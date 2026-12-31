package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.defaultPart;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.gendered;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.layer;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.only;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.part;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.unisex;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarOutfitRule.SlotChoice;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("AvatarOutfitRule — 유저의 아바타 규칙")
class AvatarOutfitRuleTest {

    private static final AvatarGender MALE = AvatarGender.MALE;
    private static final AvatarGender FEMALE = AvatarGender.FEMALE;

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

    /** 남·녀 모두 몸·상의·하의·머리카락의 기본 부위가 있는 가장 작은 구성 */
    private static List<AvatarPart> readyCatalog() {
        List<AvatarPart> catalog = new ArrayList<>();
        catalog.add(defaultPart(1, AvatarSlot.BODY, 0, gendered(AvatarLayerPosition.BODY)));
        catalog.add(defaultPart(2, AvatarSlot.HAIR, 0, unisex(AvatarLayerPosition.HAIR_FRONT)));
        catalog.add(defaultPart(3, AvatarSlot.TOP, 0, gendered(AvatarLayerPosition.TOP)));
        catalog.add(defaultPart(4, AvatarSlot.BOTTOM, 0, unisex(AvatarLayerPosition.BOTTOM)));
        return catalog;
    }

    @Nested
    @DisplayName("누가 가졌는가 · 그 성별의 그림이 있는가")
    class Ownership {

        @Test
        @DisplayName("기본 제공 부위는 판매 중·판매 끝이면 모든 유저가 가진 것이다 — 준비 중은 아니다")
        void defaultPartsAreOwnedByEveryone() {
            assertThat(
                            AvatarOutfitRule.ownedByEveryone(
                                    part(
                                            1,
                                            AvatarSlot.TOP,
                                            AvatarAcquireType.DEFAULT,
                                            AvatarSaleStatus.ON_SALE,
                                            0)))
                    .isTrue();
            assertThat(
                            AvatarOutfitRule.ownedByEveryone(
                                    part(
                                            1,
                                            AvatarSlot.TOP,
                                            AvatarAcquireType.DEFAULT,
                                            AvatarSaleStatus.ENDED,
                                            0)))
                    .isTrue();
            assertThat(
                            AvatarOutfitRule.ownedByEveryone(
                                    part(
                                            1,
                                            AvatarSlot.TOP,
                                            AvatarAcquireType.DEFAULT,
                                            AvatarSaleStatus.DRAFT,
                                            0)))
                    .isFalse();
        }

        @Test
        @DisplayName("레벨 획득·다이아 구매 부위는 판매 중이어도 보유 행이 있어야 한다")
        void otherPartsNeedOwnership() {
            assertThat(
                            AvatarOutfitRule.ownedByEveryone(
                                    part(
                                            1,
                                            AvatarSlot.TOP,
                                            AvatarAcquireType.LEVEL,
                                            AvatarSaleStatus.ON_SALE,
                                            0)))
                    .isFalse();
            assertThat(
                            AvatarOutfitRule.ownedByEveryone(
                                    part(
                                            1,
                                            AvatarSlot.TOP,
                                            AvatarAcquireType.PURCHASE,
                                            AvatarSaleStatus.ENDED,
                                            0)))
                    .isFalse();
        }

