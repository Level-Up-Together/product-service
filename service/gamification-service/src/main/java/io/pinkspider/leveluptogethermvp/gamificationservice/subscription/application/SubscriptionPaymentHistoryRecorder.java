package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.ResolvedPrice;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.SubscriptionPaymentHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentEventType;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.SubscriptionPaymentHistoryRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-486: 구독 결제 이력 적재 — 호출자(grant/웹훅) 트랜잭션에 참여한다.
 *
 * <p>호출자가 이미 "만료 엄격 연장" 조건으로 중복을 걸러주므로 여기서는 uk 키 존재 확인만 한 번 더 한다(verify·웹훅이 같은 결제를 각자 기록하려는 교차 케이스
 * 방어). 잔여 동시성 레이스는 uk_subscription_payment_dedup 이 막고, 그때의 예외는 호출자 트랜잭션 실패 → 스토어 웹훅 재시도로 수렴한다.
 *
 * <p><b>거래(주문) 하나는 결제 행 하나</b> (LUT-965): "만료가 늘었다" 는 결제의 증거가 아니다. Google 은 무료 체험이 끝난 뒤 결제를 기다리는
 * 동안·유예 기간에 결제 없이 만료만 뒤로 민다. 그때마다 만료가 달라 uk 키를 통과해, 같은 주문이 "갱신" 으로 여러 번 적혔다(운영 2026-12 — 체험 구독자
 * 1명에게 0원 갱신 3행). 그래서 같은 거래 ID 의 결제 행({@code PURCHASE}·{@code RENEWAL})이 이미 있으면 적지 않는다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SubscriptionPaymentHistoryRecorder {

    /** 결제 행으로 세는 종류 — 환불({@code REFUND})은 원 결제와 같은 거래 ID 를 쓰므로 뺀다 */
    static final Set<SubscriptionPaymentEventType> PAYMENT_EVENTS =
            EnumSet.of(SubscriptionPaymentEventType.PURCHASE, SubscriptionPaymentEventType.RENEWAL);

    private final SubscriptionPaymentHistoryRepository repository;
    private final SubscriptionPriceResolver priceResolver;

    /**
     * @return 행을 새로 적었으면 true, 이미 있는 결제라 건너뛰었으면 false
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public boolean record(
            UserSubscription subscription,
            SubscriptionPaymentEventType eventType,
            boolean trial,
            BigDecimal priceAmount,
            String priceCurrency,
            String transactionId,
            LocalDateTime expiresAt,
            LocalDateTime occurredAt) {
        if (repository.existsByUserIdAndEventTypeAndExpiresAt(
                subscription.getUserId(), eventType, expiresAt)) {
            log.info(
                    "구독 결제 이력 중복 — 스킵: userId={}, event={}, expiresAt={}",
                    subscription.getUserId(),
                    eventType,
                    expiresAt);
            return false;
        }
        if (transactionId != null
                && PAYMENT_EVENTS.contains(eventType)
                && repository.existsByUserIdAndTransactionIdAndEventTypeIn(
                        subscription.getUserId(), transactionId, PAYMENT_EVENTS)) {
            log.info(
                    "구독 결제 이력 — 같은 거래 ID 의 결제 행이 이미 있음, 스킵: userId={}, event={}, transactionId={},"
                            + " expiresAt={}",
                    subscription.getUserId(),
                    eventType,
                    transactionId,
                    expiresAt);
            return false;
        }
        // LUT-600: 스토어가 금액을 안 주면(Android) 플랜 정가로 채우고 출처를 남긴다
        ResolvedPrice price =
                priceResolver.resolve(
                        priceAmount,
                        priceCurrency,
                        trial,
                        subscription.getPlan(),
                        subscription.getPlatform(),
                        occurredAt == null ? null : occurredAt.toLocalDate());
        repository.save(
                SubscriptionPaymentHistory.builder()
                        .userId(subscription.getUserId())
                        .platform(subscription.getPlatform())
                        .productId(subscription.getProductId())
                        .basePlanId(subscription.getBasePlanId())
                        .plan(subscription.getPlan())
                        .eventType(eventType)
                        .trial(trial)
                        .priceAmount(price.amount())
                        .priceCurrency(price.currency())
                        .priceSource(price.source())
                        // LUT-666: 테스트 결제 여부는 구매(구독 행)의 성질 — 호출자가 기록 직전에 최신 환경으로 맞춘다
                        .testPurchase(Boolean.TRUE.equals(subscription.getTestPurchase()))
                        .transactionId(transactionId)
                        .expiresAt(expiresAt)
                        .occurredAt(occurredAt)
                        .build());
        log.info(
                "구독 결제 이력 기록: userId={}, event={}, plan={}, expiresAt={}, price={} {} ({})",
                subscription.getUserId(),
                eventType,
                subscription.getPlan(),
                expiresAt,
                price.amount(),
                price.currency(),
                price.source());
        return true;
    }
}
