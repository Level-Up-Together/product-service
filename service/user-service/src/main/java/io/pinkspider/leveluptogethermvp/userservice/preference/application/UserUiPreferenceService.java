package io.pinkspider.leveluptogethermvp.userservice.preference.application;

import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto.UserUiPreferenceRequest;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto.UserUiPreferenceResponse;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.entity.UserUiPreference;
import io.pinkspider.leveluptogethermvp.userservice.preference.infrastructure.UserUiPreferenceRepository;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "userTransactionManager", readOnly = true)
public class UserUiPreferenceService {

    private final UserUiPreferenceRepository preferenceRepository;
    private final MissionCategoryService missionCategoryService;

    /** LUT-877: 접어 둔 길드 묶음 상한 — 컬럼(1000자) 안에 들어가게 */
    static final int MAX_COLLAPSED_GUILDS = 50;

    /** 레벨업 구독 권유의 "나중에" 횟수 상한 — 웹은 2 이상인지만 본다. 터무니없는 값이 저장되지 않게 맞춘다 */
    static final int MAX_SUBSCRIPTION_OFFER_DISMISS_COUNT = 9_999;

    /** 레벨로 받는 가장 큰 값 — 이보다 크면 레벨이 아닌 값으로 보고 뺀다 (다섯 자리) */
    static final long MAX_SUBSCRIPTION_OFFER_LEVEL = 99_999L;

    /**
     * 권유한 레벨 목록 상한 — 레벨 1000 까지 10 단위로 다 권유해도 100개쯤이다. 다섯 자리 × 300개 + 쉼표 = 1,799자라 컬럼(2000자) 안에
     * 들어간다.
     */
    static final int MAX_SUBSCRIPTION_OFFER_LEVELS = 300;

    /** 조회는 행을 만들지 않는다 — 나의 미션 진입마다 호출되므로 순수 읽기 유지 */
    public UserUiPreferenceResponse getPreferences(String userId) {
        return preferenceRepository
                .findByUserId(userId)
                .map(UserUiPreferenceResponse::from)
                .orElseGet(UserUiPreferenceResponse::defaults);
    }

    /** 부분 업데이트 — null 필드는 변경하지 않는다 (알림 설정과 동일 방식) */
    @Transactional(transactionManager = "userTransactionManager")
    public UserUiPreferenceResponse updatePreferences(
            String userId, UserUiPreferenceRequest request) {
        UserUiPreference preference =
                preferenceRepository
                        .findByUserId(userId)
                        .orElseGet(
                                () ->
                                        preferenceRepository.save(
                                                UserUiPreference.createDefault(userId)));

        if (request.getMissionCompletedSectionCollapsed() != null) {
            preference.setMissionCompletedSectionCollapsed(
                    request.getMissionCompletedSectionCollapsed());
        }

        // LUT-548: 홈 피드 카테고리 필터 — 빈 배열은 "전체"(필터 해제)로 저장
        if (request.getHomeFeedCategoryIds() != null) {
            preference.setHomeFeedCategoryIds(
                    sanitizeCategoryIds(request.getHomeFeedCategoryIds()));
        }

        // LUT-632: 탑 자동 착석 설정 + 첫 안내 확인
        if (request.getTowerAutoSeat() != null) {
            preference.setTowerAutoSeat(request.getTowerAutoSeat());
        }
        if (request.getTowerAutoSeatNoticeSeen() != null) {
            preference.setTowerAutoSeatNoticeSeen(request.getTowerAutoSeatNoticeSeen());
        }
        // LUT-877: 나의 미션에서 접어 둔 길드 묶음 — 통째로 바꾼다(빈 배열 = 모두 펼침)
        if (request.getMissionCollapsedGuildIds() != null) {
            preference.setMissionCollapsedGuildIds(
                    sanitizeGuildIds(request.getMissionCollapsedGuildIds()));
        }
        // LUT-893: 자동 번역 — 화면의 기본 표시만 바꾼다(서버는 이 값과 상관없이 번역을 싣는다)
        if (request.getAutoTranslate() != null) {
            preference.setAutoTranslate(request.getAutoTranslate());
        }
        // 레벨업 구독 권유 기록 — 판정은 웹이 하고 서버는 계정 기준으로 저장만 한다. 숫자·시각은 보낸 값으로, 목록은 통째로 바꾼다
        if (request.getSubscriptionOfferDismissCount() != null) {
            preference.setSubscriptionOfferDismissCount(
                    clampDismissCount(request.getSubscriptionOfferDismissCount()));
        }
        if (request.getSubscriptionOfferLastAutoAt() != null) {
            preference.setSubscriptionOfferLastAutoAt(
                    request.getSubscriptionOfferLastAutoAt().truncatedTo(ChronoUnit.SECONDS));
        }
        if (request.getSubscriptionOfferShownLevels() != null) {
            preference.setSubscriptionOfferShownLevels(
                    sanitizeOfferLevels(request.getSubscriptionOfferShownLevels()));
        }
        log.info("UI 환경설정 수정: userId={}", userId);
        return UserUiPreferenceResponse.from(preference);
    }

