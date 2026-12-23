package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.apple.itunes.storekit.model.AutoRenewStatus;
import com.apple.itunes.storekit.model.Environment;
import com.apple.itunes.storekit.model.JWSRenewalInfoDecodedPayload;
import com.apple.itunes.storekit.model.JWSTransactionDecodedPayload;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondRefundService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondRefundResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application.SubscriptionRefundAmountResolver.RefundAmount;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.AppleSubscriptionNotification;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.GoogleSubscriptionState;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentEventType;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentIssue;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionWebhookTxService 테스트 (LUT-452)")
class SubscriptionWebhookTxServiceTest {

    @Mock
    private io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure
                    .UserSubscriptionRepository
            userSubscriptionRepository;

    @Mock private SubscriptionPaymentHistoryRecorder paymentHistoryRecorder;

    @Mock private SubscriptionGrantTxService grantTxService;

    @Mock private GoogleOrderLedgerSync ledgerSync;

    @Mock private SubscriptionRefundAmountResolver refundAmountResolver;

    @Mock private DiamondRefundService diamondRefundService;

    @InjectMocks private SubscriptionWebhookTxService webhookTxService;

    @BeforeEach
    void defaultRefundAmountUnknown() {
        // LUT-663: 환불액을 못 구한 기본 상황 — 기록기가 정가로 채우는 기존 경로
        lenient()
                .when(refundAmountResolver.forApple(any(), any()))
                .thenReturn(RefundAmount.UNKNOWN);
        lenient()
                .when(refundAmountResolver.forGoogle(any(), any()))
                .thenReturn(RefundAmount.UNKNOWN);
    }

    private static final LocalDateTime NOW = LocalDateTime.now();

    private UserSubscription row(LocalDateTime expiresAt) {
        return UserSubscription.builder()
                .userId("user-1")
                .platform("ios")
                .productId("membership_1m")
                .plan(SubscriptionPlan.MONTHLY)
                .startedAt(NOW.minusMonths(2))
                .expiresAt(expiresAt)
                .autoRenew(true)
                .trialUsed(false)
                .originalTransactionId("orig-tx-001")
                .purchaseToken(null)
                .build();
    }

    private static long millis(LocalDateTime ldt) {
        return ldt.toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private JWSTransactionDecodedPayload transaction(String productId, LocalDateTime expiresAt) {
        return new JWSTransactionDecodedPayload()
                .originalTransactionId("orig-tx-001")
                .productId(productId)
                .expiresDate(millis(expiresAt));
    }

    @Nested
    @DisplayName("Apple (ASSN V2)")
    class AppleTest {

        @Test
        @DisplayName("DID_RENEW — 만료 연장 + 유예 해제, 플랜 동기화")
        void didRenewExtends() {
            UserSubscription sub = row(NOW.minusDays(1));
            sub.enterGracePeriod(NOW.plusDays(10));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            LocalDateTime newExpiry =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_RENEW",
                            "BILLING_RECOVERY",
                            transaction("membership_1y", newExpiry),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.ON)));

