package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application;

import io.pinkspider.global.exception.CustomException;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.GoogleOrder;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.ResolvedPrice;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.SubscriptionPaymentHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.PriceSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentEventType;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.SubscriptionPaymentHistoryRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-617: Android 구독 갱신 원장을 Play 주문 연번 기준으로 맞춘다.
 *
 * <p>예전엔 RTDN·자가 치유·verify 가 모두 "처리 시점의 {@code latestOrderId} 1건" 만 기록했다. RTDN 이 갱신마다 들어오면 충분하지만,
 * 전달 경로가 끊기면(2026-10-26 dev Pub/Sub 구독 만료) 중간 갱신 {@code ..2~..4} 가 영구 누락됐다. 갱신 주문 ID 는 {@code
 * GPA.xxxx..N} 연번이므로 원장의 마지막 N 과 Play 의 최신 N 사이를 Orders API({@code orders.get})로 채우면 RTDN 유실과 무관하게
 * 원장이 완결된다.
 *
 * <p><b>갱신 연번은 {@code ..0} 부터다</b> (LUT-965): 초회 주문이 {@code GPA.xxxx}, 첫 갱신이 {@code GPA.xxxx..0},
 * 그다음이 {@code ..1}. 예전엔 {@code ..1} 부터 대조해 첫 갱신(무료 체험 뒤 첫 유료 결제 포함)이 원장에서 빠졌다(운영 2026-10-29 테스트 구독
 * — {@code ..1~..5} 만 있고 {@code ..0} 없음). 초회 주문과 {@code ..0} 을 구분하려고 초회 주문의 연번을 {@link
 * #INITIAL_ORDER}(-1)로 둔다.
 *
 * <p><b>결제가 끝난 주문만 적는다</b> (LUT-965): 결제 실패 뒤 유예 기간에는 {@code latestOrderId} 가 결제 대기·실패 주문을 가리킬 수
 * 있다. orders.get 의 {@code state} 가 {@code PENDING}·{@code CANCELED} 인 주문은 건너뛰고, 호출자가 "결제가 끝나지 않은
 * 상태" 라고 알려 주면 ({@code latestUnpaid}) 주문 조회가 실패했을 때의 폴백 기록도 하지 않는다 — 안 그러면 내지 않은 결제가 정가로 매출에 잡힌다.
 *
 * <ul>
 *   <li>주문 조회는 <b>best-effort</b>: 실패해도 권한 동기화는 막지 않는다. 최신 주문만은 조회 실패 시 예전 방식(이벤트 시각·가격 null)으로라도
 *       기록하고, 중간 주문은 다음 호출 때 다시 시도된다(원장의 마지막 N 이 그대로라 같은 구간을 다시 본다).
 *   <li>주문이 주는 {@code createTime}·{@code total}·{@code servicePeriodEnd} 가 원장의
 *       occurred_at·금액(STORE)·expires_at 이 된다. 같은 만료의 행이 다른 주문 ID 로 이미 있으면(자가 치유가 늦게 기록한 경우) 주문
 *       기준으로 <b>정정</b>한다.
 *   <li>{@code full=true}(수동 정합)는 첫 갱신({@code ..0})부터 전부 대조하고, {@code full=false}(RTDN·자가 치유)는 마지막
 *       N 다음부터만 본다.
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GoogleOrderLedgerSync {

    /** GPA.3329-9857-6705-37595 / GPA.3329-9857-6705-37595..5 → base + 연번 */
    static final Pattern ORDER_ID = Pattern.compile("^(.+?)(?:\\.\\.(\\d+))?$");

    /** 한 번에 되짚는 최대 주문 수 — 폭주 방지(월 구독 5년치) */
    static final int MAX_BACKFILL = 60;

    /** 초회 주문(접미사 없는 {@code GPA.xxxx})의 연번 — 갱신 주문은 Play 가 {@code ..0} 부터 매긴다 */
    static final int INITIAL_ORDER = -1;

    /** 결제가 끝나지 않은 주문 상태(orders.get {@code state}) — 원장에 적지 않는다. 환불된 주문은 결제됐던 주문이라 적는다 */
    static final Set<String> UNPAID_ORDER_STATES = Set.of("PENDING", "CANCELED");

    public static final String SOURCE_RTDN = "rtdn";
    public static final String SOURCE_RECONCILE = "reconcile";

    /** LUT-677 일일 정합 스케줄러 — 이 라벨의 백필이 0 이 아니면 RTDN 전달 경로 이상 신호 */
    public static final String SOURCE_DAILY = "daily";

    private final SubscriptionPaymentHistoryRepository repository;
    private final SubscriptionPaymentHistoryRecorder recorder;
    private final SubscriptionVerificationService verificationService;
    private final SubscriptionPriceResolver priceResolver;
    private final RtdnMetrics metrics;

    /**
     * 최신 주문까지의 갱신 결제 이력을 맞춘다.
     *
     * @param subscription 구독 행 (userId·platform·plan 출처)
     * @param latestOrderId Play {@code subscriptionsv2.latestOrderId} — null 이면 주문 ID 없이 1건 기록
     * @param trial 최신 결제가 무료 체험인지 (주문 ID 가 없거나 최초 주문일 때만 의미 있음 — 갱신은 항상 유료)
     * @param latestExpiresAt 최신 만료(구독 행에 반영된 값) — 최신 주문의 expires_at 폴백
     * @param fallbackOccurredAt 주문 조회가 안 될 때 쓸 결제 시각(RTDN eventTime) — null 이면 now
     * @param full true 면 첫 갱신(..0)부터 전부 대조(수동 정합), false 면 마지막 기록 다음부터
     * @return 새로 쓰거나 정정한 행 수
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public int syncRenewals(
            UserSubscription subscription,
            String latestOrderId,
            boolean trial,
            LocalDateTime latestExpiresAt,
            LocalDateTime fallbackOccurredAt,
            boolean full) {
        return syncRenewals(
                subscription,
                latestOrderId,
                trial,
                latestExpiresAt,
                fallbackOccurredAt,
                full,
                full ? SOURCE_RECONCILE : SOURCE_RTDN);
    }

    /**
     * @param source 카운터 라벨 — {@link #SOURCE_RTDN} / {@link #SOURCE_RECONCILE} / {@link
     *     #SOURCE_DAILY}(LUT-677 일일 정합: 여기서 백필이 생기면 RTDN 전달 경로가 끊겼다는 신호)
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public int syncRenewals(
            UserSubscription subscription,
            String latestOrderId,
            boolean trial,
            LocalDateTime latestExpiresAt,
            LocalDateTime fallbackOccurredAt,
            boolean full,
            String source) {
        return syncRenewals(
                subscription,
                latestOrderId,
                trial,
                latestExpiresAt,
                fallbackOccurredAt,
                full,
                source,
                false);
    }

    /**
     * @param latestUnpaid 최신 주문의 결제가 아직 끝나지 않았는가({@code
     *     GoogleSubscriptionState.isPaymentUnsettled()} — 결제 대기·유예 기간·계정 보류). true 면 주문 조회 없이 적는 폴백
     *     기록을 하지 않는다. 결제가 끝난 앞 주문의 백필과 초회 주문 정정은 그대로 한다
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public int syncRenewals(
            UserSubscription subscription,
            String latestOrderId,
            boolean trial,
            LocalDateTime latestExpiresAt,
            LocalDateTime fallbackOccurredAt,
            boolean full,
            String source,
            boolean latestUnpaid) {
        LocalDateTime fallback =
                fallbackOccurredAt != null ? fallbackOccurredAt : LocalDateTime.now();
        Matcher matcher = latestOrderId == null ? null : ORDER_ID.matcher(latestOrderId);
        if (matcher == null || !matcher.matches() || matcher.group(2) == null) {
            // 주문 ID 가 없거나 초회 주문(연번 없음) — 되짚을 갱신이 없다
            // LUT-677: 초회 주문의 PURCHASE 행(verify 가 금액 없이 기록)은 주문 기준으로 한 번 정정
            int corrected =
                    latestOrderId == null ? 0 : correctInitialOrder(subscription, latestOrderId);
            metrics.ledgerRowsWritten(source, corrected);
            if (latestUnpaid) {
                // 결제가 끝나지 않은 상태 — 만료가 늘었어도 결제가 아니다
                return corrected;
            }
            // 이 주문이 아직 원장에 없을 때만 1건 적는다(재구독처럼 새 주문이 스토어 알림으로 먼저 온 경우).
            // 이미 적힌 주문이면 기록기가 거래 ID 로 걸러낸다 — 매일 도는 정합이 구매 행 뒤에 "갱신" 을 한 번 더 적거나,
            // 결제 없이 만료만 밀린 것을 갱신으로 적지 않게 (LUT-965)
            boolean recorded =
                    recorder.record(
                            subscription,
                            SubscriptionPaymentEventType.RENEWAL,
                            trial,
                            null,
                            null,
                            latestOrderId,
                            latestExpiresAt,
                            fallback);
            return (recorded ? 1 : 0) + corrected;
        }

        String base = matcher.group(1);
        int latestN = Integer.parseInt(matcher.group(2));
        List<SubscriptionPaymentHistory> siblings =
                repository.findByUserIdAndTransactionIdStartingWith(subscription.getUserId(), base);
        Set<String> recordedIds =
                siblings.stream()
                        .map(SubscriptionPaymentHistory::getTransactionId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
        int maxRecorded =
                recordedIds.stream()
                        .map(GoogleOrderLedgerSync::suffixOf)
                        .filter(Objects::nonNull)
                        .mapToInt(Integer::intValue)
                        .max()
                        .orElse(INITIAL_ORDER);

        // 갱신 연번은 ..0 부터 — 원장에 초회 주문만 있으면(마지막 연번 -1) ..0 부터 본다
        int from = full ? 0 : maxRecorded + 1;
        from = Math.max(from, latestN - MAX_BACKFILL + 1);
        from = Math.max(from, 0);

        int written = 0;
        for (int n = from; n <= latestN; n++) {
            String orderId = base + ".." + n;
            boolean isLatest = n == latestN;
            if (!full && recordedIds.contains(orderId)) {
                continue;
            }
            Optional<GoogleOrder> order = lookup(orderId);
            if (order != null && order.isPresent()) {
                if (isUnpaid(order.get())) {
                    // 결제 대기·취소 주문 — 유예 기간의 최신 주문이 여기 해당한다. 결제되면 다음 동기화가 적는다
                    log.info(
                            "Google 주문 결제 전 — 건너뜀: userId={}, orderId={}, state={}",
                            subscription.getUserId(),
                            orderId,
                            order.get().state());
                    continue;
                }
                written +=
                        upsertFromOrder(
                                subscription,
                                order.get(),
                                orderId,
                                isLatest ? latestExpiresAt : null);
            } else if (isLatest && !latestUnpaid && !recordedIds.contains(orderId)) {
                // 최신 주문은 조회가 안 돼도 비워 두지 않는다 — 예전 방식(이벤트 시각, 가격은 정가 폴백).
                // 결제가 끝나지 않은 상태(latestUnpaid)면 적지 않는다 — 낸 적 없는 결제가 정가로 잡힌다
                if (recorder.record(
                        subscription,
                        SubscriptionPaymentEventType.RENEWAL,
                        false,
                        null,
                        null,
                        orderId,
                        latestExpiresAt,
                        fallback)) {
                    written++;
                }
            } else if (order != null) {
                log.info(
                        "Google 주문 없음 — 건너뜀: userId={}, orderId={}",
                        subscription.getUserId(),
                        orderId);
            }
        }
        // LUT-677: 초회 주문(접미사 없음, PURCHASE)도 주문 기준 금액·시각으로 — 연번 대조 범위 밖이라 따로 본다
        written += correctInitialOrder(subscription, base);
        metrics.ledgerRowsWritten(source, written);
        return written;
    }

    /**
     * LUT-677: 초회 주문(접미사 없는 {@code GPA.xxxx})의 {@code PURCHASE} 행을 orders.get 의 결제 시각·금액(STORE)으로 한
     * 번 정정한다. verify 는 Google 이 금액을 주지 않아 정가(LIST)로 기록했다. 이미 STORE 이거나 무료 체험(TRIAL, 0원) 행이면 주문을
     * 조회하지 않는다 — 매일 도는 정합이 같은 행을 반복 조회하지 않게.
     *
     * @return 정정한 행 수 0 또는 1
     */
    int correctInitialOrder(UserSubscription subscription, String baseOrderId) {
        Optional<SubscriptionPaymentHistory> row =
                repository
                        .findByUserIdAndEventTypeAndTransactionId(
                                subscription.getUserId(),
                                SubscriptionPaymentEventType.PURCHASE,
                                baseOrderId)
                        .stream()
                        .findFirst();
        if (row.isEmpty()
                || row.get().getPriceSource() == PriceSource.STORE
                || Boolean.TRUE.equals(row.get().getTrial())) {
            return 0;
        }
        Optional<GoogleOrder> order = lookup(baseOrderId);
        if (order == null || order.isEmpty() || order.get().totalAmount() == null) {
            return 0;
        }
        LocalDateTime occurredAt =
                order.get().createTime() != null
                        ? order.get().createTime()
                        : row.get().getOccurredAt();
        ResolvedPrice price =
                priceResolver.resolve(
                        order.get().totalAmount(),
                        order.get().totalCurrency(),
                        false,
                        subscription.getPlan(),
                        subscription.getPlatform(),
                        (occurredAt != null ? occurredAt : LocalDateTime.now()).toLocalDate());
        boolean changed =
                row.get()
                        .correctFromStoreOrder(
                                baseOrderId,
                                occurredAt,
                                null,
                                price.amount(),
                                price.currency(),
                                price.source());
        if (!changed) {
            return 0;
        }
        repository.flush();
        log.info(
                "구독 결제 이력 초회 주문 정정: userId={}, orderId={}, occurredAt={}, price={} {} ({})",
                subscription.getUserId(),
                baseOrderId,
                occurredAt,
                price.amount(),
                price.currency(),
                price.source());
        return 1;
    }

    /** 결제가 끝나지 않은 주문인가 — 상태가 없으면(null) 결제된 것으로 본다(예전 동작) */
    private static boolean isUnpaid(GoogleOrder order) {
        // Set.of 는 contains(null) 에 NPE 를 던진다
        return order.state() != null && UNPAID_ORDER_STATES.contains(order.state());
    }

    /** orders.get — 일시 실패·거부는 삼키고 null (호출자가 폴백), 404 는 Optional.empty */
    private Optional<GoogleOrder> lookup(String orderId) {
        try {
            Optional<GoogleOrder> order = verificationService.fetchGoogleOrder(orderId);
            if (order.isEmpty()) {
                metrics.orderLookupFailed("not_found");
            }
            return order;
        } catch (StoreTransientException e) {
            metrics.orderLookupFailed("transient");
            log.warn(
                    "Google 주문 조회 일시 실패 — 다음 동기화 때 재시도: orderId={}, error={}",
                    orderId,
                    e.getMessage());
            return null;
        } catch (CustomException e) {
            metrics.orderLookupFailed("rejected");
            log.warn("Google 주문 조회 거부 — 건너뜀: orderId={}, code={}", orderId, e.getCode());
            return null;
        }
    }

    /**
     * 주문 1건을 원장에 반영한다 — 거래 ID 가 같은 행이 있으면 시각·금액·만료를 주문 기준으로 정정, 같은 만료의 다른 행이 있으면 그 행을 이 주문으로 정정,
     * 없으면 삽입.
     *
     * @return 변경(삽입·정정)된 행 수 0 또는 1
     */
    private int upsertFromOrder(
            UserSubscription subscription,
            GoogleOrder order,
            String orderId,
            LocalDateTime fallbackExpiresAt) {
        LocalDateTime expiresAt =
                order.servicePeriodEnd() != null ? order.servicePeriodEnd() : fallbackExpiresAt;
        if (expiresAt == null) {
            log.warn("Google 주문에 이용기간 종료 없음 — 건너뜀: orderId={}", orderId);
            return 0;
        }
        LocalDateTime occurredAt =
                order.createTime() != null
                        ? order.createTime()
                        : (order.servicePeriodStart() != null
                                ? order.servicePeriodStart()
                                : LocalDateTime.now());
        ResolvedPrice price =
                priceResolver.resolve(
                        order.totalAmount(),
                        order.totalCurrency(),
                        false,
                        subscription.getPlan(),
                        subscription.getPlatform(),
                        occurredAt.toLocalDate());
        String userId = subscription.getUserId();

        Optional<SubscriptionPaymentHistory> byTransaction =
                repository
                        .findByUserIdAndEventTypeAndTransactionId(
                                userId, SubscriptionPaymentEventType.RENEWAL, orderId)
                        .stream()
                        .findFirst();
        if (byTransaction.isPresent()) {
            SubscriptionPaymentHistory row = byTransaction.get();
            // 만료를 옮길 때 다른 행과 uk 가 겹치면 만료는 두고 시각·금액만 맞춘다
            LocalDateTime newExpiresAt =
                    expiresAt.equals(row.getExpiresAt())
                                    || repository
                                            .findByUserIdAndEventTypeAndExpiresAt(
                                                    userId,
                                                    SubscriptionPaymentEventType.RENEWAL,
                                                    expiresAt)
                                            .isPresent()
                            ? null
                            : expiresAt;
            boolean changed =
                    row.correctFromStoreOrder(
                            orderId,
                            occurredAt,
                            newExpiresAt,
                            price.amount(),
                            price.currency(),
                            price.source());
            if (changed) {
                repository.flush();
                log.info(
                        "구독 결제 이력 정정(주문 기준): userId={}, orderId={}, occurredAt={}, expiresAt={}",
                        userId,
                        orderId,
                        occurredAt,
                        row.getExpiresAt());
                return 1;
            }
            return 0;
        }

        Optional<SubscriptionPaymentHistory> byExpiry =
                repository.findByUserIdAndEventTypeAndExpiresAt(
                        userId, SubscriptionPaymentEventType.RENEWAL, expiresAt);
        if (byExpiry.isPresent()) {
            // 자가 치유가 늦게 기록하며 다른(최신) 주문 ID 를 붙여 둔 행 — 이 기간의 진짜 주문으로 바로잡는다
            SubscriptionPaymentHistory row = byExpiry.get();
            String previousId = row.getTransactionId();
            row.correctFromStoreOrder(
                    orderId, occurredAt, null, price.amount(), price.currency(), price.source());
            repository.flush();
            log.info(
                    "구독 결제 이력 거래 ID 정정: userId={}, expiresAt={}, {} → {}",
                    userId,
                    expiresAt,
                    previousId,
                    orderId);
            return 1;
        }

        repository.save(
                SubscriptionPaymentHistory.builder()
                        .userId(userId)
                        .platform(subscription.getPlatform())
                        .productId(subscription.getProductId())
                        .basePlanId(subscription.getBasePlanId())
                        .plan(subscription.getPlan())
                        .eventType(SubscriptionPaymentEventType.RENEWAL)
                        .trial(false)
                        .priceAmount(price.amount())
                        .priceCurrency(price.currency())
                        .priceSource(price.source())
                        .testPurchase(Boolean.TRUE.equals(subscription.getTestPurchase()))
                        .transactionId(orderId)
                        .expiresAt(expiresAt)
                        .occurredAt(occurredAt)
                        .build());
        repository.flush();
        log.info(
                "구독 결제 이력 백필: userId={}, orderId={}, occurredAt={}, expiresAt={}, price={} {} ({})",
                userId,
                orderId,
                occurredAt,
                expiresAt,
                price.amount(),
                price.currency(),
                price.source());
        return 1;
    }

    /** GPA.xxxx..7 → 7, GPA.xxxx..0(첫 갱신) → 0, GPA.xxxx(초회 주문) → -1, 형식 외 → null */
    static Integer suffixOf(String orderId) {
        Matcher m = ORDER_ID.matcher(orderId);
        if (!m.matches()) {
            return null;
        }
        return m.group(2) == null ? INITIAL_ORDER : Integer.parseInt(m.group(2));
    }
}
