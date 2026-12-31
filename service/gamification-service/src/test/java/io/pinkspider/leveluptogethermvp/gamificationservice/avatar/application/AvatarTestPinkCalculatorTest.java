package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.DiamondHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums.DiamondType;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.DiamondHistoryRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarTestPinkCalculator — 아바타 구매에 쓴 핑크 중 테스트 결제에서 온 양")
class AvatarTestPinkCalculatorTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 0, 0);

    @Mock private DiamondBundlePurchaseRepository diamondPurchaseRepository;
    @Mock private DiamondHistoryRepository diamondHistoryRepository;

    @InjectMocks private AvatarTestPinkCalculator calculator;

    /** 아바타 구매 기록 */
    private static AvatarPurchase purchase(long id, String userId, int blue, int pink) {
        AvatarPurchase purchase = AvatarPurchase.beginPart(userId, 31L, blue + pink, null);
        purchase.settle(blue, pink);
        ReflectionTestUtils.setField(purchase, "id", id);
        return purchase;
    }

    /** 다이아 결제 건 — {@code minute} 가 결제한 순서 */
    private static DiamondBundlePurchase payment(
            long id, String userId, int diamonds, boolean test, int minute) {
        DiamondBundlePurchase payment =
                DiamondBundlePurchase.builder()
                        .userId(userId)
                        .bundleId(1L)
                        .platform("ios")
                        .storeProductId("diamond_box")
                        .storeTransactionId("tx-" + id)
                        .diamondCount(diamonds)
                        .testPurchase(test)
                        .build();
        TestReflectionUtils.setId(payment, id);
        ReflectionTestUtils.setField(payment, "createdAt", T0.plusMinutes(minute));
        return payment;
    }

    /** 핑크를 쓴 원장 줄 */
    private static DiamondHistory spend(
            long id, String userId, DiamondType type, Long sourceId, int pink) {
        DiamondHistory history =
                DiamondHistory.builder()
                        .userId(userId)
                        .type(type)
                        .sourceId(sourceId)
                        .amount(-pink)
                        .pinkAmount(-pink)
                        .balanceAfter(0)
                        .build();
        TestReflectionUtils.setId(history, id);
        return history;
    }

    @Test
    @DisplayName("핑크로 산 구매가 없으면 아무것도 읽지 않는다")
    void noPinkSpent() {
        assertThat(calculator.testPinkByPurchase(List.of(purchase(1L, "u1", 30, 0)))).isEmpty();

        verifyNoInteractions(diamondPurchaseRepository, diamondHistoryRepository);
    }

    @Test
    @DisplayName("핑크를 쓴 유저에게 테스트 결제가 없으면 원장은 읽지 않는다 — 뺄 것이 없다")
    void noTestPayments() {
        when(diamondPurchaseRepository.findByUserIdIn(Set.of("u1")))
                .thenReturn(List.of(payment(10L, "u1", 100, false, 1)));

        assertThat(calculator.testPinkByPurchase(List.of(purchase(1L, "u1", 0, 30)))).isEmpty();

        verify(diamondHistoryRepository, never()).findPinkSpendsByUserIdIn(any());
    }

    @Test
    @DisplayName("테스트 결제만 한 유저 — 그 유저가 쓴 핑크는 모두 테스트 결제 핑크다. 원장은 테스트 결제가 있는 유저만 읽는다")
    void onlyTestPayments() {
        when(diamondPurchaseRepository.findByUserIdIn(Set.of("tester", "payer")))
                .thenReturn(
                        List.of(
                                payment(10L, "tester", 100, true, 1),
                                payment(11L, "payer", 100, false, 1)));
        when(diamondHistoryRepository.findPinkSpendsByUserIdIn(Set.of("tester")))
                .thenReturn(List.of(spend(100L, "tester", DiamondType.AVATAR_SHOP, 1L, 30)));

        Map<Long, Integer> result =
                calculator.testPinkByPurchase(
                        List.of(purchase(1L, "tester", 0, 30), purchase(2L, "payer", 0, 40)));

        assertThat(result).isEqualTo(Map.of(1L, 30));
    }

    @Test
    @DisplayName("실결제와 테스트 결제를 섞은 유저 — 먼저 들어온 핑크부터 쓴 것으로 보아 구매마다 테스트 결제에서 온 몫만 가린다")
    void mixedPaymentsAreSplitPerPurchase() {
        // 들어온 순서: 실결제 100 [0,100) → 테스트 50 [100,150) → 실결제 30 [150,180)
        List<DiamondBundlePurchase> payments =
                List.of(
                        payment(12L, "u1", 30, false, 3),
                        payment(10L, "u1", 100, false, 1),
                        payment(11L, "u1", 50, true, 2));
        // 쓴 순서: 선물 80 [0,80) → 구매 1 핑크 40 [80,120) → 구매 2 핑크 50 [120,170) → 구매 3 핑크 30 [170,200)
        List<DiamondHistory> spends =
                List.of(
                        spend(100L, "u1", DiamondType.GIFT, 7L, 80),
                        spend(101L, "u1", DiamondType.AVATAR_SHOP, 1L, 40),
                        spend(102L, "u1", DiamondType.AVATAR_SHOP, 2L, 50),
                        spend(103L, "u1", DiamondType.AVATAR_SHOP, 3L, 30));

        Map<Long, Integer> result =
                AvatarTestPinkCalculator.compute(Set.of(1L, 2L, 3L), payments, spends);

        // 구매 1: 실결제 20 + 테스트 20 / 구매 2: 테스트 30 + 실결제 20 / 구매 3: 실결제 10 + 추적되지 않는 핑크 20
        assertThat(result).isEqualTo(Map.of(1L, 20, 2L, 30));
    }

    @Test
    @DisplayName("기간 밖의 구매·다른 종류의 지출은 가리지 않지만 '그 전에 쓴 핑크'에는 센다. 같은 번호의 다른 종류 지출과 헷갈리지 않는다")
    void otherSpendsOnlyAdvanceThePosition() {
        // 들어온 순서: 테스트 50 [0,50) → 실결제 50 [50,100)
        List<DiamondBundlePurchase> payments =
                List.of(payment(10L, "u1", 50, true, 1), payment(11L, "u1", 50, false, 2));
        List<DiamondHistory> spends =
                List.of(
                        // 기간 밖의 아바타 구매(가릴 대상이 아니다) — 테스트 핑크 40 을 먼저 썼다
                        spend(100L, "u1", DiamondType.AVATAR_SHOP, 9L, 40),
                        // 프로필 상점 구매의 source_id 가 우연히 아바타 구매 ID 와 같다
                        spend(101L, "u1", DiamondType.SHOP, 1L, 5),
                        spend(102L, "u1", DiamondType.AVATAR_SHOP, 1L, 20));

        Map<Long, Integer> result = AvatarTestPinkCalculator.compute(Set.of(1L), payments, spends);

        // 구매 1 은 [45,65) — 테스트 결제 [0,50) 과 5 만 겹친다
        assertThat(result).isEqualTo(Map.of(1L, 5));
    }

    @Test
    @DisplayName("유저마다 따로 센다 — 다른 유저의 지출이 섞여도 서로의 순서에 끼어들지 않는다")
    void perUser() {
        List<DiamondBundlePurchase> payments =
                List.of(
                        payment(10L, "u1", 30, true, 1),
                        payment(11L, "u1", 30, false, 2),
                        payment(12L, "u2", 10, false, 1),
                        payment(13L, "u2", 10, true, 2));
        List<DiamondHistory> spends =
                List.of(
                        spend(100L, "u1", DiamondType.AVATAR_SHOP, 1L, 20),
                        spend(101L, "u2", DiamondType.AVATAR_SHOP, 2L, 15),
                        spend(102L, "u1", DiamondType.AVATAR_SHOP, 3L, 20));

        Map<Long, Integer> result =
                AvatarTestPinkCalculator.compute(Set.of(1L, 2L, 3L), payments, spends);

        // u1: 구매 1 [0,20) 모두 테스트, 구매 3 [20,40) 테스트 10 / u2: 구매 2 [0,15) 실결제 10 + 테스트 5
        assertThat(result).isEqualTo(Map.of(1L, 20, 2L, 5, 3L, 10));
    }

    @Test
    @DisplayName("결제 건이 없는 유저의 지출(운영 지급 핑크)은 테스트 결제로 보지 않는다")
    void untrackedPinkIsNotTest() {
        Map<Long, Integer> result =
                AvatarTestPinkCalculator.compute(
                        Set.of(1L),
                        List.of(),
                        List.of(spend(100L, "u1", DiamondType.AVATAR_SHOP, 1L, 20)));

        assertThat(result).isEmpty();
    }
}
