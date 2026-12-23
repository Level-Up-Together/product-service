package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentIssue;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionStatus;
import java.time.LocalDateTime;

/**
 * 구독 권한(entitlement) 조회 응답 (LUT-450)
 *
 * <p>프론트 구독 상태의 단일 출처. 구독 이력이 없으면 {@code status=NONE}에 나머지 필드는 null/false.
 *
 * @param status 구독 상태 (NONE|ACTIVE|GRACE_PERIOD|EXPIRED)
 * @param isEntitled 구독 권한 보유 여부 (ACTIVE 또는 GRACE_PERIOD)
 * @param plan 내부 플랜 (MONTHLY|ANNUAL) — NONE이면 null
 * @param expiresAt 만료 시각 — NONE이면 null
 * @param gracePeriodExpiresAt 유예기간 종료 시각 — 유예 중이 아니면 null
 * @param autoRenew 자동갱신 여부
 * @param trialUsed 무료 체험 사용 여부 — <b>유저 평생 이력</b>("체험을 쓴 적 있다"). 체험을 소진한 유저가 정가로 재구독해도 true 이므로 "이번
 *     결제가 체험으로 시작됐는가"의 판정에 쓰면 안 된다 (LUT-500)
 * @param trial LUT-500: <b>이번 검증 결제 건</b>이 무료 체험으로 시작됐는지 — 결제 원장 {@code
 *     subscription_payment_history.trial}(LUT-486)과 같은 값. {@code /verify} 응답에만 실리고 {@code /me} 응답은
 *     null (조회는 결제 건이 아니다)
 * @param paymentIssue LUT-1013: 결제가 밀린 상태 ({@code GRACE_PERIOD} = 유예 기간, 혜택 유지 / {@code ON_HOLD} =
 *     혜택이 멈춘 채 결제 대기) — 밀리지 않았으면 null. 화면의 "결제 수단을 확인해 주세요" 안내용이고 판정은 {@link
 *     UserSubscription#resolvePaymentIssue}. <b>키는 늘 싣는다</b>(값만 null, 구독 이력이 없어도) — 웹이 키의 유무로 "이
 *     필드를 아는 서버"인지 가린다. 그래서 NON_NULL 로 빼면 안 된다. <b>Android 유예 기간은 {@code status} 가 {@code ACTIVE} 로
 *     나간다</b>(Google 이 유예 끝을 만료로 준다) — 유예 여부는 {@code status} 가 아니라 이 값으로 본다.
 * @param platform LUT-1013: 구독한 스토어 ({@code ios}|{@code android}, {@code
 *     user_subscription.platform} 그대로) — 구독 이력이 없으면 null. 웹이 "구독한 스토어"와 "지금 기기"가 다를 때 결제 수단 변경 버튼을
 *     숨기는 데 쓴다.
 */
public record SubscriptionEntitlementResponse(
        SubscriptionStatus status,
        Boolean isEntitled,
        SubscriptionPlan plan,
        LocalDateTime expiresAt,
        LocalDateTime gracePeriodExpiresAt,
        Boolean autoRenew,
        Boolean trialUsed,
        Boolean trial,
        @JsonInclude(JsonInclude.Include.ALWAYS) SubscriptionPaymentIssue paymentIssue,
        String platform) {

    /** LUT-1013 이전 시그니처 유지 — 결제 밀림·스토어 정보가 없는 응답용 (paymentIssue=null, platform=null) */
    public SubscriptionEntitlementResponse(
            SubscriptionStatus status,
            Boolean isEntitled,
            SubscriptionPlan plan,
            LocalDateTime expiresAt,
            LocalDateTime gracePeriodExpiresAt,
            Boolean autoRenew,
            Boolean trialUsed,
            Boolean trial) {
        this(
                status,
                isEntitled,
                plan,
                expiresAt,
                gracePeriodExpiresAt,
                autoRenew,
                trialUsed,
                trial,
                null,
                null);
    }

    /** LUT-500 이전 시그니처 유지 — 결제 건 정보가 없는 조회 응답용 (trial=null) */
    public SubscriptionEntitlementResponse(
            SubscriptionStatus status,
            Boolean isEntitled,
            SubscriptionPlan plan,
            LocalDateTime expiresAt,
            LocalDateTime gracePeriodExpiresAt,
            Boolean autoRenew,
            Boolean trialUsed) {
        this(status, isEntitled, plan, expiresAt, gracePeriodExpiresAt, autoRenew, trialUsed, null);
    }

    /** 구독 이력 없음 */
    public static SubscriptionEntitlementResponse none() {
        return new SubscriptionEntitlementResponse(
                SubscriptionStatus.NONE, false, null, null, null, false, false);
    }

    /** 조회 응답 — 결제 건 정보 없음 (trial=null) */
    public static SubscriptionEntitlementResponse of(
            UserSubscription subscription, LocalDateTime now) {
        return of(subscription, now, null);
    }

    /** LUT-500: 검증(결제) 응답 — 이번 결제 건의 무료 체험 여부를 함께 싣는다 */
    public static SubscriptionEntitlementResponse of(
            UserSubscription subscription, LocalDateTime now, Boolean trial) {
        SubscriptionStatus status = subscription.resolveStatus(now);
        return new SubscriptionEntitlementResponse(
                status,
                status.isEntitled(),
                subscription.getPlan(),
                subscription.getExpiresAt(),
                subscription.getGracePeriodExpiresAt(),
                subscription.getAutoRenew(),
                subscription.getTrialUsed(),
                trial,
                subscription.resolvePaymentIssue(now),
                subscription.getPlatform());
    }
}
