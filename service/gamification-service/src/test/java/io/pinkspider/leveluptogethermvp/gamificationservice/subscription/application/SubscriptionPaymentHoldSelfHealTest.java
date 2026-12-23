package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.apple.itunes.storekit.model.AutoRenewStatus;
import com.apple.itunes.storekit.model.JWSRenewalInfoDecodedPayload;
import com.apple.itunes.storekit.model.JWSTransactionDecodedPayload;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondRefundService;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.AppleSubscriptionSnapshot;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.GoogleSubscriptionState;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.SubscriptionEntitlementResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentIssue;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.UserSubscriptionRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * LUT-1013: {@code GET /subscriptions/me} 가 결제 보류를 스토어 상태로 맞추는지 — 조회 서비스·자가 치유·웹훅 적용을 실제 객체로 잇고
 * 저장소와 스토어 조회만 가짜로 둔다.
 *
 * <p>결제 보류 칸({@code payment_hold})은 배포할 때 모든 행이 false 다. 이미 보류 중인 사용자는 스토어 알림이 다시 오지 않으므로, 그 사용자가
 * 앱을 열 때의 자가 치유(만료 지남 + 자동갱신 켜짐 → 스토어 재조회)가 유일하게 값을 맞추는 길이다. 각 단위 테스트는 조각만 보므로 이 길 전체를 여기서 본다.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("결제 보류 자가 치유 — /me 가 스토어 상태로 맞춘다 (LUT-1013)")
class SubscriptionPaymentHoldSelfHealTest {

    private static final String USER_ID = "user-1";

    @Mock private UserSubscriptionRepository userSubscriptionRepository;
    @Mock private SubscriptionVerificationService verificationService;
    @Mock private SubscriptionPaymentHistoryRecorder paymentHistoryRecorder;
    @Mock private SubscriptionGrantTxService grantTxService;
    @Mock private GoogleOrderLedgerSync ledgerSync;
    @Mock private SubscriptionRefundAmountResolver refundAmountResolver;
    @Mock private DiamondRefundService diamondRefundService;

    private SubscriptionService subscriptionService;