        @Test
        @DisplayName("그 성별의 그림 — 정면·옆모습 둘 다, 그 성별 또는 공용이 있어야 한다")
        void hasLayersFor() {
            AvatarPart both = defaultPart(1, AvatarSlot.TOP, 0, gendered(AvatarLayerPosition.TOP));
            AvatarPart shared = defaultPart(2, AvatarSlot.TOP, 0, unisex(AvatarLayerPosition.TOP));
            AvatarPart femaleOnly =
                    defaultPart(3, AvatarSlot.TOP, 0, only(FEMALE, AvatarLayerPosition.TOP));
            AvatarPart frontOnly =
                    defaultPart(
                            4,
                            AvatarSlot.TOP,
                            0,
                            layer(MALE, AvatarDirection.FRONT, AvatarLayerPosition.TOP),
                            layer(FEMALE, AvatarDirection.FRONT, AvatarLayerPosition.TOP));
            // 정면은 남, 옆모습은 공용 — 둘을 합쳐 남이 입을 수 있다
            AvatarPart mixed =
                    defaultPart(
                            5,
                            AvatarSlot.TOP,
                            0,
                            layer(MALE, AvatarDirection.FRONT, AvatarLayerPosition.TOP),
                            layer(
                                    AvatarGender.UNISEX,
                                    AvatarDirection.SIDE,
                                    AvatarLayerPosition.TOP));
            AvatarPart none = defaultPart(6, AvatarSlot.TOP, 0);

            assertThat(AvatarOutfitRule.hasLayersFor(both, MALE)).isTrue();
            assertThat(AvatarOutfitRule.hasLayersFor(both, FEMALE)).isTrue();
            assertThat(AvatarOutfitRule.hasLayersFor(shared, MALE)).isTrue();
            assertThat(AvatarOutfitRule.hasLayersFor(shared, FEMALE)).isTrue();
            assertThat(AvatarOutfitRule.hasLayersFor(femaleOnly, FEMALE)).isTrue();
            assertThat(AvatarOutfitRule.hasLayersFor(femaleOnly, MALE)).isFalse();
            assertThat(AvatarOutfitRule.hasLayersFor(frontOnly, MALE)).isFalse();
            assertThat(AvatarOutfitRule.hasLayersFor(mixed, MALE)).isTrue();
            assertThat(AvatarOutfitRule.hasLayersFor(mixed, FEMALE)).isFalse();
            assertThat(AvatarOutfitRule.hasLayersFor(none, MALE)).isFalse();
        }
    }

    @Nested
    @DisplayName("기본 구성 · 준비됐는가")
    class Defaults {

        @Test
        @DisplayName("슬롯마다 기본 제공 + 판매 중 부위 가운데 정렬 순서가 가장 작은 것(같으면 ID 가 작은 것) — 결과는 슬롯 순서")
        void picksSmallestSortOrder() {
            List<AvatarPart> catalog = readyCatalog();
            catalog.add(defaultPart(13, AvatarSlot.TOP, 0, gendered(AvatarLayerPosition.TOP)));
            catalog.add(defaultPart(9, AvatarSlot.BOTTOM, -1, unisex(AvatarLayerPosition.BOTTOM)));
            catalog.add(defaultPart(20, AvatarSlot.HAT, 5, unisex(AvatarLayerPosition.HAT)));

            Map<AvatarSlot, AvatarPart> defaults = AvatarOutfitRule.defaults(catalog, FEMALE);

            assertThat(defaults.keySet())
                    .containsExactly(
                            AvatarSlot.BODY,
                            AvatarSlot.HAIR,
                            AvatarSlot.TOP,
                            AvatarSlot.BOTTOM,
                            AvatarSlot.HAT);
            assertThat(defaults.get(AvatarSlot.TOP).getId()).isEqualTo(3L); // 같은 순서면 ID 3 < 13
            assertThat(defaults.get(AvatarSlot.BOTTOM).getId()).isEqualTo(9L); // 순서 -1 < 0
            assertThat(defaults.get(AvatarSlot.HAT).getId()).isEqualTo(20L);
        }

        @Test
        @DisplayName("후보가 아닌 것 — 판매 끝·준비 중, 기본 제공이 아닌 것, 그 성별의 그림이 없는 것")
        void excludesNonCandidates() {
            List<AvatarPart> catalog = new ArrayList<>();
            catalog.add(
                    part(
                            1,
                            AvatarSlot.TOP,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            0,
                            gendered(AvatarLayerPosition.TOP)));
            catalog.add(
                    part(
                            2,
                            AvatarSlot.TOP,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.DRAFT,
                            0,
                            gendered(AvatarLayerPosition.TOP)));
            catalog.add(
                    part(
                            3,
                            AvatarSlot.TOP,
                            AvatarAcquireType.PURCHASE,
                            AvatarSaleStatus.ON_SALE,
                            0,
                            gendered(AvatarLayerPosition.TOP)));
            catalog.add(
                    part(
                            4,
                            AvatarSlot.TOP,
                            AvatarAcquireType.LEVEL,
                            AvatarSaleStatus.ON_SALE,
                            0,
                            gendered(AvatarLayerPosition.TOP)));
            // 녀만 입을 수 있는 기본 부위 — 순서는 앞이지만 남의 기본 구성에는 못 든다
            catalog.add(defaultPart(5, AvatarSlot.TOP, 1, only(FEMALE, AvatarLayerPosition.TOP)));
            catalog.add(defaultPart(6, AvatarSlot.TOP, 2, gendered(AvatarLayerPosition.TOP)));

            assertThat(AvatarOutfitRule.defaults(catalog, FEMALE).get(AvatarSlot.TOP).getId())
                    .isEqualTo(5L);
            assertThat(AvatarOutfitRule.defaults(catalog, MALE).get(AvatarSlot.TOP).getId())
                    .isEqualTo(6L);
            assertThat(AvatarOutfitRule.defaults(List.of(), MALE)).isEmpty();
        }

