package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentIssue;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

/**
 * 유저 구독 (LUT-450)
 *
 * <p>유저당 1행 — 갱신/플랜 변경/해지는 이 행을 갱신한다(이력은 스토어가 원장). 상태는 컬럼으로 저장하지 않고 {@link
 * #resolveStatus(LocalDateTime)}로 시각 기준 파생한다 — 만료·유예 전환은 시간 경과만으로 일어나므로 상태 컬럼은 필연적으로 낡는다.
 *
 * <p>프론트의 구독 상태 단일 출처는 {@code GET /api/v1/subscriptions/me} — 결제 응답으로 로컬 상태를 갱신하는 패턴(다이아 잔액 방식)을 쓰면
 * 자동갱신·해지 시점에 서버와 어긋난다.
 */
@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "user_subscription",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uk_user_subscription_user",
                    columnNames = {"user_id"}),
            // LUT-451: 같은 스토어 원구독을 두 계정이 나눠 갖는 것을 DB 레벨에서도 차단
            @UniqueConstraint(
                    name = "uk_user_subscription_original_tx",
                    columnNames = {"original_transaction_id"}),
            @UniqueConstraint(
                    name = "uk_user_subscription_purchase_token",
                    columnNames = {"purchase_token"})
        })
@Comment("유저 구독 (LUT-450)")
public class UserSubscription extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("구독 ID")
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false)
    @Comment("사용자 ID")
    private String userId;

    @NotNull
    @Column(name = "platform", nullable = false, length = 10)
    @Comment("결제 플랫폼 (ios|android)")
    private String platform;

    @NotNull
    @Column(name = "product_id", nullable = false, length = 100)
    @Comment("스토어 상품 ID (ios: membership_1m|membership_1y, android: membership)")
    private String productId;

    @Column(name = "base_plan_id", length = 50)
    @Comment("Android base plan ID (1m|1y) — iOS는 null")
    private String basePlanId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "plan", nullable = false, length = 20)
    @Comment("내부 플랜 (MONTHLY|ANNUAL)")
    private SubscriptionPlan plan;

    @NotNull
    @Column(name = "started_at", nullable = false)
    @Comment("최초 구독 시작 시각")
    private LocalDateTime startedAt;

    @NotNull
    @Column(name = "expires_at", nullable = false)
    @Comment("만료 시각 (갱신 시 연장)")
    private LocalDateTime expiresAt;

    @NotNull
    @Column(name = "auto_renew", nullable = false)
    @Comment("자동갱신 여부")
    private Boolean autoRenew;

    @Column(name = "grace_period_expires_at")
    @Comment("유예기간 종료 시각 (결제 재시도 중 — null이면 유예 없음)")
    private LocalDateTime gracePeriodExpiresAt;

    @NotNull
    @Column(name = "trial_used", nullable = false)
    @Comment("무료 체험 사용 여부")
    private Boolean trialUsed;

    @Column(name = "original_transaction_id", length = 500)
    @Comment("iOS originalTransactionId — 갱신 웹훅(ASSN V2) 매칭 키")
    private String originalTransactionId;

    @Column(name = "purchase_token", length = 1000)
    @Comment("Android purchaseToken — 갱신 웹훅(RTDN) 매칭 키")
    private String purchaseToken;

    /**
     * LUT-666: 스토어 테스트 결제 — iOS Sandbox(TestFlight·샌드박스 계정) / Google 라이선스 테스터. 결제 단위가 아니라 구매(스토어
     * 키)의 성질이라 행에 두고, 결제 이력은 기록 시점의 이 값을 복사한다. KPI 구독·매출 집계에서 제외한다.
     */
    @NotNull
    @Column(name = "test_purchase", nullable = false)
    @Comment("스토어 테스트 결제 여부 — iOS Sandbox·Google 라이선스 테스터 (LUT-666)")
    @Builder.Default
    private Boolean testPurchase = false;

    /**
     * LUT-1013: 결제 보류 — 스토어가 결제 실패로 혜택을 멈춘 채 결제를 기다리는 상태(Google 계정 보류 / iOS 결제 재시도). 예전엔 이 상태가 그냥
     * 만료({@code EXPIRED})와 구분되지 않아, 결제가 거절된 사용자가 안내 없이 "구독이 취소됐다"고 느꼈다.
     *
     * <p><b>안내용 표시일 뿐이다</b> — 권한({@link #isEntitled}), 원장, KPI, 스티펜드는 이 값을 보지 않는다. 화면에 보일지는 {@link
     * #resolvePaymentIssue(LocalDateTime)} 가 시각과 함께 판정한다(이 값이 true 로 남아도 끝없이 보이지 않게). 값은 스토어 상태를
     * 반영하는 길(웹훅·자가 치유·구매)이 맞춘다.
     */
    @NotNull
    @Column(name = "payment_hold", nullable = false)
    @Comment("결제 보류 — 스토어가 결제 실패로 혜택을 멈추고 결제를 기다리는 중 (Google 계정 보류·iOS 결제 재시도, LUT-1013)")
    @Builder.Default
    private Boolean paymentHold = false;

    /**
     * 결제 보류 안내를 보여 주는 상한 — 만료 뒤 이 일수까지. Google 계정 보류와 Apple 결제 재시도 모두 길어야 60일이다. 스토어의 "끝났다" 알림을 놓쳐
     * {@link #paymentHold} 가 true 로 남아도 안내가 이 기간 뒤에는 사라진다.
     */
    public static final int PAYMENT_HOLD_NOTICE_DAYS = 60;

    /** 시각 기준 상태 파생 — 만료 전 ACTIVE, 만료 후 유예기간 내 GRACE_PERIOD, 그 외 EXPIRED. */
    public SubscriptionStatus resolveStatus(LocalDateTime now) {
        if (expiresAt.isAfter(now)) {
            return SubscriptionStatus.ACTIVE;
        }
        if (gracePeriodExpiresAt != null && gracePeriodExpiresAt.isAfter(now)) {
            return SubscriptionStatus.GRACE_PERIOD;
        }
        return SubscriptionStatus.EXPIRED;
    }

    /** 구독 권한(entitlement) 보유 여부 — 유예기간에도 권한은 유지된다. */
    public boolean isEntitled(LocalDateTime now) {
        return resolveStatus(now).isEntitled();
    }

    /**
     * LUT-1013: 결제가 밀린 상태인지 — 화면의 "결제 수단을 확인해 주세요" 안내용. 밀리지 않았으면 null.
     *
     * <ul>
     *   <li>{@code GRACE_PERIOD}: 유예 종료 시각이 있고 아직 안 지났다(혜택 유지 중). <b>Android 유예 기간은 {@link
     *       #resolveStatus} 가 {@code ACTIVE} 다</b> — Google 이 유예 끝 시각을 만료로 주어 만료·유예 종료가 같은 미래 값이기
     *       때문이다. 그래서 상태가 아니라 유예 종료 시각으로 판정한다(iOS 는 만료가 지난 {@code GRACE_PERIOD} 상태).
     *   <li>{@code ON_HOLD}: 위가 아니고, 권한이 없고, {@link #paymentHold} 이고, 만료 뒤 {@link
     *       #PAYMENT_HOLD_NOTICE_DAYS}일 안이다.
     * </ul>
     */
    public SubscriptionPaymentIssue resolvePaymentIssue(LocalDateTime now) {
        if (gracePeriodExpiresAt != null && gracePeriodExpiresAt.isAfter(now)) {
            return SubscriptionPaymentIssue.GRACE_PERIOD;
        }
        if (Boolean.TRUE.equals(paymentHold)
                && !isEntitled(now)
                && now.isBefore(expiresAt.plusDays(PAYMENT_HOLD_NOTICE_DAYS))) {
            return SubscriptionPaymentIssue.ON_HOLD;
        }
        return null;
    }

    /** 유예기간 진입 (갱신 결제 실패 — LUT-452 웹훅에서 사용) */
    public void enterGracePeriod(LocalDateTime gracePeriodExpiresAt) {
        this.gracePeriodExpiresAt = gracePeriodExpiresAt;
    }

    /** 갱신 성공 — 만료 연장 + 유예 해제 (LUT-451/452에서 사용) */
    public void renew(LocalDateTime newExpiresAt) {
        this.expiresAt = newExpiresAt;
        this.gracePeriodExpiresAt = null;
    }
}
