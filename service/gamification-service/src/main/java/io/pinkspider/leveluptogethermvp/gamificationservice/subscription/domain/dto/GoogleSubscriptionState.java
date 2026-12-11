package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto;

import java.time.LocalDateTime;

/**
 * LUT-452: Play Developer API subscriptionsv2 로 조회한 구독 현재 상태.
 *
 * <p>영수증 검증(LUT-451)과 RTDN 웹훅이 공유한다 — RTDN 은 트리거일 뿐이고 상태의 진실은 항상 이 재조회 결과다(페이로드 위조 방어 겸용).
 *
 * @param productId 스토어 상품 ID
 * @param basePlanId base plan ID (1m|1y)
 * @param startedAt 최초 시작 시각 — 없으면 null
 * @param expiresAt 만료 시각 (Google 유예기간 중에는 유예를 반영한 값)
 * @param autoRenew 자동갱신 여부
 * @param trial 오퍼(무료 체험) 적용 구매 여부
 * @param subscriptionState 원문 상태 (예: SUBSCRIPTION_STATE_ACTIVE|_IN_GRACE_PERIOD|_CANCELED)
 * @param linkedPurchaseToken LUT-499: 이 구매가 대체한 이전 purchaseToken(재구독·플랜 변경 시 존재). 구독 연속성 키 — 새 토큰으로
 *     온 알림을 옛 토큰으로 기록된 행에 이어 붙이는 데 쓴다. 없으면 null
 * @param latestOrderId LUT-499: 최신 결제 주문 ID(GPA.xxxx) — 결제 이력의 거래 ID. 없으면 null
 * @param obfuscatedExternalAccountId LUT-507: 결제 시 앱이 실은 obfuscatedAccountId(= 앱 계정 토큰) — 실제 결제 계정
 *     판정용. 없으면 null
 * @param testPurchase LUT-666: 응답에 {@code testPurchase} 가 있으면 true — 라이선스 테스터 결제(실매출 아님)
 */
public record GoogleSubscriptionState(
        String productId,
        String basePlanId,
        LocalDateTime startedAt,
        LocalDateTime expiresAt,
        boolean autoRenew,
        boolean trial,
        String subscriptionState,
        String linkedPurchaseToken,
        String latestOrderId,
        String obfuscatedExternalAccountId,
        boolean testPurchase) {

    /** LUT-666 이전 시그니처 유지 — 테스트 결제 여부 미확보 경로용(실결제로 본다) */
    public GoogleSubscriptionState(
            String productId,
            String basePlanId,
            LocalDateTime startedAt,
            LocalDateTime expiresAt,
            boolean autoRenew,
            boolean trial,
            String subscriptionState,
            String linkedPurchaseToken,
            String latestOrderId,
            String obfuscatedExternalAccountId) {
        this(
                productId,
                basePlanId,
                startedAt,
                expiresAt,
                autoRenew,
                trial,
                subscriptionState,
                linkedPurchaseToken,
                latestOrderId,
                obfuscatedExternalAccountId,
                false);
    }

    /** LUT-507 이전 시그니처 유지 — 앱 계정 토큰 미확보 경로용 */
    public GoogleSubscriptionState(
            String productId,
            String basePlanId,
            LocalDateTime startedAt,
            LocalDateTime expiresAt,
            boolean autoRenew,
            boolean trial,
            String subscriptionState,
            String linkedPurchaseToken,
            String latestOrderId) {
        this(
                productId,
                basePlanId,
                startedAt,
                expiresAt,
                autoRenew,
                trial,
                subscriptionState,
                linkedPurchaseToken,
                latestOrderId,
                null);
    }

    /** LUT-499 이전 시그니처 유지 — 연속성 키·주문 ID 미확보 경로용 */
    public GoogleSubscriptionState(
            String productId,
            String basePlanId,
            LocalDateTime startedAt,
            LocalDateTime expiresAt,
            boolean autoRenew,
            boolean trial,
            String subscriptionState) {
        this(
                productId,
                basePlanId,
                startedAt,
                expiresAt,
                autoRenew,
                trial,
                subscriptionState,
                null,
                null,
                null);
    }

    public static final String STATE_PENDING = "SUBSCRIPTION_STATE_PENDING";
    public static final String STATE_IN_GRACE_PERIOD = "SUBSCRIPTION_STATE_IN_GRACE_PERIOD";
    public static final String STATE_ON_HOLD = "SUBSCRIPTION_STATE_ON_HOLD";

    public boolean isPending() {
        return STATE_PENDING.equals(subscriptionState);
    }

    public boolean isInGracePeriod() {
        return STATE_IN_GRACE_PERIOD.equals(subscriptionState);
    }

    /** 계정 보류 — 유예 기간까지 결제가 안 돼 권한이 멈춘 상태 */
    public boolean isOnHold() {
        return STATE_ON_HOLD.equals(subscriptionState);
    }

    /**
     * 최신 주문의 결제가 아직 끝나지 않았는가 — 가입 결제 대기, 갱신 결제 실패 뒤의 유예 기간·계정 보류.
     *
     * <p>이 상태의 {@code latestOrderId} 는 결제된 주문이 아니라 결제 대기·실패 주문일 수 있다(운영 2026-12 — 유예 기간에 들어가며 주문
     * 번호에 {@code ..0} 이 붙은 것으로 보였다. Play 문서로는 확인하지 못해 원장 동기화가 주문 상태도 따로 본다). 만료({@code expiresAt})는
     * 결제 없이도 뒤로 밀리므로(유예 기간 반영) "만료가 늘었다" 만으로 결제 이력을 적으면 안 된다.
     */
    public boolean isPaymentUnsettled() {
        return isPending() || isInGracePeriod() || isOnHold();
    }
}
