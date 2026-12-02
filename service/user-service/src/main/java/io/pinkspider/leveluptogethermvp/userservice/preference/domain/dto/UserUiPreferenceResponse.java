package io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.entity.UserUiPreference;
import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record UserUiPreferenceResponse(
        Boolean missionCompletedSectionCollapsed,
        List<Long> homeFeedCategoryIds,
        Boolean towerAutoSeat,
        Boolean towerAutoSeatNoticeSeen,
        /** LUT-877: 나의 미션에서 접어 둔 길드 묶음의 길드 ID (없으면 빈 목록 = 모두 펼침) */
        List<Long> missionCollapsedGuildIds,
        /** LUT-893: 자동 번역 — 사용자 글의 번역문을 기본으로 보여 줄지 (없으면 true) */
        Boolean autoTranslate) {
    public UserUiPreferenceResponse {
        if (missionCompletedSectionCollapsed == null) {
            missionCompletedSectionCollapsed = false;
        }
        homeFeedCategoryIds =
                homeFeedCategoryIds == null ? List.of() : List.copyOf(homeFeedCategoryIds);
        // LUT-632: 탑 자동 착석은 기본 켬, 첫 안내는 기본 미확인
        if (towerAutoSeat == null) {
            towerAutoSeat = true;
        }
        if (towerAutoSeatNoticeSeen == null) {
            towerAutoSeatNoticeSeen = false;
        }
        missionCollapsedGuildIds =
                missionCollapsedGuildIds == null
                        ? List.of()
                        : List.copyOf(missionCollapsedGuildIds);
        // LUT-893: 자동 번역은 기본 켬
        if (autoTranslate == null) {
            autoTranslate = true;
        }
    }

    /** LUT-877 호환 생성자 — 자동 번역 기본값(켬) */
    public UserUiPreferenceResponse(
            Boolean missionCompletedSectionCollapsed,
            List<Long> homeFeedCategoryIds,
            Boolean towerAutoSeat,
            Boolean towerAutoSeatNoticeSeen,
            List<Long> missionCollapsedGuildIds) {
        this(
                missionCompletedSectionCollapsed,
                homeFeedCategoryIds,
                towerAutoSeat,
                towerAutoSeatNoticeSeen,
                missionCollapsedGuildIds,
                null);
    }

    /** LUT-632 호환 생성자 — 접어 둔 길드 묶음 없음(모두 펼침) */
    public UserUiPreferenceResponse(
            Boolean missionCompletedSectionCollapsed,
            List<Long> homeFeedCategoryIds,
            Boolean towerAutoSeat,
            Boolean towerAutoSeatNoticeSeen) {
        this(
                missionCompletedSectionCollapsed,
                homeFeedCategoryIds,
                towerAutoSeat,
                towerAutoSeatNoticeSeen,
                List.of());
    }

    /** LUT-548 호환 생성자 — 탑 자동 착석 기본값 */
    public UserUiPreferenceResponse(
            Boolean missionCompletedSectionCollapsed, List<Long> homeFeedCategoryIds) {
        this(missionCompletedSectionCollapsed, homeFeedCategoryIds, null, null, List.of());
    }

    /** LUT-437 호환 생성자 — 홈 피드 카테고리 필터 없음(전체) */
    public UserUiPreferenceResponse(Boolean missionCompletedSectionCollapsed) {
        this(missionCompletedSectionCollapsed, List.of());
    }

    /** 저장된 설정이 없는 유저 기본값 (프론트의 '미존재 = 펼침 / 전체 카테고리 / 자동 착석 켬 / 길드 묶음 모두 펼침 / 자동 번역 켬' 처리와 동일 결과) */
    public static UserUiPreferenceResponse defaults() {
        return new UserUiPreferenceResponse(false, List.of(), true, false, List.of(), true);
    }

    public static UserUiPreferenceResponse from(UserUiPreference preference) {
        return new UserUiPreferenceResponse(
                preference.getMissionCompletedSectionCollapsed(),
                preference.getHomeFeedCategoryIds(),
                preference.getTowerAutoSeat(),
                preference.getTowerAutoSeatNoticeSeen(),
                preference.getMissionCollapsedGuildIds(),
                preference.getAutoTranslate());
    }
}