        @Test
        @DisplayName("준비됐다 = 남·녀 각각 몸·상의·하의의 기본 부위가 있다 — 머리카락·신발·모자는 없어도 된다")
        void available() {
            List<AvatarPart> catalog = readyCatalog();
            assertThat(AvatarOutfitRule.available(catalog)).isTrue();

            catalog.removeIf(part -> part.getSlot() == AvatarSlot.HAIR);
            assertThat(AvatarOutfitRule.available(catalog)).isTrue();
        }

        @Test
        @DisplayName("준비되지 않았다 — 아무것도 없음 · 한 슬롯이 빠짐 · 한 성별의 그림만 있음 · 판매 끝뿐임")
        void notAvailable() {
            assertThat(AvatarOutfitRule.available(List.of())).isFalse();

            for (AvatarSlot missing : List.of(AvatarSlot.BODY, AvatarSlot.TOP, AvatarSlot.BOTTOM)) {
                List<AvatarPart> catalog = readyCatalog();
                catalog.removeIf(part -> part.getSlot() == missing);
                assertThat(AvatarOutfitRule.available(catalog)).as(missing.name()).isFalse();
            }

            // 상의가 녀 그림뿐 — 남의 기본 구성이 모자란다
            List<AvatarPart> femaleTopOnly = readyCatalog();
            femaleTopOnly.removeIf(part -> part.getSlot() == AvatarSlot.TOP);
            femaleTopOnly.add(
                    defaultPart(30, AvatarSlot.TOP, 0, only(FEMALE, AvatarLayerPosition.TOP)));
            assertThat(AvatarOutfitRule.available(femaleTopOnly)).isFalse();
            // 반대로 남 그림뿐
            List<AvatarPart> maleTopOnly = readyCatalog();
            maleTopOnly.removeIf(part -> part.getSlot() == AvatarSlot.TOP);
            maleTopOnly.add(
                    defaultPart(31, AvatarSlot.TOP, 0, only(MALE, AvatarLayerPosition.TOP)));
            assertThat(AvatarOutfitRule.available(maleTopOnly)).isFalse();

            // 몸이 판매 끝뿐 — 가진 사람은 입을 수 있지만 기본 구성은 아니다
            List<AvatarPart> endedBody = readyCatalog();
            endedBody.removeIf(part -> part.getSlot() == AvatarSlot.BODY);
            endedBody.add(
                    part(
                            32,
                            AvatarSlot.BODY,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            0,
                            gendered(AvatarLayerPosition.BODY)));
            assertThat(AvatarOutfitRule.available(endedBody)).isFalse();
        }
    }

    @Nested
    @DisplayName("고르지 않은 몸·머리카락 채우기 · 그릴 부위")
    class PartsToDraw {

