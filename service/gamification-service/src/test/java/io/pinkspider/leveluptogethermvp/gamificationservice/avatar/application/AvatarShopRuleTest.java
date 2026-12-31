package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.defaultPart;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.part;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.unisex;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("AvatarShopRule — 아바타 상점 규칙")
class AvatarShopRuleTest {

    private static AvatarPart shopPart(long id, AvatarSaleStatus status, Integer requiredLevel) {
        AvatarPart part =
                part(
                        id,
                        AvatarSlot.SHOES,
                        AvatarAcquireType.PURCHASE,
                        status,
                        0,
                        unisex(AvatarLayerPosition.SHOES));
        part.changeAcquire(AvatarAcquireType.PURCHASE, 30, requiredLevel, null);
        return part;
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
    @DisplayName("목록의 표시")
    class Listing {

        @Test
        @DisplayName("가졌는가 — 기본 제공 부위(판매 중·판매 끝)는 모두가 가졌고, 그 밖은 보유 행이 있어야 한다")
        void owned() {
            AvatarPart defaultOnSale =
                    defaultPart(1, AvatarSlot.TOP, 0, unisex(AvatarLayerPosition.TOP));
            AvatarPart defaultEnded =
                    part(
                            2,
                            AvatarSlot.TOP,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            0,
                            unisex(AvatarLayerPosition.TOP));
            AvatarPart shop = shopPart(3, AvatarSaleStatus.ON_SALE, null);
            AvatarPart level =
                    part(
                            4,
                            AvatarSlot.HAT,
                            AvatarAcquireType.LEVEL,
                            AvatarSaleStatus.ON_SALE,
                            0,
                            unisex(AvatarLayerPosition.HAT));

            assertThat(AvatarShopRule.owned(defaultOnSale, Set.of())).isTrue();
            assertThat(AvatarShopRule.owned(defaultEnded, Set.of())).isTrue();
            assertThat(AvatarShopRule.owned(shop, Set.of())).isFalse();
            assertThat(AvatarShopRule.owned(shop, Set.of(3L))).isTrue();
            assertThat(AvatarShopRule.owned(level, Set.of(3L))).isFalse();
            assertThat(AvatarShopRule.owned(level, Set.of(4L))).isTrue();
        }

        @Test
        @DisplayName("목록에 싣는가 — 판매 중이면 싣고, 판매가 끝났으면 가진 것만, 준비 중은 싣지 않는다")
        void listed() {
            assertThat(AvatarShopRule.listed(shopPart(1, AvatarSaleStatus.ON_SALE, null), false))
                    .isTrue();
            assertThat(AvatarShopRule.listed(shopPart(1, AvatarSaleStatus.ON_SALE, null), true))
                    .isTrue();
            assertThat(AvatarShopRule.listed(shopPart(1, AvatarSaleStatus.ENDED, null), false))
                    .isFalse();
            assertThat(AvatarShopRule.listed(shopPart(1, AvatarSaleStatus.ENDED, null), true))
                    .isTrue();
            assertThat(AvatarShopRule.listed(shopPart(1, AvatarSaleStatus.DRAFT, null), true))
                    .isFalse();
            assertThat(AvatarShopRule.listed(shopPart(1, AvatarSaleStatus.DRAFT, null), false))
                    .isFalse();
        }

        @Test
        @DisplayName("잠겼는가 — 다이아 구매 부위이고 내 레벨이 필요한 레벨보다 낮을 때만")
        void locked() {
            AvatarPart needsFive = shopPart(1, AvatarSaleStatus.ON_SALE, 5);

            assertThat(AvatarShopRule.locked(needsFive, 4)).isTrue();
            assertThat(AvatarShopRule.locked(needsFive, 5)).isFalse();
            assertThat(AvatarShopRule.locked(needsFive, 6)).isFalse();
            assertThat(AvatarShopRule.locked(needsFive, AvatarShopRule.ANONYMOUS_LEVEL)).isTrue();
            // 필요한 레벨이 없으면 잠기지 않는다
            assertThat(AvatarShopRule.locked(shopPart(2, AvatarSaleStatus.ON_SALE, null), 1))
                    .isFalse();
            // 레벨 획득·기본 제공 부위는 잠금 대상이 아니다(레벨 획득의 레벨은 "그 레벨이 되면 받는다"이다)
            AvatarPart level =
                    part(
                            3,
                            AvatarSlot.HAT,
                            AvatarAcquireType.LEVEL,
                            AvatarSaleStatus.ON_SALE,
                            0,
                            unisex(AvatarLayerPosition.HAT));
            assertThat(AvatarShopRule.locked(level, 1)).isFalse();
            assertThat(
                            AvatarShopRule.locked(
                                    defaultPart(
                                            4, AvatarSlot.TOP, 0, unisex(AvatarLayerPosition.TOP)),
                                    1))
                    .isFalse();
        }

        @Test
        @DisplayName("살 수 있는가 — 로그인·다이아 구매·판매 중·가지지 않음·잠기지 않음이 모두 맞아야 한다")
        void purchasable() {
            AvatarPart onSale = shopPart(1, AvatarSaleStatus.ON_SALE, null);

            assertThat(AvatarShopRule.purchasable(true, onSale, false, false)).isTrue();
            assertThat(AvatarShopRule.purchasable(false, onSale, false, false)).isFalse();
            assertThat(AvatarShopRule.purchasable(true, onSale, true, false)).isFalse();
            assertThat(AvatarShopRule.purchasable(true, onSale, false, true)).isFalse();
            assertThat(
                            AvatarShopRule.purchasable(
                                    true, shopPart(2, AvatarSaleStatus.ENDED, null), false, false))
                    .isFalse();
            AvatarPart level =
                    part(
                            3,
                            AvatarSlot.HAT,
                            AvatarAcquireType.LEVEL,
                            AvatarSaleStatus.ON_SALE,
                            0,
                            unisex(AvatarLayerPosition.HAT));
            assertThat(AvatarShopRule.purchasable(true, level, false, false)).isFalse();
        }

        @Test
        @DisplayName("목록의 순서 — 슬롯 → 정렬 순서 → ID")
        void partOrder() {
            List<AvatarPart> sorted =
                    List.of(
                                    defaultPart(9, AvatarSlot.HAT, 0),
                                    defaultPart(7, AvatarSlot.TOP, 2),
                                    defaultPart(8, AvatarSlot.TOP, 1),
                                    defaultPart(5, AvatarSlot.TOP, 1),
                                    defaultPart(6, AvatarSlot.BODY, 9))
                            .stream()
                            .sorted(AvatarShopRule.PART_ORDER)
                            .toList();

            assertThat(sorted).extracting(AvatarPart::getId).containsExactly(6L, 5L, 8L, 7L, 9L);
        }
    }

    @Nested
    @DisplayName("Idempotency-Key")
    class Key {

        @Test
        @DisplayName("없거나 빈 헤더는 null(멱등 처리 없음), 맞는 키는 앞뒤 공백을 떼고 그대로")
        void normalize() {
            assertThat(AvatarShopRule.normalizeKey(null)).isNull();
            assertThat(AvatarShopRule.normalizeKey("")).isNull();
            assertThat(AvatarShopRule.normalizeKey("   ")).isNull();
            assertThat(AvatarShopRule.normalizeKey(" 0f8fad5b-d9cb-469f-a165-70867728950e "))
                    .isEqualTo("0f8fad5b-d9cb-469f-a165-70867728950e");
            assertThat(AvatarShopRule.normalizeKey("abcd1234")).isEqualTo("abcd1234");
            assertThat(AvatarShopRule.normalizeKey("a".repeat(64))).hasSize(64);
        }

        @ParameterizedTest
        @ValueSource(strings = {"short", "abcd 1234", "키-12345678", "abcd_1234"})
        @DisplayName("형식이 틀리면 400 121150 — 8자 미만·공백·한글·밑줄")
        void invalid(String header) {
            AvatarException e =
                    rejected(
                            AvatarError.SHOP_KEY_INVALID,
                            () -> AvatarShopRule.normalizeKey(header));

            assertThat(e.getStatus().value()).isEqualTo(400);
            assertThat(e.getCode()).isEqualTo("121150");
        }

        @Test
        @DisplayName("65자는 틀린 키다")
        void tooLong() {
            rejected(
                    AvatarError.SHOP_KEY_INVALID,
                    () -> AvatarShopRule.normalizeKey("a".repeat(65)));
        }
    }

    @Nested
    @DisplayName("구매를 거절하는 사유")
    class Purchase {

        @Test
        @DisplayName("살 수 있는 상품이면 가격을 돌려준다")
        void forSale() {
            assertThat(AvatarShopRule.requireForSale(shopPart(1, AvatarSaleStatus.ON_SALE, 5)))
                    .isEqualTo(30);
        }

        @Test
        @DisplayName("없는 부위·준비 중인 부위는 404 121152")
        void notFound() {
            AvatarException e =
                    rejected(
                            AvatarError.SHOP_PART_NOT_FOUND,
                            () -> AvatarShopRule.requireForSale(null));
            assertThat(e.getStatus().value()).isEqualTo(404);
            assertThat(e.getCode()).isEqualTo("121152");
            rejected(
                    AvatarError.SHOP_PART_NOT_FOUND,
                    () -> AvatarShopRule.requireForSale(shopPart(1, AvatarSaleStatus.DRAFT, null)));
        }

        @Test
        @DisplayName("판매가 끝난 부위는 400 121153")
        void notOnSale() {
            AvatarException e =
                    rejected(
                            AvatarError.SHOP_NOT_ON_SALE,
                            () ->
                                    AvatarShopRule.requireForSale(
                                            shopPart(1, AvatarSaleStatus.ENDED, null)));
            assertThat(e.getStatus().value()).isEqualTo(400);
            assertThat(e.getCode()).isEqualTo("121153");
        }

        @Test
        @DisplayName("기본 제공·레벨 획득 부위, 가격이 없는 부위는 400 121154")
        void notPurchasable() {
            AvatarException e =
                    rejected(
                            AvatarError.SHOP_NOT_PURCHASABLE,
                            () ->
                                    AvatarShopRule.requireForSale(
                                            defaultPart(
                                                    1,
                                                    AvatarSlot.TOP,
                                                    0,
                                                    unisex(AvatarLayerPosition.TOP))));
            assertThat(e.getStatus().value()).isEqualTo(400);
            assertThat(e.getCode()).isEqualTo("121154");
            rejected(
                    AvatarError.SHOP_NOT_PURCHASABLE,
                    () ->
                            AvatarShopRule.requireForSale(
                                    part(
                                            2,
                                            AvatarSlot.HAT,
                                            AvatarAcquireType.LEVEL,
                                            AvatarSaleStatus.ON_SALE,
                                            0,
                                            unisex(AvatarLayerPosition.HAT))));
            AvatarPart noPrice = shopPart(3, AvatarSaleStatus.ON_SALE, null);
            noPrice.changeAcquire(AvatarAcquireType.PURCHASE, null, null, null);
            rejected(
                    AvatarError.SHOP_NOT_PURCHASABLE, () -> AvatarShopRule.requireForSale(noPrice));
        }

        @Test
        @DisplayName("이미 가졌으면 409 121155 — value.owned")
        void alreadyOwned() {
            assertThatCode(() -> AvatarShopRule.requireNotOwned(false)).doesNotThrowAnyException();
            AvatarException e =
                    rejected(
                            AvatarError.SHOP_ALREADY_OWNED,
                            () -> AvatarShopRule.requireNotOwned(true));
            assertThat(e.getStatus().value()).isEqualTo(409);
            assertThat(e.getCode()).isEqualTo("121155");
            assertThat(e.getDetail()).isEqualTo(Map.of("owned", true));
        }

        @Test
        @DisplayName("레벨이 모자라면 403 121156 — value 에 필요한 레벨과 내 레벨, 문구에는 필요한 레벨(문자열)")
        void levelLocked() {
            AvatarPart needsFive = shopPart(1, AvatarSaleStatus.ON_SALE, 5);
            assertThatCode(() -> AvatarShopRule.requireLevel(needsFive, 5))
                    .doesNotThrowAnyException();

            AvatarException e =
                    rejected(
                            AvatarError.SHOP_LEVEL_LOCKED,
                            () -> AvatarShopRule.requireLevel(needsFive, 3));

            assertThat(e.getStatus().value()).isEqualTo(403);
            assertThat(e.getCode()).isEqualTo("121156");
            assertThat(e.getDetail()).isEqualTo(Map.of("required_level", 5, "level", 3));
            assertThat(e.getMessageArgs()).containsExactly("5");
        }

        @Test
        @DisplayName("다이아가 모자라면 400 121157 — value 에 모자란 개수·가격·잔액, 문구에는 모자란 개수(문자열)")
        void insufficient() {
            assertThatCode(() -> AvatarShopRule.requireAffordable(30, 30))
                    .doesNotThrowAnyException();
            assertThatCode(() -> AvatarShopRule.requireAffordable(30, 31))
                    .doesNotThrowAnyException();

            AvatarException e =
                    rejected(
                            AvatarError.SHOP_INSUFFICIENT_DIAMONDS,
                            () -> AvatarShopRule.requireAffordable(30, 18));

            assertThat(e.getStatus().value()).isEqualTo(400);
            assertThat(e.getCode()).isEqualTo("121157");
            assertThat(e.getDetail()).isEqualTo(Map.of("shortage", 12, "price", 30, "balance", 18));
            assertThat(e.getMessageArgs()).containsExactly("12");
            // 차감 직전에 잔액이 줄어 실패한 경우에도 모자란 개수는 음수가 되지 않는다
            assertThat(AvatarShopRule.insufficient(30, 40).getDetail().get("shortage"))
                    .isEqualTo(0);
        }
    }
}