    /** JWS 시각은 ms 단위라 비교 기준도 ms 로 자른다 */
    private final LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);

    @BeforeEach
    void setUp() {
        SubscriptionWebhookTxService webhookTxService =
                new SubscriptionWebhookTxService(
                        userSubscriptionRepository,
                        paymentHistoryRecorder,
                        grantTxService,
                        ledgerSync,
                        refundAmountResolver,
                        diamondRefundService);
        subscriptionService =
                new SubscriptionService(
                        userSubscriptionRepository,
                        new SubscriptionSelfHealService(verificationService, webhookTxService));
    }

    private UserSubscription androidRow(LocalDateTime expiresAt, boolean autoRenew) {
        return UserSubscription.builder()
                .userId(USER_ID)
                .platform("android")
                .productId("membership")
                .basePlanId("1y")
                .plan(SubscriptionPlan.ANNUAL)
                .startedAt(now.minusDays(30))
                .expiresAt(expiresAt)
                .autoRenew(autoRenew)
                .trialUsed(true)
                .purchaseToken("token-001")
                .build();
    }

    private UserSubscription iosRow(LocalDateTime expiresAt, boolean autoRenew) {
        return UserSubscription.builder()
                .userId(USER_ID)
                .platform("ios")
                .productId("membership_1y")
                .plan(SubscriptionPlan.ANNUAL)
                .startedAt(now.minusDays(30))
                .expiresAt(expiresAt)
                .autoRenew(autoRenew)
                .trialUsed(true)
                .originalTransactionId("orig-tx-001")
                .build();
    }

    private GoogleSubscriptionState googleState(String state, LocalDateTime expiresAt) {
        return new GoogleSubscriptionState("membership", "1y", null, expiresAt, true, false, state);
    }

    @Test
    @DisplayName(
            "Android — 배포 전부터 보류 중이던 행(표시 false·만료 지남·자동갱신 켜짐)은 조회 때 Play 를 다시 읽어 ON_HOLD 로 응답한다")
    void androidOnHoldRowFromBeforeDeployIsHealed() {
        LocalDateTime heldSince = now.minusDays(4);
        UserSubscription row = androidRow(heldSince, true);
        assertThat(row.getPaymentHold()).isFalse();
        when(userSubscriptionRepository.findByUserId(USER_ID)).thenReturn(Optional.of(row));
        when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                .thenReturn(Optional.of(row));
        when(verificationService.fetchGoogleSubscription("token-001"))
                .thenReturn(googleState("SUBSCRIPTION_STATE_ON_HOLD", heldSince));

        SubscriptionEntitlementResponse response = subscriptionService.getMyEntitlement(USER_ID);

        assertThat(row.getPaymentHold()).isTrue();
        assertThat(response.status()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(response.isEntitled()).isFalse();
        assertThat(response.paymentIssue()).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        assertThat(response.platform()).isEqualTo("android");
        // 결제가 없으니 원장은 건드리지 않는다
        verify(ledgerSync, never())
                .syncRenewals(
                        any(),
                        any(),
                        org.mockito.ArgumentMatchers.anyBoolean(),
                        any(),
                        any(),
                        org.mockito.ArgumentMatchers.anyBoolean(),
                        any(),
                        org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    @DisplayName("Android — 보류 중 결제가 복구됐는데 알림을 놓친 행은 조회 때 ACTIVE 로 돌아오고 안내가 사라진다")
    void androidRecoveredRowIsHealed() {
        UserSubscription row = androidRow(now.minusDays(4), true);
        row.setPaymentHold(true);
        when(userSubscriptionRepository.findByUserId(USER_ID)).thenReturn(Optional.of(row));
        when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                .thenReturn(Optional.of(row));
        when(verificationService.fetchGoogleSubscription("token-001"))
                .thenReturn(googleState("SUBSCRIPTION_STATE_ACTIVE", now.plusYears(1)));

        SubscriptionEntitlementResponse response = subscriptionService.getMyEntitlement(USER_ID);

        assertThat(row.getPaymentHold()).isFalse();
        assertThat(response.status()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(response.isEntitled()).isTrue();
        assertThat(response.paymentIssue()).isNull();
    }

    @Test
    @DisplayName("Android — 유예가 끝났는데 보류 알림을 놓친 행(만료·유예 종료가 같은 지난 시각)도 조회 때 ON_HOLD 로 맞춰진다")
    void androidGraceEndedRowIsHealedToOnHold() {
        LocalDateTime graceEnd = now.minusHours(2);
        UserSubscription row = androidRow(graceEnd, true);
        row.enterGracePeriod(graceEnd);
        when(userSubscriptionRepository.findByUserId(USER_ID)).thenReturn(Optional.of(row));
        when(userSubscriptionRepository.findByPurchaseToken("token-001"))
                .thenReturn(Optional.of(row));
        when(verificationService.fetchGoogleSubscription("token-001"))
                .thenReturn(googleState("SUBSCRIPTION_STATE_ON_HOLD", graceEnd));

        SubscriptionEntitlementResponse response = subscriptionService.getMyEntitlement(USER_ID);

        assertThat(response.paymentIssue()).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        assertThat(response.gracePeriodExpiresAt()).isNull();
    }

    @Test
    @DisplayName("iOS — 결제 재시도 중인데 알림을 놓친 행은 조회 때 App Store 상태를 읽어 ON_HOLD 로 응답한다")
    void iosBillingRetryRowIsHealed() {
        LocalDateTime expiredAt = now.minusDays(2);
        UserSubscription row = iosRow(expiredAt, true);
        when(userSubscriptionRepository.findByUserId(USER_ID)).thenReturn(Optional.of(row));
        when(userSubscriptionRepository.findByOriginalTransactionId("orig-tx-001"))
                .thenReturn(Optional.of(row));
        when(verificationService.fetchAppleLatestSubscription("orig-tx-001"))
                .thenReturn(
                        new AppleSubscriptionSnapshot(
                                new JWSTransactionDecodedPayload()
                                        .originalTransactionId("orig-tx-001")
                                        .productId("membership_1y")
                                        .expiresDate(
                                                expiredAt.toInstant(ZoneOffset.UTC).toEpochMilli()),
                                new JWSRenewalInfoDecodedPayload()
                                        .autoRenewStatus(AutoRenewStatus.ON)
                                        .isInBillingRetryPeriod(true)));

        SubscriptionEntitlementResponse response = subscriptionService.getMyEntitlement(USER_ID);

        assertThat(row.getPaymentHold()).isTrue();
        assertThat(response.status()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(response.paymentIssue()).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        assertThat(response.platform()).isEqualTo("ios");
        assertThat(response.expiresAt()).isEqualTo(expiredAt);
    }

    // LUT-1020: 유예 중인 행은 권한이 있어 자가 치유 대상이 아니다 — 스냅샷 동기화가 유예 중에 도는 길은 조회에는 없다
    @Test
    @DisplayName("iOS — 유예 중인 행은 조회 때 App Store 를 다시 읽지 않고 GRACE_PERIOD 로 응답한다")
    void iosGraceRowIsNotRefetched() {
        UserSubscription row = iosRow(now.minusDays(2), true);
        row.enterGracePeriod(now.plusDays(14));
        row.setPaymentHold(true);
        when(userSubscriptionRepository.findByUserId(USER_ID)).thenReturn(Optional.of(row));

        SubscriptionEntitlementResponse response = subscriptionService.getMyEntitlement(USER_ID);

        assertThat(response.status()).isEqualTo(SubscriptionStatus.GRACE_PERIOD);
        assertThat(response.isEntitled()).isTrue();
        assertThat(response.paymentIssue()).isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
        assertThat(response.gracePeriodExpiresAt()).isEqualTo(now.plusDays(14));
        verify(verificationService, never()).fetchAppleLatestSubscription(any());
    }

    @Test
    @DisplayName("자동갱신이 꺼진 만료 행은 스토어를 다시 읽지 않는다 — 저장된 표시대로 응답한다(자가 치유 대상 아님)")
    void autoRenewOffRowIsNotRefetched() {
        UserSubscription row = androidRow(now.minusDays(4), false);
        when(userSubscriptionRepository.findByUserId(USER_ID)).thenReturn(Optional.of(row));

        SubscriptionEntitlementResponse response = subscriptionService.getMyEntitlement(USER_ID);

        assertThat(response.status()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(response.paymentIssue()).isNull();
        verify(verificationService, never()).fetchGoogleSubscription(any());
    }

    @Test
    @DisplayName("스토어 재조회가 실패하면 저장된 값으로 응답한다 — 켜져 있던 결제 보류 안내는 그대로 보인다")
    void storeFailureKeepsStoredPaymentHold() {
        UserSubscription row = androidRow(now.minusDays(4), true);
        row.setPaymentHold(true);
        when(userSubscriptionRepository.findByUserId(USER_ID)).thenReturn(Optional.of(row));
        when(verificationService.fetchGoogleSubscription("token-001"))
                .thenThrow(new CustomException("120702", "error.iap.verification_failed"));

        SubscriptionEntitlementResponse response = subscriptionService.getMyEntitlement(USER_ID);

        assertThat(response.paymentIssue()).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        assertThat(row.getPaymentHold()).isTrue();
    }
}
