package io.pinkspider.global.translation.mission;

import io.pinkspider.global.translation.dto.TranslationInfo;
import java.util.Collection;
import java.util.Map;

/**
 * LUT-946: 다른 서비스가 보여 주는 미션 이름(프로필·랭킹의 진행 중 미션)을 읽는 사람 언어로 번역한다.
 *
 * <p>미션을 가진 서비스(mission-service)가 구현한다 — 프로필(user)·랭킹(gamification)이 미션 저장소를 직접 보지 않게 한다. 규칙은 캘린더
 * 블록(LUT-914 {@code MissionTranslator.translateTitles})과 같다: 제목만 번역하고, 읽는 사람이 만든 미션·어드민이 읽는 사람 언어의
 * 제목을 채운 미션은 원문({@code is_translated: false}). 번역 캐시는 미션 화면과 같은 행을 쓴다.
 */
public interface MissionTitleTranslationSource {

    /**
     * @param missionIds 이름을 번역할 미션 (보는 사람에게 보이는 미션만 넘긴다)
     * @param viewerId 읽는 사람 (비로그인 null)
     * @param acceptLanguage Accept-Language 헤더 (기기·브라우저 언어는 {@code ContentLocaleContextHolder} 가
     *     정한다)
     * @return 미션 ID → 번역 (없는 미션은 빠진다). 실패하면 빈 맵 — 화면은 원문으로 그린다
     */
    Map<Long, TranslationInfo> translateTitles(
            Collection<Long> missionIds, String viewerId, String acceptLanguage);
}
