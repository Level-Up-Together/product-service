package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.concat;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.defaultPart;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.gendered;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.only;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.part;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.unisex;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.url;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCanvasResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarRenderLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSkinColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRef;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearableLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearablePartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.MyAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.PublicAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarFixtures;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserAvatarReader — 유저의 아바타를 읽어 응답으로 조립")
class UserAvatarReaderTest {

    private static final String USER = "user-1";
    private static final AvatarGender MALE = AvatarGender.MALE;
    private static final AvatarGender FEMALE = AvatarGender.FEMALE;
    private static final AvatarGender UNISEX = AvatarGender.UNISEX;
    private static final AvatarDirection FRONT = AvatarDirection.FRONT;
    private static final AvatarDirection SIDE = AvatarDirection.SIDE;

    @Mock private UserAvatarRepository userAvatarRepository;
    @Mock private UserAvatarPartRepository userAvatarPartRepository;
    @Mock private AvatarPartRepository partRepository;
    @Mock private AvatarPaletteRepository paletteRepository;
    private UserAvatarReader reader;

    /** 저장소의 부위 — findWearableWithLayers 가 "기본 제공(준비 중 제외) + 요청한 ID" 를 그대로 흉내 낸다 */
    private final List<AvatarPart> stored = new ArrayList<>();

    private final List<AvatarPalette> skinColors = new ArrayList<>();

    @BeforeEach
    void setUp() {
        reader =
                new UserAvatarReader(
                        userAvatarRepository,
                        userAvatarPartRepository,
                        partRepository,
                        paletteRepository,
                        new AvatarPartProperties());
        lenient()
                .when(partRepository.findWearableWithLayers(anyCollection()))
                .thenAnswer(
                        invocation -> {
                            Collection<Long> ids = invocation.getArgument(0);
                            return stored.stream()
                                    .filter(
                                            p ->
                                                    AvatarOutfitRule.ownedByEveryone(p)
                                                            || ids.contains(p.getId()))
                                    .toList();
                        });
        lenient()
                .when(
                        paletteRepository.findByPaletteTypeOrderBySortOrderAscIdAsc(
                                AvatarPaletteType.SKIN))
                .thenAnswer(invocation -> List.copyOf(skinColors));
        lenient()
                .when(paletteRepository.findById(anyLong()))
                .thenAnswer(
                        invocation ->
                                skinColors.stream()
                                        .filter(c -> c.getId().equals(invocation.getArgument(0)))
                                        .findFirst());
    }

    private AvatarPalette color(long id, AvatarPaletteType type, String hex, int order) {
        AvatarPalette palette = new AvatarPalette(type, hex, order);
        TestReflectionUtils.setId(palette, id);
        skinColors.add(palette);
        return palette;
    }

    /** 남·녀 모두 몸·머리카락·상의·하의의 기본 부위가 있다 */
    private void seedDefaults() {
        stored.add(
                defaultPart(
                        1,
                        AvatarSlot.BODY,
                        0,
                        concat(
                                gendered(AvatarLayerPosition.BODY),
                                unisex(AvatarLayerPosition.BODY_DETAIL))));
        stored.add(defaultPart(2, AvatarSlot.HAIR, 0, unisex(AvatarLayerPosition.HAIR_FRONT)));
        stored.add(defaultPart(3, AvatarSlot.TOP, 0, gendered(AvatarLayerPosition.TOP)));
        stored.add(defaultPart(4, AvatarSlot.BOTTOM, 0, unisex(AvatarLayerPosition.BOTTOM)));
    }

    private static Map<AvatarSlot, Long> worn(Object... slotsAndParts) {
        Map<AvatarSlot, Long> worn = new EnumMap<>(AvatarSlot.class);
        for (int i = 0; i < slotsAndParts.length; i += 2) {
            worn.put((AvatarSlot) slotsAndParts[i], (Long) slotsAndParts[i + 1]);
        }
        return worn;
    }

    @Nested
    @DisplayName("내 아바타")
    class Mine {