        @Test
        @DisplayName("채울 부위 — 몸·머리카락만, 그 성별의 그림이 있는 기본 제공 부위 가운데 판매 중을 먼저 고른다")
        void fillsPreferOnSale() {
            List<AvatarPart> catalog = new ArrayList<>();
            // 판매 끝난 몸이 정렬 순서는 더 앞이지만 판매 중인 몸이 있으면 그것을 쓴다
            catalog.add(
                    part(
                            1,
                            AvatarSlot.BODY,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            -5,
                            unisex(AvatarLayerPosition.BODY)));
            catalog.add(defaultPart(2, AvatarSlot.BODY, 3, unisex(AvatarLayerPosition.BODY)));
            catalog.add(defaultPart(3, AvatarSlot.BODY, 7, unisex(AvatarLayerPosition.BODY)));
            catalog.add(defaultPart(5, AvatarSlot.HAIR, 0, unisex(AvatarLayerPosition.HAIR_FRONT)));
            // 신발·모자·상의·하의는 채우지 않는다
            catalog.add(defaultPart(7, AvatarSlot.SHOES, 0, unisex(AvatarLayerPosition.SHOES)));
            catalog.add(defaultPart(8, AvatarSlot.TOP, 0, unisex(AvatarLayerPosition.TOP)));

            Map<AvatarSlot, AvatarPart> fills = AvatarOutfitRule.fills(catalog, FEMALE);

            assertThat(fills.keySet()).containsExactly(AvatarSlot.BODY, AvatarSlot.HAIR);
            assertThat(fills.get(AvatarSlot.BODY).getId()).isEqualTo(2L);
            assertThat(fills.get(AvatarSlot.HAIR).getId()).isEqualTo(5L);
        }

        @Test
        @DisplayName("채울 부위 — 판매 중인 것이 없으면 판매 끝난 것에서 정렬 순서가 가장 작은 것(같으면 ID 가 작은 것)")
        void fillsFallBackToEnded() {
            List<AvatarPart> catalog = new ArrayList<>();
            catalog.add(
                    part(
                            11,
                            AvatarSlot.BODY,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            2,
                            unisex(AvatarLayerPosition.BODY)));
            catalog.add(
                    part(
                            12,
                            AvatarSlot.BODY,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            1,
                            unisex(AvatarLayerPosition.BODY)));
            catalog.add(
                    part(
                            13,
                            AvatarSlot.BODY,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            1,
                            unisex(AvatarLayerPosition.BODY)));
            // 판매 중인 몸은 녀 그림뿐 — 남에게는 후보가 아니라 판매 끝난 것으로 채운다
            catalog.add(
                    defaultPart(14, AvatarSlot.BODY, 0, only(FEMALE, AvatarLayerPosition.BODY)));

            assertThat(AvatarOutfitRule.fills(catalog, MALE).get(AvatarSlot.BODY).getId())
                    .isEqualTo(12L);
            assertThat(AvatarOutfitRule.fills(catalog, FEMALE).get(AvatarSlot.BODY).getId())
                    .isEqualTo(14L);
            // 새로 만들 때의 기본 구성은 판매 중만 본다 — 남의 기본 구성에는 몸이 없다
            assertThat(AvatarOutfitRule.defaults(catalog, MALE)).doesNotContainKey(AvatarSlot.BODY);
        }

        @Test
        @DisplayName("채울 부위가 아닌 것 — 준비 중, 기본 제공이 아닌 것, 그 성별의 그림이 없는 것. 없으면 그 슬롯은 비운다")
        void fillsExcludeNonCandidates() {
            List<AvatarPart> catalog = new ArrayList<>();
            catalog.add(
                    part(
                            21,
                            AvatarSlot.BODY,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.DRAFT,
                            0,
                            unisex(AvatarLayerPosition.BODY)));
            catalog.add(
                    part(
                            22,
                            AvatarSlot.BODY,
                            AvatarAcquireType.PURCHASE,
                            AvatarSaleStatus.ENDED,
                            0,
                            unisex(AvatarLayerPosition.BODY)));
            catalog.add(
                    part(
                            23,
                            AvatarSlot.HAIR,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            0,
                            only(FEMALE, AvatarLayerPosition.HAIR_FRONT)));

            assertThat(AvatarOutfitRule.fills(catalog, MALE)).isEmpty();
            assertThat(AvatarOutfitRule.fills(catalog, FEMALE).keySet())
                    .containsExactly(AvatarSlot.HAIR);
            assertThat(AvatarOutfitRule.fills(List.of(), MALE)).isEmpty();
        }

