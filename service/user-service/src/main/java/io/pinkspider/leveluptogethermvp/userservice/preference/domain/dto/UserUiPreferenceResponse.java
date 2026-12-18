package io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.entity.UserUiPreference;
import java.time.LocalDateTime;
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
        Boolean autoTranslate,
        /** 레벨업 구독 권유 — 구독 화면의 "나중에" 를 누른 횟수 (없으면 0) */
        Integer subscriptionOfferDismissCount,
        /**
         * 레벨업 구독 권유 — 마지막으로 구독 화면에 자동 이동한 시각 (UTC, 없으면 null). <b>null 이어도 응답에 싣는다</b> — 웹은 세 필드 중
         * 하나라도 있으면 이 값을 지원하는 서버로 본다
         */
        LocalDateTime subscriptionOfferLastAutoAt,
        /** 레벨업 구독 권유 — 이미 권유한 레벨 목록, 오름차순 (없으면 빈 목록) */
        List<Long> subscriptionOfferShownLevels) {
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
        // 레벨업 구독 권유 기록 — 없으면 0 · 없음(null) · 빈 목록
        if (subscriptionOfferDismissCount == null) {
            subscriptionOfferDismissCount = 0;
        }
        subscriptionOfferShownLevels =
                subscriptionOfferShownLevels == null
                        ? List.of()
                        : List.copyOf(subscriptionOfferShownLevels);
    }

    /** LUT-893 호환 생성자 — 레벨업 구독 권유 기록 없음(0 · 없음 · 빈 목록) */
    public UserUiPreferenceResponse(
            Boolean missionCompletedSectionCollapsed,
            List<Long> homeFeedCategoryIds,
            Boolean towerAutoSeat,
            Boolean towerAutoSeatNoticeSeen,
            List<Long> missionCollapsedGuildIds,
            Boolean autoTranslate) {
        this(
                missionCompletedSectionCollapsed,
                homeFeedCategoryIds,
                towerAutoSeat,
                towerAutoSeatNoticeSeen,
                missionCollapsedGuildIds,
                autoTranslate,
                null,
                null,
                null);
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

    /**
     * 저장된 설정이 없는 유저 기본값 (프론트의 '미존재 = 펼침 / 전체 카테고리 / 자동 착석 켬 / 길드 묶음 모두 펼침 / 자동 번역 켬 / 구독 권유 기록 없음'
     * 처리와 동일 결과)
     */
    public static UserUiPreferenceResponse defaults() {
        return new UserUiPreferenceResponse(
                false, List.of(), true, false, List.of(), true, 0, null, List.of());
    }

    public static UserUiPreferenceResponse from(UserUiPreference preference) {
        return new UserUiPreferenceResponse(
                preference.getMissionCompletedSectionCollapsed(),
                preference.getHomeFeedCategoryIds(),
                preference.getTowerAutoSeat(),
                preference.getTowerAutoSeatNoticeSeen(),
                preference.getMissionCollapsedGuildIds(),
                preference.getAutoTranslate(),
                preference.getSubscriptionOfferDismissCount(),
                preference.getSubscriptionOfferLastAutoAt(),
                preference.getSubscriptionOfferShownLevels());
    }
}
