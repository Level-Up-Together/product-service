package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondRefundService;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.GoogleOrder;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.GoogleSubscriptionState;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.SubscriptionEntitlementResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.SubscriptionPaymentHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.PriceSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentEventType;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentIssue;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.SubscriptionPaymentHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.UserSubscriptionRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-965: Android 구독 원장이 "거래(주문) 하나 = 결제 행 하나" 로 쌓이는지 실제 DB(H2)로 확인한다.
 *
 * <p>운영에서 본 순서를 그대로 밟는다 — 7일 무료 체험 구매 → 다음 날 일일 정합 → 체험 종료 뒤 결제 없이 만료만 하루씩 밀림 → 유예 기간(최신 주문 {@code
 * ..0} 이 결제 대기) → 결제 성공. 예전 코드는 앞의 세 단계에서 0원 "갱신" 행을 만들었고, 마지막 단계의 첫 유료 결제({@code ..0})는 적지 못했다.
 *
 * <p>"같은 거래 ID 의 결제 행이 있는가" 는 저장소 쿼리이고, 그 결과가 만료 유니크 키와 함께 맞물리는지는 Mockito 단위 테스트로 검증되지 않는다. Play
 * 조회({@link SubscriptionVerificationService})만 가짜로 두고 원장 쪽은 실제 빈으로 돈다. 스프링 컨텍스트를 새로 만들지 않으려고 {@code
 * GoogleOrderLedgerSync} 는 실제 빈들로 직접 조립한다(가짜 빈 주입 없음 — 기본 컨텍스트 재사용).
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Android 구독 원장 흐름 통합 테스트 (LUT-965)")
class SubscriptionLedgerFlowIntegrationTest {

