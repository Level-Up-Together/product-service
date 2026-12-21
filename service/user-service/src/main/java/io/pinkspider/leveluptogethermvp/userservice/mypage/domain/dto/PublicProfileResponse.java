package io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.dto.TranslationInfo;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 공개 프로필 응답 DTO (타인이 볼 수 있는 정보) */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class PublicProfileResponse {

    private String userId;
    private String nickname;
    private String profileImageUrl;
    private String bio;

    /** LUT-937: 다른 사람 프로필에서만 — 자기소개를 읽는 사람 언어로 번역한 결과(번역하지 않았으면 필드가 없다). 본인 프로필은 원문이다. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private TranslationInfo translation;

    private EquippedTitleInfo leftTitle;
    private EquippedTitleInfo rightTitle;

    // LUT-904: 닉네임 옆 국기 — 국가를 고르고 표시를 켠 경우에만 ISO alpha-2 코드, 아니면 null (본인 프로필도 같은 규칙)
    private String countryCode;

    // 레벨 정보
    private Integer level;

    // LUT-348: 레벨에서 환산한 희귀도 등급 (상점 할증 기준)
    private String rarity;

    // 통계 정보
    private LocalDate startDate;
    private Long daysSinceJoined;
    private Integer clearedMissionsCount;
    private Integer acquiredTitlesCount;

    // LUT-340: 친구 수 (탈퇴 유저 제외 — 친구 목록 개수와 동일)
    private Integer friendsCount;

    // LUT-555: 현재 연속 출석 일수 (attendance_record 체인 — 업적 화면 "현재 n일 출석중"과 동일, 오늘·어제 출석 없으면 0)
    private Integer consecutiveDays;

    // LUT-717: 연속 실천 일수 — 하루 미션 1개 이상 완료(유저 로컬 자정·완료 시각 기준). 오늘 미수행이면 어제까지 값, 그 전이면 0 / 최장
    private Integer practiceStreakDays;
    private Integer maxPracticeStreakDays;

    // 소속 길드 목록
    private java.util.List<GuildInfo> guilds;

    // 본인 여부
    @JsonProperty("is_owner")
    private Boolean isOwner;

    // LUT-455: 구독자 여부 (구독자 뱃지 표시용 — 활성/유예기간이면 true)
    @JsonProperty("is_subscriber")
    private Boolean isSubscriber;

    // 친구 관계 상태 (NONE, PENDING_SENT, PENDING_RECEIVED, ACCEPTED)
    private String friendshipStatus;

    // 친구 요청 ID (PENDING_RECEIVED일 때 수락/거절에 사용)
    private Long friendRequestId;

    // 신고 처리중 여부
    private Boolean isUnderReview;

    // LUT-257: 현재 실시간 진행중인 미션 (없으면 null)
    private InProgressMissionInfo inProgressMission;

    // LUT-296: 장착중 아이템 목록 (타입당 최대 1개, 없으면 빈 배열)
    private java.util.List<EquippedItemInfo> equippedItems;

    /**
     * LUT-257: 현재 진행중인 미션 정보. 조회자에게 비노출(is_visible=false)이면 미션ID/미션명은 null 로 마스킹되어 내려간다 (프론트는 "비공개
     * 미션 진행중" 표시). 카테고리(category_id/category_name)는 공개범위와 무관하게 항상 내려간다 (LUT-283).
     */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class InProgressMissionInfo {
        private Long missionId;
        private Long categoryId;
        private String categoryName;
        private String title;
        private String visibility;

        @JsonProperty("is_visible")
        private Boolean isVisible;

        private java.time.LocalDateTime startedAt;

        /**
         * LUT-946: 미션 이름을 읽는 사람 언어로 번역한 결과(캘린더 블록과 같은 모양 — {@code title} 만). 보이지 않는 미션·읽는 사람이 만든
         * 미션·어드민이 그 언어 제목을 채운 미션은 번역하지 않는다(없음 또는 {@code is_translated: false}).
         */
        @com.fasterxml.jackson.annotation.JsonInclude(
                com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        @lombok.Setter
        private io.pinkspider.global.translation.dto.TranslationInfo translation;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class EquippedTitleInfo {
        private Long titleId;
        private String name;
        private String nameEn;
        private String nameAr;
        private String nameJa;
        private String nameZh;
        private String displayName;
        private String rarity;
        private String colorCode;
        private String iconUrl;
    }

    /** LUT-296: 장착중 아이템 정보. 다국어 이름은 원본 그대로 내려 프론트에서 locale 처리한다. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class EquippedItemInfo {
        private Long shopItemId;
        private String name;
        private String nameEn;
        private String nameAr;
        private String nameJa;
        private String nameZh;
        private String description;
        private String descriptionEn;
        private String descriptionAr;
        private String descriptionJa;
        private String descriptionZh;
        private String itemType;
        private String rarity;
        private String imageUrl;
        private String imagePosition;

        /** LUT-342: EFFECT 타입 전용 이펙트 코드 — 웹 이펙트 렌더링 식별자 (그 외 타입은 null) */
        private String effectCode;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class GuildInfo {
        private Long guildId;
        private String name;
        private String imageUrl;
        private Integer level;
        private Integer memberCount;

        /**
         * LUT-945: 길드 이름을 읽는 사람 언어로 번역한 결과(길드 화면의 {@code translation} 과 같은 모양 — {@code title} = 길드
         * 이름, 소개는 없다). 번역하지 않았거나 내 프로필에서 내가 마스터인 길드면 필드가 없다.
         */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private TranslationInfo translation;
    }
}
