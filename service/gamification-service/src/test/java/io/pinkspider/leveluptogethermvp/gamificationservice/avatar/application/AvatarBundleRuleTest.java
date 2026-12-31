package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.defaultPart;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.part;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarBundleSaleRequirement;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("AvatarBundleRule — 아바타 묶음 규칙")
class AvatarBundleRuleTest {

    /** 판매 중인 다이아 구매 부위 */
    static AvatarPart shop(long id, AvatarSlot slot, int price, Integer requiredLevel) {
        AvatarPart part = part(id, slot, AvatarAcquireType.PURCHASE, AvatarSaleStatus.ON_SALE, 0);
        part.changeAcquire(AvatarAcquireType.PURCHASE, price, requiredLevel, null);
        return part;
    }

    private static Map<Long, AvatarPart> byId(AvatarPart... parts) {
        Map<Long, AvatarPart> map = new LinkedHashMap<>();
        for (AvatarPart part : parts) {
            map.put(part.getId(), part);
        }
        return map;
    }

    private static AvatarException rejected(AvatarError error, ThrowingCallable call) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        return caught[0];
    }

    @Nested
    @DisplayName("묶음에 담을 부위")
    class Parts {

        @Test
        @DisplayName("다이아 구매 부위를 슬롯마다 하나씩 — 준비 중인 부위도, 0개·1개도 저장은 된다")
        void valid() {
            AvatarPart top = shop(1, AvatarSlot.TOP, 30, null);
            AvatarPart draftShoes =
                    part(
                            2,
                            AvatarSlot.SHOES,
                            AvatarAcquireType.PURCHASE,
                            AvatarSaleStatus.DRAFT,
                            0);

            assertThatCode(
                            () ->
                                    AvatarBundleRule.validateParts(
                                            List.of(1L, 2L), byId(top, draftShoes)))
                    .doesNotThrowAnyException();
            assertThatCode(() -> AvatarBundleRule.validateParts(List.of(1L), byId(top)))
                    .doesNotThrowAnyException();
            assertThatCode(() -> AvatarBundleRule.validateParts(List.of(), Map.of()))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("10개를 넘으면 400 121161 — value.max·count")
        void tooMany() {
            List<Long> eleven = new ArrayList<>();
            for (long id = 1; id <= 11; id++) {
                eleven.add(id);
            }

            AvatarException e =
                    rejected(
                            AvatarError.BUNDLE_TOO_MANY_PARTS,
                            () -> AvatarBundleRule.validateParts(eleven, Map.of()));

            assertThat(e.getStatus().value()).isEqualTo(400);
            assertThat(e.getCode()).isEqualTo("121161");
            assertThat(e.getDetail()).isEqualTo(Map.of("max", 10, "count", 11));
            assertThat(e.getMessageArgs()).containsExactly("10");
        }

        @Test
        @DisplayName("같은 부위 두 번 400 121162 · 없는 부위 400 121163 — value.part_ids")
        void duplicateAndMissing() {
            AvatarPart top = shop(1, AvatarSlot.TOP, 30, null);

            AvatarException duplicate =
                    rejected(
                            AvatarError.BUNDLE_PART_DUPLICATE,
                            () -> AvatarBundleRule.validateParts(List.of(1L, 9L, 1L), byId(top)));
            assertThat(duplicate.getCode()).isEqualTo("121162");
            assertThat(duplicate.getDetail()).isEqualTo(Map.of("part_ids", List.of(1L)));

            AvatarException missing =
                    rejected(
                            AvatarError.BUNDLE_PART_NOT_FOUND,
                            () -> AvatarBundleRule.validateParts(List.of(1L, 8L, 9L), byId(top)));
            assertThat(missing.getCode()).isEqualTo("121163");
            assertThat(missing.getDetail()).isEqualTo(Map.of("part_ids", List.of(8L, 9L)));
            assertThat(missing.getMessageArgs()).containsExactly("8, 9");
        }

        @Test
        @DisplayName("다이아 구매 부위가 아니면 400 121164 — 기본 제공·레벨 획득")
        void notPurchase() {
            AvatarPart top = shop(1, AvatarSlot.TOP, 30, null);
            AvatarPart basic = defaultPart(2, AvatarSlot.BOTTOM, 0);
            AvatarPart level =
                    part(3, AvatarSlot.HAT, AvatarAcquireType.LEVEL, AvatarSaleStatus.ON_SALE, 0);

            AvatarException e =
                    rejected(
                            AvatarError.BUNDLE_PART_NOT_PURCHASE,
                            () ->
                                    AvatarBundleRule.validateParts(
                                            List.of(1L, 2L, 3L), byId(top, basic, level)));

            assertThat(e.getCode()).isEqualTo("121164");
            assertThat(e.getDetail()).isEqualTo(Map.of("part_ids", List.of(2L, 3L)));
        }

        @Test
        @DisplayName("같은 슬롯의 부위가 둘이면 400 121165 — value.part_ids·slot")
        void slotDuplicate() {
            AvatarPart top = shop(1, AvatarSlot.TOP, 30, null);
            AvatarPart otherTop = shop(2, AvatarSlot.TOP, 40, null);
            AvatarPart shoes = shop(3, AvatarSlot.SHOES, 20, null);

            AvatarException e =
                    rejected(
                            AvatarError.BUNDLE_PART_SLOT_DUPLICATE,
                            () ->
                                    AvatarBundleRule.validateParts(
                                            List.of(1L, 3L, 2L), byId(top, otherTop, shoes)));

            assertThat(e.getCode()).isEqualTo("121165");
            assertThat(e.getDetail()).isEqualTo(Map.of("part_ids", List.of(1L, 2L), "slot", "TOP"));
            assertThat(e.getMessageArgs()).containsExactly("TOP");
        }

        @Test
        @DisplayName("든 부위 바꾸기 — 그대로인 부위의 행은 두고, 빠진 것만 지우고, 새 것만 넣는다")
        void replaceParts() {
            AvatarBundle bundle =
                    AvatarBundle.draft(
                            new AvatarPartTexts(
                                    "한 벌", null, null, null, null, null, null, null, null, null),
                            80,
                            0);
            bundle.replaceParts(List.of(1L, 2L, 3L));
            var keptRow = bundle.getParts().get(1);

            bundle.replaceParts(List.of(4L, 2L));

            assertThat(bundle.partIds()).containsExactly(2L, 4L);
            assertThat(bundle.getParts()).contains(keptRow);
            assertThat(bundle.getParts())
                    .allSatisfy(p -> assertThat(p.getBundle()).isSameAs(bundle));
            assertThat(bundle.getSaleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
            assertThat(bundle.getPrice()).isEqualTo(80);
        }
    }

    @Nested
    @DisplayName("판매 조건·판매 상태")
    class Sale {

        @Test
        @DisplayName("모자란 항목 — 이름·가격·든 부위 2개·든 부위가 모두 판매 중")
        void missingForSale() {
            List<AvatarPart> two =
                    List.of(shop(1, AvatarSlot.TOP, 30, null), shop(2, AvatarSlot.SHOES, 20, null));

            assertThat(AvatarBundleRule.missingForSale("한 벌", "Outfit", 80, two)).isEmpty();
            assertThat(AvatarBundleRule.missingForSale(" ", null, 0, List.of()))
                    .containsExactly(
                            AvatarBundleSaleRequirement.NAME_KO,
                            AvatarBundleSaleRequirement.NAME_EN,
                            AvatarBundleSaleRequirement.PRICE,
                            AvatarBundleSaleRequirement.PARTS);
            assertThat(AvatarBundleRule.missingForSale(null, " ", null, two.subList(0, 1)))
                    .containsExactly(
                            AvatarBundleSaleRequirement.NAME_KO,
                            AvatarBundleSaleRequirement.NAME_EN,
                            AvatarBundleSaleRequirement.PRICE,
                            AvatarBundleSaleRequirement.PARTS);
            AvatarPart ended =
                    part(3, AvatarSlot.HAT, AvatarAcquireType.PURCHASE, AvatarSaleStatus.ENDED, 0);
            assertThat(
                            AvatarBundleRule.missingForSale(
                                    "한 벌", "Outfit", 1, List.of(two.get(0), ended)))
                    .containsExactly(AvatarBundleSaleRequirement.PARTS_ON_SALE);
        }

        @Test
        @DisplayName("팔 수 있는 부위 — 판매 중인 다이아 구매 부위만(준비 중·판매 끝·얻는 방법이 바뀐 부위·가격 없는 부위는 아니다)")
        void sellable() {
            assertThat(AvatarBundleRule.sellable(shop(1, AvatarSlot.TOP, 30, null))).isTrue();
            assertThat(
                            AvatarBundleRule.sellable(
                                    part(
                                            2,
                                            AvatarSlot.TOP,
                                            AvatarAcquireType.PURCHASE,
                                            AvatarSaleStatus.DRAFT,
                                            0)))
                    .isFalse();
            assertThat(
                            AvatarBundleRule.sellable(
                                    part(
                                            3,
                                            AvatarSlot.TOP,
                                            AvatarAcquireType.PURCHASE,
                                            AvatarSaleStatus.ENDED,
                                            0)))
                    .isFalse();
            assertThat(AvatarBundleRule.sellable(defaultPart(4, AvatarSlot.TOP, 0))).isFalse();
            AvatarPart noPrice = shop(5, AvatarSlot.TOP, 30, null);
            noPrice.changeAcquire(AvatarAcquireType.PURCHASE, null, null, null);
            assertThat(AvatarBundleRule.sellable(noPrice)).isFalse();
            assertThat(
                            AvatarBundleRule.unsellablePartIds(
                                    List.of(
                                            shop(1, AvatarSlot.TOP, 30, null),
                                            noPrice,
                                            defaultPart(4, AvatarSlot.HAT, 0))))
                    .containsExactly(5L, 4L);
        }

        @Test
        @DisplayName("판매 조건이 모자라면 400 121167 — value.missing, 판매 중이 아닌 부위가 있으면 value.part_ids 도")
        void requireReadyForSale() {
            List<AvatarPart> two =
                    List.of(shop(1, AvatarSlot.TOP, 30, null), shop(2, AvatarSlot.SHOES, 20, null));
            assertThatCode(() -> AvatarBundleRule.requireReadyForSale("한 벌", "Outfit", 80, two))
                    .doesNotThrowAnyException();

            AvatarException e =
                    rejected(
                            AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                            () ->
                                    AvatarBundleRule.requireReadyForSale(
                                            "한 벌", null, 80, two.subList(0, 1)));
            assertThat(e.getStatus().value()).isEqualTo(400);
            assertThat(e.getCode()).isEqualTo("121167");
            assertThat(e.getDetail()).isEqualTo(Map.of("missing", List.of("NAME_EN", "PARTS")));
            assertThat(e.getMessageArgs()).containsExactly("NAME_EN, PARTS");

            AvatarPart ended =
                    part(3, AvatarSlot.HAT, AvatarAcquireType.PURCHASE, AvatarSaleStatus.ENDED, 0);
            AvatarException notOnSale =
                    rejected(
                            AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                            () ->
                                    AvatarBundleRule.requireReadyForSale(
                                            "한 벌", "Outfit", 80, List.of(two.get(0), ended)));
            assertThat(notOnSale.getDetail())
                    .isEqualTo(
                            Map.of("missing", List.of("PARTS_ON_SALE"), "part_ids", List.of(3L)));
        }

        @Test
        @DisplayName("판매 상태 전환 — 준비 중 → 판매 중, 판매 중 ↔ 판매 끝만. 그 밖은 400 121166")
        void transition() {
            assertThatCode(
                            () ->
                                    AvatarBundleRule.requireTransition(
                                            AvatarSaleStatus.DRAFT, AvatarSaleStatus.ON_SALE))
                    .doesNotThrowAnyException();
            assertThatCode(
                            () ->
                                    AvatarBundleRule.requireTransition(
                                            AvatarSaleStatus.ENDED, AvatarSaleStatus.ON_SALE))
                    .doesNotThrowAnyException();

            AvatarException e =
                    rejected(
                            AvatarError.BUNDLE_INVALID_STATUS_TRANSITION,
                            () ->
                                    AvatarBundleRule.requireTransition(
                                            AvatarSaleStatus.ON_SALE, AvatarSaleStatus.DRAFT));
            assertThat(e.getCode()).isEqualTo("121166");
            assertThat(e.getDetail()).isEqualTo(Map.of("from", "ON_SALE", "to", "DRAFT"));
            rejected(
                    AvatarError.BUNDLE_INVALID_STATUS_TRANSITION,
                    () ->
                            AvatarBundleRule.requireTransition(
                                    AvatarSaleStatus.DRAFT, AvatarSaleStatus.ENDED));
        }
    }

    @Nested
    @DisplayName("유저가 낼 값·가졌는가·잠겼는가")
    class Price {

        private final List<AvatarPart> parts =
                List.of(
                        shop(1, AvatarSlot.TOP, 30, null),
                        shop(2, AvatarSlot.BOTTOM, 40, 5),
                        shop(3, AvatarSlot.SHOES, 20, 3));

        @Test
        @DisplayName("낼 값 = 묶음 가격 − 가진 부위의 낱개 가격. 0 아래로는 내려가지 않는다")
        void myPrice() {
            assertThat(AvatarBundleRule.partsPriceTotal(parts)).isEqualTo(90);
            // 아무것도 안 가졌다
            assertThat(AvatarBundleRule.myPrice(80, parts, Set.of())).isEqualTo(80);
            // 일부 보유
            assertThat(AvatarBundleRule.myPrice(80, parts, Set.of(1L))).isEqualTo(50);
            assertThat(AvatarBundleRule.myPrice(80, parts, Set.of(1L, 2L))).isEqualTo(10);
            // 가진 부위의 낱개 합(70)이 묶음 가격(60)보다 크다 — 남은 부위를 그냥 받는다
            assertThat(AvatarBundleRule.myPrice(60, parts, Set.of(1L, 2L))).isZero();
            // 모두 보유
            assertThat(AvatarBundleRule.myPrice(80, parts, Set.of(1L, 2L, 3L))).isZero();
            // 낱개 합(90)보다 묶음(120)이 비싸도 낼 값은 묶음 가격에서 뺀다
            assertThat(AvatarBundleRule.myPrice(120, parts, Set.of())).isEqualTo(120);
            assertThat(AvatarBundleRule.myPrice(120, parts, Set.of(3L))).isEqualTo(100);
            // 묶음 밖의 부위를 가진 것은 상관없다
            assertThat(AvatarBundleRule.myPrice(80, parts, Set.of(99L))).isEqualTo(80);
            // 가격이 없는 부위는 0 으로 센다
            AvatarPart noPrice = shop(4, AvatarSlot.HAT, 10, null);
            noPrice.changeAcquire(AvatarAcquireType.PURCHASE, null, null, null);
            assertThat(AvatarBundleRule.partsPriceTotal(List.of(parts.get(0), noPrice)))
                    .isEqualTo(30);
        }

        @Test
        @DisplayName("모두 가졌는가")
        void ownedAll() {
            assertThat(AvatarBundleRule.ownedAll(parts, Set.of(1L, 2L, 3L, 9L))).isTrue();
            assertThat(AvatarBundleRule.ownedAll(parts, Set.of(1L, 2L))).isFalse();
            assertThat(AvatarBundleRule.ownedAll(parts, Set.of())).isFalse();
        }

        @Test
        @DisplayName("든 부위 중 하나라도 레벨이 모자라면 잠긴다 — 거절의 required_level 은 그중 가장 높은 레벨")
        void locked() {
            assertThat(AvatarBundleRule.locked(parts, 5)).isFalse();
            assertThat(AvatarBundleRule.locked(parts, 4)).isTrue();
            assertThat(AvatarBundleRule.locked(parts, 1)).isTrue();
            assertThatCode(() -> AvatarBundleRule.requireLevel(parts, 5))
                    .doesNotThrowAnyException();

            AvatarException one =
                    rejected(
                            AvatarError.SHOP_LEVEL_LOCKED,
                            () -> AvatarBundleRule.requireLevel(parts, 4));
            assertThat(one.getDetail()).isEqualTo(Map.of("required_level", 5, "level", 4));
            AvatarException both =
                    rejected(
                            AvatarError.SHOP_LEVEL_LOCKED,
                            () -> AvatarBundleRule.requireLevel(parts, 1));
            assertThat(both.getStatus().value()).isEqualTo(403);
            assertThat(both.getDetail()).isEqualTo(Map.of("required_level", 5, "level", 1));
            assertThat(both.getMessageArgs()).containsExactly("5");
        }
    }
}
