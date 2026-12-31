package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.DiamondHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums.DiamondType;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.PinkFundingAllocator;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.PinkFundingAllocator.Allocation;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.PinkFundingAllocator.Lot;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.DiamondHistoryRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 아바타 구매에 쓴 핑크 다이아 중 <b>테스트 결제(샌드박스·테스터 결제)에서 온 양</b>을 가린다 — 통계의 "판매 다이아 합계"에서 그만큼을 뺀다(KPI 가 테스트
 * 결제를 매출에서 빼는 것과 같은 취지).
 *
 * <p>방법은 선물하기의 핑크 출처 계산({@link PinkFundingAllocator})과 같다: 유저의 다이아 결제 건을 결제한 순서로 늘어놓으면 "핑크가 들어온
 * 순서"가 되고, 먼저 들어온 핑크부터 쓴 것으로 본다. 그 유저가 핑크를 쓴 원장 줄을 쓴 순서대로 따라가며, 아바타 구매 한 건이 차지한 구간이 테스트 결제 건과 겹친
 * 만큼이 그 구매의 "테스트 결제 핑크"다. 실결제와 테스트 결제를 섞어 쓴 유저도 구매마다 정확히 가려진다. 결제 건으로 추적되지 않는 핑크(운영 지급 등)는 테스트 결제로
 * 보지 않는다.
 *
 * <p>읽기는 두 번이다(핑크를 쓴 유저들의 결제 건, 그중 테스트 결제가 있는 유저들의 핑크 지출 원장) — 핑크로 아바타를 산 유저 수에 비례한다.
 */
@Component
@RequiredArgsConstructor
public class AvatarTestPinkCalculator {

    private static final Comparator<DiamondBundlePurchase> RECEIVED_ORDER =
            Comparator.comparing(
                            DiamondBundlePurchase::getCreatedAt,
                            Comparator.nullsFirst(Comparator.naturalOrder()))
                    .thenComparing(DiamondBundlePurchase::getId);

    private final DiamondBundlePurchaseRepository diamondPurchaseRepository;
    private final DiamondHistoryRepository diamondHistoryRepository;

    /**
     * @param purchases 통계에 든 아바타 구매
     * @return 구매 기록 ID → 그 구매에 쓴 핑크 중 테스트 결제에서 온 양(0 인 구매는 없다)
     */
    public Map<Long, Integer> testPinkByPurchase(Collection<AvatarPurchase> purchases) {
        Set<String> pinkSpenders =
                purchases.stream()
                        .filter(purchase -> purchase.getPinkSpent() > 0)
                        .map(AvatarPurchase::getUserId)
                        .collect(Collectors.toSet());
        if (pinkSpenders.isEmpty()) {
            return Map.of();
        }
        List<DiamondBundlePurchase> payments =
                diamondPurchaseRepository.findByUserIdIn(pinkSpenders);
        Set<String> testPayers =
                payments.stream()
                        .filter(payment -> Boolean.TRUE.equals(payment.getTestPurchase()))
                        .map(DiamondBundlePurchase::getUserId)
                        .collect(Collectors.toSet());
        if (testPayers.isEmpty()) {
            return Map.of();
        }
        Set<Long> purchaseIds =
                purchases.stream().map(AvatarPurchase::getId).collect(Collectors.toSet());
        return compute(
                purchaseIds,
                payments,
                diamondHistoryRepository.findPinkSpendsByUserIdIn(testPayers));
    }

    /**
     * @param purchaseIds 가릴 아바타 구매 기록 ID
     * @param payments 그 유저들의 다이아 결제 건(순서 무관 — 여기서 결제한 순서로 늘어놓는다)
     * @param pinkSpends 그 유저들이 핑크를 쓴 원장 줄 — <b>쓴 순서(ID 순)</b>
     */
    static Map<Long, Integer> compute(
            Set<Long> purchaseIds,
            List<DiamondBundlePurchase> payments,
            List<DiamondHistory> pinkSpends) {
        Map<String, List<DiamondBundlePurchase>> paymentsByUser =
                payments.stream().collect(Collectors.groupingBy(DiamondBundlePurchase::getUserId));
        Map<String, Long> spentBefore = new HashMap<>();
        Map<Long, Integer> result = new HashMap<>();
        for (DiamondHistory spend : pinkSpends) {
            int cost = -spend.getPinkAmount();
            long before = spentBefore.getOrDefault(spend.getUserId(), 0L);
            spentBefore.put(spend.getUserId(), before + cost);
            if (spend.getType() != DiamondType.AVATAR_SHOP
                    || !purchaseIds.contains(spend.getSourceId())) {
                continue;
            }
            List<DiamondBundlePurchase> received =
                    paymentsByUser.getOrDefault(spend.getUserId(), List.of()).stream()
                            .sorted(RECEIVED_ORDER)
                            .toList();
            Set<Long> testPaymentIds =
                    received.stream()
                            .filter(payment -> Boolean.TRUE.equals(payment.getTestPurchase()))
                            .map(DiamondBundlePurchase::getId)
                            .collect(Collectors.toSet());
            List<Lot> lots =
                    received.stream()
                            .map(payment -> new Lot(payment.getId(), payment.getDiamondCount()))
                            .toList();
            int testPink =
                    PinkFundingAllocator.allocate(lots, before, cost).stream()
                            .filter(allocation -> testPaymentIds.contains(allocation.purchaseId()))
                            .mapToInt(Allocation::amount)
                            .sum();
            if (testPink > 0) {
                result.merge(spend.getSourceId(), testPink, Integer::sum);
            }
        }
        return result;
    }
}
