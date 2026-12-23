package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums;

/**
 * 구독 결제가 밀린 상태 — 화면이 "결제 수단을 확인해 주세요" 를 안내하는 데만 쓴다. 권한 판정({@link SubscriptionStatus#isEntitled()})과
 * 무관하고, {@link SubscriptionStatus} 에 값을 더하지 않으려고(구 앱 파서) 따로 둔다.
 *
 * <p>응답 {@code payment_issue} 에 이름 그대로 나간다 — 이름을 바꾸지 말 것(추가만).
 */
public enum SubscriptionPaymentIssue {

    /**
     * 유예 기간 — 갱신 결제가 실패했지만 스토어가 혜택을 유지한 채 다시 시도하는 중. 기한은 {@code grace_period_expires_at}. Android 는
     * 이때 {@code status} 가 {@code ACTIVE}, iOS 는 {@code GRACE_PERIOD} 다.
     */
    GRACE_PERIOD,

    /** 결제 보류 — 혜택이 멈춘 채 스토어가 결제를 기다리는 중(Google 계정 보류 / iOS 결제 재시도). 결제 수단을 고치면 복구된다. */
    ON_HOLD
}
