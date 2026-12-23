package io.pinkspider.leveluptogethermvp.towerservice.application;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource.ShownMissionTitle;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerEntryException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerMissionTranslationResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerOccupant;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerOccupantRepository;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresence;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresenceService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

/**
 * LUT-1006: 탑 '미션 중' 카드의 미션 이름을 <b>읽는 사람 언어로</b> — 받는 쪽이 따로 조회한다.
 *
 * <p>미션 이름은 presence 에 실려 방 전체에 한 번 브로드캐스트된다({@code ENTER}·{@code USER_STATE}·스냅샷). 받는 사람마다 언어가 달라
 * 그 값 하나로는 번역할 수 없어, 예전엔 다른 언어 화면에도 원문 이름이 보였다. 5개 언어 이름을 함께 싣지 않고 조회로 푼 까닭: 기기 언어가 5개 밖인 독자({@code
 * X-Content-Language})를 못 덮고, "내가 만든 미션은 원문" 같은 규칙이 읽는 사람마다 다르며, 아무도 안 읽는 언어까지 미션 시작마다 번역하게 된다.
 * 스냅샷에 넣지 않은 까닭: 첫 번역은 Google 호출이라 방 입장이 그만큼 늦어질 수 있다. 채팅 묶음 번역과 같은 방식이다 — 화면이 보이는 점유자만 모아 부른다.
 *
 * <p>미션은 presence 의 {@code missionId}(서버만 본다)로 찾고, 번역은 미션 서비스의 {@link
 * MissionTitleTranslationSource} 가 한다(탑은 미션 저장소를 직접 보지 않는다). 번역 규칙은 그쪽 것 그대로다.
 *
 * <p>LUT-1021: <b>요청한 사람 자신의 점유자도 돌려준다</b>(요청에 들어 있으면). 예전엔 "내 미션은 원문"이라며 내 점유자를 통째로 뺐는데, 내가 수행하는
 * 미션이 내가 쓴 미션은 아니다 — 길드 마스터가 만든 길드 미션이나 어드민이 언어별 제목을 넣은 미션북·추천·시스템 미션을 하고 있으면 같은 미션이 미션 시작 시트에서는 그
 * 언어 이름으로, 내 카드에서는 원문으로 보였다. 기준은 다른 화면(프로필·랭킹·시작 시트)과 같다 — <b>내가 직접 쓴 미션은 원문({@code is_translated:
 * false}), 남이 만든 미션은 번역 이름, 언어별 제목이 있는 미션은 그 제목</b>. 판정은 미션 서비스가 읽는 사람으로 한다. 여기서는 누구의 카드인지 가리지 않는다.
 *
 * <p><b>트랜잭션을 걸지 않는다</b> — 번역은 Google 호출일 수 있어 탑 DB 연결을 붙든 채 기다리지 않는다(점유자 조회는 저장소가 자기 트랜잭션으로 끝낸다).
 * <b>다른 스레드로 넘기지도 않는다</b> — 읽는 사람 언어({@code ContentLocaleContextHolder})가 요청 스레드에 묶여 있다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TowerMissionTranslationService {

    /** 한 번에 조회할 수 있는 점유자 수 — 방 정원(기본 30)보다 넉넉하게, 채팅 묶음 번역과 같은 상한 */
    public static final int MAX_OCCUPANT_IDS = 50;

    private final TowerOccupantRepository occupantRepository;
    private final TowerPresenceService presenceService;
    private final MissionTitleTranslationSource missionTitleTranslationSource;

    /**
     * @param instanceId 방(인스턴스) ID
     * @param userId 읽는 사람 (방문객 null)
     * @param visitorKey 방문객 세션 키 (로그인 유저는 무시)
     * @param occupantIds 번역을 볼 점유자 ID — 쉼표로 구분한 숫자 1~{@value #MAX_OCCUPANT_IDS}개
     * @param acceptLanguage Accept-Language 헤더 (기기·브라우저 언어는 {@code ContentLocaleContextHolder})
     * @throws TowerEntryException 점유자 ID 형식 오류 400 {@code 150211} · 그 방의 점유자가 아님 403 {@code 150205}
     */
    public TowerMissionTranslationResponse translate(
            Long instanceId,
            @Nullable String userId,
            @Nullable String visitorKey,
            @Nullable String occupantIds,
            @Nullable String acceptLanguage) {
        Set<Long> requested = parseOccupantIds(occupantIds);
        requireOccupant(instanceId, userId, visitorKey);

        Map<Long, ShownMissionTitle> shown = shownTitles(instanceId, requested);
        if (shown.isEmpty()) {
            return TowerMissionTranslationResponse.empty();
        }
        Map<Long, TranslationInfo> translations;
        try {
            translations =
                    missionTitleTranslationSource.translateShownTitles(
                            shown, userId, acceptLanguage);
        } catch (RuntimeException e) {
            // 번역이 안 돼도 화면은 원문으로 그린다 — 오류로 올리지 않는다
            log.warn(
                    "[tower] 미션 이름 번역 실패 — 원문으로: instanceId={} count={} error={}",
                    instanceId,
                    shown.size(),
                    e.getMessage());
            return TowerMissionTranslationResponse.empty();
        }
        List<TowerMissionTranslationResponse.Item> items = new ArrayList<>();
        if (translations != null) {
            for (Long occupantId : shown.keySet()) { // 요청한 순서
                TranslationInfo translation = translations.get(occupantId);
                if (translation != null) {
                    items.add(new TowerMissionTranslationResponse.Item(occupantId, translation));
                }
            }
        }
        return new TowerMissionTranslationResponse(items);
    }

    /** 쉼표로 구분한 숫자 1~50개 — 비었거나, 숫자가 아니거나, 넘치면 400. 같은 ID 는 한 번만(요청한 순서 유지) */
    private static Set<Long> parseOccupantIds(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            throw TowerEntryException.invalidOccupantIds(MAX_OCCUPANT_IDS);
        }
        String[] tokens = raw.split(",", -1);
        if (tokens.length > MAX_OCCUPANT_IDS) {
            throw TowerEntryException.invalidOccupantIds(MAX_OCCUPANT_IDS);
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (String token : tokens) {
            String value = token.trim();
            // 숫자(0~9)만, 18자리까지 — Long 범위를 넘는 값을 파싱하다 터지지 않게
            if (value.isEmpty()
                    || value.length() > 18
                    || !value.chars().allMatch(c -> c >= '0' && c <= '9')) {
                throw TowerEntryException.invalidOccupantIds(MAX_OCCUPANT_IDS);
            }
            ids.add(Long.parseLong(value));
        }
        return ids;
    }

    /** 스냅샷과 같은 권한 — 그 방의 점유자(로그인 유저 또는 방문객 키)만 */
    private void requireOccupant(
            Long instanceId, @Nullable String userId, @Nullable String visitorKey) {
        Optional<TowerOccupant> me =
                userId != null
                        ? occupantRepository.findByUserId(userId)
                        : (visitorKey == null || visitorKey.isBlank()
                                ? Optional.empty()
                                : occupantRepository.findByVisitorKey(visitorKey));
        if (me.isEmpty() || !me.get().getInstanceId().equals(instanceId)) {
            throw TowerEntryException.notInInstance();
        }
    }

    /**
     * 요청한 점유자 중 번역할 이름이 있는 사람 — 점유자 ID → (미션 ID, 화면에 보이는 제목), 요청한 순서.
     *
     * <p>뺀다: 그 방에 없는 ID · 미션 중이 아니거나 미션 정보가 없는 사람(휴식·비공개 미션) · 미션 ID 를 모르는 presence(배포 전에 쓰인 것, 롤링
     * 배포 중 옛 서버가 다시 쓴 것, Redis 유실 뒤 다시 만든 것). 요청한 사람 자신의 점유자도 같은 기준으로 본다(LUT-1021 — 따로 빼지 않는다).
     */
    private Map<Long, ShownMissionTitle> shownTitles(Long instanceId, Set<Long> requested) {
        Map<Long, TowerPresence> inRoom = new HashMap<>();
        for (TowerPresence presence : presenceService.listRaw(instanceId)) {
            if (presence.occupantId() != null) {
                inRoom.put(presence.occupantId(), presence);
            }
        }
        Map<Long, ShownMissionTitle> shown = new LinkedHashMap<>();
        for (Long occupantId : requested) {
            TowerPresence presence = inRoom.get(occupantId);
            if (presence == null
                    || !TowerPresence.STATE_MISSION.equals(presence.state())
                    || presence.mission() == null
                    || presence.mission().title() == null
                    || presence.missionId() == null) {
                continue;
            }
            shown.put(
                    occupantId,
                    new ShownMissionTitle(presence.missionId(), presence.mission().title()));
        }
        return shown;
    }
}