        @Test
        @DisplayName("그릴 부위 — 고르지 않은 몸·머리카락을 채운다. 결과는 슬롯 순서")
        void fillsBodyAndHair() {
            Map<AvatarSlot, AvatarPart> fills =
                    AvatarOutfitRule.fills(
                            List.of(
                                    defaultPart(
                                            1,
                                            AvatarSlot.BODY,
                                            0,
                                            unisex(AvatarLayerPosition.BODY)),
                                    defaultPart(
                                            2,
                                            AvatarSlot.HAIR,
                                            0,
                                            unisex(AvatarLayerPosition.HAIR_FRONT))),
                            FEMALE);
            Map<AvatarSlot, AvatarPart> saved = new EnumMap<>(AvatarSlot.class);
            saved.put(AvatarSlot.BOTTOM, defaultPart(4, AvatarSlot.BOTTOM, 0));
            saved.put(AvatarSlot.TOP, defaultPart(3, AvatarSlot.TOP, 0));

            assertThat(AvatarOutfitRule.partsToDraw(saved, fills))
                    .extracting(AvatarPart::getId)
                    .containsExactly(1L, 2L, 3L, 4L);
        }

        @Test
        @DisplayName("그릴 부위 — 고른 몸·머리카락이 있으면 그것을 그린다 · 채울 부위가 없는 슬롯은 그리지 않는다")
        void savedWinsAndMissingFillIsSkipped() {
            Map<AvatarSlot, AvatarPart> fills =
                    AvatarOutfitRule.fills(
                            List.of(
                                    defaultPart(
                                            1,
                                            AvatarSlot.BODY,
                                            0,
                                            unisex(AvatarLayerPosition.BODY))),
                            MALE);
            Map<AvatarSlot, AvatarPart> saved = new EnumMap<>(AvatarSlot.class);
            saved.put(AvatarSlot.BODY, defaultPart(11, AvatarSlot.BODY, 5));
            saved.put(AvatarSlot.TOP, defaultPart(3, AvatarSlot.TOP, 0));

            // 몸은 고른 11, 머리카락은 채울 부위가 없어 빠진다
            assertThat(AvatarOutfitRule.partsToDraw(saved, fills))
                    .extracting(AvatarPart::getId)
                    .containsExactly(11L, 3L);
            assertThat(AvatarOutfitRule.partsToDraw(Map.of(), Map.of())).isEmpty();
        }
    }

    @Nested
    @DisplayName("저장 검사")
    class Validate {

        private final List<AvatarPart> catalog = readyCatalog();

        Validate() {
            catalog.add(
                    part(
                            10,
                            AvatarSlot.SHOES,
                            AvatarAcquireType.PURCHASE,
                            AvatarSaleStatus.ON_SALE,
                            0,
                            unisex(AvatarLayerPosition.SHOES)));
            catalog.add(
                    part(
                            11,
                            AvatarSlot.HAT,
                            AvatarAcquireType.LEVEL,
                            AvatarSaleStatus.ENDED,
                            0,
                            unisex(AvatarLayerPosition.HAT)));
            catalog.add(
                    part(
                            12,
                            AvatarSlot.TOP,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            0,
                            gendered(AvatarLayerPosition.TOP)));
            catalog.add(
                    part(
                            13,
                            AvatarSlot.TOP,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.DRAFT,
                            0,
                            gendered(AvatarLayerPosition.TOP)));
            catalog.add(defaultPart(14, AvatarSlot.TOP, 9, only(FEMALE, AvatarLayerPosition.TOP)));
        }

        private Map<Long, AvatarPart> byId() {
            return catalog.stream()
                    .collect(Collectors.toMap(AvatarPart::getId, Function.identity()));
        }

        private Map<AvatarSlot, Long> validate(
                AvatarGender gender, Set<Long> owned, SlotChoice... choices) {
            return AvatarOutfitRule.validateOutfit(gender, List.of(choices), byId(), owned);
        }

        private static SlotChoice choice(AvatarSlot slot, long partId) {
            return new SlotChoice(slot, partId);
        }

