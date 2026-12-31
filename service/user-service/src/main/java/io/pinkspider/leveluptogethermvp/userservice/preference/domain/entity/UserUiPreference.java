package io.pinkspider.leveluptogethermvp.userservice.preference.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.userservice.core.converter.LongListConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

/**
 * LUT-437: 유저 UI 환경설정 (기기 간 동기화용).
 *
 * <p>알림 설정(notification_preference)과 달리 순수 화면 토글만 담는다. 앞으로 생길 다른 UI 토글도 이 테이블에 컬럼을 추가해 재사용한다.
 */
@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "user_ui_preference",
        indexes = @Index(name = "idx_user_ui_pref_user", columnList = "user_id", unique = true))
@Comment("유저 UI 환경설정")
public class UserUiPreference extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("ID")
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false, unique = true)
    @Comment("사용자 ID")
    private String userId;

    @Column(name = "mission_completed_section_collapsed")
    @Comment("나의 미션 '오늘 완료한 미션' 섹션 접힘 여부")
    @lombok.Builder.Default
    private Boolean missionCompletedSectionCollapsed = false;

    /** LUT-548: 홈 피드 카테고리 필터 — 빈 목록이 "전체". 쉼표 구분 문자열 컬럼(비면 NULL). */
    @Convert(converter = LongListConverter.class)
    @Column(name = "home_feed_category_ids", length = 500)
    @Comment("홈 피드 카테고리 필터 (쉼표 구분 카테고리 ID, 비면 전체)")
    @lombok.Builder.Default
    private List<Long> homeFeedCategoryIds = new ArrayList<>();

    /** LUT-632: 탑 자동 착석 — 탑 밖에서 미션을 시작하면 탑에 앉힌다 (기본 켬). 끄면 앉히지 않는다 */
    @Column(name = "tower_auto_seat", nullable = false)
    @Comment("탑 자동 착석 (기본 켬)")
    @lombok.Builder.Default
    private Boolean towerAutoSeat = true;

    /** LUT-632/713: 탑 자동 착석 첫 안내를 봤는지 */
    @Column(name = "tower_auto_seat_notice_seen", nullable = false)
    @Comment("탑 자동 착석 첫 안내 확인 여부")
    @lombok.Builder.Default
    private Boolean towerAutoSeatNoticeSeen = false;

    /** LUT-877: 나의 미션에서 접어 둔 길드 묶음 — 빈 목록이 "모두 펼침". 쉼표 구분 문자열 컬럼(비면 NULL). */
    @Convert(converter = LongListConverter.class)
    @Column(name = "mission_collapsed_guild_ids", length = 1000)
    @Comment("나의 미션에서 접어 둔 길드 묶음의 길드 ID (쉼표 구분, 비면 모두 펼침)")
    @lombok.Builder.Default
    private List<Long> missionCollapsedGuildIds = new ArrayList<>();

    /** LUT-893: 자동 번역 — 사용자 글의 번역문을 기본으로 보여 줄지 (기본 켬). 화면 표시만 바꾸고 서버는 이 값과 상관없이 번역을 싣는다 */
    @Column(name = "auto_translate", nullable = false)
    @Comment("자동 번역 — 사용자 글의 번역문을 기본으로 보여 줄지 (기본 켬)")
    @lombok.Builder.Default
    private Boolean autoTranslate = true;

    /**
     * 레벨업 구독 권유 — 구독 화면의 "나중에" 를 누른 횟수 (기본 0). 권유를 띄울지는 웹이 판정하고 서버는 계정 기준으로 저장만 한다 (기기 저장만 하면
     * 재설치·다른 기기에서 다시 권유한다).
     */
    @Column(name = "subscription_offer_dismiss_count", nullable = false)
    @Comment("레벨업 구독 권유 '나중에' 누른 횟수 (기본 0)")
    @lombok.Builder.Default
    private Integer subscriptionOfferDismissCount = 0;

    /** 레벨업 구독 권유 — 마지막으로 구독 화면에 자동 이동한 시각 (UTC, 초 단위). 한 번도 없으면 NULL */
    @Column(name = "subscription_offer_last_auto_at")
    @Comment("레벨업 구독 권유 — 구독 화면에 마지막으로 자동 이동한 시각 (UTC, 없으면 NULL)")
    private LocalDateTime subscriptionOfferLastAutoAt;

    /** 레벨업 구독 권유 — 이미 권유한 레벨 (오름차순). 빈 목록이 "없음". 쉼표 구분 문자열 컬럼(비면 NULL). */
    @Convert(converter = LongListConverter.class)
    @Column(name = "subscription_offer_shown_levels", length = 2000)
    @Comment("레벨업 구독 권유 — 이미 권유한 레벨 목록 (쉼표 구분, 비면 없음)")
    @lombok.Builder.Default
    private List<Long> subscriptionOfferShownLevels = new ArrayList<>();

    public static UserUiPreference createDefault(String userId) {
        return UserUiPreference.builder().userId(userId).build();
    }
}
