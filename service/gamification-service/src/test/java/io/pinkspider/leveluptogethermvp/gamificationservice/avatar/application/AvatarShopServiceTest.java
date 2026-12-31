package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.defaultPart;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.gendered;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.part;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.unisex;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.url;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCanvasResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogBundleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSkinColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRef;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearableLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarShopService — 아바타 상점 목록")
class AvatarShopServiceTest {

    private static final String USER = "user-1";

    @Mock private AvatarPartRepository partRepository;
    @Mock private UserAvatarPartRepository userAvatarPartRepository;
    @Mock private UserExperienceService userExperienceService;
    @Mock private AvatarPaletteRepository paletteRepository;
    @Mock private AvatarBundleRepository bundleRepository;
    private AvatarShopService service;

    /** 저장소가 돌려줄 부위 — 쿼리가 거른 결과(판매 중 + 기본 제공 + 가진 것)라고 본다 */
    private final List<AvatarPart> catalog = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service =
                new AvatarShopService(
                        partRepository,
                        userAvatarPartRepository,
                        userExperienceService,
                        paletteRepository,
                        bundleRepository,
                        new AvatarPartProperties());
        when(partRepository.findCatalogWithLayers(anyCollection())).thenAnswer(i -> catalog);
    }

    private AvatarPart shop(long id, AvatarSlot slot, AvatarSaleStatus status, Integer level) {
        AvatarPart part =
                part(
                        id,
                        slot,
                        AvatarAcquireType.PURCHASE,
                        status,
                        0,
                        unisex(
                                slot == AvatarSlot.HAT
                                        ? AvatarLayerPosition.HAT
                                        : AvatarLayerPosition.SHOES));
        part.changeAcquire(AvatarAcquireType.PURCHASE, 30, level, null);
        catalog.add(part);
        return part;
    }

    private void seedDefaults() {
        catalog.add(defaultPart(1, AvatarSlot.BODY, 0, gendered(AvatarLayerPosition.BODY)));
        catalog.add(defaultPart(3, AvatarSlot.TOP, 0, unisex(AvatarLayerPosition.TOP)));
        catalog.add(defaultPart(4, AvatarSlot.BOTTOM, 0, unisex(AvatarLayerPosition.BOTTOM)));
    }

    private static AvatarCatalogPartResponse find(AvatarCatalogResponse response, long id) {
        return response.parts().stream().filter(p -> p.id() == id).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("비로그인 — 기본 제공 부위만 가진 것으로, 레벨 1 로 본다. 아무것도 살 수 없다. 보유·레벨을 읽지 않는다")
    void anonymous() {
        seedDefaults();
        shop(17, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, null);
        shop(18, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, 5);
        catalog.add(
                part(
                        20,
                        AvatarSlot.HAT,
                        AvatarAcquireType.LEVEL,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        unisex(AvatarLayerPosition.HAT)));

        AvatarCatalogResponse response = service.getCatalog(null, null, "ko");

        assertThat(response.canvas()).isEqualTo(new AvatarCanvasResponse(391, 300));
        assertThat(response.bundles()).isEmpty();
        assertThat(response.parts())
                .extracting(AvatarCatalogPartResponse::id)
                .containsExactly(1L, 3L, 4L, 17L, 18L, 20L);
        assertThat(response.parts())
                .extracting(AvatarCatalogPartResponse::owned)
                .containsExactly(true, true, true, false, false, false);
        assertThat(response.parts()).noneMatch(AvatarCatalogPartResponse::purchasable);
        // 필요한 레벨 5 인 신발만 잠긴다(비로그인은 레벨 1)
        assertThat(find(response, 17).locked()).isFalse();
        assertThat(find(response, 18).locked()).isTrue();
        assertThat(find(response, 20).locked()).isFalse();
        verifyNoInteractions(userAvatarPartRepository, userExperienceService);
        verify(partRepository).findCatalogWithLayers(List.of(UserAvatarReader.NO_PART_ID));
    }

    @Test
    @DisplayName(
            "로그인 — 가진 부위는 owned, 레벨이 모자란 부위는 locked, 살 수 있는 것만 purchasable. 판매가 끝난 부위는 가진 것만 실린다")
    void loggedIn() {
        seedDefaults();
        shop(17, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, null);
        shop(18, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, 5);
        shop(19, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, 3);
        shop(21, AvatarSlot.HAT, AvatarSaleStatus.ENDED, null);
        // 쿼리가 가진 것이 아닌 판매 끝 부위를 돌려주더라도 목록에는 싣지 않는다
        shop(22, AvatarSlot.HAT, AvatarSaleStatus.ENDED, null);
        when(userAvatarPartRepository.findPartIdsByUserId(USER)).thenReturn(List.of(17L, 21L));
        when(userExperienceService.getUserLevel(USER)).thenReturn(3);

        AvatarCatalogResponse response = service.getCatalog(USER, null, "ko");

        assertThat(response.parts())
                .extracting(AvatarCatalogPartResponse::id)
                .containsExactly(1L, 3L, 4L, 17L, 18L, 19L, 21L);
        assertThat(find(response, 17).owned()).isTrue();
        assertThat(find(response, 17).purchasable()).isFalse();
        assertThat(find(response, 18).owned()).isFalse();
        assertThat(find(response, 18).locked()).isTrue();
        assertThat(find(response, 18).purchasable()).isFalse();
        assertThat(find(response, 19).locked()).isFalse();
        assertThat(find(response, 19).purchasable()).isTrue();
        // 판매가 끝났지만 가진 모자 — 살 수는 없다
        assertThat(find(response, 21).owned()).isTrue();
        assertThat(find(response, 21).saleStatus()).isEqualTo(AvatarSaleStatus.ENDED);
        assertThat(find(response, 21).purchasable()).isFalse();
        // 기본 제공 부위는 가진 것이라 살 수 없다
        assertThat(find(response, 3).purchasable()).isFalse();
        ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(partRepository).findCatalogWithLayers(ids.capture());
        assertThat(ids.getValue()).containsExactlyInAnyOrder(17L, 21L);
    }

    @Test
    @DisplayName("가격·필요한 레벨은 다이아 구매 부위만, 획득 레벨은 레벨 획득 부위만 싣는다 — 그 밖은 null")
    void acquireFields() {
        seedDefaults();
        shop(18, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, 5);
        shop(19, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, null);
        catalog.add(
                part(
                        20,
                        AvatarSlot.HAT,
                        AvatarAcquireType.LEVEL,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        unisex(AvatarLayerPosition.HAT)));

        AvatarCatalogResponse response = service.getCatalog(null, null, "ko");

        AvatarCatalogPartResponse purchase = find(response, 18);
        assertThat(purchase.acquireType()).isEqualTo(AvatarAcquireType.PURCHASE);
        assertThat(purchase.price()).isEqualTo(30);
        assertThat(purchase.requiredLevel()).isEqualTo(5);
        assertThat(purchase.acquireLevel()).isNull();
        assertThat(find(response, 19).requiredLevel()).isNull();
        AvatarCatalogPartResponse level = find(response, 20);
        assertThat(level.price()).isNull();
        assertThat(level.requiredLevel()).isNull();
        assertThat(level.acquireLevel()).isEqualTo(5);
        AvatarCatalogPartResponse basic = find(response, 3);
        assertThat(basic.price()).isNull();
        assertThat(basic.requiredLevel()).isNull();
        assertThat(basic.acquireLevel()).isNull();
        assertThat(basic.sortOrder()).isZero();
        assertThat(basic.saleStatus()).isEqualTo(AvatarSaleStatus.ON_SALE);
    }

    @Test
    @DisplayName("slot 을 주면 그 슬롯의 부위만 싣는다 — 성별별 기본 구성은 슬롯과 상관없이 전체다")
    void slotFilter() {
        seedDefaults();
        shop(17, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, null);
        shop(21, AvatarSlot.HAT, AvatarSaleStatus.ON_SALE, null);

        AvatarCatalogResponse shoes = service.getCatalog(null, AvatarSlot.SHOES, "ko");

        assertThat(shoes.parts()).extracting(AvatarCatalogPartResponse::id).containsExactly(17L);
        List<AvatarSlotRef> defaults =
                List.of(
                        new AvatarSlotRef(AvatarSlot.BODY, 1L),
                        new AvatarSlotRef(AvatarSlot.TOP, 3L),
                        new AvatarSlotRef(AvatarSlot.BOTTOM, 4L));
        assertThat(shoes.defaults())
                .containsExactly(
                        Map.entry(AvatarGender.MALE, defaults),
                        Map.entry(AvatarGender.FEMALE, defaults));
        // 부위가 없는 슬롯은 빈 목록
        assertThat(service.getCatalog(null, AvatarSlot.GLASSES, "ko").parts()).isEmpty();
    }

    @Test
    @DisplayName("이름·설명은 요청 언어의 값 — 그 언어 값이 없으면 한국어. 설명이 없으면 null")
    void localizedTexts() {
        AvatarPart hoodie = shop(31, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, null);
        hoodie.changeTexts(
                new AvatarPartTexts(
                        "초록 신발",
                        "Green shoes",
                        null,
                        "緑のくつ",
                        null,
                        "풀밭에서 신는 신발",
                        "Shoes for the meadow",
                        null,
                        null,
                        null));
        shop(32, AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, null);

        assertThat(find(service.getCatalog(null, null, "ko"), 31).name()).isEqualTo("초록 신발");
        assertThat(find(service.getCatalog(null, null, "ko"), 31).description())
                .isEqualTo("풀밭에서 신는 신발");
        AvatarCatalogPartResponse en = find(service.getCatalog(null, null, "en-US,en;q=0.9"), 31);
        assertThat(en.name()).isEqualTo("Green shoes");
        assertThat(en.description()).isEqualTo("Shoes for the meadow");
        AvatarCatalogPartResponse ja = find(service.getCatalog(null, null, "ja"), 31);
        assertThat(ja.name()).isEqualTo("緑のくつ");
        assertThat(ja.description()).isEqualTo("풀밭에서 신는 신발");
        assertThat(find(service.getCatalog(null, null, null), 31).name()).isEqualTo("초록 신발");
        // 설명을 적지 않은 부위
        assertThat(find(service.getCatalog(null, null, "ko"), 32).description()).isNull();
    }

    @Test
    @DisplayName("그림은 겹치는 순서 → 방향 → 성별 순이고, 보이는 범위는 재 둔 그림만 싣는다(없으면 null)")
    void layers() {
        AvatarPart body = defaultPart(1, AvatarSlot.BODY, 0, gendered(AvatarLayerPosition.BODY));
        body.getLayers().stream()
                .filter(
                        l ->
                                l.getGender() == AvatarGender.MALE
                                        && l.getDirection() == AvatarDirection.FRONT)
                .forEach(l -> l.changeContentBounds(120, 40, 270, 294));
        catalog.add(body);

        List<AvatarWearableLayerResponse> layers =
                find(service.getCatalog(null, null, "ko"), 1).layers();

        assertThat(layers)
                .extracting(l -> l.direction() + "/" + l.gender())
                .containsExactly("FRONT/MALE", "FRONT/FEMALE", "SIDE/MALE", "SIDE/FEMALE");
        AvatarWearableLayerResponse maleFront = layers.get(0);
        assertThat(maleFront.layerPosition()).isEqualTo(AvatarLayerPosition.BODY);
        assertThat(maleFront.zOrder()).isEqualTo(30);
        assertThat(maleFront.tint()).isEqualTo(AvatarLayerTint.SKIN);
        assertThat(maleFront.imageUrl())
                .isEqualTo(
                        url(1, AvatarGender.MALE, AvatarDirection.FRONT, AvatarLayerPosition.BODY));
        assertThat(maleFront.contentBounds()).isEqualTo(new AvatarContentBounds(120, 40, 270, 294));
        assertThat(layers.get(1).contentBounds()).isNull();
    }

    @Test
    @DisplayName("고를 수 있는 색 — 피부색 목록을 보이는 순서대로 싣는다(내 아바타 응답과 같은 모양). 슬롯과 상관없다")
    void palettes() {
        AvatarPalette first = new AvatarPalette(AvatarPaletteType.SKIN, "#f6d7c3", 0);
        TestReflectionUtils.setId(first, 1L);
        AvatarPalette second = new AvatarPalette(AvatarPaletteType.SKIN, "#e8b796", 1);
        TestReflectionUtils.setId(second, 3L);
        when(paletteRepository.findByPaletteTypeOrderBySortOrderAscIdAsc(AvatarPaletteType.SKIN))
                .thenReturn(List.of(first, second));

        AvatarCatalogResponse response = service.getCatalog(null, AvatarSlot.SHOES, "ko");

        assertThat(response.palettes())
                .containsExactly(
                        Map.entry(
                                AvatarPaletteType.SKIN,
                                List.of(
                                        new AvatarSkinColorResponse(1L, "#f6d7c3"),
                                        new AvatarSkinColorResponse(3L, "#e8b796"))));
    }

    @Test
    @DisplayName("부위가 하나도 없으면 빈 목록 — 성별 키와 bundles·palettes.SKIN 은 늘 있다")
    void empty() {
        AvatarCatalogResponse response = service.getCatalog(null, null, "ko");

        assertThat(response.parts()).isEmpty();
        assertThat(response.bundles()).isEmpty();
        assertThat(response.palettes())
                .containsExactly(Map.entry(AvatarPaletteType.SKIN, List.of()));
        assertThat(response.defaults())
                .containsExactly(
                        Map.entry(AvatarGender.MALE, List.of()),
                        Map.entry(AvatarGender.FEMALE, List.of()));
    }

    // ---------- 묶음 ----------

    private AvatarBundle bundle(long id, int price, int sortOrder, Long... partIds) {
        AvatarBundle bundle =
                AvatarBundle.draft(
                        new AvatarPartTexts(
                                "한 벌" + id,
                                "Outfit " + id,
                                null,
                                null,
                                null,
                                "묶음 설명",
                                null,
                                null,
                                null,
                                null),
                        price,
                        sortOrder);
        TestReflectionUtils.setId(bundle, id);
        bundle.changeSaleStatus(AvatarSaleStatus.ON_SALE);
        bundle.replaceParts(List.of(partIds));
        return bundle;
    }

    private AvatarPart shopPart(long id, AvatarSlot slot, int price, Integer requiredLevel) {
        AvatarPart part = AvatarBundleRuleTest.shop(id, slot, price, requiredLevel);
        catalog.add(part);
        return part;
    }

    @Test
    @DisplayName("묶음 — 판매 중인 묶음 중 든 부위가 모두 판매 중인 것만 싣는다. 낼 값·가졌는가·잠겼는가·살 수 있는가를 유저마다 계산한다")
    void bundles() {
        shopPart(31, AvatarSlot.TOP, 30, null);
        shopPart(32, AvatarSlot.BOTTOM, 40, 5);
        shopPart(33, AvatarSlot.SHOES, 20, null);
        AvatarPart endedHat = shopPart(34, AvatarSlot.HAT, 10, null);
        endedHat.changeSaleStatus(AvatarSaleStatus.ENDED);
        when(bundleRepository.findWithPartsBySaleStatus(AvatarSaleStatus.ON_SALE))
                .thenReturn(
                        List.of(
                                bundle(4, 80, 0, 33L, 31L, 32L),
                                // 든 부위(모자)의 판매가 끝났다 — 유저가 그 모자를 가져서 목록에는 실려도 묶음은 빠진다
                                bundle(5, 50, 1, 31L, 34L),
                                // 든 부위가 목록에 아예 없다(판매 끝·가지지 않음)
                                bundle(6, 50, 2, 31L, 99L)));
        when(userAvatarPartRepository.findPartIdsByUserId(USER)).thenReturn(List.of(31L, 34L));
        when(userExperienceService.getUserLevel(USER)).thenReturn(5);

        AvatarCatalogResponse response = service.getCatalog(USER, null, "ko");

        assertThat(response.bundles())
                .extracting(AvatarCatalogBundleResponse::id)
                .containsExactly(4L);
        AvatarCatalogBundleResponse bundle = response.bundles().get(0);
        assertThat(bundle.name()).isEqualTo("한 벌4");
        assertThat(bundle.description()).isEqualTo("묶음 설명");
        assertThat(bundle.price()).isEqualTo(80);
        // 가진 상의(30)를 뺀 값
        assertThat(bundle.myPrice()).isEqualTo(50);
        // 든 부위는 부위 순서(상의 → 하의 → 신발)
        assertThat(bundle.parts())
                .containsExactly(
                        new AvatarCatalogBundleResponse.BundlePart(31L, 30, true),
                        new AvatarCatalogBundleResponse.BundlePart(32L, 40, false),
                        new AvatarCatalogBundleResponse.BundlePart(33L, 20, false));
        assertThat(bundle.ownedAll()).isFalse();
        assertThat(bundle.locked()).isFalse();
        assertThat(bundle.purchasable()).isTrue();
        assertThat(service.getCatalog(USER, null, "en").bundles().get(0).name())
                .isEqualTo("Outfit 4");

        // 레벨 4 — 하의(레벨 5 부터)가 잠겨 묶음도 잠긴다
        when(userExperienceService.getUserLevel(USER)).thenReturn(4);
        AvatarCatalogBundleResponse locked = service.getCatalog(USER, null, "ko").bundles().get(0);
        assertThat(locked.locked()).isTrue();
        assertThat(locked.purchasable()).isFalse();

        // 모두 가졌다 — 낼 값 0, 살 수 없다
        when(userExperienceService.getUserLevel(USER)).thenReturn(9);
        when(userAvatarPartRepository.findPartIdsByUserId(USER)).thenReturn(List.of(31L, 32L, 33L));
        AvatarCatalogBundleResponse ownedAll =
                service.getCatalog(USER, null, "ko").bundles().get(0);
        assertThat(ownedAll.ownedAll()).isTrue();
        assertThat(ownedAll.myPrice()).isZero();
        assertThat(ownedAll.purchasable()).isFalse();
    }

    @Test
    @DisplayName("묶음 — 비로그인은 낼 값이 묶음 가격이고 살 수 없다(레벨 1 로 잠금을 본다). 묶음에 든 부위는 slot 과 상관없이 parts 에 실린다")
    void bundlesForAnonymousAndSlotFilter() {
        shopPart(31, AvatarSlot.TOP, 30, null);
        shopPart(33, AvatarSlot.SHOES, 20, null);
        shopPart(35, AvatarSlot.SHOES, 25, null);
        shopPart(36, AvatarSlot.BOTTOM, 15, null);
        when(bundleRepository.findWithPartsBySaleStatus(AvatarSaleStatus.ON_SALE))
                .thenReturn(List.of(bundle(4, 45, 0, 31L, 33L)));

        AvatarCatalogResponse response = service.getCatalog(null, AvatarSlot.SHOES, "ko");

        AvatarCatalogBundleResponse bundle = response.bundles().get(0);
        assertThat(bundle.myPrice()).isEqualTo(45);
        assertThat(bundle.ownedAll()).isFalse();
        assertThat(bundle.locked()).isFalse();
        assertThat(bundle.purchasable()).isFalse();
        // 신발 둘 + 묶음에 든 상의(31). 묶음에 들지 않은 하의(36)는 slot 필터에 걸러진다
        assertThat(response.parts())
                .extracting(AvatarCatalogPartResponse::id)
                .containsExactly(31L, 33L, 35L);
    }
}