        @Test
        @DisplayName("아무것도 등록되지 않았다 — 준비 안 됨·만들지 않음. 키마다 빈 값이 들어 있다")
        void nothingRegistered() {
            when(userAvatarRepository.findWithSlots(USER)).thenReturn(Optional.empty());

            MyAvatarResponse response = reader.readMine(USER, "ko");

            assertThat(response.available()).isFalse();
            assertThat(response.configured()).isFalse();
            assertThat(response.gender()).isNull();
            assertThat(response.skinColor()).isNull();
            assertThat(response.version()).isZero();
            assertThat(response.slots()).isEmpty();
            assertThat(response.render()).isNull();
            assertThat(response.canvas()).isEqualTo(new AvatarCanvasResponse(391, 300));
            assertThat(response.parts()).isEmpty();
            assertThat(response.defaults())
                    .containsExactly(Map.entry(MALE, List.of()), Map.entry(FEMALE, List.of()));
            assertThat(response.palettes())
                    .containsExactly(Map.entry(AvatarPaletteType.SKIN, List.of()));
            // 찾을 부위 ID 가 없어도 빈 IN 을 보내지 않는다
            verify(partRepository).findWearableWithLayers(List.of(UserAvatarReader.NO_PART_ID));
        }

        @Test
        @DisplayName("만들기 전 — 준비됨. 입을 수 있는 부위·성별별 기본 구성·고를 수 있는 색을 싣는다")
        void beforeFirstSave() {
            seedDefaults();
            color(1, AvatarPaletteType.SKIN, "#f6d7c3", 0);
            color(3, AvatarPaletteType.SKIN, "#e8b796", 1);
            when(userAvatarRepository.findWithSlots(USER)).thenReturn(Optional.empty());

            MyAvatarResponse response = reader.readMine(USER, "ko");

            assertThat(response.available()).isTrue();
            assertThat(response.configured()).isFalse();
            assertThat(response.render()).isNull();
            assertThat(response.parts())
                    .extracting(AvatarWearablePartResponse::id)
                    .containsExactly(1L, 2L, 3L, 4L);
            List<AvatarSlotRef> expectedDefaults =
                    List.of(
                            new AvatarSlotRef(AvatarSlot.BODY, 1L),
                            new AvatarSlotRef(AvatarSlot.HAIR, 2L),
                            new AvatarSlotRef(AvatarSlot.TOP, 3L),
                            new AvatarSlotRef(AvatarSlot.BOTTOM, 4L));
            assertThat(response.defaults())
                    .containsExactly(
                            Map.entry(MALE, expectedDefaults), Map.entry(FEMALE, expectedDefaults));
            assertThat(response.palettes())
                    .containsExactly(
                            Map.entry(
                                    AvatarPaletteType.SKIN,
                                    List.of(
                                            new AvatarSkinColorResponse(1L, "#f6d7c3"),
                                            new AvatarSkinColorResponse(3L, "#e8b796"))));
        }

        @Test
        @DisplayName("빈 행(version 0)만 있는 유저는 만들지 않은 유저다")
        void blankRowIsNotConfigured() {
            seedDefaults();
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(Optional.of(UserAvatarFixtures.blank(USER, FEMALE)));

            MyAvatarResponse response = reader.readMine(USER, "ko");

            assertThat(response.configured()).isFalse();
            assertThat(response.gender()).isNull();
            assertThat(response.version()).isZero();
            assertThat(response.slots()).isEmpty();
            assertThat(response.render()).isNull();
        }