        @Test
        @DisplayName("상의·하의만 골라도 된다 — 결과는 슬롯 순서")
        void minimal() {
            Map<AvatarSlot, Long> worn =
                    validate(
                            MALE,
                            Set.of(),
                            choice(AvatarSlot.BOTTOM, 4),
                            choice(AvatarSlot.TOP, 3));

            assertThat(worn)
                    .containsExactly(
                            Map.entry(AvatarSlot.TOP, 3L), Map.entry(AvatarSlot.BOTTOM, 4L));
        }

        @Test
        @DisplayName("몸·머리카락·신발·모자까지 — 가진 부위와 판매 끝인 기본 부위·가진 부위도 입을 수 있다")
        void full() {
            Map<AvatarSlot, Long> worn =
                    validate(
                            FEMALE,
                            Set.of(10L, 11L),
                            choice(AvatarSlot.BODY, 1),
                            choice(AvatarSlot.HAIR, 2),
                            choice(AvatarSlot.TOP, 12), // 판매 끝인 기본 부위
                            choice(AvatarSlot.BOTTOM, 4),
                            choice(AvatarSlot.SHOES, 10), // 구매해서 가진 부위
                            choice(AvatarSlot.HAT, 11)); // 판매가 끝났지만 가진 부위

            assertThat(worn.keySet())
                    .containsExactly(
                            AvatarSlot.BODY,
                            AvatarSlot.HAIR,
                            AvatarSlot.TOP,
                            AvatarSlot.BOTTOM,
                            AvatarSlot.SHOES,
                            AvatarSlot.HAT);
            assertThat(worn.get(AvatarSlot.TOP)).isEqualTo(12L);
        }

        @Test
        @DisplayName("같은 슬롯이 두 번이면 400 121143")
        void duplicateSlot() {
            AvatarException e =
                    rejected(
                            () ->
                                    validate(
                                            MALE,
                                            Set.of(),
                                            choice(AvatarSlot.TOP, 3),
                                            choice(AvatarSlot.BOTTOM, 4),
                                            choice(AvatarSlot.TOP, 12)),
                            AvatarError.ME_SLOT_DUPLICATE);

            assertThat(e.getStatus().value()).isEqualTo(400);
            assertThat(e.getMessageArgs()).containsExactly("TOP");
            assertThat(e.getDetail()).isEqualTo(Map.of("slot", "TOP"));
        }

        @Test
        @DisplayName("열리지 않은 슬롯은 400 121144")
        void slotNotOpen() {
            AvatarException e =
                    rejected(
                            () ->
                                    validate(
                                            MALE,
                                            Set.of(),
                                            choice(AvatarSlot.TOP, 3),
                                            choice(AvatarSlot.BOTTOM, 4),
                                            choice(AvatarSlot.GLASSES, 99)),
                            AvatarError.ME_SLOT_NOT_OPEN);

            assertThat(e.getDetail()).isEqualTo(Map.of("slot", "GLASSES"));
        }

        @Test
        @DisplayName("상의·하의가 빠지면 400 121145 — 빠진 슬롯을 싣는다")
        void requiredSlotMissing() {
            assertThat(
                            rejected(
                                            () ->
                                                    validate(
                                                            MALE,
                                                            Set.of(),
                                                            choice(AvatarSlot.TOP, 3)),
                                            AvatarError.ME_REQUIRED_SLOT_MISSING)
                                    .getDetail())
                    .isEqualTo(Map.of("missing_slots", List.of("BOTTOM")));
            assertThat(
                            rejected(
                                            () ->
                                                    validate(
                                                            MALE,
                                                            Set.of(),
                                                            choice(AvatarSlot.BOTTOM, 4),
                                                            choice(AvatarSlot.BODY, 1)),
                                            AvatarError.ME_REQUIRED_SLOT_MISSING)
                                    .getDetail())
                    .isEqualTo(Map.of("missing_slots", List.of("TOP")));
            assertThat(
                            rejected(
                                            () -> validate(MALE, Set.of()),
                                            AvatarError.ME_REQUIRED_SLOT_MISSING)
                                    .getDetail())
                    .isEqualTo(Map.of("missing_slots", List.of("TOP", "BOTTOM")));
        }

