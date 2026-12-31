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

    /**
     * 화면이 <b>이미 보여 주고 있는 미션 이름</b>(대표 제목 그대로 — 한 값이 여러 독자에게 나가 독자별로 현지화하지 못한 것)을 읽는 사람 언어로 번역한다. 탑의
     * '미션 중' 카드(LUT-1006)가 쓴다 — 이름은 방 전체에 한 번 브로드캐스트되고, 받는 쪽이 자기 언어의 이름만 따로 조회한다.
     *
     * <p>{@link #translateTitles} 와 다른 점 둘:
     *
     * <ul>
     *   <li><b>보여 준 제목이 지금 미션 제목과 같을 때만</b> 돌려준다. 수행 중에 이름을 바꿨으면 번역은 지금 제목으로 만든 다른 글이라 싣지 않는다 (캘린더
     *       블록의 고정 미션과 같은 규칙). 같은 미션을 이름 바꾸기 전후에 시작한 두 사람이 한 화면에 있을 수 있어, 미션이 아니라 <b>화면의 항목(
     *       키)</b>마다 견준다.
     *   <li>어드민이 읽는 사람 언어의 제목을 채운 미션(미션북·시스템 미션의 title_en 등)은 "원문"이 아니라 <b>그 제목</b>을 돌려준다({@code
     *       is_translated: true}). {@code translateTitles} 를 쓰는 화면은 응답의 제목이 이미 그 언어라 원문으로 두지만, 여기는
     *       화면에 대표 제목이 보이고 있다. <b>만든 사람이 읽는 사람이어도 같다</b>(LUT-1021) — 미션북에서 가져온 미션·추천 미션은 가져온 사람이 만든
     *       사람으로 적힌다.
     * </ul>
     *
     * 그 밖의 규칙은 같다 — 제목만, 읽는 사람이 직접 쓴 미션은 원문({@code is_translated: false} — 그런 미션에는 언어별 제목이 없다), 원문
     * 언어가 읽는 사람 언어와 같으면 건너뜀, 번역 캐시는 미션 화면과 같은 행.
     *
     * @param shown 호출자가 정한 키(예: 탑 점유자 ID) → 그 항목이 보여 주는 미션과 제목 (보는 사람에게 보이는 미션만 넘긴다)
     * @param viewerId 읽는 사람 (비로그인 null)
     * @param acceptLanguage Accept-Language 헤더 (기기·브라우저 언어는 {@code ContentLocaleContextHolder} 가
     *     정한다)
     * @return 키 → 번역 (없는 미션·제목이 바뀐 미션의 키는 빠진다). 실패하면 빈 맵 — 화면은 원문으로 그린다
     */
    <K> Map<K, TranslationInfo> translateShownTitles(
            Map<K, ShownMissionTitle> shown, String viewerId, String acceptLanguage);

    /**
     * 화면의 한 항목이 보여 주고 있는 미션 이름.
     *
     * @param missionId 미션 ID
     * @param title 그 항목이 보여 주는 원문 제목 (보여 주기 시작할 때의 대표 제목)
     */
    record ShownMissionTitle(Long missionId, String title) {}
}