        @Test
        @DisplayName("만든 뒤 — 저장한 그대로의 slots 와, 고르지 않은 몸·머리카락을 기본 부위로 채운 render")
        void afterSave() {
            seedDefaults();
            color(3, AvatarPaletteType.SKIN, "#e8b796", 0);
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            FEMALE,
                                            3L,
                                            4,
                                            worn(AvatarSlot.BOTTOM, 4L, AvatarSlot.TOP, 3L))));

            MyAvatarResponse response = reader.readMine(USER, "ko");

            assertThat(response.configured()).isTrue();
            assertThat(response.gender()).isEqualTo(FEMALE);
            assertThat(response.skinColor()).isEqualTo(new AvatarSkinColorResponse(3L, "#e8b796"));
            assertThat(response.version()).isEqualTo(4);
            // 저장한 그대로 — 채운 몸·머리카락은 slots 에 없다
            assertThat(response.slots())
                    .containsExactly(
                            new AvatarSlotRef(AvatarSlot.TOP, 3L),
                            new AvatarSlotRef(AvatarSlot.BOTTOM, 4L));
            assertThat(response.render().front())
                    .extracting(AvatarRenderLayerResponse::imageUrl)
                    .containsExactly(
                            url(1, FEMALE, FRONT, AvatarLayerPosition.BODY),
                            url(1, UNISEX, FRONT, AvatarLayerPosition.BODY_DETAIL),
                            url(4, UNISEX, FRONT, AvatarLayerPosition.BOTTOM),
                            url(3, FEMALE, FRONT, AvatarLayerPosition.TOP),
                            url(2, UNISEX, FRONT, AvatarLayerPosition.HAIR_FRONT));
            assertThat(response.render().front())
                    .extracting(AvatarRenderLayerResponse::tint)
                    .containsExactly(AvatarLayerTint.SKIN, null, null, null, null);
            assertThat(response.render().side())
                    .extracting(AvatarRenderLayerResponse::imageUrl)
                    .containsExactly(
                            url(1, FEMALE, SIDE, AvatarLayerPosition.BODY),
                            url(1, UNISEX, SIDE, AvatarLayerPosition.BODY_DETAIL),
                            url(4, UNISEX, SIDE, AvatarLayerPosition.BOTTOM),
                            url(3, FEMALE, SIDE, AvatarLayerPosition.TOP),
                            url(2, UNISEX, SIDE, AvatarLayerPosition.HAIR_FRONT));
        }

        @Test
        @DisplayName("기본 구성이 준비되지 않았어도(available false) 저장된 상태는 그대로 준다 — 몸은 판매 끝난 기본 부위로 채운다")
        void savedStateEvenWhenNotAvailable() {
            seedDefaults();
            stored.removeIf(p -> p.getSlot() == AvatarSlot.BODY);
            stored.add(
                    part(
                            31,
                            AvatarSlot.BODY,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            0,
                            gendered(AvatarLayerPosition.BODY)));
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            FEMALE,
                                            null,
                                            2,
                                            worn(AvatarSlot.TOP, 3L, AvatarSlot.BOTTOM, 4L))));

            MyAvatarResponse response = reader.readMine(USER, "ko");

            assertThat(response.available()).isFalse();
            assertThat(response.configured()).isTrue();
            assertThat(response.version()).isEqualTo(2);
            assertThat(response.slots()).hasSize(2);
            assertThat(response.render().front())
                    .extracting(AvatarRenderLayerResponse::partId)
                    .containsExactly(31L, 4L, 3L, 2L);
            // 새로 만들 때의 기본 구성에는 판매 끝난 몸이 없다
            assertThat(response.defaults().get(FEMALE))
                    .extracting(AvatarSlotRef::slot)
                    .containsExactly(AvatarSlot.HAIR, AvatarSlot.TOP, AvatarSlot.BOTTOM);
        }

        @Test
        @DisplayName("입을 수 있는 부위 = 기본 제공(판매 중·판매 끝) + 내가 가진 부위 — 부위 → 정렬 순서 → ID 순, 준비 중과 남의 것은 없다")
        void wearableParts() {
            seedDefaults();
            stored.add(
                    part(
                            12,
                            AvatarSlot.TOP,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            -1,
                            gendered(AvatarLayerPosition.TOP)));
            stored.add(
                    part(
                            13,
                            AvatarSlot.TOP,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.DRAFT,
                            0,
                            gendered(AvatarLayerPosition.TOP)));
            stored.add(
                    part(
                            17,
                            AvatarSlot.SHOES,
                            AvatarAcquireType.PURCHASE,
                            AvatarSaleStatus.ENDED,
                            0,
                            unisex(AvatarLayerPosition.SHOES)));
            stored.add(
                    part(
                            18,
                            AvatarSlot.SHOES,
                            AvatarAcquireType.PURCHASE,
                            AvatarSaleStatus.ON_SALE,
                            0,
                            unisex(AvatarLayerPosition.SHOES)));
            stored.add(
                    part(
                            20,
                            AvatarSlot.HAT,
                            AvatarAcquireType.LEVEL,
                            AvatarSaleStatus.ON_SALE,
                            0,
                            unisex(AvatarLayerPosition.HAT)));
            when(userAvatarRepository.findWithSlots(USER)).thenReturn(Optional.empty());
            when(userAvatarPartRepository.findPartIdsByUserId(USER)).thenReturn(List.of(17L, 20L));

            MyAvatarResponse response = reader.readMine(USER, "ko");

            // 12 = 판매 끝인 기본 부위(순서 -1 이라 상의 중 맨 앞), 17·20 = 가진 부위, 13(준비 중)·18(가지지 않음)은 없다
            assertThat(response.parts())
                    .extracting(AvatarWearablePartResponse::id)
                    .containsExactly(1L, 2L, 12L, 3L, 4L, 17L, 20L);
            // 판매 끝인 부위는 기본 구성에 들지 않는다
            assertThat(response.defaults().get(MALE))
                    .contains(new AvatarSlotRef(AvatarSlot.TOP, 3L));
            ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
            verify(partRepository).findWearableWithLayers(ids.capture());
            assertThat(ids.getValue()).containsExactlyInAnyOrder(17L, 20L);

            AvatarWearablePartResponse body = response.parts().get(0);
            assertThat(body.slot()).isEqualTo(AvatarSlot.BODY);
            assertThat(body.acquireType()).isEqualTo(AvatarAcquireType.DEFAULT);
            assertThat(body.saleStatus()).isEqualTo(AvatarSaleStatus.ON_SALE);
            assertThat(body.sortOrder()).isZero();
            // 그림은 겹치는 순서 → 방향 → 성별
            assertThat(body.layers())
                    .extracting(l -> l.layerPosition() + "/" + l.direction() + "/" + l.gender())
                    .containsExactly(
                            "BODY/FRONT/MALE",
                            "BODY/FRONT/FEMALE",
                            "BODY/SIDE/MALE",
                            "BODY/SIDE/FEMALE",
                            "BODY_DETAIL/FRONT/UNISEX",
                            "BODY_DETAIL/SIDE/UNISEX");
            AvatarWearableLayerResponse first = body.layers().get(0);
            assertThat(first.zOrder()).isEqualTo(30);
            assertThat(first.tint()).isEqualTo(AvatarLayerTint.SKIN);
            assertThat(first.imageUrl()).isEqualTo(url(1, MALE, FRONT, AvatarLayerPosition.BODY));
            assertThat(body.layers().get(4).tint()).isNull();
        }

        @Test
        @DisplayName("부위 이름은 요청 언어의 이름 — 그 언어 이름이 없거나 언어를 모르면 한국어")
        void localizedNames() {
            seedDefaults();
            AvatarPart koreanOnly =
                    defaultPart(9, AvatarSlot.HAT, 0, unisex(AvatarLayerPosition.HAT));
            koreanOnly.changeTexts(
                    new AvatarPart.AvatarPartTexts(
                            "밀짚모자", null, null, null, null, null, null, null, null, null));
            stored.add(koreanOnly);
            when(userAvatarRepository.findWithSlots(USER)).thenReturn(Optional.empty());

            assertThat(reader.readMine(USER, "ko").parts().get(0).name()).isEqualTo("부위1");
            assertThat(reader.readMine(USER, "en-US,en;q=0.9").parts().get(0).name())
                    .isEqualTo("Part 1");
            assertThat(reader.readMine(USER, "ja").parts().get(0).name()).isEqualTo("パーツ1");
            assertThat(reader.readMine(USER, "ar").parts().get(0).name()).isEqualTo("جزء 1");
            assertThat(reader.readMine(USER, "zh").parts().get(0).name()).isEqualTo("部件1");
            assertThat(reader.readMine(USER, null).parts().get(0).name()).isEqualTo("부위1");
            // 영어 이름이 없는 부위는 한국어 이름으로
            assertThat(reader.readMine(USER, "en").parts())
                    .filteredOn(p -> p.id() == 9L)
                    .extracting(AvatarWearablePartResponse::name)
                    .containsExactly("밀짚모자");
        }

        @Test
        @DisplayName("피부색을 고르지 않았거나 고른 색이 색 목록에서 빠졌으면 색 목록의 첫 색으로 채운다 — 색 목록이 비었으면 null")
        void skinColorFallsBackToFirstColor() {
            seedDefaults();
            when(userAvatarRepository.findWithSlots(USER))
                    .thenAnswer(
                            invocation ->
                                    Optional.of(
                                            UserAvatarFixtures.saved(
                                                    USER,
                                                    MALE,
                                                    null,
                                                    1,
                                                    worn(
                                                            AvatarSlot.TOP,
                                                            3L,
                                                            AvatarSlot.BOTTOM,
                                                            4L))));

            // 색 목록이 비었다 — 입힐 색이 없다
            assertThat(reader.readMine(USER, "ko").skinColor()).isNull();

            color(1, AvatarPaletteType.SKIN, "#f6d7c3", 0);
            color(3, AvatarPaletteType.SKIN, "#e8b796", 1);
            // 고르지 않고 저장한 아바타 — 첫 색
            assertThat(reader.readMine(USER, "ko").skinColor())
                    .isEqualTo(new AvatarSkinColorResponse(1L, "#f6d7c3"));

            // 고른 색(99)이 색 목록에서 빠졌다 — 첫 색
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            99L,
                                            1,
                                            worn(AvatarSlot.TOP, 3L, AvatarSlot.BOTTOM, 4L))));
            assertThat(reader.readMine(USER, "ko").skinColor())
                    .isEqualTo(new AvatarSkinColorResponse(1L, "#f6d7c3"));
        }

        @Test
        @DisplayName("아바타를 만들지 않은 사람의 skin_color 는 색 목록이 있어도 null 이다")
        void notConfiguredHasNoSkinColor() {
            seedDefaults();
            color(1, AvatarPaletteType.SKIN, "#f6d7c3", 0);
            when(userAvatarRepository.findWithSlots(USER)).thenReturn(Optional.empty());

            assertThat(reader.readMine(USER, "ko").skinColor()).isNull();
        }

        @Test
        @DisplayName("입고 있지만 이제는 가진 것이 아닌 부위 — 그리기는 하지만 입을 수 있는 부위 목록에는 없다")
        void wornButNoLongerOwned() {
            seedDefaults();
            stored.add(
                    part(
                            18,
                            AvatarSlot.SHOES,
                            AvatarAcquireType.PURCHASE,
                            AvatarSaleStatus.ON_SALE,
                            0,
                            unisex(AvatarLayerPosition.SHOES)));
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            null,
                                            2,
                                            worn(
                                                    AvatarSlot.TOP, 3L,
                                                    AvatarSlot.BOTTOM, 4L,
                                                    AvatarSlot.SHOES, 18L,
                                                    // 저장소에서 사라진 부위는 그리지 않는다
                                                    AvatarSlot.HAT, 404L))));

            MyAvatarResponse response = reader.readMine(USER, "ko");

            assertThat(response.slots())
                    .extracting(AvatarSlotRef::partId)
                    .containsExactly(3L, 4L, 18L, 404L);
            assertThat(response.render().front())
                    .extracting(AvatarRenderLayerResponse::partId)
                    .contains(18L)
                    .doesNotContain(404L);
            assertThat(response.parts())
                    .extracting(AvatarWearablePartResponse::id)
                    .doesNotContain(18L, 404L);
        }

        @Test
        @DisplayName("몸·머리카락을 골랐으면 고른 것을 그린다 — 기본 부위로 바꾸지 않는다")
        void savedBodyAndHair() {
            seedDefaults();
            stored.add(defaultPart(21, AvatarSlot.BODY, 5, gendered(AvatarLayerPosition.BODY)));
            stored.add(
                    defaultPart(22, AvatarSlot.HAIR, 5, only(MALE, AvatarLayerPosition.HAIR_BACK)));
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            null,
                                            1,
                                            worn(
                                                    AvatarSlot.BODY, 21L,
                                                    AvatarSlot.HAIR, 22L,
                                                    AvatarSlot.TOP, 3L,
                                                    AvatarSlot.BOTTOM, 4L))));

            assertThat(reader.readMine(USER, "ko").render().front())
                    .extracting(AvatarRenderLayerResponse::partId)
                    .containsExactly(22L, 21L, 4L, 3L);
        }
    }

    @Nested
    @DisplayName("남의 아바타")
    class Public {

        @Test
        @DisplayName("만든 유저 — 성별·피부색·버전과 그릴 그림만. 쿼리는 아바타 1번, 부위+그림 1번, 색 1번")
        void configured() {
            seedDefaults();
            color(3, AvatarPaletteType.SKIN, "#e8b796", 0);
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            3L,
                                            7,
                                            worn(AvatarSlot.TOP, 3L, AvatarSlot.BOTTOM, 4L))));

            PublicAvatarResponse response = reader.readPublic(USER);

            assertThat(response.configured()).isTrue();
            assertThat(response.gender()).isEqualTo(MALE);
            assertThat(response.skinColor()).isEqualTo(new AvatarSkinColorResponse(3L, "#e8b796"));
            assertThat(response.version()).isEqualTo(7);
            assertThat(response.canvas()).isEqualTo(new AvatarCanvasResponse(391, 300));
            assertThat(response.render().front())
                    .extracting(AvatarRenderLayerResponse::imageUrl)
                    .containsExactly(
                            url(1, MALE, FRONT, AvatarLayerPosition.BODY),
                            url(1, UNISEX, FRONT, AvatarLayerPosition.BODY_DETAIL),
                            url(4, UNISEX, FRONT, AvatarLayerPosition.BOTTOM),
                            url(3, MALE, FRONT, AvatarLayerPosition.TOP),
                            url(2, UNISEX, FRONT, AvatarLayerPosition.HAIR_FRONT));
            assertThat(response.render().side()).hasSize(5);
            verify(userAvatarRepository).findWithSlots(USER);
            verify(partRepository).findWearableWithLayers(Set.of(3L, 4L));
            verify(paletteRepository).findById(3L);
            // 가진 부위·색 목록은 읽지 않는다 — 고른 색을 찾았으면 첫 색도 읽지 않는다
            verifyNoInteractions(userAvatarPartRepository);
            verify(paletteRepository, never())
                    .findByPaletteTypeOrderBySortOrderAscIdAsc(AvatarPaletteType.SKIN);
            verify(paletteRepository, never())
                    .findFirstByPaletteTypeOrderBySortOrderAscIdAsc(AvatarPaletteType.SKIN);
        }

        @Test
        @DisplayName("피부색을 고르지 않았거나 고른 색이 없으면(색 목록에서 빠짐·피부색이 아님) 색 목록의 첫 색으로 채운다 — 색 목록이 비었으면 null")
        void skinColorFallsBackToFirstColor() {
            seedDefaults();
            AvatarPalette hair = color(5, AvatarPaletteType.HAIR, "#222222", 0);
            AvatarPalette first = new AvatarPalette(AvatarPaletteType.SKIN, "#f6d7c3", 0);
            TestReflectionUtils.setId(first, 1L);
            when(paletteRepository.findFirstByPaletteTypeOrderBySortOrderAscIdAsc(
                            AvatarPaletteType.SKIN))
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.of(first));
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            null,
                                            1,
                                            worn(AvatarSlot.TOP, 3L, AvatarSlot.BOTTOM, 4L))))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            null,
                                            1,
                                            worn(AvatarSlot.TOP, 3L, AvatarSlot.BOTTOM, 4L))))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            99L,
                                            1,
                                            worn(AvatarSlot.TOP, 3L, AvatarSlot.BOTTOM, 4L))))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            hair.getId(),
                                            1,
                                            worn(AvatarSlot.TOP, 3L, AvatarSlot.BOTTOM, 4L))));

            // 고르지 않았고 색 목록도 비었다
            assertThat(reader.readPublic(USER).skinColor()).isNull();
            // 고르지 않았으면 고른 색을 찾지 않고 바로 첫 색을 읽는다
            verify(paletteRepository, never()).findById(anyLong());
            assertThat(reader.readPublic(USER).skinColor())
                    .isEqualTo(new AvatarSkinColorResponse(1L, "#f6d7c3"));
            // 색 목록에서 빠진 색 · 피부색이 아닌 색
            assertThat(reader.readPublic(USER).skinColor())
                    .isEqualTo(new AvatarSkinColorResponse(1L, "#f6d7c3"));
            assertThat(reader.readPublic(USER).skinColor())
                    .isEqualTo(new AvatarSkinColorResponse(1L, "#f6d7c3"));
        }

        @Test
        @DisplayName("아바타 행이 없는 유저(없는 유저 포함)·빈 행뿐인 유저는 configured: false — 부위를 읽지도 않는다")
        void notConfigured() {
            when(userAvatarRepository.findWithSlots("nobody")).thenReturn(Optional.empty());
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(Optional.of(UserAvatarFixtures.blank(USER, MALE)));

            for (String userId : List.of("nobody", USER)) {
                PublicAvatarResponse response = reader.readPublic(userId);

                assertThat(response.configured()).isFalse();
                assertThat(response.gender()).isNull();
                assertThat(response.skinColor()).isNull();
                assertThat(response.version()).isZero();
                assertThat(response.render()).isNull();
                assertThat(response.canvas()).isEqualTo(new AvatarCanvasResponse(391, 300));
            }
            verifyNoInteractions(partRepository, paletteRepository);
            assertThat(reader.notConfigured()).isEqualTo(reader.readPublic("nobody"));
        }

        @Test
        @DisplayName("기본 구성이 준비되지 않았어도 저장된 아바타는 그려 준다 — 몸은 판매 끝난 기본 부위로 채운다")
        void drawnEvenWhenNotAvailable() {
            seedDefaults();
            // 판매 중인 기본 몸이 없다(= 새로 만들 수 없다). 판매 끝난 기본 몸만 남았다
            stored.removeIf(p -> p.getSlot() == AvatarSlot.BODY);
            stored.add(
                    part(
                            31,
                            AvatarSlot.BODY,
                            AvatarAcquireType.DEFAULT,
                            AvatarSaleStatus.ENDED,
                            0,
                            gendered(AvatarLayerPosition.BODY)));
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            null,
                                            3,
                                            worn(AvatarSlot.TOP, 3L, AvatarSlot.BOTTOM, 4L))));

            PublicAvatarResponse response = reader.readPublic(USER);

            assertThat(response.configured()).isTrue();
            assertThat(response.version()).isEqualTo(3);
            assertThat(response.render().front())
                    .extracting(AvatarRenderLayerResponse::partId)
                    .containsExactly(31L, 4L, 3L, 2L);
        }

        @Test
        @DisplayName("채울 기본 부위가 아예 없으면 그 슬롯만 빼고 그린다")
        void drawnWithoutBody() {
            seedDefaults();
            stored.removeIf(p -> p.getSlot() == AvatarSlot.BODY || p.getSlot() == AvatarSlot.HAIR);
            when(userAvatarRepository.findWithSlots(USER))
                    .thenReturn(
                            Optional.of(
                                    UserAvatarFixtures.saved(
                                            USER,
                                            MALE,
                                            null,
                                            3,
                                            worn(AvatarSlot.TOP, 3L, AvatarSlot.BOTTOM, 4L))));

            PublicAvatarResponse response = reader.readPublic(USER);

            assertThat(response.configured()).isTrue();
            assertThat(response.render().front())
                    .extracting(AvatarRenderLayerResponse::partId)
                    .containsExactly(4L, 3L);
        }

        @Test
        @DisplayName("설정으로 캔버스 크기를 바꾸면 응답의 canvas 도 그 값이다")
        void canvasFromProperties() {
            AvatarPartProperties properties = new AvatarPartProperties();
            properties.setCanvasWidth(512);
            properties.setCanvasHeight(400);
            UserAvatarReader custom =
                    new UserAvatarReader(
                            userAvatarRepository,
                            userAvatarPartRepository,
                            partRepository,
                            paletteRepository,
                            properties);

            assertThat(custom.notConfigured().canvas())
                    .isEqualTo(new AvatarCanvasResponse(512, 400));
        }
    }
}
