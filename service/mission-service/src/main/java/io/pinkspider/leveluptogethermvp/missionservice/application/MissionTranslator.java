package io.pinkspider.leveluptogethermvp.missionservice.application;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * LUT-894: 다른 사람이 만든 미션의 번역({@code translation}) — 제목·설명(대표 컬럼). 규칙은 피드·길드 글과 같다({@link
 * TranslationService}: 원문 언어가 읽는 사람 언어와 같으면 건너뛰기·글자 2개 기준·캐시 3단계).
 *
 * <p>번역하지 않는 미션 (원문 = {@code is_translated: false}):
 *
 * <ul>
 *   <li>내가 만든 미션 — 내 미션은 원문
 *   <li>어드민이 읽는 사람 언어의 제목·설명을 따로 채운 미션(시스템 미션의 title_en 등) — 응답 title·description 이 이미 그 언어
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class MissionTranslator {

    private final TranslationService translationService;

    /**
     * 미션 목록을 한 번에 번역해 응답에 싣는다 (Google 호출은 캐시 미스만 모아 목록당 1회).
     *
     * @param missions 응답을 만든 미션 (응답과 ID 로 짝짓는다)
     * @param responses 번역을 실을 응답
     * @param viewerId 읽는 사람 (비로그인 null)
     * @param acceptLanguage Accept-Language 헤더 (없으면 기본 언어 영어 — 피드와 같다). LUT-895: 기기·브라우저 언어({@code
     *     X-Content-Language})가 있으면 그 언어로 번역한다({@link ContentLocaleContextHolder#targetLocale}) —
     *     어드민 다국어 문구(title_en 등)는 기본 언어(en·ar·ja·zh 간체)뿐이라 그 밖 언어 독자에게는 대표 컬럼을 번역한다
     */
    public void apply(
            Collection<Mission> missions,
            Collection<MissionResponse> responses,
            String viewerId,
            String acceptLanguage) {
        if (missions.isEmpty() || responses.isEmpty()) {
            return;
        }
        Map<Long, TranslationInfo> translations = translate(missions, viewerId, acceptLanguage);
        for (MissionResponse response : responses) {
            TranslationInfo translation = translations.get(response.getId());
            if (translation != null) {
                response.setTranslation(translation);
            }
        }
    }

    /** 미션 ID → 번역 (내가 만든 미션·어드민 다국어 문구가 있는 미션은 원문) */
    public Map<Long, TranslationInfo> translate(
            Collection<Mission> missions, String viewerId, String acceptLanguage) {
        return translate(missions, viewerId, acceptLanguage, false);
    }

    /**
     * LUT-914: 미션 ID → <b>제목만</b> 번역 — 캘린더 블록처럼 미션 이름만 보여 주는 곳. 설명은 Google 에 보내지 않고, 번역 캐시는 {@link
     * #translate} 가 쓰는 제목 행을 함께 쓴다(같은 미션·같은 필드·같은 원문 해시). 결과의 {@code content} 는 없다.
     *
     * <p>원문으로 두는 미션: 내가 만든 미션, 어드민이 읽는 사람 언어의 제목을 채운 미션({@link Mission#hasLocalizedTitle} — 설명만 채운
     * 미션은 제목이 대표 컬럼이라 번역한다).
     */
    public Map<Long, TranslationInfo> translateTitles(
            Collection<Mission> missions, String viewerId, String acceptLanguage) {
        return translate(missions, viewerId, acceptLanguage, true);
    }

    /**
     * LUT-1006: 미션 ID → 제목 번역 — 화면이 <b>대표 제목(현지화 전)을 그대로 보여 주고 있는 곳</b>(탑의 '미션 중' 카드: 한 값이 방 전체에
     * 브로드캐스트돼 독자별로 현지화하지 못한다). {@link #translateTitles} 와 다른 점은 하나다 — 어드민이 읽는 사람 언어의 제목을 채운 미션은
     * "원문"이 아니라 <b>그 제목</b>을 돌려준다({@code is_translated: true}, Google 을 부르지 않는다). {@code
     * translateTitles} 가 그런 미션을 원문으로 두는 까닭은 응답의 제목이 이미 그 언어이기 때문인데, 여기서는 화면에 대표 제목(한국어)이 보이고 있다.
     *
     * <p>읽는 사람이 직접 쓴 미션은 여기서도 원문이다(내 미션은 원문). 그 밖(Google 번역·같은 언어 건너뛰기·캐시)은 {@code translateTitles}
     * 그대로.
     *
     * <p>LUT-1021: <b>그 언어 제목이 있는 미션은 만든 사람이 읽는 사람이어도 그 제목</b>을 돌려준다. 미션북에서 가져온 미션·추천 미션은 {@code
     * creator_id} 가 가져온 사람이지만 글은 어드민이 언어별로 쓴 것이고, 다른 화면(미션 목록·시작 시트·프로필·랭킹 — {@link
     * Mission#getLocalizedTitle})도 만든 사람을 가리지 않고 그 언어 제목을 보여 준다. 사용자가 직접 쓴 미션에는 언어별 제목이 없어(생성·수정
     * 요청에 그 칸이 없다) 이 규칙에 걸리지 않는다. 만든 사람이면 이 규칙을 건너뛰게 두면, 미션북 미션을 수행 중인 사람은 탑의 자기 카드만 대표 제목(한국어)으로
     * 남는다 — 같은 방의 다른 사람에게는 그 언어 제목으로 보이는데.
     */
    public Map<Long, TranslationInfo> translateRepresentativeTitles(
            Collection<Mission> missions, String viewerId, String acceptLanguage) {
        Map<Long, TranslationInfo> result =
                new HashMap<>(translate(missions, viewerId, acceptLanguage, true));
        String targetLocale = ContentLocaleContextHolder.targetLocale(acceptLanguage);
        for (Mission mission : missions) {
            if (mission.hasLocalizedTitle(targetLocale)) {
                result.put(
                        mission.getId(),
                        TranslationInfo.builder()
                                .title(mission.getLocalizedTitle(targetLocale))
                                .sourceLocale(mission.getSourceLocale())
                                .targetLocale(targetLocale)
                                .isTranslated(true)
                                .build());
            }
        }
        return result;
    }

    private Map<Long, TranslationInfo> translate(
            Collection<Mission> missions,
            String viewerId,
            String acceptLanguage,
            boolean titleOnly) {
        String targetLocale = ContentLocaleContextHolder.targetLocale(acceptLanguage);
        List<TranslationService.BatchItem> items = new ArrayList<>();
        Map<Long, TranslationInfo> original = new HashMap<>();
        for (Mission mission : missions) {
            boolean localized =
                    titleOnly
                            ? mission.hasLocalizedTitle(targetLocale)
                            : mission.hasLocalizedText(targetLocale);
            if ((viewerId != null && viewerId.equals(mission.getCreatorId())) || localized) {
                original.put(
                        mission.getId(), TranslationInfo.notTranslated(mission.getSourceLocale()));
            } else {
                items.add(
                        new TranslationService.BatchItem(
                                mission.getId(),
                                mission.getTitle(),
                                titleOnly ? null : mission.getDescription(),
                                mission.getSourceLocale()));
            }
        }
        Map<Long, TranslationInfo> result =
                new HashMap<>(
                        translationService.translateContents(
                                ContentType.MISSION, items, targetLocale));
        for (TranslationService.BatchItem item : items) {
            result.putIfAbsent(
                    item.contentId(), TranslationInfo.notTranslated(item.sourceLocale()));
        }
        result.putAll(original);
        return result;
    }
}