            assertThat(sub.getExpiresAt()).isEqualTo(newExpiry);
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.getPlan()).isEqualTo(SubscriptionPlan.ANNUAL);
            assertThat(sub.getProductId()).isEqualTo("membership_1y");
            assertThat(sub.getAutoRenew()).isTrue();
            // LUT-486: 만료 엄격 연장 = RENEWAL 결제 이력 기록
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.RENEWAL),
                            eq(false),
                            any(),
                            any(),
                            any(),
                            eq(newExpiry),
                            any());
        }

        @Test
        @DisplayName("DID_CHANGE_RENEWAL_STATUS(해지) — 자동갱신만 끄고 만료까지 권한 유지")
        void renewalStatusDisabled() {
            UserSubscription sub = row(NOW.plusDays(20));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_CHANGE_RENEWAL_STATUS",
                            "AUTO_RENEW_DISABLED",
                            transaction("membership_1m", NOW.plusDays(20)),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.OFF)));

            assertThat(sub.getAutoRenew()).isFalse();
            assertThat(sub.getExpiresAt()).isAfter(NOW); // 권한은 유지
        }

        @Test
        @DisplayName("DID_FAIL_TO_RENEW(GRACE_PERIOD) — 유예기간 진입")
        void failToRenewEntersGrace() {
            UserSubscription sub = row(NOW.minusHours(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            LocalDateTime graceUntil = NOW.plusDays(16).withNano(0);
            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_FAIL_TO_RENEW",
                            "GRACE_PERIOD",
                            transaction("membership_1m", NOW.minusHours(1)),
                            new JWSRenewalInfoDecodedPayload()
                                    .gracePeriodExpiresDate(millis(graceUntil))));

            assertThat(sub.getGracePeriodExpiresAt()).isEqualTo(graceUntil);
            assertThat(sub.isEntitled(NOW)).isTrue();
        }

        @Test
        @DisplayName("GRACE_PERIOD_EXPIRED — 유예 해제 + 자동갱신 끔")
        void gracePeriodExpiredClears() {
            UserSubscription sub = row(NOW.minusDays(10));
            sub.enterGracePeriod(NOW.minusMinutes(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "GRACE_PERIOD_EXPIRED",
                            null,
                            transaction("membership_1m", NOW.minusDays(10)),
                            null));

            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.getAutoRenew()).isFalse();
            assertThat(sub.isEntitled(NOW)).isFalse();
        }

        @Test
        @DisplayName("REFUND — 권한 즉시 종료 (만료를 회수 시각으로 당김)")
        void refundRevokes() {
            UserSubscription sub = row(NOW.plusDays(20));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            LocalDateTime revokedAt = NOW.minusHours(2).withNano(0);
            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "REFUND",
                            null,
                            transaction("membership_1m", NOW.plusDays(20))
                                    .revocationDate(millis(revokedAt)),
                            null));

            assertThat(sub.getExpiresAt()).isEqualTo(revokedAt);
            assertThat(sub.getAutoRenew()).isFalse();
            assertThat(sub.isEntitled(NOW)).isFalse();
            // LUT-486: 환불 = REFUND 결제 이력 기록 (회수 시각 기준)
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.REFUND),
                            eq(false),
                            any(),
                            any(),
                            any(),
                            eq(revokedAt),
                            eq(revokedAt));
        }

        @Test
        @DisplayName("REFUND — 환불액은 알림 거래의 실제 금액·통화로 기록한다 (LUT-663)")
        void refundRecordsStoreAmount() {
            UserSubscription sub = row(NOW.plusDays(20));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            when(refundAmountResolver.forApple(eq(sub), any()))
                    .thenReturn(new RefundAmount(new BigDecimal("4.99"), "USD"));
            LocalDateTime revokedAt = NOW.minusHours(2).withNano(0);

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "REFUND",
                            null,
                            transaction("membership_1m", NOW.plusDays(20))
                                    .transactionId("tx-refund")
                                    .revocationDate(millis(revokedAt)),
                            null));

            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.REFUND),
                            eq(false),
                            eq(new BigDecimal("4.99")),
                            eq("USD"),
                            eq("tx-refund"),
                            eq(revokedAt),
                            eq(revokedAt));
        }

        @Test
        @DisplayName("PRICE_INCREASE(ACCEPTED, 가격 변경 동의) — 상태 변화 없음")
        void priceIncreaseNoop() {
            UserSubscription sub = row(NOW.plusDays(20));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "PRICE_INCREASE",
                            "ACCEPTED",
                            transaction("membership_1m", NOW.plusDays(20)),
                            null));

            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusDays(20));
            assertThat(sub.getAutoRenew()).isTrue();
        }

        // LUT-507: 결제 알림의 appAccountToken 이 다른 앱 계정이면 결제한 계정으로 이전을 시도한다
        @Test
        @DisplayName("LUT-507: SUBSCRIBED 거래의 appAccountToken 이 다른 계정이면 그 계정으로 이전(upsert)한다")
        void subscribedWithOtherPayerTokenTransfers() {
            UserSubscription expired = row(NOW.minusDays(2));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(expired));
            java.util.UUID payer =
                    java.util.UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
            JWSTransactionDecodedPayload tx =
                    transaction("membership_1m", NOW.plusMonths(1))
                            .appAccountToken(payer)
                            .transactionId("tx-900");
            when(grantTxService.upsert(
                            eq(payer.toString()),
                            eq(SubscriptionPlan.MONTHLY),
                            eq("ios"),
                            any(),
                            eq(NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS)),
                            any()))
                    .thenReturn(row(NOW.plusMonths(1)));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification("SUBSCRIBED", "RESUBSCRIBE", tx, null));

            verify(grantTxService)
                    .upsert(
                            eq(payer.toString()),
                            eq(SubscriptionPlan.MONTHLY),
                            eq("ios"),
                            any(),
                            eq(NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS)),
                            any());
            // 옛 주인 행은 건드리지 않는다 (이전은 upsert 가 처리)
            assertThat(expired.getExpiresAt()).isEqualTo(NOW.minusDays(2));
        }

        @Test
        @DisplayName("LUT-507: 이전이 거절되면(옛 주인 권한 보유, 120802) 기존 행에 그대로 동기화한다")
        void transferRejectedFallsBackToOwnerRow() {
            UserSubscription active = row(NOW.plusDays(10));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(active));
            java.util.UUID payer =
                    java.util.UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
            JWSTransactionDecodedPayload tx =
                    transaction("membership_1m", NOW.plusMonths(1)).appAccountToken(payer);
            when(grantTxService.upsert(any(), any(), any(), any(), any(), any()))
                    .thenThrow(
                            new io.pinkspider.global.exception.CustomException(
                                    "120802", "error.subscription.transaction_already_used"));

            assertThatCode(
                            () ->
                                    webhookTxService.applyAppleNotification(
                                            new AppleSubscriptionNotification(
                                                    "DID_RENEW", null, tx, null)))
                    .doesNotThrowAnyException();

            assertThat(active.getExpiresAt())
                    .isEqualTo(NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
        }

        @Test
        @DisplayName("LUT-507: appAccountToken 이 현재 주인이면 이전 없이 동기화한다")
        void ownerTokenNoTransfer() {
            UserSubscription mine = row(NOW.plusDays(10));
            mine.setUserId("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(mine));
            JWSTransactionDecodedPayload tx =
                    transaction("membership_1m", NOW.plusMonths(1))
                            .appAccountToken(
                                    java.util.UUID.fromString(
                                            "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification("DID_RENEW", null, tx, null));

            verify(grantTxService, never()).upsert(any(), any(), any(), any(), any(), any());
            assertThat(mine.getExpiresAt())
                    .isEqualTo(NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
        }

        @Test
        @DisplayName("매칭 행이 없으면 예외 없이 스킵한다 (verify 이전 구매)")
        void missingRowIsNoop() {
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.empty());

            assertThatCode(
                            () ->
                                    webhookTxService.applyAppleNotification(
                                            new AppleSubscriptionNotification(
                                                    "DID_RENEW",
                                                    null,
                                                    transaction("membership_1m", NOW.plusMonths(1)),
                                                    null)))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("Google (RTDN)")
    class GoogleTest {

        private UserSubscription androidRow(LocalDateTime expiresAt) {
            UserSubscription sub = row(expiresAt);
            sub.setPlatform("android");
            sub.setProductId("membership");
            sub.setBasePlanId("1m");
            sub.setOriginalTransactionId(null);
            sub.setPurchaseToken("token-001");
            return sub;
        }

        @Test
        @DisplayName("ACTIVE 상태 적용 — 만료/플랜/자동갱신 동기화 + 유예 해제")
        void activeStateApplied() {
            UserSubscription sub = androidRow(NOW.minusDays(1));
            sub.enterGracePeriod(NOW.plusDays(5));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1y",
                            null,
                            NOW.plusYears(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE"));

            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusYears(1));
            assertThat(sub.getPlan()).isEqualTo(SubscriptionPlan.ANNUAL);
            assertThat(sub.getBasePlanId()).isEqualTo("1y");
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            // LUT-486: 만료 엄격 연장 = RENEWAL 결제 이력 기록 (Google 은 가격 미제공 → null)
            verify(ledgerSync)
                    .syncRenewals(
                            eq(sub),
                            eq(null),
                            eq(false),
                            eq(NOW.plusYears(1)),
                            isNull(),
                            eq(false),
                            eq(GoogleOrderLedgerSync.SOURCE_RTDN),
                            eq(false));
        }

        @Test
        @DisplayName("IN_GRACE_PERIOD — 유예기간 진입 (expiryTime을 유예 종료로 사용)")
        void gracePeriodStateApplied() {
            UserSubscription sub = androidRow(NOW.minusDays(1));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            NOW.plusDays(14),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_IN_GRACE_PERIOD"));

            assertThat(sub.getGracePeriodExpiresAt()).isEqualTo(NOW.plusDays(14));
            // LUT-965: 유예 기간의 만료 연장은 결제가 아니다 — 원장 동기화에 "결제가 끝나지 않음" 으로 넘긴다
            verify(ledgerSync)
                    .syncRenewals(
                            eq(sub),
                            isNull(),
                            eq(false),
                            eq(NOW.plusDays(14)),
                            isNull(),
                            eq(false),
                            eq(GoogleOrderLedgerSync.SOURCE_RTDN),
                            eq(true));
        }

        @Test
        @DisplayName("LUT-965: 계정 보류(ON_HOLD)도 결제가 끝나지 않은 상태로 원장 동기화에 넘긴다")
        void onHoldStatePassesUnpaid() {
            UserSubscription sub = androidRow(NOW.minusDays(1));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            NOW.plusHours(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ON_HOLD",
                            null,
                            "GPA.9999-0002..0"));

            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            verify(ledgerSync)
                    .syncRenewals(
                            eq(sub),
                            eq("GPA.9999-0002..0"),
                            eq(false),
                            eq(NOW.plusHours(1)),
                            isNull(),
                            eq(false),
                            eq(GoogleOrderLedgerSync.SOURCE_RTDN),
                            eq(true));
        }

        @Test
        @DisplayName("CANCELED — 자동갱신 꺼짐 반영, 만료까지 권한 유지")
        void canceledStateApplied() {
            UserSubscription sub = androidRow(NOW.plusDays(20));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            NOW.plusDays(20),
                            false,
                            false,
                            "SUBSCRIPTION_STATE_CANCELED"));

            assertThat(sub.getAutoRenew()).isFalse();
            assertThat(sub.isEntitled(NOW)).isTrue();
            // LUT-486: 만료 연장 없는 상태 변경(해지 등)은 결제 이력을 남기지 않는다
            verify(ledgerSync, never())
                    .syncRenewals(
                            any(),
                            any(),
                            anyBoolean(),
                            any(),
                            any(),
                            anyBoolean(),
                            any(),
                            anyBoolean());
        }

        @Test
        @DisplayName("REVOKED/환불 — 권한 즉시 종료")
        void revokeEndsEntitlement() {
            UserSubscription sub = androidRow(NOW.plusDays(20));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.revokeByPurchaseToken("token-001");

            assertThat(sub.getExpiresAt()).isBeforeOrEqualTo(LocalDateTime.now());
            assertThat(sub.getAutoRenew()).isFalse();
            // LUT-486: 환불 = REFUND 결제 이력 기록
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.REFUND),
                            eq(false),
                            eq(null),
                            eq(null),
                            eq(null),
                            any(),
                            any());
        }

        @Test
        @DisplayName("voided 환불은 주문 ID 로 찾은 실제 금액·통화와 주문 ID 를 기록한다 (LUT-663)")
        void voidedRefundRecordsOrderAmount() {
            UserSubscription sub = androidRow(NOW.plusDays(20));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));
            when(refundAmountResolver.forGoogle(sub, "GPA.3333-4444"))
                    .thenReturn(new RefundAmount(new BigDecimal("4900"), "KRW"));

            webhookTxService.revokeByPurchaseToken("token-001", "GPA.3333-4444");

            assertThat(sub.getAutoRenew()).isFalse();
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.REFUND),
                            eq(false),
                            eq(new BigDecimal("4900")),
                            eq("KRW"),
                            eq("GPA.3333-4444"),
                            any(),
                            any());
        }

        // LUT-499: 재구독·플랜 변경은 새 purchaseToken 을 발급하고 옛 토큰을 linkedPurchaseToken 으로 가리킨다.
        // 새 토큰으로 온 알림을 옛 토큰 행에 이어 붙여야 이력이 갈라지지 않는다.
        // LUT-507: 만료된 옛 주인의 옛 토큰(linkedPurchaseToken)으로 매칭됐지만 새 결제의 obfuscatedExternalAccountId 가
        // 다른 앱 계정이면 옛 행에 이어 붙이지 않고 결제한 계정으로 이전한다 (옛 주인 권한이 되살아나면 안 된다)
        @Test
        @DisplayName("LUT-507: 새 결제의 앱 계정 토큰이 다른 계정이면 연속성 키로 잇지 않고 그 계정으로 이전한다")
        void googleResubscribeByOtherAccountTransfers() {
            UserSubscription expiredOld = androidRow(NOW.minusDays(5));
            when(userSubscriptionRepository.findByPurchaseToken("token-002"))
                    .thenReturn(Optional.empty());
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(expiredOld));
            String payer = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";
            when(grantTxService.upsert(
                            eq(payer),
                            eq(SubscriptionPlan.ANNUAL),
                            eq("android"),
                            any(),
                            eq(NOW.plusYears(1)),
                            any()))
                    .thenReturn(androidRow(NOW.plusYears(1)));

            webhookTxService.applyGoogleState(
                    "token-002",
                    new GoogleSubscriptionState(
                            "membership",
                            "1y",
                            null,
                            NOW.plusYears(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE",
                            "token-001",
                            "GPA.2222",
                            payer));

            verify(grantTxService)
                    .upsert(
                            eq(payer),
                            eq(SubscriptionPlan.ANNUAL),
                            eq("android"),
                            any(),
                            eq(NOW.plusYears(1)),
                            any());
            // 옛 주인 행은 토큰 교체·만료 연장 없이 그대로
            assertThat(expiredOld.getPurchaseToken()).isEqualTo("token-001");
            assertThat(expiredOld.getExpiresAt()).isEqualTo(NOW.minusDays(5));
        }

        @Test
        @DisplayName("LUT-499: 새 토큰이 매칭 안 되면 linkedPurchaseToken 행에 이어 붙이고 토큰을 교체한다")
        void linkedPurchaseTokenContinuity() {
            UserSubscription sub = androidRow(NOW.minusDays(1));
            when(userSubscriptionRepository.findByPurchaseToken("token-002"))
                    .thenReturn(Optional.empty());
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-002",
                    new GoogleSubscriptionState(
                            "membership",
                            "1y",
                            null,
                            NOW.plusYears(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE",
                            "token-001",
                            "GPA.1234-5678"));

            assertThat(sub.getPurchaseToken()).isEqualTo("token-002");
            assertThat(sub.getPlan()).isEqualTo(SubscriptionPlan.ANNUAL);
            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusYears(1));
            // 거래 ID = latestOrderId
            verify(ledgerSync)
                    .syncRenewals(
                            eq(sub),
                            eq("GPA.1234-5678"),
                            eq(false),
                            eq(NOW.plusYears(1)),
                            isNull(),
                            eq(false),
                            eq(GoogleOrderLedgerSync.SOURCE_RTDN),
                            eq(false));
        }

        @Test
        @DisplayName("LUT-499: 갱신 이력의 거래 ID 로 latestOrderId 를 기록한다")
        void latestOrderIdRecorded() {
            UserSubscription sub = androidRow(NOW.minusDays(1));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            NOW.plusMonths(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE",
                            null,
                            "GPA.9999-0001"));

            verify(ledgerSync)
                    .syncRenewals(
                            eq(sub),
                            eq("GPA.9999-0001"),
                            eq(false),
                            eq(NOW.plusMonths(1)),
                            isNull(),
                            eq(false),
                            eq(GoogleOrderLedgerSync.SOURCE_RTDN),
                            eq(false));
        }

        @Test
        @DisplayName("매칭 행이 없으면 예외 없이 스킵한다")
        void missingRowIsNoop() {
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.empty());

            assertThatCode(
                            () ->
                                    webhookTxService.applyGoogleState(
                                            "token-001",
                                            new GoogleSubscriptionState(
                                                    "membership",
                                                    "1m",
                                                    null,
                                                    NOW.plusDays(1),
                                                    true,
                                                    false,
                                                    "SUBSCRIPTION_STATE_ACTIVE")))
                    .doesNotThrowAnyException();
            assertThatCode(() -> webhookTxService.revokeByPurchaseToken("token-001"))
                    .doesNotThrowAnyException();
        }
    }

    // LUT-499: 자가 치유 — Get All Subscription Statuses 스냅샷을 웹훅과 같은 규칙으로 반영한다
    @Nested
    @DisplayName("Apple 스냅샷 반영 (LUT-499 자가 치유)")
    class AppleSnapshotTest {

        @Test
        @DisplayName("최신 트랜잭션으로 만료를 연장하고 갱신 정보의 autoRenew 를 반영한다")
        void snapshotExtendsExpiry() {
            // JWS 만료는 ms 단위라 비교 기준도 ms 로 절삭한다
            LocalDateTime target =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            UserSubscription sub = row(NOW.minusDays(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            JWSRenewalInfoDecodedPayload renewal =
                    new JWSRenewalInfoDecodedPayload().autoRenewStatus(AutoRenewStatus.ON);

            webhookTxService.applyAppleSnapshot(
                    "orig-tx-001",
                    new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto
                            .AppleSubscriptionSnapshot(
                            transaction("membership_1m", target), renewal));

            assertThat(sub.getExpiresAt()).isEqualTo(target);
            assertThat(sub.getAutoRenew()).isTrue();
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.RENEWAL),
                            eq(false),
                            any(),
                            any(),
                            any(),
                            eq(target),
                            any());
        }

        @Test
        @DisplayName("환불(revocationDate)된 트랜잭션이면 권한을 즉시 종료하고 REFUND 를 기록한다")
        void snapshotRevoked() {
            UserSubscription sub = row(NOW.plusDays(10));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            JWSTransactionDecodedPayload revoked =
                    transaction("membership_1m", NOW.plusDays(10))
                            .transactionId("tx-777")
                            .revocationDate(millis(NOW.minusHours(1)));

            webhookTxService.applyAppleSnapshot(
                    "orig-tx-001",
                    new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto
                            .AppleSubscriptionSnapshot(revoked, null));

            assertThat(sub.isEntitled(NOW)).isFalse();
            assertThat(sub.getAutoRenew()).isFalse();
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.REFUND),
                            eq(false),
                            eq(null),
                            eq(null),
                            eq("tx-777"),
                            any(),
                            any());
        }

        @Test
        @DisplayName("행이나 스냅샷이 없으면 예외 없이 스킵한다")
        void snapshotMissingIsNoop() {
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.empty());

            assertThatCode(
                            () ->
                                    webhookTxService.applyAppleSnapshot(
                                            "orig-tx-001",
                                            new io.pinkspider.leveluptogethermvp.gamificationservice
                                                    .subscription.domain.dto
                                                    .AppleSubscriptionSnapshot(
                                                    transaction("membership_1m", NOW), null)))
                    .doesNotThrowAnyException();
            assertThatCode(() -> webhookTxService.applyAppleSnapshot("orig-tx-001", null))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("행은 있지만 스냅샷이 null 이면 예외 없이 스킵한다")
        void snapshotNullWithRowIsNoop() {
            UserSubscription sub = row(NOW.plusDays(10));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            assertThatCode(() -> webhookTxService.applyAppleSnapshot("orig-tx-001", null))
                    .doesNotThrowAnyException();

            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusDays(10));
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("행은 있지만 스냅샷의 트랜잭션이 null 이면 예외 없이 스킵한다")
        void snapshotWithoutTransactionIsNoop() {
            UserSubscription sub = row(NOW.plusDays(10));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            assertThatCode(
                            () ->
                                    webhookTxService.applyAppleSnapshot(
                                            "orig-tx-001",
                                            new io.pinkspider.leveluptogethermvp.gamificationservice
                                                    .subscription.domain.dto
                                                    .AppleSubscriptionSnapshot(null, null)))
                    .doesNotThrowAnyException();

            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusDays(10));
        }
    }

    @Nested
    @DisplayName("Apple 분기 보강 — 알림 타입·payload 필드별")
    class AppleBranchTest {

        private JWSTransactionDecodedPayload bareTransaction() {
            return new JWSTransactionDecodedPayload().originalTransactionId("orig-tx-001");
        }

        @Test
        @DisplayName("트랜잭션이 없는 알림(TEST 등)은 조회 없이 스킵한다")
        void nullTransactionSkipped() {
            assertThatCode(
                            () ->
                                    webhookTxService.applyAppleNotification(
                                            new AppleSubscriptionNotification(
                                                    "TEST", null, null, null)))
                    .doesNotThrowAnyException();

            verify(userSubscriptionRepository, never()).findByOriginalTransactionId(any());
        }

        @Test
        @DisplayName("originalTransactionId 가 없는 트랜잭션은 조회 없이 스킵한다")
        void nullOriginalTransactionIdSkipped() {
            JWSTransactionDecodedPayload tx =
                    new JWSTransactionDecodedPayload().productId("membership_1m");

            assertThatCode(
                            () ->
                                    webhookTxService.applyAppleNotification(
                                            new AppleSubscriptionNotification(
                                                    "DID_RENEW", null, tx, null)))
                    .doesNotThrowAnyException();

            verify(userSubscriptionRepository, never()).findByOriginalTransactionId(any());
        }

        @Test
        @DisplayName("EXPIRED — 만료 시각이 있으면 반영하고 유예·자동갱신을 끈다")
        void expiredWithExpiresDate() {
            UserSubscription sub = row(NOW.plusDays(20));
            sub.enterGracePeriod(NOW.plusDays(30));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            LocalDateTime expiredAt = NOW.minusHours(1).withNano(0);

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "EXPIRED", "VOLUNTARY", transaction("membership_1m", expiredAt), null));

            assertThat(sub.getExpiresAt()).isEqualTo(expiredAt);
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.getAutoRenew()).isFalse();
        }

        @Test
        @DisplayName("EXPIRED — 만료 시각이 없으면 기존 만료를 유지한 채 자동갱신만 끈다")
        void expiredWithoutExpiresDate() {
            UserSubscription sub = row(NOW.plusDays(20));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "EXPIRED", "VOLUNTARY", bareTransaction(), null));

            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusDays(20));
            assertThat(sub.getAutoRenew()).isFalse();
        }

        @Test
        @DisplayName("REVOKE — 회수 시각이 없으면 현재 시각으로 종료하고, 이미 만료된 행은 만료를 당기지 않는다")
        void revokeWithoutRevocationDateOnExpiredRow() {
            UserSubscription sub = row(NOW.minusDays(3));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "REVOKE", null, bareTransaction().transactionId("tx-rv"), null));

            // 회수 시각(now)이 기존 만료보다 뒤라 만료는 그대로
            assertThat(sub.getExpiresAt()).isEqualTo(NOW.minusDays(3));
            assertThat(sub.getAutoRenew()).isFalse();
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.REFUND),
                            eq(false),
                            eq(null),
                            eq(null),
                            eq("tx-rv"),
                            any(),
                            any());
        }

        @Test
        @DisplayName("OFFER_REDEEMED — 소개 오퍼(rawOfferType=1)면 체험 사용 표시 + 가격·구매시각으로 이력 기록")
        void offerRedeemedIntroductoryTrial() {
            UserSubscription sub = row(NOW.minusDays(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            LocalDateTime newExpiry =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            LocalDateTime purchasedAt =
                    NOW.minusMinutes(5).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            JWSTransactionDecodedPayload tx =
                    transaction("membership_1m", newExpiry)
                            .transactionId("tx-offer")
                            .price(4900000L)
                            .currency("KRW")
                            .purchaseDate(millis(purchasedAt));
            tx.setRawOfferType(1);

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification("OFFER_REDEEMED", "INITIAL_BUY", tx, null));

            assertThat(sub.getTrialUsed()).isTrue();
            assertThat(sub.getExpiresAt()).isEqualTo(newExpiry);
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.RENEWAL),
                            eq(true),
                            eq(new java.math.BigDecimal("4900.000")),
                            eq("KRW"),
                            eq("tx-offer"),
                            eq(newExpiry),
                            eq(purchasedAt));
        }

        @Test
        @DisplayName("DID_RENEW — 프로모션 오퍼(rawOfferType=2)는 체험으로 치지 않는다")
        void promotionalOfferIsNotTrial() {
            UserSubscription sub = row(NOW.minusDays(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            JWSTransactionDecodedPayload tx = transaction("membership_1m", NOW.plusMonths(1));
            tx.setRawOfferType(2);

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification("DID_RENEW", null, tx, null));

            assertThat(sub.getTrialUsed()).isFalse();
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.RENEWAL),
                            eq(false),
                            any(),
                            any(),
                            any(),
                            any(),
                            any());
        }

        @Test
        @DisplayName("DID_CHANGE_RENEWAL_PREF — 상품·만료가 없는 트랜잭션은 플랜/만료를 건드리지 않고 이력도 없다")
        void renewalPrefWithoutProductAndExpiry() {
            UserSubscription sub = row(NOW.plusDays(10));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_CHANGE_RENEWAL_PREF", "DOWNGRADE", bareTransaction(), null));

            assertThat(sub.getPlan()).isEqualTo(SubscriptionPlan.MONTHLY);
            assertThat(sub.getProductId()).isEqualTo("membership_1m");
            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusDays(10));
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("SUBSCRIBED — 앱 계정 토큰이 없으면 이전 없이 트랜잭션 기준으로 동기화한다")
        void subscribedWithoutTokenSyncs() {
            UserSubscription sub = row(NOW.minusDays(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            LocalDateTime newExpiry =
                    NOW.plusYears(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "SUBSCRIBED",
                            "INITIAL_BUY",
                            transaction("membership_1y", newExpiry),
                            null));

            verify(grantTxService, never()).upsert(any(), any(), any(), any(), any(), any());
            assertThat(sub.getPlan()).isEqualTo(SubscriptionPlan.ANNUAL);
            assertThat(sub.getExpiresAt()).isEqualTo(newExpiry);
        }

        @Test
        @DisplayName("DID_FAIL_TO_RENEW — renewalInfo 가 없으면 유예기간에 진입하지 않는다")
        void failToRenewWithoutRenewalInfo() {
            UserSubscription sub = row(NOW.minusHours(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_FAIL_TO_RENEW",
                            null,
                            transaction("membership_1m", NOW.minusHours(1)),
                            null));

            assertThat(sub.getGracePeriodExpiresAt()).isNull();
        }

        @Test
        @DisplayName("DID_FAIL_TO_RENEW — renewalInfo 에 유예 종료 시각이 없으면 유예기간에 진입하지 않는다")
        void failToRenewWithoutGraceDate() {
            UserSubscription sub = row(NOW.minusHours(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_FAIL_TO_RENEW",
                            null,
                            transaction("membership_1m", NOW.minusHours(1)),
                            new JWSRenewalInfoDecodedPayload()));

            assertThat(sub.getGracePeriodExpiresAt()).isNull();
        }

        @Test
        @DisplayName("DID_CHANGE_RENEWAL_STATUS — renewalInfo 에 autoRenewStatus 가 없으면 기존 값을 유지한다")
        void renewalStatusWithoutValueKept() {
            UserSubscription sub = row(NOW.plusDays(20));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_CHANGE_RENEWAL_STATUS",
                            null,
                            transaction("membership_1m", NOW.plusDays(20)),
                            new JWSRenewalInfoDecodedPayload()));

            assertThat(sub.getAutoRenew()).isTrue();
        }

        @Test
        @DisplayName("미처리 타입(CONSUMPTION_REQUEST 등)은 상태 변화 없이 스킵한다")
        void unknownTypeSkipped() {
            UserSubscription sub = row(NOW.plusDays(20));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "CONSUMPTION_REQUEST",
                            null,
                            transaction("membership_1m", NOW.plusDays(20)),
                            null));

            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusDays(20));
            assertThat(sub.getAutoRenew()).isTrue();
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());
        }
    }

    @Nested
    @DisplayName("LUT-507 Apple 소유권 이전 판정 분기")
    class AppleTransferBranchTest {

        private static final String PAYER = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";

        @Test
        @DisplayName("다른 계정 토큰이라도 만료 시각이 없으면 이전하지 않고 기존 행에 동기화한다")
        void otherTokenWithoutExpiryNoTransfer() {
            UserSubscription sub = row(NOW.plusDays(10));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            JWSTransactionDecodedPayload tx =
                    new JWSTransactionDecodedPayload()
                            .originalTransactionId("orig-tx-001")
                            .productId("membership_1y")
                            .appAccountToken(java.util.UUID.fromString(PAYER));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification("SUBSCRIBED", null, tx, null));

            verify(grantTxService, never()).upsert(any(), any(), any(), any(), any(), any());
            assertThat(sub.getPlan()).isEqualTo(SubscriptionPlan.ANNUAL);
            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusDays(10));
        }

        @Test
        @DisplayName("다른 계정 토큰이라도 상품 ID 가 없으면 이전하지 않고 만료만 연장한다")
        void otherTokenWithoutProductNoTransfer() {
            UserSubscription sub = row(NOW.plusDays(10));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            LocalDateTime newExpiry =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            JWSTransactionDecodedPayload tx =
                    new JWSTransactionDecodedPayload()
                            .originalTransactionId("orig-tx-001")
                            .expiresDate(millis(newExpiry))
                            .appAccountToken(java.util.UUID.fromString(PAYER));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification("DID_RENEW", null, tx, null));

            verify(grantTxService, never()).upsert(any(), any(), any(), any(), any(), any());
            assertThat(sub.getPlan()).isEqualTo(SubscriptionPlan.MONTHLY);
            assertThat(sub.getExpiresAt()).isEqualTo(newExpiry);
        }

        @Test
        @DisplayName("이전 시 소개 오퍼·원구매일·갱신정보 없음 → trial=true, autoRenew=true 로 upsert 한다")
        void transferCarriesTrialAndOriginalPurchaseDate() {
            UserSubscription expired = row(NOW.minusDays(2));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(expired));
            LocalDateTime newExpiry =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            LocalDateTime originalPurchase =
                    NOW.minusDays(40).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            JWSTransactionDecodedPayload tx =
                    transaction("membership_1m", newExpiry)
                            .appAccountToken(java.util.UUID.fromString(PAYER))
                            .originalPurchaseDate(millis(originalPurchase));
            tx.setRawOfferType(1);
            when(grantTxService.upsert(any(), any(), any(), any(), any(), any()))
                    .thenReturn(row(newExpiry));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification("OFFER_REDEEMED", null, tx, null));

            org.mockito.ArgumentCaptor<
                            io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain
                                    .dto.SubscriptionVerificationResult>
                    captor =
                            org.mockito.ArgumentCaptor.forClass(
                                    io.pinkspider.leveluptogethermvp.gamificationservice
                                            .subscription.domain.dto.SubscriptionVerificationResult
                                            .class);
            verify(grantTxService)
                    .upsert(
                            eq(PAYER),
                            eq(SubscriptionPlan.MONTHLY),
                            eq("ios"),
                            captor.capture(),
                            eq(newExpiry),
                            any());
            assertThat(captor.getValue().trial()).isTrue();
            assertThat(captor.getValue().autoRenew()).isTrue();
            assertThat(captor.getValue().startedAt()).isEqualTo(originalPurchase);
            assertThat(captor.getValue().appAccountToken()).isEqualTo(PAYER);
        }

        @Test
        @DisplayName("이전 시 갱신정보의 autoRenewStatus 가 없으면 autoRenew=true 로 본다")
        void transferRenewalInfoWithoutStatusIsAutoRenew() {
            UserSubscription expired = row(NOW.minusDays(2));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(expired));
            LocalDateTime newExpiry =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            JWSTransactionDecodedPayload tx =
                    transaction("membership_1m", newExpiry)
                            .appAccountToken(java.util.UUID.fromString(PAYER));
            tx.setRawOfferType(2);
            when(grantTxService.upsert(any(), any(), any(), any(), any(), any()))
                    .thenReturn(row(newExpiry));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_RENEW", null, tx, new JWSRenewalInfoDecodedPayload()));

            org.mockito.ArgumentCaptor<
                            io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain
                                    .dto.SubscriptionVerificationResult>
                    captor =
                            org.mockito.ArgumentCaptor.forClass(
                                    io.pinkspider.leveluptogethermvp.gamificationservice
                                            .subscription.domain.dto.SubscriptionVerificationResult
                                            .class);
            verify(grantTxService).upsert(any(), any(), any(), captor.capture(), any(), any());
            assertThat(captor.getValue().autoRenew()).isTrue();
            assertThat(captor.getValue().trial()).isFalse();
        }

        @Test
        @DisplayName("이전 시 갱신정보 autoRenewStatus=OFF 면 autoRenew=false 로 upsert 한다")
        void transferRenewalInfoOff() {
            UserSubscription expired = row(NOW.minusDays(2));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(expired));
            LocalDateTime newExpiry =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            JWSTransactionDecodedPayload tx =
                    transaction("membership_1m", newExpiry)
                            .appAccountToken(java.util.UUID.fromString(PAYER));
            when(grantTxService.upsert(any(), any(), any(), any(), any(), any()))
                    .thenReturn(row(newExpiry));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "SUBSCRIBED",
                            null,
                            tx,
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.OFF)));

            org.mockito.ArgumentCaptor<
                            io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain
                                    .dto.SubscriptionVerificationResult>
                    captor =
                            org.mockito.ArgumentCaptor.forClass(
                                    io.pinkspider.leveluptogethermvp.gamificationservice
                                            .subscription.domain.dto.SubscriptionVerificationResult
                                            .class);
            verify(grantTxService).upsert(any(), any(), any(), captor.capture(), any(), any());
            assertThat(captor.getValue().autoRenew()).isFalse();
        }

        @Test
        @DisplayName("이전 시 갱신정보 autoRenewStatus=ON 이면 autoRenew=true 로 upsert 한다")
        void transferRenewalInfoOn() {
            UserSubscription expired = row(NOW.minusDays(2));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(expired));
            LocalDateTime newExpiry =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            JWSTransactionDecodedPayload tx =
                    transaction("membership_1m", newExpiry)
                            .appAccountToken(java.util.UUID.fromString(PAYER));
            when(grantTxService.upsert(any(), any(), any(), any(), any(), any()))
                    .thenReturn(row(newExpiry));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "SUBSCRIBED",
                            null,
                            tx,
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.ON)));

            org.mockito.ArgumentCaptor<
                            io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain
                                    .dto.SubscriptionVerificationResult>
                    captor =
                            org.mockito.ArgumentCaptor.forClass(
                                    io.pinkspider.leveluptogethermvp.gamificationservice
                                            .subscription.domain.dto.SubscriptionVerificationResult
                                            .class);
            verify(grantTxService).upsert(any(), any(), any(), captor.capture(), any(), any());
            assertThat(captor.getValue().autoRenew()).isTrue();
        }
    }

    @Nested
    @DisplayName("Google (RTDN) 분기 보강")
    class GoogleBranchTest {

        private static final String PAYER = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";

        private UserSubscription androidRow(LocalDateTime expiresAt) {
            UserSubscription sub = row(expiresAt);
            sub.setPlatform("android");
            sub.setProductId("membership");
            sub.setBasePlanId("1m");
            sub.setOriginalTransactionId(null);
            sub.setPurchaseToken("token-001");
            return sub;
        }

        @Test
        @DisplayName("LUT-499: linkedPurchaseToken 행도 없으면 스킵한다")
        void linkedTokenRowMissingSkipped() {
            when(userSubscriptionRepository.findByPurchaseToken("token-002"))
                    .thenReturn(Optional.empty());
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.empty());

            assertThatCode(
                            () ->
                                    webhookTxService.applyGoogleState(
                                            "token-002",
                                            new GoogleSubscriptionState(
                                                    "membership",
                                                    "1m",
                                                    null,
                                                    NOW.plusMonths(1),
                                                    true,
                                                    false,
                                                    "SUBSCRIPTION_STATE_ACTIVE",
                                                    "token-001",
                                                    "GPA.1")))
                    .doesNotThrowAnyException();

            verify(ledgerSync, never())
                    .syncRenewals(
                            any(),
                            any(),
                            anyBoolean(),
                            any(),
                            any(),
                            anyBoolean(),
                            any(),
                            anyBoolean());
        }

        @Test
        @DisplayName("PENDING 상태는 아무것도 반영하지 않고 스킵한다")
        void pendingStateSkipped() {
            UserSubscription sub = androidRow(NOW.plusDays(5));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1y",
                            null,
                            NOW.plusYears(1),
                            true,
                            false,
                            GoogleSubscriptionState.STATE_PENDING));

            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusDays(5));
            assertThat(sub.getPlan()).isEqualTo(SubscriptionPlan.MONTHLY);
        }

        @Test
        @DisplayName("LUT-507: 앱 계정 토큰이 현재 주인이면 이전 없이 동기화한다")
        void ownerTokenNoTransfer() {
            UserSubscription sub = androidRow(NOW.minusDays(1));
            sub.setUserId(PAYER);
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            NOW.plusMonths(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE",
                            null,
                            "GPA.5",
                            PAYER));

            verify(grantTxService, never()).upsert(any(), any(), any(), any(), any(), any());
            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusMonths(1));
        }

        @Test
        @DisplayName("LUT-507: 다른 계정 토큰이라도 상품 ID 가 없으면 이전을 시도하지 않는다 (unknown_product 120801)")
        void otherTokenWithoutProductNoTransfer() {
            UserSubscription sub = androidRow(NOW.minusDays(1));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () ->
                                    webhookTxService.applyGoogleState(
                                            "token-001",
                                            new GoogleSubscriptionState(
                                                    null,
                                                    "1m",
                                                    null,
                                                    NOW.plusMonths(1),
                                                    true,
                                                    false,
                                                    "SUBSCRIPTION_STATE_ACTIVE",
                                                    null,
                                                    "GPA.5",
                                                    PAYER)))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "120801");

            verify(grantTxService, never()).upsert(any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("LUT-507: 이전이 거절되면(120802) 연속성 키로 옛 행에 이어 붙이고 동기화한다")
        void transferRejectedFallsBackToContinuity() {
            UserSubscription old = androidRow(NOW.plusDays(3));
            when(userSubscriptionRepository.findByPurchaseToken("token-002"))
                    .thenReturn(Optional.empty());
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(old));
            when(grantTxService.upsert(any(), any(), any(), any(), any(), any()))
                    .thenThrow(
                            new io.pinkspider.global.exception.CustomException(
                                    "120802", "error.subscription.transaction_already_used"));

            webhookTxService.applyGoogleState(
                    "token-002",
                    new GoogleSubscriptionState(
                            "membership",
                            "1y",
                            null,
                            NOW.plusYears(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE",
                            "token-001",
                            "GPA.7",
                            PAYER));

            assertThat(old.getPurchaseToken()).isEqualTo("token-002");
            assertThat(old.getPlan()).isEqualTo(SubscriptionPlan.ANNUAL);
            assertThat(old.getExpiresAt()).isEqualTo(NOW.plusYears(1));
        }

        @Test
        @DisplayName("체험(trial) 구매 상태면 trialUsed 를 켜고 이력에도 trial=true 로 남긴다")
        void trialMarksTrialUsed() {
            UserSubscription sub = androidRow(NOW.minusDays(1));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            NOW.plusDays(7),
                            true,
                            true,
                            "SUBSCRIPTION_STATE_ACTIVE",
                            null,
                            "GPA.8"));

            assertThat(sub.getTrialUsed()).isTrue();
            verify(ledgerSync)
                    .syncRenewals(
                            eq(sub),
                            eq("GPA.8"),
                            eq(true),
                            eq(NOW.plusDays(7)),
                            isNull(),
                            eq(false),
                            eq(GoogleOrderLedgerSync.SOURCE_RTDN),
                            eq(false));
        }

        @Test
        @DisplayName("이미 만료된 행의 환불은 만료를 당기지 않고 유예·자동갱신만 해제한다")
        void revokeOnExpiredRowKeepsExpiry() {
            UserSubscription sub = androidRow(NOW.minusDays(4));
            sub.enterGracePeriod(NOW.plusDays(1));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.revokeByPurchaseToken("token-001");

            assertThat(sub.getExpiresAt()).isEqualTo(NOW.minusDays(4));
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.getAutoRenew()).isFalse();
        }
    }

    @Nested
    @DisplayName("LUT-666: 스토어 테스트 결제 표시")
    class TestPurchaseTest {

        private static final String PAYER = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";

        private UserSubscription androidRow(LocalDateTime expiresAt) {
            UserSubscription sub = row(expiresAt);
            sub.setPlatform("android");
            sub.setProductId("membership");
            sub.setBasePlanId("1m");
            sub.setOriginalTransactionId(null);
            sub.setPurchaseToken("token-001");
            return sub;
        }

        @Test
        @DisplayName("Apple 알림 — Sandbox(TestFlight) 트랜잭션이면 구독 행을 테스트 결제로 표시한 뒤 이력을 기록한다")
        void appleSandboxMarksRow() {
            UserSubscription sub = row(NOW.minusDays(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            LocalDateTime newExpiry =
                    NOW.plusDays(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_RENEW",
                            null,
                            transaction("membership_1m", newExpiry)
                                    .environment(Environment.SANDBOX),
                            null));

            assertThat(sub.getTestPurchase()).isTrue();
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.RENEWAL),
                            eq(false),
                            any(),
                            any(),
                            any(),
                            eq(newExpiry),
                            any());
        }

        @Test
        @DisplayName("Apple 알림 — Production 트랜잭션이면 실결제로 되돌리고, 환경이 없으면 기존 값을 유지한다")
        void appleProductionClearsAndMissingKeeps() {
            UserSubscription sub = row(NOW.plusDays(10));
            sub.setTestPurchase(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "PRICE_INCREASE",
                            null,
                            transaction("membership_1m", NOW.plusDays(10)),
                            null));
            assertThat(sub.getTestPurchase()).isTrue();

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "PRICE_INCREASE",
                            null,
                            transaction("membership_1m", NOW.plusDays(10))
                                    .environment(Environment.PRODUCTION),
                            null));
            assertThat(sub.getTestPurchase()).isFalse();
        }

        @Test
        @DisplayName("Apple 자가 치유 스냅샷 — Sandbox 트랜잭션이면 테스트 결제로 표시한다")
        void appleSnapshotSandboxMarksRow() {
            UserSubscription sub = row(NOW.minusDays(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleSnapshot(
                    "orig-tx-001",
                    new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto
                            .AppleSubscriptionSnapshot(
                            transaction(
                                            "membership_1m",
                                            NOW.plusDays(1)
                                                    .truncatedTo(
                                                            java.time.temporal.ChronoUnit.MILLIS))
                                    .environment(Environment.SANDBOX),
                            null));

            assertThat(sub.getTestPurchase()).isTrue();
        }

        @Test
        @DisplayName("Apple 소유권 이전 — 이전 요청 결과에 테스트 결제 여부를 싣는다")
        void appleTransferCarriesTestPurchase() {
            UserSubscription expired = row(NOW.minusDays(2));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(expired));
            LocalDateTime newExpiry =
                    NOW.plusDays(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            when(grantTxService.upsert(any(), any(), any(), any(), any(), any()))
                    .thenReturn(row(newExpiry));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "SUBSCRIBED",
                            null,
                            transaction("membership_1m", newExpiry)
                                    .appAccountToken(java.util.UUID.fromString(PAYER))
                                    .environment(Environment.SANDBOX),
                            null));

            org.mockito.ArgumentCaptor<
                            io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain
                                    .dto.SubscriptionVerificationResult>
                    captor =
                            org.mockito.ArgumentCaptor.forClass(
                                    io.pinkspider.leveluptogethermvp.gamificationservice
                                            .subscription.domain.dto.SubscriptionVerificationResult
                                            .class);
            verify(grantTxService)
                    .upsert(eq(PAYER), any(), eq("ios"), captor.capture(), eq(newExpiry), any());
            assertThat(captor.getValue().testPurchase()).isTrue();
        }

        @Test
        @DisplayName("Google RTDN — testPurchase 상태면 구독 행을 테스트 결제로 표시하고, 아니면 실결제로 둔다")
        void googleStateMarksRow() {
            UserSubscription sub = androidRow(NOW.minusDays(1));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            NOW.plusMinutes(5),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE",
                            null,
                            "GPA.1111..3",
                            null,
                            true));
            assertThat(sub.getTestPurchase()).isTrue();

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            NOW.plusMonths(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE"));
            assertThat(sub.getTestPurchase()).isFalse();
        }

        @Test
        @DisplayName("Google 소유권 이전 — 이전 요청 결과에 테스트 결제 여부를 싣는다")
        void googleTransferCarriesTestPurchase() {
            UserSubscription expiredOld = androidRow(NOW.minusDays(5));
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(expiredOld));
            when(grantTxService.upsert(any(), any(), any(), any(), any(), any()))
                    .thenReturn(androidRow(NOW.plusMinutes(5)));

            webhookTxService.applyGoogleState(
                    "token-001",
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            NOW.plusMinutes(5),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE",
                            null,
                            "GPA.2222",
                            PAYER,
                            true));

            org.mockito.ArgumentCaptor<
                            io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain
                                    .dto.SubscriptionVerificationResult>
                    captor =
                            org.mockito.ArgumentCaptor.forClass(
                                    io.pinkspider.leveluptogethermvp.gamificationservice
                                            .subscription.domain.dto.SubscriptionVerificationResult
                                            .class);
            verify(grantTxService)
                    .upsert(
                            eq(PAYER),
                            any(),
                            eq("android"),
                            captor.capture(),
                            eq(NOW.plusMinutes(5)),
                            any());
            assertThat(captor.getValue().testPurchase()).isTrue();
        }
    }

    // LUT-887: 환불 알림이 구독이 아니라 다이아 묶음(소모성·일회성) 거래의 것이면 다이아 환불로 넘긴다
    @Nested
    @DisplayName("다이아 묶음 거래 환불 (LUT-887)")
    class DiamondRefundRoutingTest {

        private static final DiamondRefundResponse REFUNDED =
                new DiamondRefundResponse(11L, false, java.util.List.of(501L), java.util.List.of());

        private JWSTransactionDecodedPayload consumable(String transactionId) {
            // 소모성 상품은 transactionId 와 originalTransactionId 가 같다
            return new JWSTransactionDecodedPayload()
                    .transactionId(transactionId)
                    .originalTransactionId(transactionId)
                    .productId("diamond_box_1");
        }

        @Test
        @DisplayName("Apple REFUND — 구독 행이 없고 다이아 결제 건이 있으면 다이아 환불로 처리한다 (환불 시각 전달)")
        void appleRefundOfDiamondPurchase() {
            LocalDateTime revokedAt =
                    NOW.minusMinutes(3).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            when(userSubscriptionRepository.findByOriginalTransactionId("2000001"))
                    .thenReturn(Optional.empty());
            when(diamondRefundService.refundByStoreTransactionId("2000001", revokedAt, "apple"))
                    .thenReturn(Optional.of(REFUNDED));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "REFUND",
                            null,
                            consumable("2000001").revocationDate(millis(revokedAt)),
                            null));

            verify(diamondRefundService).refundByStoreTransactionId("2000001", revokedAt, "apple");
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("Apple REVOKE — 환불 시각이 없으면 null 로 넘긴다(서비스가 지금 시각으로 채움)")
        void appleRevokeWithoutRevocationDate() {
            when(userSubscriptionRepository.findByOriginalTransactionId("2000001"))
                    .thenReturn(Optional.empty());
            when(diamondRefundService.refundByStoreTransactionId("2000001", null, "apple"))
                    .thenReturn(Optional.of(REFUNDED));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification("REVOKE", null, consumable("2000001"), null));

            verify(diamondRefundService).refundByStoreTransactionId("2000001", null, "apple");
        }

        @Test
        @DisplayName("Apple REFUND — transactionId 로 못 찾으면 originalTransactionId 로 한 번 더 찾는다")
        void appleRefundFallsBackToOriginalTransactionId() {
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-9"))
                    .thenReturn(Optional.empty());
            when(diamondRefundService.refundByStoreTransactionId("tx-9", null, "apple"))
                    .thenReturn(Optional.empty());
            when(diamondRefundService.refundByStoreTransactionId("orig-9", null, "apple"))
                    .thenReturn(Optional.of(REFUNDED));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "REFUND",
                            null,
                            new JWSTransactionDecodedPayload()
                                    .transactionId("tx-9")
                                    .originalTransactionId("orig-9"),
                            null));

            verify(diamondRefundService).refundByStoreTransactionId("orig-9", null, "apple");
        }

        @Test
        @DisplayName("Apple REFUND — 구독 행도 다이아 결제 건도 없으면 예외 없이 스킵한다")
        void appleRefundUnmatched() {
            when(userSubscriptionRepository.findByOriginalTransactionId("2000001"))
                    .thenReturn(Optional.empty());

            assertThatCode(
                            () ->
                                    webhookTxService.applyAppleNotification(
                                            new AppleSubscriptionNotification(
                                                    "REFUND", null, consumable("2000001"), null)))
                    .doesNotThrowAnyException();
            // 같은 ID 라 두 번 찾지 않는다
            verify(diamondRefundService, org.mockito.Mockito.times(1))
                    .refundByStoreTransactionId(any(), any(), any());
        }

        @Test
        @DisplayName("Apple 환불이 아닌 알림(DID_RENEW 등)은 구독 행이 없어도 다이아 환불을 찾지 않는다")
        void appleNonRefundTypeNotRouted() {
            when(userSubscriptionRepository.findByOriginalTransactionId("2000001"))
                    .thenReturn(Optional.empty());

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_RENEW", null, consumable("2000001"), null));

            verify(diamondRefundService, never()).refundByStoreTransactionId(any(), any(), any());
        }

        @Test
        @DisplayName("Apple REFUND — 구독 행이 매칭되면 예전처럼 구독 환불로만 처리한다")
        void appleSubscriptionRefundUnchanged() {
            UserSubscription sub = row(NOW.plusDays(20));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "REFUND", null, transaction("membership_1m", NOW.plusDays(20)), null));

            assertThat(sub.getAutoRenew()).isFalse();
            verify(diamondRefundService, never()).refundByStoreTransactionId(any(), any(), any());
        }

        @Test
        @DisplayName("Google 일회성 상품 환불 — purchaseToken 으로 다이아 환불, 결과(찾음/없음)를 돌려준다")
        void googleOneTimeRefund() {
            when(diamondRefundService.refundByStoreTransactionId("token-diamond", null, "google"))
                    .thenReturn(Optional.of(REFUNDED));

            assertThat(webhookTxService.refundGoogleDiamondPurchase("token-diamond")).isTrue();
            assertThat(webhookTxService.refundGoogleDiamondPurchase("token-unknown")).isFalse();
        }

        @Test
        @DisplayName("Google 환불 — 구독 행이 없으면 다이아 결제 건인지 본다(productType 없는 알림 대비)")
        void googleVoidedWithoutSubscriptionRow() {
            when(userSubscriptionRepository.findByPurchaseToken("token-diamond"))
                    .thenReturn(Optional.empty());
            when(diamondRefundService.refundByStoreTransactionId("token-diamond", null, "google"))
                    .thenReturn(Optional.of(REFUNDED));

            webhookTxService.revokeByPurchaseToken("token-diamond", "GPA.1111");

            verify(diamondRefundService)
                    .refundByStoreTransactionId("token-diamond", null, "google");
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("Google 환불 — 구독 행이 매칭되면 예전처럼 구독 환불로만 처리한다")
        void googleSubscriptionRefundUnchanged() {
            UserSubscription sub =
                    UserSubscription.builder()
                            .userId("user-1")
                            .platform("android")
                            .productId("membership")
                            .plan(SubscriptionPlan.MONTHLY)
                            .startedAt(NOW.minusMonths(1))
                            .expiresAt(NOW.plusDays(20))
                            .autoRenew(true)
                            .trialUsed(false)
                            .purchaseToken("token-001")
                            .build();
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.revokeByPurchaseToken("token-001", "GPA.1111");

            assertThat(sub.getAutoRenew()).isFalse();
            verify(diamondRefundService, never()).refundByStoreTransactionId(any(), any(), any());
        }
    }

    // LUT-1013: 결제 보류 표시(payment_hold) — 스토어가 혜택을 멈춘 채 결제를 기다리는 상태. 예전엔 이 상태가 그냥 만료와
    // 구분되지 않아 결제가 거절된 사용자에게 안내할 수 없었다. 안내용 표시라 권한·원장 동작은 그대로여야 한다
    @Nested
    @DisplayName("결제 보류 표시 (LUT-1013)")
    class PaymentHoldTest {

        private UserSubscription androidRow(LocalDateTime expiresAt) {
            UserSubscription sub = row(expiresAt);
            sub.setPlatform("android");
            sub.setProductId("membership");
            sub.setBasePlanId("1y");
            sub.setOriginalTransactionId(null);
            sub.setPurchaseToken("token-001");
            return sub;
        }

        private GoogleSubscriptionState googleState(String state, LocalDateTime expiresAt) {
            return new GoogleSubscriptionState(
                    "membership",
                    "1y",
                    null,
                    expiresAt,
                    !"SUBSCRIPTION_STATE_CANCELED".equals(state)
                            && !"SUBSCRIPTION_STATE_EXPIRED".equals(state),
                    false,
                    state);
        }

        private AppleSubscriptionNotification apple(
                String type,
                String subtype,
                LocalDateTime transactionExpiresAt,
                JWSRenewalInfoDecodedPayload renewalInfo) {
            return new AppleSubscriptionNotification(
                    type, subtype, transaction("membership_1m", transactionExpiresAt), renewalInfo);
        }

        // ---------- Google ----------

        @Test
        @DisplayName("Google 계정 보류(ON_HOLD) — 결제 보류를 켠다. 권한은 없고(만료 지남) 유예는 지운다")
        void googleOnHoldSetsPaymentHold() {
            UserSubscription sub = androidRow(NOW.plusDays(2));
            sub.enterGracePeriod(NOW.plusDays(2)); // 유예 기간이던 행
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001", googleState("SUBSCRIPTION_STATE_ON_HOLD", NOW.minusMinutes(5)));

            assertThat(sub.getPaymentHold()).isTrue();
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.isEntitled(NOW)).isFalse();
            assertThat(sub.resolvePaymentIssue(NOW)).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        }

        @Test
        @DisplayName("Google 보류 뒤 복구(ACTIVE) — 결제 보류를 끄고 만료를 연장한다")
        void googleRecoveredClearsPaymentHold() {
            UserSubscription sub = androidRow(NOW.minusDays(3));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001", googleState("SUBSCRIPTION_STATE_ACTIVE", NOW.plusYears(1)));

            assertThat(sub.getPaymentHold()).isFalse();
            assertThat(sub.isEntitled(NOW)).isTrue();
            assertThat(sub.resolvePaymentIssue(NOW)).isNull();
        }

        @Test
        @DisplayName("Google 보류 뒤 해지(CANCELED)·만료(EXPIRED) — 결제 보류를 끈다 (그냥 끝난 구독)")
        void googleCanceledOrExpiredClearsPaymentHold() {
            for (String state :
                    new String[] {"SUBSCRIPTION_STATE_CANCELED", "SUBSCRIPTION_STATE_EXPIRED"}) {
                UserSubscription sub = androidRow(NOW.minusDays(3));
                sub.setPaymentHold(true);
                when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                        .thenReturn(Optional.of(sub));

                webhookTxService.applyGoogleState(
                        "token-001", googleState(state, NOW.minusDays(3)));

                assertThat(sub.getPaymentHold()).as(state).isFalse();
                assertThat(sub.getAutoRenew()).as(state).isFalse();
                assertThat(sub.resolvePaymentIssue(NOW)).as(state).isNull();
            }
        }

        @Test
        @DisplayName(
                "Google 유예(IN_GRACE_PERIOD) — 결제 보류는 끄고(혜택 유지 중), 만료·유예 종료가 같은 값이라 상태는 ACTIVE·결제"
                        + " 밀림은 유예")
        void googleGraceIsNotPaymentHold() {
            UserSubscription sub = androidRow(NOW.minusMinutes(1));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001",
                    googleState("SUBSCRIPTION_STATE_IN_GRACE_PERIOD", NOW.plusDays(14)));

            assertThat(sub.getPaymentHold()).isFalse();
            assertThat(sub.getExpiresAt()).isEqualTo(NOW.plusDays(14));
            assertThat(sub.getGracePeriodExpiresAt()).isEqualTo(NOW.plusDays(14));
            assertThat(sub.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.ACTIVE);
            assertThat(sub.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
        }

        @Test
        @DisplayName("Google 결제 대기(PENDING)는 지금처럼 아무것도 바꾸지 않는다 — 결제 보류도 그대로")
        void googlePendingKeepsPaymentHold() {
            UserSubscription sub = androidRow(NOW.minusDays(3));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyGoogleState(
                    "token-001", googleState("SUBSCRIPTION_STATE_PENDING", NOW.plusDays(1)));

            assertThat(sub.getPaymentHold()).isTrue();
            assertThat(sub.getExpiresAt()).isEqualTo(NOW.minusDays(3));
        }

        @Test
        @DisplayName("Google 환불·회수 — 결제 보류를 끈다")
        void googleRevokeClearsPaymentHold() {
            UserSubscription sub = androidRow(NOW.minusDays(3));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.revokeByPurchaseToken("token-001", "GPA.1111");

            assertThat(sub.getPaymentHold()).isFalse();
        }

        // ---------- Apple ----------

        @Test
        @DisplayName(
                "Apple DID_FAIL_TO_RENEW(유예 있음) — 결제 보류를 켜 두지만 유예 중에는 유예로 보이고, 유예가 끝나면 알림 없이도 보류가"
                        + " 된다")
        void appleFailToRenewWithGrace() {
            UserSubscription sub = row(NOW.minusHours(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            LocalDateTime graceUntil = NOW.plusDays(16).withNano(0);

            webhookTxService.applyAppleNotification(
                    apple(
                            "DID_FAIL_TO_RENEW",
                            "GRACE_PERIOD",
                            NOW.minusHours(1),
                            new JWSRenewalInfoDecodedPayload()
                                    .isInBillingRetryPeriod(true)
                                    .gracePeriodExpiresDate(millis(graceUntil))));

            assertThat(sub.getPaymentHold()).isTrue();
            assertThat(sub.getGracePeriodExpiresAt()).isEqualTo(graceUntil);
            assertThat(sub.isEntitled(NOW)).isTrue();
            assertThat(sub.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
            // 유예 종료 뒤 — GRACE_PERIOD_EXPIRED 알림을 놓쳐도 시각만으로 보류로 넘어간다
            assertThat(sub.resolvePaymentIssue(graceUntil.plusMinutes(1)))
                    .isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        }

        @Test
        @DisplayName("Apple DID_FAIL_TO_RENEW(유예 없음·갱신 정보 없음) — 알림의 뜻(결제 재시도 시작)으로 결제 보류를 켠다")
        void appleFailToRenewWithoutRenewalInfo() {
            UserSubscription sub = row(NOW.minusHours(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    apple("DID_FAIL_TO_RENEW", null, NOW.minusHours(1), null));

            assertThat(sub.getPaymentHold()).isTrue();
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.isEntitled(NOW)).isFalse();
            assertThat(sub.resolvePaymentIssue(NOW)).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        }

        @Test
        @DisplayName("Apple DID_FAIL_TO_RENEW — 갱신 정보가 결제 재시도 중이 아니라고 알려 주면 그 값을 따른다")
        void appleFailToRenewExplicitNotRetrying() {
            UserSubscription sub = row(NOW.minusHours(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    apple(
                            "DID_FAIL_TO_RENEW",
                            null,
                            NOW.minusHours(1),
                            new JWSRenewalInfoDecodedPayload().isInBillingRetryPeriod(false)));

            assertThat(sub.getPaymentHold()).isFalse();
        }

        @Test
        @DisplayName("Apple GRACE_PERIOD_EXPIRED — 유예·자동갱신은 지금처럼 끄고, 결제 재시도가 이어지므로 결제 보류를 켠다")
        void appleGracePeriodExpiredSetsPaymentHold() {
            UserSubscription sub = row(NOW.minusDays(16));
            sub.enterGracePeriod(NOW.minusMinutes(1));
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    apple("GRACE_PERIOD_EXPIRED", null, NOW.minusDays(16), null));

            assertThat(sub.getPaymentHold()).isTrue();
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.getAutoRenew()).isFalse();
            assertThat(sub.resolvePaymentIssue(NOW)).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        }

        @Test
        @DisplayName("Apple GRACE_PERIOD_EXPIRED — 갱신 정보가 결제 재시도 중이 아니라고 알려 주면 결제 보류를 끈다")
        void appleGracePeriodExpiredExplicitNotRetrying() {
            UserSubscription sub = row(NOW.minusDays(16));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    apple(
                            "GRACE_PERIOD_EXPIRED",
                            null,
                            NOW.minusDays(16),
                            new JWSRenewalInfoDecodedPayload().isInBillingRetryPeriod(false)));

            assertThat(sub.getPaymentHold()).isFalse();
        }

        @Test
        @DisplayName("Apple EXPIRED(결제 재시도 종료·자발적 해지) — 결제 보류를 끈다")
        void appleExpiredClearsPaymentHold() {
            UserSubscription sub = row(NOW.minusDays(60));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    apple(
                            "EXPIRED",
                            "BILLING_RETRY",
                            NOW.minusDays(60),
                            new JWSRenewalInfoDecodedPayload().isInBillingRetryPeriod(false)));

            assertThat(sub.getPaymentHold()).isFalse();
            assertThat(sub.resolvePaymentIssue(NOW)).isNull();
        }

        @Test
        @DisplayName("Apple DID_RENEW(BILLING_RECOVERY) — 만료가 늘면 갱신 정보에 값이 없어도 결제 보류를 끈다")
        void appleRecoveryClearsPaymentHold() {
            UserSubscription sub = row(NOW.minusDays(5));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    apple(
                            "DID_RENEW",
                            "BILLING_RECOVERY",
                            NOW.plusMonths(1),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.ON)));

            assertThat(sub.getPaymentHold()).isFalse();
            assertThat(sub.isEntitled(NOW)).isTrue();
        }

        @Test
        @DisplayName("Apple 거래 동기화 — 만료가 늘지 않고 갱신 정보에 값도 없으면 결제 보류를 그대로 둔다")
        void appleSyncWithoutExtensionKeepsPaymentHold() {
            UserSubscription sub = row(NOW.minusDays(5));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_CHANGE_RENEWAL_PREF",
                            null,
                            new JWSTransactionDecodedPayload().originalTransactionId("orig-tx-001"),
                            null));

            assertThat(sub.getPaymentHold()).isTrue();
        }

        @Test
        @DisplayName("Apple DID_CHANGE_RENEWAL_STATUS — 갱신 정보의 결제 재시도 값을 따르고, 값이 없으면 그대로 둔다")
        void appleRenewalStatusFollowsRenewalInfo() {
            UserSubscription kept = row(NOW.minusDays(5));
            kept.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(kept));

            webhookTxService.applyAppleNotification(
                    apple(
                            "DID_CHANGE_RENEWAL_STATUS",
                            "AUTO_RENEW_DISABLED",
                            NOW.minusDays(5),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.OFF)));

            assertThat(kept.getPaymentHold()).isTrue();
            assertThat(kept.getAutoRenew()).isFalse();

            UserSubscription cleared = row(NOW.minusDays(5));
            cleared.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(cleared));

            webhookTxService.applyAppleNotification(
                    apple(
                            "DID_CHANGE_RENEWAL_STATUS",
                            "AUTO_RENEW_DISABLED",
                            NOW.minusDays(5),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.OFF)
                                    .isInBillingRetryPeriod(false)));

            assertThat(cleared.getPaymentHold()).isFalse();
        }

        @Test
        @DisplayName("Apple REFUND — 결제 보류를 끈다")
        void appleRefundClearsPaymentHold() {
            UserSubscription sub = row(NOW.minusDays(5));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(apple("REFUND", null, NOW.minusDays(5), null));

            assertThat(sub.getPaymentHold()).isFalse();
        }

        @Test
        @DisplayName("Apple PRICE_INCREASE 등 상태를 바꾸지 않는 알림은 결제 보류도 그대로 둔다")
        void appleNoopTypesKeepPaymentHold() {
            UserSubscription sub = row(NOW.minusDays(5));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleNotification(
                    apple("PRICE_INCREASE", "ACCEPTED", NOW.minusDays(5), null));

            assertThat(sub.getPaymentHold()).isTrue();
        }

        // ---------- Apple 자가 치유 스냅샷 ----------

        @Test
        @DisplayName("자가 치유 스냅샷 — 결제 재시도 중이면(만료는 그대로) 결제 보류를 켠다: 알림을 놓친 행이 앱을 열 때 맞춰진다")
        void snapshotInBillingRetrySetsPaymentHold() {
            LocalDateTime expired =
                    NOW.minusDays(3).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            UserSubscription sub = row(expired);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleSnapshot(
                    "orig-tx-001",
                    new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto
                            .AppleSubscriptionSnapshot(
                            transaction("membership_1m", expired),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.ON)
                                    .isInBillingRetryPeriod(true)));

            assertThat(sub.getPaymentHold()).isTrue();
            assertThat(sub.getExpiresAt()).isEqualTo(expired);
            assertThat(sub.resolvePaymentIssue(NOW)).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
            // 결제가 없으니 원장에는 아무것도 적지 않는다
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("자가 치유 스냅샷 — 결제가 복구돼 만료가 늘었으면 결제 보류를 끈다")
        void snapshotRecoveredClearsPaymentHold() {
            LocalDateTime renewed =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            UserSubscription sub = row(NOW.minusDays(3));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleSnapshot(
                    "orig-tx-001",
                    new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto
                            .AppleSubscriptionSnapshot(
                            transaction("membership_1m", renewed),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.ON)
                                    .isInBillingRetryPeriod(false)));

            assertThat(sub.getPaymentHold()).isFalse();
            assertThat(sub.isEntitled(NOW)).isTrue();
        }

        @Test
        @DisplayName("자가 치유 스냅샷 — 환불된 거래면 결제 보류를 끈다")
        void snapshotRevokedClearsPaymentHold() {
            UserSubscription sub = row(NOW.minusDays(3));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleSnapshot(
                    "orig-tx-001",
                    new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto
                            .AppleSubscriptionSnapshot(
                            transaction("membership_1m", NOW.minusDays(3))
                                    .transactionId("tx-777")
                                    .revocationDate(millis(NOW.minusDays(4))),
                            null));

            assertThat(sub.getPaymentHold()).isFalse();
        }
    }

    // LUT-1020: iOS 유예 기간 중의 거래 동기화 — 예전엔 거래 동기화가 늘 renew() 를 불러 유예 종료 시각을 지웠다.
    // 유예 중에 플랜 변경(DID_CHANGE_RENEWAL_PREF)이나 늦게 온 예전 알림이 오면 결제가 된 것도 아닌데 유예가 사라져,
    // 권한이 끊기고 안내도 유예(GRACE_PERIOD) 대신 보류(ON_HOLD)가 됐다. 유예는 만료가 늘 때(갱신 성공)만 지운다
    @Nested
    @DisplayName("iOS 유예 기간 중 거래 동기화 (LUT-1020)")
    class AppleGracePeriodSyncTest {

        /** JWS 시각은 ms 단위라 비교 기준도 ms 로 자른다 */
        private final LocalDateTime periodEnd =
                NOW.minusDays(2).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);

        private final LocalDateTime graceUntil =
                NOW.plusDays(14).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);

        /** 결제가 실패해 유예 기간에 들어간 행 — 만료는 지났고 유예 종료는 아직이다 */
        private UserSubscription inGrace() {
            UserSubscription sub = row(periodEnd);
            sub.enterGracePeriod(graceUntil);
            sub.setPaymentHold(true); // DID_FAIL_TO_RENEW 가 켜 둔다(유예 중에는 유예로 보인다)
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            return sub;
        }

        /** 유예 중인 구독의 갱신 정보 — 자동갱신 켜짐, 결제 재시도 중, 유예 종료 시각 */
        private JWSRenewalInfoDecodedPayload graceRenewalInfo() {
            return new JWSRenewalInfoDecodedPayload()
                    .autoRenewStatus(AutoRenewStatus.ON)
                    .isInBillingRetryPeriod(true)
                    .gracePeriodExpiresDate(millis(graceUntil));
        }

        private void assertStillInGrace(UserSubscription sub) {
            assertThat(sub.getGracePeriodExpiresAt()).isEqualTo(graceUntil);
            assertThat(sub.isEntitled(NOW)).isTrue();
            assertThat(sub.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.GRACE_PERIOD);
            assertThat(sub.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
            // 결제가 없었다 — 원장에는 아무것도 적지 않는다
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName(
                "유예 중 DID_CHANGE_RENEWAL_PREF(다음 갱신부터 플랜 변경 — 만료 그대로): 유예를 지우지 않는다 — 권한 유지,"
                        + " 안내는 GRACE_PERIOD")
        void renewalPrefDuringGraceKeepsGrace() {
            UserSubscription sub = inGrace();

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_CHANGE_RENEWAL_PREF",
                            "DOWNGRADE",
                            transaction("membership_1m", periodEnd),
                            graceRenewalInfo()));

            assertStillInGrace(sub);
            assertThat(sub.getExpiresAt()).isEqualTo(periodEnd);
            assertThat(sub.getAutoRenew()).isTrue();
        }

        @Test
        @DisplayName("유예 중 DID_CHANGE_RENEWAL_PREF — 갱신 정보가 없어도 유예를 지우지 않는다")
        void renewalPrefDuringGraceWithoutRenewalInfo() {
            UserSubscription sub = inGrace();

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_CHANGE_RENEWAL_PREF",
                            null,
                            transaction("membership_1m", periodEnd),
                            null));

            assertStillInGrace(sub);
        }

        @Test
        @DisplayName("유예 중 OFFER_REDEEMED(다음 갱신부터 적용 — 만료 그대로): 유예를 지우지 않는다")
        void offerRedeemedDuringGraceKeepsGrace() {
            UserSubscription sub = inGrace();

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "OFFER_REDEEMED",
                            null,
                            transaction("membership_1m", periodEnd),
                            graceRenewalInfo()));

            assertStillInGrace(sub);
        }

        @Test
        @DisplayName("유예 중 다시 온 예전 알림(SUBSCRIBED·DID_RENEW 재전송 — 지금 기간의 거래, 만료 그대로): 유예를 지우지 않는다")
        void redeliveredCurrentPeriodNotificationKeepsGrace() {
            for (String type : new String[] {"SUBSCRIBED", "DID_RENEW"}) {
                UserSubscription sub = inGrace();

                webhookTxService.applyAppleNotification(
                        new AppleSubscriptionNotification(
                                type, null, transaction("membership_1m", periodEnd), null));

                assertThat(sub.getGracePeriodExpiresAt()).as(type).isEqualTo(graceUntil);
                assertThat(sub.isEntitled(NOW)).as(type).isTrue();
                assertThat(sub.resolvePaymentIssue(NOW))
                        .as(type)
                        .isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
            }
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName(
                "유예 중 늦게 온 더 예전 기간의 알림(만료가 더 이르다): 만료는 지금처럼 스토어 값으로 맞추되 유예는 지우지 않는다 — 권한" + " 유지")
        void olderTransactionDuringGraceKeepsGrace() {
            UserSubscription sub = inGrace();
            LocalDateTime olderPeriodEnd = periodEnd.minusMonths(1);

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_RENEW", null, transaction("membership_1m", olderPeriodEnd), null));

            assertThat(sub.getExpiresAt()).isEqualTo(olderPeriodEnd);
            assertThat(sub.getGracePeriodExpiresAt()).isEqualTo(graceUntil);
            assertThat(sub.isEntitled(NOW)).isTrue();
            assertThat(sub.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName(
                "유예 중 결제 복구 DID_RENEW(BILLING_RECOVERY — 만료가 늘어난다): 지금처럼 유예를 지우고 ACTIVE, 안내 없음, 갱신"
                        + " 1행")
        void billingRecoveryDuringGraceClearsGrace() {
            UserSubscription sub = inGrace();
            LocalDateTime renewedUntil =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_RENEW",
                            "BILLING_RECOVERY",
                            transaction("membership_1m", renewedUntil)
                                    .transactionId("tx-recovered"),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.ON)
                                    .isInBillingRetryPeriod(false)));

            assertThat(sub.getExpiresAt()).isEqualTo(renewedUntil);
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.ACTIVE);
            assertThat(sub.resolvePaymentIssue(NOW)).isNull();
            assertThat(sub.getPaymentHold()).isFalse();
            verify(paymentHistoryRecorder)
                    .record(
                            eq(sub),
                            eq(SubscriptionPaymentEventType.RENEWAL),
                            eq(false),
                            any(),
                            any(),
                            eq("tx-recovered"),
                            eq(renewedUntil),
                            any());
        }

        @Test
        @DisplayName(
                "유예 중 즉시 적용되는 플랜 변경(DID_CHANGE_RENEWAL_PREF UPGRADE — 새 기간이 시작돼 만료가 늘어난다): 결제가 됐으니"
                        + " 유예를 지운다")
        void upgradeDuringGraceClearsGrace() {
            UserSubscription sub = inGrace();
            LocalDateTime upgradedUntil =
                    NOW.plusYears(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_CHANGE_RENEWAL_PREF",
                            "UPGRADE",
                            transaction("membership_1y", upgradedUntil),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.ON)
                                    .isInBillingRetryPeriod(false)));

            assertThat(sub.getPlan()).isEqualTo(SubscriptionPlan.ANNUAL);
            assertThat(sub.getExpiresAt()).isEqualTo(upgradedUntil);
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.resolvePaymentIssue(NOW)).isNull();
        }

        @Test
        @DisplayName("유예 중이 아닌 행은 예전 그대로 — 만료가 같은 플랜 변경은 유예를 만들지 않고, 갱신은 만료를 늘린다")
        void notInGraceUnchanged() {
            UserSubscription active =
                    row(NOW.plusDays(20).truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
            LocalDateTime sameExpiry = active.getExpiresAt();
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(active));

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_CHANGE_RENEWAL_PREF",
                            "DOWNGRADE",
                            transaction("membership_1m", sameExpiry),
                            // 갱신 정보에 유예 종료 시각이 실려 와도 여기서 유예를 만들지 않는다(유예 진입은 DID_FAIL_TO_RENEW 만)
                            graceRenewalInfo().isInBillingRetryPeriod(false)));

            assertThat(active.getExpiresAt()).isEqualTo(sameExpiry);
            assertThat(active.getGracePeriodExpiresAt()).isNull();
            assertThat(active.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.ACTIVE);
            assertThat(active.resolvePaymentIssue(NOW)).isNull();
            verify(paymentHistoryRecorder, never())
                    .record(any(), any(), anyBoolean(), any(), any(), any(), any(), any());

            LocalDateTime renewed = sameExpiry.plusMonths(1);
            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_RENEW", null, transaction("membership_1m", renewed), null));

            assertThat(active.getExpiresAt()).isEqualTo(renewed);
            assertThat(active.getGracePeriodExpiresAt()).isNull();
        }

        @Test
        @DisplayName(
                "자가 치유 스냅샷 — 유예 중인 행에 같은 만료의 스냅샷이 와도 유예를 지우지 않는다(조회는 유예 중에 스토어를 다시 읽지 않지만,"
                        + " 읽더라도 안전하다)")
        void snapshotDuringGraceKeepsGrace() {
            UserSubscription sub = inGrace();

            webhookTxService.applyAppleSnapshot(
                    "orig-tx-001",
                    new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto
                            .AppleSubscriptionSnapshot(
                            transaction("membership_1m", periodEnd), graceRenewalInfo()));

            assertStillInGrace(sub);
        }

        @Test
        @DisplayName(
                "자가 치유 스냅샷 — 유예가 끝난 뒤(결제 재시도 중, 만료 그대로): 권한 없음·안내는 ON_HOLD. 끝난 유예 종료 시각은 남지만"
                        + " 판정에 영향이 없다")
        void snapshotAfterGraceEndedIsOnHold() {
            UserSubscription sub = row(periodEnd);
            LocalDateTime endedGrace = NOW.minusHours(3);
            sub.enterGracePeriod(endedGrace);
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));

            webhookTxService.applyAppleSnapshot(
                    "orig-tx-001",
                    new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto
                            .AppleSubscriptionSnapshot(
                            transaction("membership_1m", periodEnd),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.ON)
                                    .isInBillingRetryPeriod(true)));

            assertThat(sub.isEntitled(NOW)).isFalse();
            assertThat(sub.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.EXPIRED);
            assertThat(sub.resolvePaymentIssue(NOW)).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
            assertThat(sub.getGracePeriodExpiresAt()).isEqualTo(endedGrace);
        }

        @Test
        @DisplayName("자가 치유 스냅샷 — 결제가 복구돼 만료가 늘었으면 유예를 지우고 ACTIVE")
        void snapshotRecoveredClearsGrace() {
            UserSubscription sub = row(periodEnd);
            sub.enterGracePeriod(NOW.minusHours(3));
            sub.setPaymentHold(true);
            when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                    .thenReturn(Optional.of(sub));
            LocalDateTime renewedUntil =
                    NOW.plusMonths(1).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);

            webhookTxService.applyAppleSnapshot(
                    "orig-tx-001",
                    new io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto
                            .AppleSubscriptionSnapshot(
                            transaction("membership_1m", renewedUntil),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.ON)
                                    .isInBillingRetryPeriod(false)));

            assertThat(sub.getExpiresAt()).isEqualTo(renewedUntil);
            assertThat(sub.getGracePeriodExpiresAt()).isNull();
            assertThat(sub.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.ACTIVE);
            assertThat(sub.resolvePaymentIssue(NOW)).isNull();
        }

        @Test
        @DisplayName("유예 중 DID_CHANGE_RENEWAL_STATUS(자동갱신 끔)·PRICE_INCREASE 는 원래부터 유예를 건드리지 않는다")
        void nonSyncTypesNeverTouchedGrace() {
            UserSubscription sub = inGrace();

            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "DID_CHANGE_RENEWAL_STATUS",
                            "AUTO_RENEW_DISABLED",
                            transaction("membership_1m", periodEnd),
                            new JWSRenewalInfoDecodedPayload()
                                    .autoRenewStatus(AutoRenewStatus.OFF)));
            webhookTxService.applyAppleNotification(
                    new AppleSubscriptionNotification(
                            "PRICE_INCREASE",
                            "ACCEPTED",
                            transaction("membership_1m", periodEnd),
                            null));

            assertThat(sub.getAutoRenew()).isFalse();
            assertStillInGrace(sub);
        }
    }
}