        @Test
        @DisplayName("없는 부위·준비 중 부위는 404 121146")
        void partNotFound() {
            AvatarException missing =
                    rejected(
                            () ->
                                    validate(
                                            MALE,
                                            Set.of(),
                                            choice(AvatarSlot.TOP, 999),
                                            choice(AvatarSlot.BOTTOM, 4)),
                            AvatarError.ME_PART_NOT_FOUND);
            assertThat(missing.getStatus().value()).isEqualTo(404);
            assertThat(missing.getDetail()).isEqualTo(Map.of("slot", "TOP", "part_id", 999L));

            // 준비 중 부위는 가졌다고 해도 입을 수 없다
            rejected(
                    () ->
                            validate(
                                    MALE,
                                    Set.of(13L),
                                    choice(AvatarSlot.TOP, 13),
                                    choice(AvatarSlot.BOTTOM, 4)),
                    AvatarError.ME_PART_NOT_FOUND);
        }

        @Test
        @DisplayName("부위가 그 슬롯용이 아니면 400 121147")
        void slotMismatch() {
            AvatarException e =
                    rejected(
                            () ->
                                    validate(
                                            MALE,
                                            Set.of(),
                                            choice(AvatarSlot.TOP, 4),
                                            choice(AvatarSlot.BOTTOM, 4)),
                            AvatarError.ME_PART_SLOT_MISMATCH);

            assertThat(e.getDetail())
                    .isEqualTo(Map.of("slot", "TOP", "part_id", 4L, "part_slot", "BOTTOM"));
        }

        @Test
        @DisplayName("가지지 않은 부위는 403 121148 — 기본 제공이 아니면 보유 행이 있어야 한다")
        void notOwned() {
            AvatarException e =
                    rejected(
                            () ->
                                    validate(
                                            MALE,
                                            Set.of(11L), // 모자는 가졌지만 신발은 아니다
                                            choice(AvatarSlot.TOP, 3),
                                            choice(AvatarSlot.BOTTOM, 4),
                                            choice(AvatarSlot.SHOES, 10)),
                            AvatarError.ME_PART_NOT_OWNED);

            assertThat(e.getStatus().value()).isEqualTo(403);
            assertThat(e.getDetail()).isEqualTo(Map.of("slot", "SHOES", "part_id", 10L));
        }

        @Test
        @DisplayName("그 성별의 그림이 없는 부위는 400 121149 — 같은 부위를 다른 성별은 입을 수 있다")
        void genderUnavailable() {
            AvatarException e =
                    rejected(
                            () ->
                                    validate(
                                            MALE,
                                            Set.of(),
                                            choice(AvatarSlot.TOP, 14),
                                            choice(AvatarSlot.BOTTOM, 4)),
                            AvatarError.ME_PART_GENDER_UNAVAILABLE);
            assertThat(e.getDetail())
                    .isEqualTo(Map.of("slot", "TOP", "part_id", 14L, "gender", "MALE"));

            assertThat(
                            validate(
                                    FEMALE,
                                    Set.of(),
                                    choice(AvatarSlot.TOP, 14),
                                    choice(AvatarSlot.BOTTOM, 4)))
                    .containsEntry(AvatarSlot.TOP, 14L);
        }
    }

    @Nested
    @DisplayName("성별")
    class Gender {

        @Test
        @DisplayName("MALE·FEMALE 만 받는다")
        void accepted() {
            assertThat(AvatarOutfitRule.parseGender("MALE")).isEqualTo(MALE);
            assertThat(AvatarOutfitRule.parseGender("FEMALE")).isEqualTo(FEMALE);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", " ", "UNISEX", "male", "Female", "OTHER"})
        @DisplayName("없거나 모르는 값이면 400 121141 — 그림에만 쓰는 UNISEX 도 유저의 성별이 아니다")
        void rejectedValues(String raw) {
            AvatarException e =
                    rejected(
                            () -> AvatarOutfitRule.parseGender(raw), AvatarError.ME_GENDER_INVALID);

            Map<String, Object> expected = new HashMap<>();
            expected.put("gender", raw);
            assertThat(e.getDetail()).isEqualTo(expected);
        }
    }
}
