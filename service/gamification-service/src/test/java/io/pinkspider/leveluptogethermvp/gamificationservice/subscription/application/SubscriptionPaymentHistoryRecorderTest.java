package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.ResolvedPrice;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.SubscriptionPaymentHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.PriceSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentEventType;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.SubscriptionPaymentHistoryRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionPaymentHistoryRecorder 테스트 (LUT-486)")
class SubscriptionPaymentHistoryRecorderTest {

    @Mock private SubscriptionPaymentHistoryRepository repository;
    @Mock private SubscriptionPriceResolver priceResolver;

    @InjectMocks private SubscriptionPaymentHistoryRecorder recorder;

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 9, 14, 12, 0, 0);

    private UserSubscription subscription() {
        return UserSubscription.builder()
                .userId("user-1")
                .platform("ios")
                .productId("membership_1m")
                .plan(SubscriptionPlan.MONTHLY)
                .startedAt(NOW.minusMonths(1))
                .expiresAt(NOW.plusMonths(1))
                .autoRenew(true)
                .trialUsed(false)
                .build();
    }

    @Test
    @DisplayName("구독 행 스냅샷 + 결제 정보로 이력을 저장한다")
    void recordSavesHistory() {
        when(repository.existsByUserIdAndEventTypeAndExpiresAt(
                        "user-1", SubscriptionPaymentEventType.PURCHASE, NOW.plusMonths(1)))
                .thenReturn(false);
        when(priceResolver.resolve(
                        new BigDecimal("4900.00"),
                        "KRW",
                        true,
                        SubscriptionPlan.MONTHLY,
                        "ios",
                        NOW.toLocalDate()))
                .thenReturn(new ResolvedPrice(new BigDecimal("4900.00"), "KRW", PriceSource.STORE));

        recorder.record(
                subscription(),
                SubscriptionPaymentEventType.PURCHASE,
                true,
                new BigDecimal("4900.00"),
                "KRW",
                "tx-1001",
                NOW.plusMonths(1),
                NOW);

        ArgumentCaptor<SubscriptionPaymentHistory> captor =
                ArgumentCaptor.forClass(SubscriptionPaymentHistory.class);
        verify(repository).save(captor.capture());
        SubscriptionPaymentHistory saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo("user-1");
        assertThat(saved.getPlatform()).isEqualTo("ios");
        assertThat(saved.getProductId()).isEqualTo("membership_1m");
        assertThat(saved.getPlan()).isEqualTo(SubscriptionPlan.MONTHLY);
        assertThat(saved.getEventType()).isEqualTo(SubscriptionPaymentEventType.PURCHASE);
        assertThat(saved.getTrial()).isTrue();
        assertThat(saved.getPriceAmount()).isEqualByComparingTo(new BigDecimal("4900.00"));
        assertThat(saved.getPriceCurrency()).isEqualTo("KRW");
        assertThat(saved.getPriceSource()).isEqualTo(PriceSource.STORE);
        assertThat(saved.getTransactionId()).isEqualTo("tx-1001");
        assertThat(saved.getExpiresAt()).isEqualTo(NOW.plusMonths(1));
        assertThat(saved.getOccurredAt()).isEqualTo(NOW);
        // LUT-666: 실결제 구독이면 테스트 결제 아님
        assertThat(saved.getTestPurchase()).isFalse();
    }

    @Test
    @DisplayName("LUT-600: 스토어 금액이 없으면 resolver 가 정한 정가·출처(LIST)를 저장한다")
    void recordUsesResolvedListPrice() {
        when(repository.existsByUserIdAndEventTypeAndExpiresAt(
                        "user-1", SubscriptionPaymentEventType.RENEWAL, NOW.plusMonths(1)))
                .thenReturn(false);
        when(priceResolver.resolve(
                        null, null, false, SubscriptionPlan.MONTHLY, "ios", NOW.toLocalDate()))
                .thenReturn(new ResolvedPrice(new BigDecimal("4900.00"), "KRW", PriceSource.LIST));

        recorder.record(
                subscription(),
                SubscriptionPaymentEventType.RENEWAL,
                false,
                null,
                null,
                "order-1",
                NOW.plusMonths(1),
                NOW);

        ArgumentCaptor<SubscriptionPaymentHistory> captor =
                ArgumentCaptor.forClass(SubscriptionPaymentHistory.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getPriceAmount()).isEqualByComparingTo("4900.00");
        assertThat(captor.getValue().getPriceCurrency()).isEqualTo("KRW");
        assertThat(captor.getValue().getPriceSource()).isEqualTo(PriceSource.LIST);
    }

    @Test
    @DisplayName("같은 (유저, 이벤트, 만료) 이력이 이미 있으면 저장하지 않는다 — verify·웹훅 이중 도착 방어")
    void recordSkipsDuplicate() {
        when(repository.existsByUserIdAndEventTypeAndExpiresAt(
                        "user-1", SubscriptionPaymentEventType.RENEWAL, NOW.plusMonths(1)))
                .thenReturn(true);

        boolean recorded =
                recorder.record(
                        subscription(),
                        SubscriptionPaymentEventType.RENEWAL,
                        false,
                        null,
                        null,
                        null,
                        NOW.plusMonths(1),
                        NOW);

        assertThat(recorded).isFalse();
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("LUT-965: 같은 거래 ID 의 결제 행이 이미 있으면 만료가 달라도 저장하지 않는다 — 결제 없이 만료만 밀린 경우")
    void recordSkipsWhenSameTransactionAlreadyPaid() {
        // 체험 구매(PURCHASE) 행이 있는 주문. 스토어가 결제 없이 만료를 하루 뒤로 밀었다
        when(repository.existsByUserIdAndEventTypeAndExpiresAt(
                        "user-1", SubscriptionPaymentEventType.RENEWAL, NOW.plusDays(1)))
                .thenReturn(false);
        when(repository.existsByUserIdAndTransactionIdAndEventTypeIn(
                        "user-1",
                        "GPA.3348-7888",
                        SubscriptionPaymentHistoryRecorder.PAYMENT_EVENTS))
                .thenReturn(true);

        boolean recorded =
                recorder.record(
                        subscription(),
                        SubscriptionPaymentEventType.RENEWAL,
                        true,
                        null,
                        null,
                        "GPA.3348-7888",
                        NOW.plusDays(1),
                        NOW);

        assertThat(recorded).isFalse();
        verify(repository, never()).save(any());
        verify(priceResolver, never()).resolve(any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    @DisplayName("LUT-965: 결제 행으로 세는 종류는 구매·갱신뿐이다 — 환불은 원 결제와 같은 거래 ID 를 쓴다")
    void paymentEventsExcludeRefund() {
        assertThat(SubscriptionPaymentHistoryRecorder.PAYMENT_EVENTS)
                .containsExactlyInAnyOrder(
                        SubscriptionPaymentEventType.PURCHASE,
                        SubscriptionPaymentEventType.RENEWAL);
    }

    @Test
    @DisplayName("LUT-965: 환불(REFUND)은 원 결제와 거래 ID 가 같아도 저장한다 — 거래 ID 검사를 하지 않는다")
    void refundWithSameTransactionIsRecorded() {
        when(priceResolver.resolve(
                        new BigDecimal("4900.00"),
                        "KRW",
                        false,
                        SubscriptionPlan.MONTHLY,
                        "ios",
                        NOW.toLocalDate()))
                .thenReturn(new ResolvedPrice(new BigDecimal("4900.00"), "KRW", PriceSource.STORE));

        boolean recorded =
                recorder.record(
                        subscription(),
                        SubscriptionPaymentEventType.REFUND,
                        false,
                        new BigDecimal("4900.00"),
                        "KRW",
                        "tx-1001",
                        NOW,
                        NOW);

        assertThat(recorded).isTrue();
        verify(repository).save(any());
        verify(repository, never())
                .existsByUserIdAndTransactionIdAndEventTypeIn(any(), any(), any());
    }

    @Test
    @DisplayName("LUT-965: 거래 ID 가 없으면 거래 ID 검사 없이 예전처럼 저장한다")
    void nullTransactionSkipsTransactionGuard() {
        when(priceResolver.resolve(
                        null, null, false, SubscriptionPlan.MONTHLY, "ios", NOW.toLocalDate()))
                .thenReturn(new ResolvedPrice(new BigDecimal("4900.00"), "KRW", PriceSource.LIST));

        boolean recorded =
                recorder.record(
                        subscription(),
                        SubscriptionPaymentEventType.RENEWAL,
                        false,
                        null,
                        null,
                        null,
                        NOW.plusMonths(1),
                        NOW);

        assertThat(recorded).isTrue();
        verify(repository).save(any());
        verify(repository, never())
                .existsByUserIdAndTransactionIdAndEventTypeIn(any(), any(), any());
    }

    @Test
    @DisplayName("LUT-666: 구독 행이 테스트 결제(Sandbox·라이선스 테스터)면 이력도 테스트 결제로 저장한다")
    void recordCopiesTestPurchase() {
        when(repository.existsByUserIdAndEventTypeAndExpiresAt(
                        "user-1", SubscriptionPaymentEventType.RENEWAL, NOW.plusDays(1)))
                .thenReturn(false);
        when(priceResolver.resolve(
                        new BigDecimal("4900.00"),
                        "KRW",
                        false,
                        SubscriptionPlan.MONTHLY,
                        "ios",
                        NOW.toLocalDate()))
                .thenReturn(new ResolvedPrice(new BigDecimal("4900.00"), "KRW", PriceSource.STORE));
        UserSubscription sandbox = subscription();
        sandbox.setTestPurchase(true);

        recorder.record(
                sandbox,
                SubscriptionPaymentEventType.RENEWAL,
                false,
                new BigDecimal("4900.00"),
                "KRW",
                "tx-1002",
                NOW.plusDays(1),
                NOW);

        ArgumentCaptor<SubscriptionPaymentHistory> captor =
                ArgumentCaptor.forClass(SubscriptionPaymentHistory.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getTestPurchase()).isTrue();
    }
}