    /** 체험 구매 시각 */
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 1, 21, 58);

    private static final LocalDateTime TRIAL_END = T0.plusDays(7);

    @Autowired private SubscriptionPaymentHistoryRepository historyRepository;
    @Autowired private SubscriptionPaymentHistoryRecorder recorder;
    @Autowired private SubscriptionPriceResolver priceResolver;
    @Autowired private RtdnMetrics metrics;
    @Autowired private UserSubscriptionRepository userSubscriptionRepository;
    @Autowired private SubscriptionGrantTxService grantTxService;
    @Autowired private SubscriptionRefundAmountResolver refundAmountResolver;
    @Autowired private DiamondRefundService diamondRefundService;

    @Autowired
    @Qualifier("gamificationTransactionManager")
    private PlatformTransactionManager gamificationTransactionManager;

    private SubscriptionVerificationService play;
    private GoogleOrderLedgerSync sync;
    private TransactionTemplate tx;
    private String userId;
    private String baseOrderId;

    @BeforeEach
    void setUp() {
        play = mock(SubscriptionVerificationService.class);
        sync = new GoogleOrderLedgerSync(historyRepository, recorder, play, priceResolver, metrics);
        tx = new TransactionTemplate(gamificationTransactionManager);
        String unique = UUID.randomUUID().toString();
        userId = "lut965-" + unique;
        baseOrderId = "GPA.0965-" + unique.substring(0, 8);
    }

    @Test
    @DisplayName("체험 구매 → 일일 정합 → 결제 없이 만료만 밀림 → 유예 기간 → 결제 성공: 원장은 구매 1행 + 첫 유료 갱신(..0) 1행")
    void trialToPaidLedgerHasOneRowPerOrder() {
        UserSubscription sub = subscribe(TRIAL_END);
        // 1. 앱 검증(verify) — 체험 구매 1행
        tx.executeWithoutResult(
                s ->
                        recorder.record(
                                sub,
                                SubscriptionPaymentEventType.PURCHASE,
                                true,
                                null,
                                null,
                                baseOrderId,
                                TRIAL_END,
                                T0.plusSeconds(5)));
        assertThat(ledger()).hasSize(1);

        // 2. 다음 날 일일 정합 — 주문은 그대로다. 예전엔 같은 만료의 0원 "갱신" 이 한 줄 더 생겼다
        int daily =
                syncOnce(
                        sub,
                        baseOrderId,
                        true,
                        TRIAL_END,
                        GoogleOrderLedgerSync.SOURCE_DAILY,
                        false);
        assertThat(daily).isZero();
        assertThat(ledger()).hasSize(1);

        // 3. 체험이 끝난 뒤 Play 가 결제 없이 만료를 하루씩 뒤로 민다(조회 시각 + 24시간). 주문 번호는 그대로
        LocalDateTime rolled1 = TRIAL_END.plusHours(6).plusDays(1);
        LocalDateTime rolled2 = TRIAL_END.plusHours(23).plusDays(1);
        assertThat(
                        syncOnce(
                                sub,
                                baseOrderId,
                                true,
                                rolled1,
                                GoogleOrderLedgerSync.SOURCE_RTDN,
                                false))
                .isZero();
        assertThat(
                        syncOnce(
                                sub,
                                baseOrderId,
                                true,
                                rolled2,
                                GoogleOrderLedgerSync.SOURCE_DAILY,
                                false))
                .isZero();
        assertThat(ledger()).hasSize(1);

        // 4. 유예 기간 — 최신 주문이 결제 대기 중인 ..0 으로 바뀌고 만료는 14일 뒤로 밀린다
        String firstRenewal = baseOrderId + "..0";
        LocalDateTime graceEnd = TRIAL_END.plusDays(14);
        when(play.fetchGoogleOrder(firstRenewal))
                .thenReturn(Optional.of(order(firstRenewal, "PENDING", TRIAL_END, null)));
        assertThat(
                        syncOnce(
                                sub,
                                firstRenewal,
                                false,
                                graceEnd,
                                GoogleOrderLedgerSync.SOURCE_RTDN,
                                true))
                .isZero();
        //    주문 조회가 실패해도 적지 않는다 — 낸 적 없는 결제가 정가로 잡히면 안 된다
        when(play.fetchGoogleOrder(firstRenewal))
                .thenThrow(new StoreTransientException("503", null));
        assertThat(
                        syncOnce(
                                sub,
                                firstRenewal,
                                false,
                                graceEnd,
                                GoogleOrderLedgerSync.SOURCE_DAILY,
                                true))
                .isZero();
        assertThat(ledger()).hasSize(1);

        // 5. 결제 성공 — ..0 이 처리됨(PROCESSED)으로 바뀌고 만료가 1년 뒤가 된다
        LocalDateTime paidAt = TRIAL_END.plusDays(3);
        LocalDateTime paidUntil = TRIAL_END.plusYears(1);
        reset(play);
        when(play.fetchGoogleOrder(firstRenewal))
                .thenReturn(Optional.of(order(firstRenewal, "PROCESSED", paidAt, paidUntil)));
        assertThat(
                        syncOnce(
                                sub,
                                firstRenewal,
                                false,
                                paidUntil,
                                GoogleOrderLedgerSync.SOURCE_RTDN,
                                false))
                .isEqualTo(1);

        // 6. 같은 상태로 다시 불러도(일일 정합) 늘지 않는다
        assertThat(
                        syncOnce(
                                sub,
                                firstRenewal,
                                false,
                                paidUntil,
                                GoogleOrderLedgerSync.SOURCE_DAILY,
                                false))
                .isZero();

        List<SubscriptionPaymentHistory> rows = ledger();
        assertThat(rows).hasSize(2);
        SubscriptionPaymentHistory purchase = rows.get(0);
        assertThat(purchase.getEventType()).isEqualTo(SubscriptionPaymentEventType.PURCHASE);
        assertThat(purchase.getTransactionId()).isEqualTo(baseOrderId);
        assertThat(purchase.getTrial()).isTrue();
        assertThat(purchase.getPriceAmount()).isEqualByComparingTo("0");
        assertThat(purchase.getPriceSource()).isEqualTo(PriceSource.TRIAL);
        SubscriptionPaymentHistory paid = rows.get(1);
        assertThat(paid.getEventType()).isEqualTo(SubscriptionPaymentEventType.RENEWAL);
        assertThat(paid.getTransactionId()).isEqualTo(firstRenewal);
        // 체험→유료 전환 KPI 는 trial = false 인 갱신을 센다
        assertThat(paid.getTrial()).isFalse();
        assertThat(paid.getPriceAmount()).isEqualByComparingTo("44000");
        assertThat(paid.getPriceCurrency()).isEqualTo("KRW");
        assertThat(paid.getPriceSource()).isEqualTo(PriceSource.STORE);
        assertThat(paid.getOccurredAt()).isEqualTo(paidAt);
        assertThat(paid.getExpiresAt()).isEqualTo(paidUntil);
    }

    @Test
    @DisplayName("앱 재검증(verify)이 같은 주문을 더 늦은 만료로 다시 보내도 결제 행은 늘지 않는다 — 다른 주문과 환불은 적힌다")
    void sameTransactionIsRecordedOnce() {
        UserSubscription sub = subscribe(TRIAL_END);

        Boolean first =
                tx.execute(
                        s ->
                                recorder.record(
                                        sub,
                                        SubscriptionPaymentEventType.PURCHASE,
                                        true,
                                        null,
                                        null,
                                        baseOrderId,
                                        TRIAL_END,
                                        T0));
        // 만료만 하루 밀린 재검증 — 만료 유니크 키는 통과하지만 같은 거래다
        Boolean replay =
                tx.execute(
                        s ->
                                recorder.record(
                                        sub,
                                        SubscriptionPaymentEventType.RENEWAL,
                                        true,
                                        null,
                                        null,
                                        baseOrderId,
                                        TRIAL_END.plusDays(1),
                                        TRIAL_END.plusHours(6)));
        // 다른 주문(다음 결제)은 적는다
        Boolean nextOrder =
                tx.execute(
                        s ->
                                recorder.record(
                                        sub,
                                        SubscriptionPaymentEventType.RENEWAL,
                                        false,
                                        new BigDecimal("44000.00"),
                                        "KRW",
                                        baseOrderId + "..0",
                                        TRIAL_END.plusYears(1),
                                        TRIAL_END.plusDays(3)));
        // 환불은 원 결제와 같은 거래 ID 를 쓴다 — 막으면 안 된다
        Boolean refund =
                tx.execute(
                        s ->
                                recorder.record(
                                        sub,
                                        SubscriptionPaymentEventType.REFUND,
                                        false,
                                        new BigDecimal("44000.00"),
                                        "KRW",
                                        baseOrderId + "..0",
                                        TRIAL_END.plusDays(5),
                                        TRIAL_END.plusDays(5)));

        assertThat(first).isTrue();
        assertThat(replay).isFalse();
        assertThat(nextOrder).isTrue();
        assertThat(refund).isTrue();
        assertThat(ledger())
                .extracting(SubscriptionPaymentHistory::getEventType)
                .containsExactly(
                        SubscriptionPaymentEventType.PURCHASE,
                        SubscriptionPaymentEventType.RENEWAL,
                        SubscriptionPaymentEventType.REFUND);
    }

    @Test
    @DisplayName("재구독처럼 새 주문이 스토어 알림으로 먼저 오면 1행 적고, 그 뒤 정합은 만료가 달라져도 다시 적지 않는다")
    void newInitialOrderIsRecordedOnceThenIgnored() {
        UserSubscription sub = subscribe(T0.plusMonths(1));

        int first =
                syncOnce(
                        sub,
                        baseOrderId,
                        false,
                        T0.plusMonths(1),
                        GoogleOrderLedgerSync.SOURCE_RTDN,
                        false);
        int nextDay =
                syncOnce(
                        sub,
                        baseOrderId,
                        false,
                        T0.plusMonths(1).plusDays(1),
                        GoogleOrderLedgerSync.SOURCE_DAILY,
                        false);

        assertThat(first).isEqualTo(1);
        assertThat(nextDay).isZero();
        assertThat(ledger()).hasSize(1);
        assertThat(ledger().get(0).getTransactionId()).isEqualTo(baseOrderId);
    }

    @Test
    @DisplayName("전수 대조는 예전 코드가 빠뜨린 첫 갱신(..0)을 채운다 — ..1·..2 는 그대로")
    void fullReconcileFillsMissingFirstRenewal() {
        UserSubscription sub = subscribe(T0.plusMinutes(20));
        // 예전 코드가 남긴 모양: 초회 주문 + ..1 + ..2 (5분 주기 테스트 구독)
        tx.executeWithoutResult(
                s -> {
                    recorder.record(
                            sub,
                            SubscriptionPaymentEventType.PURCHASE,
                            false,
                            new BigDecimal("4900.00"),
                            "KRW",
                            baseOrderId,
                            T0.plusMinutes(5),
                            T0);
                    recorder.record(
                            sub,
                            SubscriptionPaymentEventType.RENEWAL,
                            false,
                            new BigDecimal("4900.00"),
                            "KRW",
                            baseOrderId + "..1",
                            T0.plusMinutes(15),
                            T0.plusMinutes(10));
                    recorder.record(
                            sub,
                            SubscriptionPaymentEventType.RENEWAL,
                            false,
                            new BigDecimal("4900.00"),
                            "KRW",
                            baseOrderId + "..2",
                            T0.plusMinutes(20),
                            T0.plusMinutes(15));
                });
        for (int n = 0; n <= 2; n++) {
            LocalDateTime start = T0.plusMinutes(5L * (n + 1));
            when(play.fetchGoogleOrder(baseOrderId + ".." + n))
                    .thenReturn(
                            Optional.of(
                                    new GoogleOrder(
                                            baseOrderId + ".." + n,
                                            "PROCESSED",
                                            start,
                                            new BigDecimal("4900.00"),
                                            "KRW",
                                            start,
                                            start.plusMinutes(5))));
        }

        int written =
                tx.execute(
                        s ->
                                sync.syncRenewals(
                                        sub,
                                        baseOrderId + "..2",
                                        false,
                                        T0.plusMinutes(20),
                                        null,
                                        true,
                                        GoogleOrderLedgerSync.SOURCE_RECONCILE,
                                        false));

        assertThat(written).isEqualTo(1);
        assertThat(ledger())
                .extracting(SubscriptionPaymentHistory::getTransactionId)
                .containsExactlyInAnyOrder(
                        baseOrderId, baseOrderId + "..0", baseOrderId + "..1", baseOrderId + "..2");
        SubscriptionPaymentHistory filled =
                ledger().stream()
                        .filter(r -> (baseOrderId + "..0").equals(r.getTransactionId()))
                        .findFirst()
                        .orElseThrow();
        assertThat(filled.getOccurredAt()).isEqualTo(T0.plusMinutes(5));
        assertThat(filled.getExpiresAt()).isEqualTo(T0.plusMinutes(10));
    }

    // LUT-1013: 결제 보류 칸(user_subscription.payment_hold)이 실제 DB 에 저장·조회되는지 — 운영에서 본 순서(체험 뒤 첫 결제 거절
    // →
    // 유예 → 계정 보류 → 결제 복구)로 확인한다. Mockito 단위 테스트는 엔티티 객체만 본다. Play 조회만 가짜이고, 웹훅 적용 서비스는
    // 실제 빈들로 직접 조립해 트랜잭션 템플릿 안에서 부른다(스프링 컨텍스트를 새로 만들지 않는다)
    @Test
    @DisplayName("유예 → 계정 보류 → 결제 복구: 결제 보류 표시가 DB 에 저장되고, 복구되면 꺼지며 첫 유료 갱신(..0)만 원장에 적힌다")
    void paymentHoldIsPersistedAcrossGraceHoldAndRecovery() {
        SubscriptionWebhookTxService webhook =
                new SubscriptionWebhookTxService(
                        userSubscriptionRepository,
                        recorder,
                        grantTxService,
                        sync,
                        refundAmountResolver,
                        diamondRefundService);
        String token = "token-" + userId;
        String firstRenewal = baseOrderId + "..0";
        LocalDateTime graceEnd = TRIAL_END.plusDays(14);
        UserSubscription sub = subscribe(TRIAL_END);
        tx.executeWithoutResult(
                s ->
                        recorder.record(
                                sub,
                                SubscriptionPaymentEventType.PURCHASE,
                                true,
                                null,
                                null,
                                baseOrderId,
                                TRIAL_END,
                                T0.plusSeconds(5)));
        // 새 행은 결제 보류가 꺼진 채 저장된다
        assertThat(reload().getPaymentHold()).isFalse();

        // 1. 유예 기간 — 첫 결제가 거절됐다. Google 이 만료를 유예 끝으로 밀고, 최신 주문 ..0 은 결제 대기다
        when(play.fetchGoogleOrder(firstRenewal))
                .thenReturn(Optional.of(order(firstRenewal, "PENDING", TRIAL_END, null)));
        tx.executeWithoutResult(
                s ->
                        webhook.applyGoogleState(
                                token,
                                googleState(
                                        "SUBSCRIPTION_STATE_IN_GRACE_PERIOD",
                                        graceEnd,
                                        firstRenewal)));
        UserSubscription inGrace = reload();
        LocalDateTime duringGrace = TRIAL_END.plusDays(3);
        assertThat(inGrace.getPaymentHold()).isFalse();
        assertThat(inGrace.getExpiresAt()).isEqualTo(graceEnd);
        assertThat(inGrace.getGracePeriodExpiresAt()).isEqualTo(graceEnd);
        // Android 유예는 상태가 ACTIVE 로 나간다 — 유예 여부는 결제 밀림으로만 알 수 있다
        assertThat(inGrace.resolveStatus(duringGrace)).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(inGrace.resolvePaymentIssue(duringGrace))
                .isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);

        // 2. 계정 보류 — 유예가 끝나도 결제가 안 됐다. 혜택이 멈추고 Google 이 결제를 기다린다
        tx.executeWithoutResult(
                s ->
                        webhook.applyGoogleState(
                                token,
                                googleState("SUBSCRIPTION_STATE_ON_HOLD", graceEnd, firstRenewal)));
        UserSubscription onHold = reload();
        LocalDateTime duringHold = graceEnd.plusDays(5);
        assertThat(onHold.getPaymentHold()).isTrue();
        assertThat(onHold.getGracePeriodExpiresAt()).isNull();
        SubscriptionEntitlementResponse held =
                SubscriptionEntitlementResponse.of(onHold, duringHold);
        assertThat(held.status()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(held.isEntitled()).isFalse();
        assertThat(held.paymentIssue()).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        assertThat(held.platform()).isEqualTo("android");
        // 만료 뒤 60일이 지나면 표시가 남아 있어도 안내는 끝난다
        assertThat(onHold.resolvePaymentIssue(graceEnd.plusDays(60))).isNull();
        // 유예·보류 동안 결제는 없었다 — 원장은 체험 구매 1행 그대로
        assertThat(ledger()).hasSize(1);

        // 3. 결제 복구 — 사용자가 결제 수단을 고쳤다. ..0 이 처리됨으로 바뀌고 만료가 1년 뒤가 된다
        LocalDateTime paidAt = graceEnd.plusDays(6);
        LocalDateTime paidUntil = paidAt.plusYears(1);
        reset(play);
        when(play.fetchGoogleOrder(firstRenewal))
                .thenReturn(Optional.of(order(firstRenewal, "PROCESSED", paidAt, paidUntil)));
        tx.executeWithoutResult(
                s ->
                        webhook.applyGoogleState(
                                token,
                                googleState("SUBSCRIPTION_STATE_ACTIVE", paidUntil, firstRenewal)));
        UserSubscription recovered = reload();
        assertThat(recovered.getPaymentHold()).isFalse();
        assertThat(recovered.getExpiresAt()).isEqualTo(paidUntil);
        assertThat(recovered.resolveStatus(paidAt.plusDays(1)))
                .isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(recovered.resolvePaymentIssue(paidAt.plusDays(1))).isNull();
        assertThat(ledger())
                .extracting(SubscriptionPaymentHistory::getTransactionId)
                .containsExactly(baseOrderId, firstRenewal);
    }

    // ---------- helpers ----------

    /** 다른 트랜잭션에서 다시 읽은 이 유저의 구독 행 */
    private UserSubscription reload() {
        return tx.execute(s -> userSubscriptionRepository.findByUserId(userId).orElseThrow());
    }

    /** 연간 플랜의 Play 재조회 상태 — 자동갱신 켜짐, 체험 아님(갱신 주문) */
    private GoogleSubscriptionState googleState(
            String state, LocalDateTime expiresAt, String latestOrderId) {
        return new GoogleSubscriptionState(
                "membership", "1y", T0, expiresAt, true, false, state, null, latestOrderId);
    }

    private UserSubscription subscribe(LocalDateTime expiresAt) {
        return tx.execute(
                s ->
                        userSubscriptionRepository.saveAndFlush(
                                UserSubscription.builder()
                                        .userId(userId)
                                        .platform("android")
                                        .productId("membership")
                                        .basePlanId("1y")
                                        .plan(SubscriptionPlan.ANNUAL)
                                        .startedAt(T0)
                                        .expiresAt(expiresAt)
                                        .autoRenew(true)
                                        .trialUsed(true)
                                        .purchaseToken("token-" + userId)
                                        .build()));
    }

    private int syncOnce(
            UserSubscription sub,
            String latestOrderId,
            boolean trial,
            LocalDateTime latestExpiresAt,
            String source,
            boolean latestUnpaid) {
        Integer written =
                tx.execute(
                        s ->
                                sync.syncRenewals(
                                        sub,
                                        latestOrderId,
                                        trial,
                                        latestExpiresAt,
                                        null,
                                        false,
                                        source,
                                        latestUnpaid));
        return written == null ? 0 : written;
    }

    /** 연 44,000원 주문 — 결제 대기 주문은 이용기간 종료가 없을 수 있다 */
    private GoogleOrder order(
            String orderId, String state, LocalDateTime createTime, LocalDateTime periodEnd) {
        return new GoogleOrder(
                orderId,
                state,
                createTime,
                new BigDecimal("44000.00"),
                "KRW",
                createTime,
                periodEnd);
    }

    /** 다른 트랜잭션에서 다시 읽은 이 유저의 원장 — 적힌 순서 */
    private List<SubscriptionPaymentHistory> ledger() {
        return tx.execute(
                s ->
                        historyRepository
                                .findByUserIdAndTransactionIdStartingWith(userId, baseOrderId)
                                .stream()
                                .sorted(Comparator.comparing(SubscriptionPaymentHistory::getId))
                                .toList());
    }
}