    /**
     * "나중에" 횟수 — 범위 밖 값을 거절하지 않고 맞춘다(음수 → 0, 상한 초과 → 상한). 이 저장은 화면 흐름 뒤에서 조용히 돌기 때문에, 값 하나로 저장 전체를
     * 400 으로 끊지 않는다.
     */
    private int clampDismissCount(long requested) {
        return (int) Math.max(0L, Math.min(requested, MAX_SUBSCRIPTION_OFFER_DISMISS_COUNT));
    }

    /**
     * 권유한 레벨 목록 — 레벨로 볼 수 없는 값(null·0 이하·{@link #MAX_SUBSCRIPTION_OFFER_LEVEL} 초과)과 중복을 빼고 오름차순으로
     * 둔다. {@link #MAX_SUBSCRIPTION_OFFER_LEVELS} 개를 넘으면 <b>높은 레벨 쪽</b>을 남긴다 — 레벨은 올라가기만 하므로 낮은 레벨의
     * 기록은 다시 쓰이지 않는다. 거절하지 않고 다듬는다.
     */
    private List<Long> sanitizeOfferLevels(List<Long> requested) {
        List<Long> levels =
                requested.stream()
                        .filter(
                                level ->
                                        level != null
                                                && level > 0
                                                && level <= MAX_SUBSCRIPTION_OFFER_LEVEL)
                        .distinct()
                        .sorted()
                        .collect(Collectors.toCollection(ArrayList::new));
        int overflow = levels.size() - MAX_SUBSCRIPTION_OFFER_LEVELS;
        return overflow > 0 ? new ArrayList<>(levels.subList(overflow, levels.size())) : levels;
    }

    /**
     * LUT-877: 접어 둔 길드 ID — null·0 이하·중복을 빼고 {@link #MAX_COLLAPSED_GUILDS} 개까지만 둔다. 길드가 지금 있는지·가입
     * 중인지는 보지 않는다 — 탈퇴·해체된 길드 ID 가 남아도 화면은 지금 있는 길드 묶음에만 쓰므로 무시된다(길드 DB 조회에 저장이 끌려가지 않게).
     */
    private List<Long> sanitizeGuildIds(List<Long> requested) {
        return requested.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .limit(MAX_COLLAPSED_GUILDS)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * 존재하지 않는 카테고리 ID 는 400 이 아니라 조용히 걸러낸다 — 클라이언트의 카테고리 목록 캐시(30분)가 낡아 삭제된 ID 를 보낼 수 있다. 비활성 카테고리는
     * 저장하고 적용 시점에 클라이언트가 걸러낸다. 카테고리 조회 자체가 실패하면 필터링 없이 요청값(중복 제거)을 저장한다 — 저장이 메타 DB 장애에 끌려가지 않게 한다.
     */
    private List<Long> sanitizeCategoryIds(List<Long> requested) {
        List<Long> distinct =
                requested.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (distinct.isEmpty()) {
            return new ArrayList<>();
        }
        try {
            Set<Long> existing =
                    missionCategoryService.getCategoriesByIds(distinct).stream()
                            .map(MissionCategoryResponse::getId)
                            .collect(Collectors.toSet());
            return distinct.stream()
                    .filter(existing::contains)
                    .collect(Collectors.toCollection(ArrayList::new));
        } catch (Exception e) {
            log.warn("홈 피드 카테고리 검증 실패 — 요청값 그대로 저장: error={}", e.getMessage());
            return new ArrayList<>(distinct);
        }
    }
}
