package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleRequirement;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("AvatarPartRule — 아바타 아이템 저장 규칙")
class AvatarPartRuleTest {

    static AvatarPartLayerSpec layer(
            AvatarGender gender, AvatarDirection direction, AvatarLayerPosition position) {
        return new AvatarPartLayerSpec(
                gender, direction, position, gender + "-" + direction + "-" + position + ".png");
    }

    /** 남·녀 × 정면·옆모습 네 장 — 판매 조건을 채우는 가장 작은 묶음 */
    static List<AvatarPartLayerSpec> fourLayers(AvatarLayerPosition position) {
        return List.of(
                layer(AvatarGender.MALE, AvatarDirection.FRONT, position),
                layer(AvatarGender.MALE, AvatarDirection.SIDE, position),
                layer(AvatarGender.FEMALE, AvatarDirection.FRONT, position),
                layer(AvatarGender.FEMALE, AvatarDirection.SIDE, position));
    }

    private static AvatarException rejected(ThrowingCallable call, AvatarError error) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            assertThat(e.getCode()).isEqualTo(error.code());
                            assertThat(e.getStatus()).isEqualTo(error.status());
                            caught[0] = e;
                        });
        return caught[0];
    }

    @Nested
    @DisplayName("부위")
    class Slot {

        @ParameterizedTest
        @EnumSource(
                value = AvatarSlot.class,
                names = {"BODY", "HAIR", "TOP", "BOTTOM", "SHOES", "HAT"})
        @DisplayName("열린 부위는 등록할 수 있다")
        void openSlot(AvatarSlot slot) {
            assertThatCode(() -> AvatarPartRule.requireOpenSlot(slot)).doesNotThrowAnyException();
        }

        @ParameterizedTest
        @EnumSource(
                value = AvatarSlot.class,
                mode = EnumSource.Mode.EXCLUDE,
                names = {"BODY", "HAIR", "TOP", "BOTTOM", "SHOES", "HAT"})
        @DisplayName("자리만 잡아 둔 부위로 등록하면 400 121103")
        void reservedSlot(AvatarSlot slot) {
            AvatarException e =
                    rejected(() -> AvatarPartRule.requireOpenSlot(slot), AvatarError.SLOT_NOT_OPEN);

            assertThat(e.getMessageArgs()).containsExactly(slot.name());
            assertThat(e.getDetail()).containsEntry("slot", slot.name());
        }

        @Test
        @DisplayName("부위는 등록한 뒤 바꿀 수 없다 — 다르면 400 121104")
        void sameSlot() {
            assertThatCode(() -> AvatarPartRule.requireSameSlot(AvatarSlot.TOP, AvatarSlot.TOP))
                    .doesNotThrowAnyException();

            AvatarException e =
                    rejected(
                            () -> AvatarPartRule.requireSameSlot(AvatarSlot.TOP, AvatarSlot.HAT),
                            AvatarError.SLOT_IMMUTABLE);
            assertThat(e.getDetail())
                    .containsEntry("slot", "TOP")
                    .containsEntry("requested_slot", "HAT");
        }
    }

    @Nested
    @DisplayName("숫자 범위")
    class Numbers {

        @Test
        @DisplayName("비운 값과 경계 값(가격·정렬 0, 레벨 1)은 통과한다")
        void accepted() {
            assertThatCode(() -> AvatarPartRule.validateNumbers(null, null, null, null))
                    .doesNotThrowAnyException();
            assertThatCode(() -> AvatarPartRule.validateNumbers(0, 1, 1, 0))
                    .doesNotThrowAnyException();
            assertThatCode(() -> AvatarPartRule.validateNumbers(500, 30, 99, 12))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("가격·정렬 순서가 음수거나 레벨이 1 미만이면 400 121105 — 어느 값인지 알려 준다")
        void rejectedValues() {
            assertField(() -> AvatarPartRule.validateNumbers(-1, null, null, null), "price", 0);
            assertField(
                    () -> AvatarPartRule.validateNumbers(null, 0, null, null), "required_level", 1);
            assertField(
                    () -> AvatarPartRule.validateNumbers(null, null, 0, null), "acquire_level", 1);
            assertField(
                    () -> AvatarPartRule.validateNumbers(null, null, null, -1), "sort_order", 0);
        }

        private void assertField(ThrowingCallable call, String field, int min) {
            AvatarException e = rejected(call, AvatarError.INVALID_NUMBER);
            assertThat(e.getMessageArgs()).containsExactly(field);
            assertThat(e.getDetail()).isEqualTo(Map.of("field", field, "min", min));
        }
    }

    @Nested
    @DisplayName("무료 → 유료")
    class FreeToPaid {

        @ParameterizedTest
        @EnumSource(AvatarAcquireType.class)
        @DisplayName("준비 중에는 얻는 방법을 자유롭게 바꾼다")
        void draftIsFree(AvatarAcquireType current) {
            for (AvatarAcquireType requested : AvatarAcquireType.values()) {
                assertThatCode(
                                () ->
                                        AvatarPartRule.requireNotFreeToPaid(
                                                AvatarSaleStatus.DRAFT, current, requested))
                        .doesNotThrowAnyException();
            }
        }

        @ParameterizedTest
        @EnumSource(
                value = AvatarSaleStatus.class,
                names = {"ON_SALE", "ENDED"})
        @DisplayName("한 번이라도 판매한 아이템은 무료(기본 제공·레벨 획득)에서 다이아 구매로 바꿀 수 없다 — 400 121106")
        void soldFreeCannotBecomePaid(AvatarSaleStatus status) {
            rejected(
                    () ->
                            AvatarPartRule.requireNotFreeToPaid(
                                    status, AvatarAcquireType.DEFAULT, AvatarAcquireType.PURCHASE),
                    AvatarError.FREE_TO_PAID);
            rejected(
                    () ->
                            AvatarPartRule.requireNotFreeToPaid(
                                    status, AvatarAcquireType.LEVEL, AvatarAcquireType.PURCHASE),
                    AvatarError.FREE_TO_PAID);
        }

        @ParameterizedTest
        @EnumSource(
                value = AvatarSaleStatus.class,
                names = {"ON_SALE", "ENDED"})
        @DisplayName("판매한 아이템도 무료끼리, 유료 → 무료, 유료 그대로는 바꿀 수 있다")
        void otherChangesAllowed(AvatarSaleStatus status) {
            assertThatCode(
                            () -> {
                                AvatarPartRule.requireNotFreeToPaid(
                                        status, AvatarAcquireType.DEFAULT, AvatarAcquireType.LEVEL);
                                AvatarPartRule.requireNotFreeToPaid(
                                        status, AvatarAcquireType.LEVEL, AvatarAcquireType.DEFAULT);
                                AvatarPartRule.requireNotFreeToPaid(
                                        status,
                                        AvatarAcquireType.PURCHASE,
                                        AvatarAcquireType.DEFAULT);
                                AvatarPartRule.requireNotFreeToPaid(
                                        status,
                                        AvatarAcquireType.PURCHASE,
                                        AvatarAcquireType.PURCHASE);
                            })
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("그림 목록")
    class Layers {

        @Test
        @DisplayName("빈 목록·네 장·부위의 두 자리를 모두 쓴 목록은 통과한다")
        void accepted() {
            assertThatCode(() -> AvatarPartRule.validateLayers(AvatarSlot.TOP, List.of()))
                    .doesNotThrowAnyException();
            assertThatCode(
                            () ->
                                    AvatarPartRule.validateLayers(
                                            AvatarSlot.TOP, fourLayers(AvatarLayerPosition.TOP)))
                    .doesNotThrowAnyException();
            assertThatCode(
                            () ->
                                    AvatarPartRule.validateLayers(
                                            AvatarSlot.BODY,
                                            List.of(
                                                    layer(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.BODY),
                                                    layer(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.BODY_DETAIL))))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("부위에 허용되지 않은 자리는 400 121109 — 허용된 자리를 알려 준다")
        void positionNotAllowed() {
            AvatarException e =
                    rejected(
                            () ->
                                    AvatarPartRule.validateLayers(
                                            AvatarSlot.HAIR,
                                            List.of(
                                                    layer(
                                                            AvatarGender.UNISEX,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAT))),
                            AvatarError.LAYER_POSITION_NOT_ALLOWED);

            assertThat(e.getMessageArgs()).containsExactly("HAT");
            assertThat(e.getDetail())
                    .containsEntry("layer_position", "HAT")
                    .containsEntry("allowed_positions", List.of("HAIR_BACK", "HAIR_FRONT"));
        }

        @Test
        @DisplayName("같은 (성별, 방향, 자리)가 두 장이면 400 121108 — 주소가 달라도 같다")
        void duplicate() {
            AvatarException e =
                    rejected(
                            () ->
                                    AvatarPartRule.validateLayers(
                                            AvatarSlot.TOP,
                                            List.of(
                                                    new AvatarPartLayerSpec(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.SIDE,
                                                            AvatarLayerPosition.TOP,
                                                            "one.png"),
                                                    new AvatarPartLayerSpec(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.SIDE,
                                                            AvatarLayerPosition.TOP,
                                                            "two.png"))),
                            AvatarError.LAYER_DUPLICATE);

            assertThat(e.getDetail())
                    .isEqualTo(
                            Map.of(
                                    "gender", "MALE",
                                    "direction", "SIDE",
                                    "layer_position", "TOP"));
        }

        @Test
        @DisplayName("같은 (방향, 자리)에 공용 그림과 남·녀 그림을 함께 두면 400 121110")
        void unisexConflict() {
            AvatarException e =
                    rejected(
                            () ->
                                    AvatarPartRule.validateLayers(
                                            AvatarSlot.HAT,
                                            List.of(
                                                    layer(
                                                            AvatarGender.FEMALE,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAT),
                                                    layer(
                                                            AvatarGender.UNISEX,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAT))),
                            AvatarError.LAYER_UNISEX_CONFLICT);

            assertThat(e.getDetail())
                    .isEqualTo(Map.of("direction", "FRONT", "layer_position", "HAT"));
        }

        @Test
        @DisplayName("공용 그림과 남·녀 그림이 방향이나 자리가 다르면 함께 둘 수 있다")
        void unisexWithDifferentDirectionOrPosition() {
            assertThatCode(
                            () ->
                                    AvatarPartRule.validateLayers(
                                            AvatarSlot.HAIR,
                                            List.of(
                                                    layer(
                                                            AvatarGender.UNISEX,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAIR_FRONT),
                                                    // 방향이 다르다
                                                    layer(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.SIDE,
                                                            AvatarLayerPosition.HAIR_FRONT),
                                                    // 자리가 다르다
                                                    layer(
                                                            AvatarGender.FEMALE,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAIR_BACK),
                                                    // 공용끼리는 방향이 달라 겹치지 않는다
                                                    layer(
                                                            AvatarGender.UNISEX,
                                                            AvatarDirection.SIDE,
                                                            AvatarLayerPosition.HAIR_BACK))))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("판매 상태 전환")
    class Transition {

        @Test
        @DisplayName("준비 중 → 판매 중, 판매 중 ↔ 판매 끝은 된다")
        void allowed() {
            assertThatCode(
                            () -> {
                                AvatarPartRule.requireTransition(
                                        AvatarSaleStatus.DRAFT, AvatarSaleStatus.ON_SALE);
                                AvatarPartRule.requireTransition(
                                        AvatarSaleStatus.ON_SALE, AvatarSaleStatus.ENDED);
                                AvatarPartRule.requireTransition(
                                        AvatarSaleStatus.ENDED, AvatarSaleStatus.ON_SALE);
                            })
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("준비 중으로 되돌리거나 준비 중에서 바로 판매 끝으로 가면 400 121111")
        void rejectedTransitions() {
            AvatarException e =
                    rejected(
                            () ->
                                    AvatarPartRule.requireTransition(
                                            AvatarSaleStatus.ON_SALE, AvatarSaleStatus.DRAFT),
                            AvatarError.INVALID_STATUS_TRANSITION);
            assertThat(e.getMessageArgs()).containsExactly("ON_SALE", "DRAFT");
            assertThat(e.getDetail()).isEqualTo(Map.of("from", "ON_SALE", "to", "DRAFT"));

            rejected(
                    () ->
                            AvatarPartRule.requireTransition(
                                    AvatarSaleStatus.ENDED, AvatarSaleStatus.DRAFT),
                    AvatarError.INVALID_STATUS_TRANSITION);
            rejected(
                    () ->
                            AvatarPartRule.requireTransition(
                                    AvatarSaleStatus.DRAFT, AvatarSaleStatus.ENDED),
                    AvatarError.INVALID_STATUS_TRANSITION);
        }
    }

    @Nested
    @DisplayName("판매 조건")
    class SaleRequirements {

        @Test
        @DisplayName("이름 두 개와 네 조합의 그림이 있으면 기본 제공 아이템은 다 갖춘 것이다")
        void ready() {
            assertThat(
                            AvatarPartRule.missingForSale(
                                    "밀짚모자",
                                    "Straw hat",
                                    AvatarAcquireType.DEFAULT,
                                    null,
                                    null,
                                    fourLayers(AvatarLayerPosition.HAT)))
                    .isEmpty();
        }

        @Test
        @DisplayName("공용 그림은 남·녀 양쪽 조합을 채운다")
        void unisexCoversBothGenders() {
            assertThat(
                            AvatarPartRule.missingForSale(
                                    "밀짚모자",
                                    "Straw hat",
                                    AvatarAcquireType.DEFAULT,
                                    null,
                                    null,
                                    List.of(
                                            layer(
                                                    AvatarGender.UNISEX,
                                                    AvatarDirection.FRONT,
                                                    AvatarLayerPosition.HAT),
                                            layer(
                                                    AvatarGender.UNISEX,
                                                    AvatarDirection.SIDE,
                                                    AvatarLayerPosition.HAT))))
                    .isEmpty();
        }

        @Test
        @DisplayName("자리가 둘인 부위는 조합마다 어느 자리든 한 장이면 된다")
        void anyPositionCounts() {
            assertThat(
                            AvatarPartRule.missingForSale(
                                    "단발",
                                    "Bob",
                                    AvatarAcquireType.DEFAULT,
                                    null,
                                    null,
                                    List.of(
                                            layer(
                                                    AvatarGender.MALE,
                                                    AvatarDirection.FRONT,
                                                    AvatarLayerPosition.HAIR_FRONT),
                                            layer(
                                                    AvatarGender.MALE,
                                                    AvatarDirection.SIDE,
                                                    AvatarLayerPosition.HAIR_BACK),
                                            layer(
                                                    AvatarGender.FEMALE,
                                                    AvatarDirection.FRONT,
                                                    AvatarLayerPosition.HAIR_BACK),
                                            layer(
                                                    AvatarGender.FEMALE,
                                                    AvatarDirection.SIDE,
                                                    AvatarLayerPosition.HAIR_FRONT))))
                    .isEmpty();
        }

        @Test
        @DisplayName("아무것도 없으면 이름과 네 조합이 모두 모자란다 — 순서는 이름 → 그림")
        void everythingMissing() {
            assertThat(
                            AvatarPartRule.missingForSale(
                                    " ", null, AvatarAcquireType.DEFAULT, null, null, List.of()))
                    .containsExactly(
                            AvatarSaleRequirement.NAME_KO,
                            AvatarSaleRequirement.NAME_EN,
                            AvatarSaleRequirement.LAYER_MALE_FRONT,
                            AvatarSaleRequirement.LAYER_MALE_SIDE,
                            AvatarSaleRequirement.LAYER_FEMALE_FRONT,
                            AvatarSaleRequirement.LAYER_FEMALE_SIDE);
            assertThat(
                            AvatarPartRule.missingForSale(
                                    null, "  ", AvatarAcquireType.DEFAULT, null, null, List.of()))
                    .contains(AvatarSaleRequirement.NAME_KO, AvatarSaleRequirement.NAME_EN);
        }

        @Test
        @DisplayName("한쪽 성별·한쪽 방향만 있으면 빠진 조합만 모자란다")
        void partialLayers() {
            assertThat(
                            AvatarPartRule.missingForSale(
                                    "밀짚모자",
                                    "Straw hat",
                                    AvatarAcquireType.DEFAULT,
                                    null,
                                    null,
                                    List.of(
                                            layer(
                                                    AvatarGender.MALE,
                                                    AvatarDirection.FRONT,
                                                    AvatarLayerPosition.HAT),
                                            layer(
                                                    AvatarGender.FEMALE,
                                                    AvatarDirection.SIDE,
                                                    AvatarLayerPosition.HAT))))
                    .containsExactly(
                            AvatarSaleRequirement.LAYER_MALE_SIDE,
                            AvatarSaleRequirement.LAYER_FEMALE_FRONT);
        }

        @Test
        @DisplayName("다이아 구매는 가격이 1 이상이어야 한다 — 비었거나 0 이면 모자란다")
        void purchaseNeedsPrice() {
            List<AvatarPartLayerSpec> layers = fourLayers(AvatarLayerPosition.TOP);

            assertThat(
                            AvatarPartRule.missingForSale(
                                    "셔츠", "Shirt", AvatarAcquireType.PURCHASE, null, null, layers))
                    .containsExactly(AvatarSaleRequirement.PRICE);
            assertThat(
                            AvatarPartRule.missingForSale(
                                    "셔츠", "Shirt", AvatarAcquireType.PURCHASE, 0, null, layers))
                    .containsExactly(AvatarSaleRequirement.PRICE);
            assertThat(
                            AvatarPartRule.missingForSale(
                                    "셔츠", "Shirt", AvatarAcquireType.PURCHASE, 1, null, layers))
                    .isEmpty();
        }

        @Test
        @DisplayName("레벨 획득은 획득 레벨이 있어야 한다 — 가격은 보지 않는다")
        void levelNeedsAcquireLevel() {
            List<AvatarPartLayerSpec> layers = fourLayers(AvatarLayerPosition.TOP);

            assertThat(
                            AvatarPartRule.missingForSale(
                                    "셔츠", "Shirt", AvatarAcquireType.LEVEL, null, null, layers))
                    .containsExactly(AvatarSaleRequirement.ACQUIRE_LEVEL);
            assertThat(
                            AvatarPartRule.missingForSale(
                                    "셔츠", "Shirt", AvatarAcquireType.LEVEL, null, 5, layers))
                    .isEmpty();
        }

        @Test
        @DisplayName("모자란 항목이 있으면 400 121112 — 항목 이름을 문구와 value.missing 에 싣는다")
        void requireReady() {
            assertThatCode(() -> AvatarPartRule.requireReadyForSale(List.of()))
                    .doesNotThrowAnyException();

            AvatarException e =
                    rejected(
                            () ->
                                    AvatarPartRule.requireReadyForSale(
                                            List.of(
                                                    AvatarSaleRequirement.NAME_EN,
                                                    AvatarSaleRequirement.LAYER_FEMALE_SIDE)),
                            AvatarError.NOT_READY_FOR_SALE);
            assertThat(e.getMessageArgs()).containsExactly("NAME_EN, LAYER_FEMALE_SIDE");
            assertThat(e.getDetail())
                    .isEqualTo(Map.of("missing", List.of("NAME_EN", "LAYER_FEMALE_SIDE")));
        }
    }
}
