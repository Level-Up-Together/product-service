package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import java.util.ArrayList;
import java.util.List;

/**
 * LUT-887: 선물에 쓰인 핑크 다이아가 어느 결제 건에서 왔는지 계산한다 — 상태를 따로 두지 않는 선입선출 계산.
 *
 * <p>유저의 결제 건을 결제 순서대로 늘어놓으면 "핑크가 들어온 순서" 가 된다(결제 한 건 = 그 건의 다이아 개수만큼의 구간). 유저가 지금까지 쓴 핑크 총합을
 * {@code spentBefore} 라 하면 이번 선물의 핑크는 구간 {@code [spentBefore, spentBefore + cost)} 을 차지한다. 그 구간과
 * 겹치는 결제 건마다 겹친 양이 그 결제 건의 몫이고, 결제 건 총합을 넘는 부분은 결제 건으로 추적되지 않는 핑크({@code purchaseId = null})다.
 *
 * <p>일반 구매({@code spendCombined})에는 손대지 않는다 — 원장({@code diamond_history.pink_amount})에 이미 쓴 양이 남아
 * 있어 선물할 때만 계산하면 된다.
 */
public final class PinkFundingAllocator {

    private PinkFundingAllocator() {}

    /** 결제 한 건 — 지급한 핑크 다이아 수 */
    public record Lot(Long purchaseId, int amount) {}

    /** 이 선물에 쓰인 몫 — {@code purchaseId} 가 null 이면 결제 건으로 추적되지 않는 핑크 */
    public record Allocation(Long purchaseId, int amount) {}

    /**
     * @param lots 결제 순서대로 늘어놓은 결제 건 (환불된 건 포함)
     * @param spentBefore 이 선물 전에 쓴 핑크 총합 (0 이상)
     * @param cost 이 선물에 쓰는 핑크 (0 이면 빈 목록)
     */
    public static List<Allocation> allocate(List<Lot> lots, long spentBefore, int cost) {
        List<Allocation> result = new ArrayList<>();
        if (cost <= 0) {
            return result;
        }
        long start = Math.max(0, spentBefore);
        long end = start + cost;
        long lotStart = 0;
        long covered = 0;
        for (Lot lot : lots) {
            if (lot.amount() <= 0) {
                continue;
            }
            long lotEnd = lotStart + lot.amount();
            long overlap = Math.min(end, lotEnd) - Math.max(start, lotStart);
            if (overlap > 0) {
                result.add(new Allocation(lot.purchaseId(), (int) overlap));
                covered += overlap;
            }
            lotStart = lotEnd;
            if (lotStart >= end) {
                break;
            }
        }
        if (covered < cost) {
            result.add(new Allocation(null, (int) (cost - covered)));
        }
        return result;
    }
}
