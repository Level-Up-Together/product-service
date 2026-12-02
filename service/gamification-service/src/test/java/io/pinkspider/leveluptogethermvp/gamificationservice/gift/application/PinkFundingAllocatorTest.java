package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.PinkFundingAllocator.Allocation;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.PinkFundingAllocator.Lot;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** LUT-887: 선물에 쓰인 핑크 다이아가 어느 결제 건에서 왔는지 — 먼저 들어온 것부터 쓴 것으로 계산한다. */
class PinkFundingAllocatorTest {

    private static final List<Lot> LOTS =
            List.of(new Lot(1L, 100), new Lot(2L, 50), new Lot(3L, 30));

    @Test
    @DisplayName("쓴 적이 없으면 첫 결제 건에서 전부 나온다")
    void fitsInFirstLot() {
        assertThat(PinkFundingAllocator.allocate(LOTS, 0, 40))
                .containsExactly(new Allocation(1L, 40));
    }

    @Test
    @DisplayName("이전에 쓴 양만큼 건너뛴 자리에서 시작한다 — 한 결제 건 안에 다 들어감")
    void startsAfterSpent() {
        assertThat(PinkFundingAllocator.allocate(LOTS, 60, 40))
                .containsExactly(new Allocation(1L, 40));
        // 첫 건을 정확히 다 쓴 뒤 → 둘째 건의 처음부터
        assertThat(PinkFundingAllocator.allocate(LOTS, 100, 50))
                .containsExactly(new Allocation(2L, 50));
    }

    @Test
    @DisplayName("결제 두 건에 걸치면 겹친 양만큼 나눈다")
    void spansTwoLots() {
        assertThat(PinkFundingAllocator.allocate(LOTS, 80, 50))
                .containsExactly(new Allocation(1L, 20), new Allocation(2L, 30));
    }

    @Test
    @DisplayName("세 건에 걸치면 가운데 건은 통째로 든다")
    void spansThreeLots() {
        assertThat(PinkFundingAllocator.allocate(LOTS, 90, 80))
                .containsExactly(
                        new Allocation(1L, 10), new Allocation(2L, 50), new Allocation(3L, 20));
    }

    @Test
    @DisplayName("결제 건이 없으면 전부 추적되지 않는 핑크(purchaseId null)")
    void noLots() {
        assertThat(PinkFundingAllocator.allocate(List.of(), 0, 30))
                .containsExactly(new Allocation(null, 30));
    }

    @Test
    @DisplayName("결제 건 총합을 넘는 부분만 추적되지 않는 핑크로 남는다")
    void partlyUntracked() {
        // 총 180 중 170 을 이미 씀 → 남은 10 만 3번 결제 건, 나머지 20 은 추적 불가
        assertThat(PinkFundingAllocator.allocate(LOTS, 170, 30))
                .containsExactly(new Allocation(3L, 10), new Allocation(null, 20));
        // 이미 결제 건 총합보다 많이 썼으면 전부 추적 불가
        assertThat(PinkFundingAllocator.allocate(LOTS, 500, 30))
                .containsExactly(new Allocation(null, 30));
    }

    @Test
    @DisplayName("가격이 0 이면 몫이 없다")
    void zeroCost() {
        assertThat(PinkFundingAllocator.allocate(LOTS, 10, 0)).isEmpty();
        assertThat(PinkFundingAllocator.allocate(LOTS, 10, -5)).isEmpty();
    }

    @Test
    @DisplayName("개수가 0 이하인 결제 건은 건너뛰고, 음수로 들어온 쓴 양은 0 으로 본다")
    void ignoresEmptyLotsAndNegativeSpent() {
        List<Lot> lots = List.of(new Lot(1L, 0), new Lot(2L, -3), new Lot(3L, 20));
        assertThat(PinkFundingAllocator.allocate(lots, -10, 15))
                .containsExactly(new Allocation(3L, 15));
    }

    @Test
    @DisplayName("몫의 합은 항상 가격과 같다")
    void allocationsSumToCost() {
        for (long spent = 0; spent <= 200; spent += 7) {
            for (int cost = 1; cost <= 120; cost += 13) {
                int sum =
                        PinkFundingAllocator.allocate(LOTS, spent, cost).stream()
                                .mapToInt(Allocation::amount)
                                .sum();
                assertThat(sum).as("spent=%d cost=%d", spent, cost).isEqualTo(cost);
            }
        }
    }
}
