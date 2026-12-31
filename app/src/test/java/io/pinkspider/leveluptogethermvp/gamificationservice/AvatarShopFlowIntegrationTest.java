package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarShopService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse.Balance;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarRenderLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearablePartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.MyAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.UserAvatarSaveRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.DiamondHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserDiamond;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums.DiamondType;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.DiamondHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserDiamondRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.Notification;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 아바타 상점(목록·구매)을 실제 DB(H2)·실제 빈으로 확인한다. Mockito 단위 테스트로는 보이지 않는 것들이다:
 *
 * <ul>
 *   <li>구매 한 건이 한 트랜잭션으로 구매 기록·다이아 차감·원장·보유 행을 남기고, 거절된 구매는 아무것도 남기지 않는지.
 *   <li>블루를 먼저 쓰고 모자란 만큼 핑크를 쓴 값이 원장({@code pink_amount} 음수)과 구매 기록에 같은 값으로 남는지 — 선물하기의 "쓴 핑크" 합계가
 *       이 값을 센다.
 *   <li>같은 Idempotency-Key 재요청·동시 요청, 키 없이 두 번 누른 요청이 유니크 제약으로 한 번만 결제되고 500 이 아니라 409 로 끝나는지.
 *   <li>목록 JPQL(판매 중 + 기본 제공 + 가진 부위)과 산 부위가 내 아바타에서 입을 수 있는 부위로 나오는지.
 *   <li>커밋 뒤 구매 알림이 받는 사람 언어의 이름과 프로필의 내 아바타 탭 링크로 만들어지는지.
 * </ul>
 *
 * <p>기본 스프링 컨텍스트를 그대로 쓴다. 서비스가 스스로 커밋하는 것까지 보려고 테스트 트랜잭션을 걸지 않고, 만든 행은 테스트마다 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("아바타 상점 통합 테스트")
class AvatarShopFlowIntegrationTest {

    private static final String ME = "lut992-me";
    private static final String OTHER = "lut992-other";
    private static final String KEY = "0f8fad5b-d9cb-469f-a165-70867728950e";
    private static final String OTHER_KEY = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
    private static final AvatarGender UNISEX = AvatarGender.UNISEX;

    @Autowired private AvatarShopService shopService;
    @Autowired private AvatarPurchaseService purchaseService;
    @Autowired private UserAvatarService userAvatarService;
    @Autowired private DiamondService diamondService;
    @Autowired private AvatarPartRepository partRepository;
    @Autowired private AvatarPaletteRepository paletteRepository;
    @Autowired private AvatarPurchaseRepository purchaseRepository;
    @Autowired private UserAvatarPartRepository userAvatarPartRepository;
    @Autowired private UserAvatarRepository userAvatarRepository;
    @Autowired private UserDiamondRepository userDiamondRepository;
    @Autowired private DiamondHistoryRepository diamondHistoryRepository;
    @Autowired private UserExperienceRepository userExperienceRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private WebApplicationContext webApplicationContext;

    // 기본 제공 부위(판매 중)
    private Long body;
    private Long top;
    private Long bottom;
    // 다이아 구매 부위
    private Long hoodie; // 30, 레벨 제한 없음
    private Long sneakers; // 30, 레벨 제한 없음
    private Long crown; // 30, 레벨 5 부터

    @BeforeEach
    void setUp() {
        clear();
        body = seed("body", AvatarSlot.BODY, AvatarAcquireType.DEFAULT, AvatarSaleStatus.ON_SALE);
        top = seed("top", AvatarSlot.TOP, AvatarAcquireType.DEFAULT, AvatarSaleStatus.ON_SALE);
        bottom =
                seed(
                        "bottom",
                        AvatarSlot.BOTTOM,
                        AvatarAcquireType.DEFAULT,
                        AvatarSaleStatus.ON_SALE);
        hoodie = seedShop("hoodie", AvatarSlot.TOP, AvatarSaleStatus.ON_SALE, 30, null);
        sneakers = seedShop("sneakers", AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, 30, null);
        crown = seedShop("crown", AvatarSlot.HAT, AvatarSaleStatus.ON_SALE, 30, 5);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        clear();
    }

    private void clear() {
        for (String userId : List.of(ME, OTHER)) {
            notificationRepository.deleteAll(
                    notificationRepository
                            .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 100))
                            .getContent());
            diamondHistoryRepository.deleteAll(histories(userId));
            userDiamondRepository.findByUserId(userId).ifPresent(userDiamondRepository::delete);
            userExperienceRepository
                    .findByUserId(userId)
                    .ifPresent(userExperienceRepository::delete);
        }
        purchaseRepository.deleteAll();
        userAvatarRepository.deleteAll();
        userAvatarPartRepository.deleteAll();
        partRepository.deleteAll();
        paletteRepository.deleteAll();
    }

    // ---------- 도우미 ----------

    private static AvatarLayerPosition positionOf(AvatarSlot slot) {
        return switch (slot) {
            case BODY -> AvatarLayerPosition.BODY;
            case TOP -> AvatarLayerPosition.TOP;
            case BOTTOM -> AvatarLayerPosition.BOTTOM;
            case SHOES -> AvatarLayerPosition.SHOES;
            default -> AvatarLayerPosition.HAT;
        };
    }

    private static String url(String name, AvatarDirection direction) {
        return "https://cdn.test/avatar/part/" + name + "-" + direction + ".png";
    }

    private Long seed(
            String name, AvatarSlot slot, AvatarAcquireType acquireType, AvatarSaleStatus status) {
        return save(name, slot, acquireType, status, null, null, null);
    }

    private Long seedShop(
            String name, AvatarSlot slot, AvatarSaleStatus status, Integer price, Integer level) {
        return save(name, slot, AvatarAcquireType.PURCHASE, status, price, level, null);
    }

    private Long save(
            String name,
            AvatarSlot slot,
            AvatarAcquireType acquireType,
            AvatarSaleStatus status,
            Integer price,
            Integer requiredLevel,
            Integer acquireLevel) {
        AvatarPart part = AvatarPart.builder().slot(slot).saleStatus(status).sortOrder(0).build();
        part.changeTexts(
                new AvatarPartTexts(
                        name + " 한국어",
                        name + " English",
                        null,
                        null,
                        null,
                        name + " 설명",
                        null,
                        null,
                        null,
                        null));
        part.changeAcquire(acquireType, price, requiredLevel, acquireLevel);
        List<AvatarPartLayerSpec> specs = new ArrayList<>();
        for (AvatarDirection direction : AvatarDirection.values()) {
            specs.add(
                    new AvatarPartLayerSpec(
                            UNISEX, direction, positionOf(slot), url(name, direction)));
        }
        part.replaceLayers(specs);
        return partRepository.saveAndFlush(part).getId();
    }

    private void wallet(String userId, int blue, int pink) {
        UserDiamond diamond =
                userDiamondRepository
                        .findByUserId(userId)
                        .orElseGet(() -> UserDiamond.create(userId));
        diamond.setBalance(blue);
        diamond.setPinkBalance(pink);
        userDiamondRepository.saveAndFlush(diamond);
    }

    private void level(String userId, int level) {
        UserExperience experience =
                userExperienceRepository
                        .findByUserId(userId)
                        .orElseGet(() -> UserExperience.builder().userId(userId).build());
        experience.setCurrentLevel(level);
        userExperienceRepository.saveAndFlush(experience);
    }

    private Balance balance(String userId) {
        var balances = diamondService.getBalances(userId);
        return Balance.of(balances.getBlueBalance(), balances.getPinkBalance());
    }

    private List<DiamondHistory> histories(String userId) {
        return diamondHistoryRepository
                .findByUserIdOrderByIdDesc(userId, PageRequest.of(0, 100))
                .getContent();
    }

    private static AvatarCatalogPartResponse find(AvatarCatalogResponse catalog, Long id) {
        return catalog.parts().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    private AvatarException rejected(AvatarError error, Callable<?> call) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(call::call)
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        return caught[0];
    }

    private Notification awaitNotification(String userId, NotificationType type) {
        long deadline = System.currentTimeMillis() + 10_000;
        while (true) {
            Optional<Notification> found =
                    notificationRepository.findUnreadByUserId(userId).stream()
                            .filter(n -> n.getNotificationType() == type)
                            .findFirst();
            if (found.isPresent()) {
                return found.get();
            }
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError(type + " 알림이 만들어지지 않았다: userId=" + userId);
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
    }

    private static void loginAs(String userId) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(userId, null, List.of()));
    }

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    // ---------- 목록 ----------

    @Test
    @DisplayName("목록 — 판매 중인 부위 전부 + 내가 가진 부위(판매가 끝났어도). 준비 중은 없다. 비로그인은 구경만 한다")
    void catalog() {
        Long levelHat =
                save(
                        "level-hat",
                        AvatarSlot.HAT,
                        AvatarAcquireType.LEVEL,
                        AvatarSaleStatus.ON_SALE,
                        null,
                        null,
                        7);
        Long endedOwned =
                seedShop("ended-owned", AvatarSlot.SHOES, AvatarSaleStatus.ENDED, 20, null);
        Long endedNotOwned =
                seedShop("ended-other", AvatarSlot.SHOES, AvatarSaleStatus.ENDED, 20, null);
        Long draft = seedShop("draft", AvatarSlot.SHOES, AvatarSaleStatus.DRAFT, 20, null);
        Long endedDefault =
                seed("old-top", AvatarSlot.TOP, AvatarAcquireType.DEFAULT, AvatarSaleStatus.ENDED);
        userAvatarPartRepository.saveAndFlush(
                new UserAvatarPart(
                        ME,
                        endedOwned,
                        AvatarAcquireSource.PURCHASE,
                        20,
                        java.time.LocalDateTime.of(2026, 12, 31, 3, 0)));
        level(ME, 3);

        // 비로그인 — 기본 제공만 가졌고 레벨 1, 아무것도 살 수 없다
        AvatarCatalogResponse anonymous = shopService.getCatalog(null, null, "ko");
        assertThat(anonymous.parts())
                .extracting(AvatarCatalogPartResponse::id)
                .containsExactly(
                        body, top, hoodie, endedDefault, bottom, sneakers, crown, levelHat);
        assertThat(anonymous.parts()).noneMatch(AvatarCatalogPartResponse::purchasable);
        assertThat(find(anonymous, top).owned()).isTrue();
        assertThat(find(anonymous, endedDefault).owned()).isTrue();
        assertThat(find(anonymous, hoodie).owned()).isFalse();
        assertThat(find(anonymous, crown).locked()).isTrue();
        assertThat(anonymous.bundles()).isEmpty();
        // 색 목록이 비어 있어도 SKIN 키는 있다
        assertThat(anonymous.palettes())
                .containsExactly(Map.entry(AvatarPaletteType.SKIN, List.of()));
        assertThat(anonymous.canvas().width()).isEqualTo(391);
        assertThat(anonymous.defaults().get(AvatarGender.MALE)).hasSize(3);
        assertThat(anonymous.defaults().get(AvatarGender.FEMALE)).hasSize(3);

        // 로그인 — 가진 판매 끝 부위가 더 실리고, 남의 판매 끝 부위·준비 중은 없다
        AvatarCatalogResponse mine = shopService.getCatalog(ME, null, "en");
        assertThat(mine.parts())
                .extracting(AvatarCatalogPartResponse::id)
                .contains(endedOwned)
                .doesNotContain(endedNotOwned, draft);
        AvatarCatalogPartResponse hoodiePart = find(mine, hoodie);
        assertThat(hoodiePart.name()).isEqualTo("hoodie English");
        assertThat(hoodiePart.description()).isEqualTo("hoodie 설명");
        assertThat(hoodiePart.price()).isEqualTo(30);
        assertThat(hoodiePart.requiredLevel()).isNull();
        assertThat(hoodiePart.acquireLevel()).isNull();
        assertThat(hoodiePart.owned()).isFalse();
        assertThat(hoodiePart.locked()).isFalse();
        assertThat(hoodiePart.purchasable()).isTrue();
        assertThat(hoodiePart.layers()).hasSize(2);
        assertThat(hoodiePart.layers().get(0).contentBounds()).isNull();
        // 레벨 3 — 레벨 5 부터인 왕관은 잠기고 살 수 없다
        assertThat(find(mine, crown).requiredLevel()).isEqualTo(5);
        assertThat(find(mine, crown).locked()).isTrue();
        assertThat(find(mine, crown).purchasable()).isFalse();
        assertThat(find(mine, endedOwned).owned()).isTrue();
        assertThat(find(mine, endedOwned).purchasable()).isFalse();
        assertThat(find(mine, levelHat).acquireLevel()).isEqualTo(7);
        assertThat(find(mine, levelHat).price()).isNull();
        assertThat(find(mine, levelHat).purchasable()).isFalse();

        // slot 을 주면 그 슬롯만 — 기본 구성은 그대로 전체
        AvatarCatalogResponse shoes = shopService.getCatalog(ME, AvatarSlot.SHOES, "ko");
        assertThat(shoes.parts())
                .extracting(AvatarCatalogPartResponse::id)
                .containsExactly(sneakers, endedOwned);
        assertThat(shoes.defaults().get(AvatarGender.MALE)).hasSize(3);
    }

    // ---------- 구매 ----------

    @Test
    @DisplayName("구매 → 보유·잔액·원장·구매 기록 → 내 아바타에서 입을 수 있음 → 입고 저장 → 같은 키 재요청은 차감 없음 → 키 없이 다시 사면 409")
    void purchaseFlow() {
        wallet(ME, 10, 35);

        // ① 구매 — 블루 10 을 먼저 다 쓰고 핑크 20
        AvatarPurchaseResponse bought = purchaseService.purchasePart(ME, hoodie, KEY);

        assertThat(bought)
                .isEqualTo(new AvatarPurchaseResponse(hoodie, 30, 10, 20, new Balance(0, 15, 15)));
        assertThat(balance(ME)).isEqualTo(new Balance(0, 15, 15));
        // 구매 기록
        List<AvatarPurchase> purchases = purchaseRepository.findAll();
        assertThat(purchases).hasSize(1);
        AvatarPurchase purchase = purchases.get(0);
        assertThat(purchase.getUserId()).isEqualTo(ME);
        assertThat(purchase.getPartId()).isEqualTo(hoodie);
        assertThat(purchase.getBundleId()).isNull();
        assertThat(purchase.getPrice()).isEqualTo(30);
        assertThat(purchase.getBlueSpent()).isEqualTo(10);
        assertThat(purchase.getPinkSpent()).isEqualTo(20);
        assertThat(purchase.getIdempotencyKey()).isEqualTo(KEY);
        assertThat(purchase.getCreatedAt()).isNotNull();
        // 원장 — AVATAR_SHOP, source_id = 구매 기록 ID, 핑크에서 나간 양만 음수
        assertThat(histories(ME)).hasSize(1);
        DiamondHistory history = histories(ME).get(0);
        assertThat(history.getType()).isEqualTo(DiamondType.AVATAR_SHOP);
        assertThat(history.getSourceId()).isEqualTo(purchase.getId());
        assertThat(history.getAmount()).isEqualTo(-30);
        assertThat(history.getPinkAmount()).isEqualTo(-20);
        assertThat(history.getBalanceAfter()).isEqualTo(15);
        assertThat(history.getDescription()).isEqualTo("hoodie 한국어 구매");
        // 선물하기의 핑크 출처 계산이 쓰는 "쓴 핑크" 합계에 아바타 구매의 핑크가 든다
        assertThat(diamondService.getSpentPinkTotal(ME)).isEqualTo(20L);
        // 보유 행
        List<UserAvatarPart> owned = userAvatarPartRepository.findAll();
        assertThat(owned).hasSize(1);
        assertThat(owned.get(0).getUserId()).isEqualTo(ME);
        assertThat(owned.get(0).getPartId()).isEqualTo(hoodie);
        assertThat(owned.get(0).getAcquireSource()).isEqualTo(AvatarAcquireSource.PURCHASE);
        assertThat(owned.get(0).getPaidPrice()).isEqualTo(30);

        // ② 산 부위는 목록에서 가진 것으로, 내 아바타에서 입을 수 있는 부위로 나온다
        AvatarCatalogResponse catalog = shopService.getCatalog(ME, null, "ko");
        assertThat(find(catalog, hoodie).owned()).isTrue();
        assertThat(find(catalog, hoodie).purchasable()).isFalse();
        assertThat(find(catalog, sneakers).purchasable()).isTrue();
        assertThat(userAvatarService.getMine(ME, "ko").parts())
                .extracting(AvatarWearablePartResponse::id)
                .containsExactly(body, top, hoodie, bottom);
        // 남의 목록에는 영향이 없다
        assertThat(find(shopService.getCatalog(OTHER, null, "ko"), hoodie).owned()).isFalse();

        // ③ 입고 저장한다
        MyAvatarResponse worn =
                userAvatarService.save(
                        ME,
                        new UserAvatarSaveRequest(
                                "FEMALE",
                                null,
                                List.of(
                                        new AvatarSlotRequest(AvatarSlot.TOP, hoodie),
                                        new AvatarSlotRequest(AvatarSlot.BOTTOM, bottom))),
                        "ko");
        assertThat(worn.version()).isEqualTo(1);
        assertThat(worn.render().front())
                .extracting(AvatarRenderLayerResponse::imageUrl)
                .contains(url("hoodie", AvatarDirection.FRONT));

        // ④ 같은 키로 다시 — 차감·지급 없이 저장된 결과와 지금 잔액
        AvatarPurchaseResponse replay = purchaseService.purchasePart(ME, hoodie, KEY);
        assertThat(replay).isEqualTo(bought);
        assertThat(purchaseRepository.count()).isEqualTo(1);
        assertThat(histories(ME)).hasSize(1);
        assertThat(userAvatarPartRepository.count()).isEqualTo(1);
        // 잔액이 바뀐 뒤의 재요청에는 지금 잔액이 실린다
        wallet(ME, 7, 15);
        assertThat(purchaseService.purchasePart(ME, hoodie, KEY).balance())
                .isEqualTo(new Balance(7, 15, 22));
        // 다른 부위를 살 때 그 키를 다시 쓰면 400 — 저장된 구매를 그 부위의 결과로 돌려주지 않는다
        rejected(
                AvatarError.SHOP_KEY_INVALID,
                () -> purchaseService.purchasePart(ME, sneakers, KEY));

        // ⑤ 키 없이(또는 다른 키로) 다시 사면 이미 보유 409 — 차감 없음
        AvatarException again =
                rejected(
                        AvatarError.SHOP_ALREADY_OWNED,
                        () -> purchaseService.purchasePart(ME, hoodie, null));
        assertThat(again.getStatus().value()).isEqualTo(409);
        assertThat(again.getDetail()).isEqualTo(Map.of("owned", true));
        rejected(
                AvatarError.SHOP_ALREADY_OWNED,
                () -> purchaseService.purchasePart(ME, hoodie, OTHER_KEY));
        assertThat(balance(ME)).isEqualTo(new Balance(7, 15, 22));
        assertThat(purchaseRepository.count()).isEqualTo(1);
        assertThat(histories(ME)).hasSize(1);
    }

    @Test
    @DisplayName("구매 알림 — 커밋 뒤에 받는 사람 언어의 이름으로 만들어지고, 누르면 프로필의 내 아바타 탭으로 간다")
    void purchaseNotification() {
        wallet(ME, 30, 0);

        purchaseService.purchasePart(ME, hoodie, null);

        Long purchaseId = purchaseRepository.findAll().get(0).getId();
        Notification notification = awaitNotification(ME, NotificationType.AVATAR_PART_PURCHASED);
        // 테스트 유저는 유저 표에 없어 기본 언어(영어)로 만들어진다 — 이름도 영어 이름이다
        assertThat(notification.getTitle()).isEqualTo("Avatar Item Purchased!");
        assertThat(notification.getMessage())
                .isEqualTo("You bought the 'hoodie English' item. Try it on now!");
        assertThat(notification.getActionUrl()).isEqualTo("/profile/" + ME + "?tab=avatar");
        assertThat(notification.getReferenceId()).isEqualTo(purchaseId);
        assertThat(notification.getReferenceType()).isEqualTo("AVATAR_PURCHASE");
    }

    @Test
    @DisplayName("거절 — 레벨 잠금 → 다이아 부족 순으로 걸리고, 거절된 구매는 아무것도 남기지 않는다")
    void rejections() {
        wallet(ME, 5, 10);

        // 레벨 1 — 레벨 5 부터인 왕관은 다이아가 모자라도 레벨 사유가 먼저다
        AvatarException locked =
                rejected(
                        AvatarError.SHOP_LEVEL_LOCKED,
                        () -> purchaseService.purchasePart(ME, crown, KEY));
        assertThat(locked.getStatus().value()).isEqualTo(403);
        assertThat(locked.getDetail()).isEqualTo(Map.of("required_level", 5, "level", 1));

        // 레벨이 되면 다이아 부족
        level(ME, 5);
        AvatarException shortage =
                rejected(
                        AvatarError.SHOP_INSUFFICIENT_DIAMONDS,
                        () -> purchaseService.purchasePart(ME, crown, KEY));
        assertThat(shortage.getStatus().value()).isEqualTo(400);
        assertThat(shortage.getDetail())
                .isEqualTo(Map.of("shortage", 15, "price", 30, "balance", 15));

        // 없는 부위·준비 중 404, 판매 끝 400, 기본 제공·레벨 획득 400
        Long draft = seedShop("draft", AvatarSlot.SHOES, AvatarSaleStatus.DRAFT, 1, null);
        Long ended = seedShop("ended", AvatarSlot.SHOES, AvatarSaleStatus.ENDED, 1, null);
        Long levelHat =
                save(
                        "level-hat",
                        AvatarSlot.HAT,
                        AvatarAcquireType.LEVEL,
                        AvatarSaleStatus.ON_SALE,
                        null,
                        null,
                        2);
        assertThat(
                        rejected(
                                        AvatarError.SHOP_PART_NOT_FOUND,
                                        () -> purchaseService.purchasePart(ME, 999_999L, null))
                                .getStatus()
                                .value())
                .isEqualTo(404);
        rejected(
                AvatarError.SHOP_PART_NOT_FOUND,
                () -> purchaseService.purchasePart(ME, draft, null));
        rejected(AvatarError.SHOP_NOT_ON_SALE, () -> purchaseService.purchasePart(ME, ended, null));
        rejected(
                AvatarError.SHOP_NOT_PURCHASABLE,
                () -> purchaseService.purchasePart(ME, top, null));
        rejected(
                AvatarError.SHOP_NOT_PURCHASABLE,
                () -> purchaseService.purchasePart(ME, levelHat, null));
        rejected(
                AvatarError.SHOP_KEY_INVALID,
                () -> purchaseService.purchasePart(ME, hoodie, "short"));

        // 아무것도 남지 않았다 — 거절된 키는 다시 쓸 수 있다
        assertThat(purchaseRepository.count()).isZero();
        assertThat(userAvatarPartRepository.count()).isZero();
        assertThat(histories(ME)).isEmpty();
        assertThat(balance(ME)).isEqualTo(new Balance(5, 10, 15));
        wallet(ME, 0, 30);
        assertThat(purchaseService.purchasePart(ME, crown, KEY))
                .isEqualTo(new AvatarPurchaseResponse(crown, 30, 0, 30, new Balance(0, 0, 0)));
    }

    @Test
    @DisplayName("키 없이 두 번 누른 구매가 겹쳐도 한 번만 결제된다 — 진 쪽은 500 이 아니라 이미 보유 409")
    void concurrentPurchasesWithoutKey() throws Exception {
        wallet(ME, 40, 40);

        List<Object> results =
                runTogether(
                        () -> purchaseService.purchasePart(ME, hoodie, null),
                        () -> purchaseService.purchasePart(ME, hoodie, null));

        assertThat(results).filteredOn(r -> r instanceof AvatarPurchaseResponse).hasSize(1);
        assertThat(results)
                .filteredOn(r -> r instanceof AvatarException)
                .singleElement()
                .satisfies(
                        e ->
                                assertThat(((AvatarException) e).getError())
                                        .isEqualTo(AvatarError.SHOP_ALREADY_OWNED));
        assertThat(balance(ME)).isEqualTo(new Balance(10, 40, 50));
        assertThat(purchaseRepository.count()).isEqualTo(1);
        assertThat(userAvatarPartRepository.count()).isEqualTo(1);
        assertThat(histories(ME)).hasSize(1);
    }

    @Test
    @DisplayName("같은 키의 요청이 겹쳐도 한 번만 결제된다 — 늦은 쪽은 저장된 결과로 답하거나 처리 중 409")
    void concurrentPurchasesWithSameKey() throws Exception {
        wallet(ME, 40, 40);

        List<Object> results =
                runTogether(
                        () -> purchaseService.purchasePart(ME, hoodie, KEY),
                        () -> purchaseService.purchasePart(ME, hoodie, KEY));

        assertThat(results).filteredOn(r -> r instanceof AvatarPurchaseResponse).isNotEmpty();
        assertThat(results)
                .allSatisfy(
                        r -> {
                            if (r instanceof AvatarException e) {
                                assertThat(e.getError()).isEqualTo(AvatarError.SHOP_IN_PROGRESS);
                                assertThat(e.getDetail()).isEqualTo(Map.of("in_progress", true));
                            } else {
                                assertThat(r).isInstanceOf(AvatarPurchaseResponse.class);
                                assertThat(((AvatarPurchaseResponse) r).paidPrice()).isEqualTo(30);
                            }
                        });
        assertThat(balance(ME)).isEqualTo(new Balance(10, 40, 50));
        assertThat(purchaseRepository.count()).isEqualTo(1);
        assertThat(userAvatarPartRepository.count()).isEqualTo(1);
        assertThat(histories(ME)).hasSize(1);
    }

    @Test
    @DisplayName("다른 부위 두 개를 동시에 사면(다이아 낙관적 락 충돌) 다시 돌려 둘 다 산다 — 차감은 두 번, 합이 맞다")
    void concurrentPurchasesOfDifferentParts() throws Exception {
        wallet(ME, 40, 40);

        List<Object> results =
                runTogether(
                        () -> purchaseService.purchasePart(ME, hoodie, null),
                        () -> purchaseService.purchasePart(ME, sneakers, null));

        assertThat(results)
                .allSatisfy(r -> assertThat(r).isInstanceOf(AvatarPurchaseResponse.class));
        assertThat(balance(ME)).isEqualTo(new Balance(0, 20, 20));
        assertThat(purchaseRepository.count()).isEqualTo(2);
        assertThat(userAvatarPartRepository.count()).isEqualTo(2);
        // 블루 40 을 먼저 쓰고 핑크 20 — 두 구매의 원장 합이 그렇다
        assertThat(histories(ME)).hasSize(2);
        assertThat(histories(ME).stream().mapToInt(DiamondHistory::getAmount).sum()).isEqualTo(-60);
        assertThat(histories(ME).stream().mapToInt(DiamondHistory::getPinkAmount).sum())
                .isEqualTo(-20);
        assertThat(diamondService.getSpentPinkTotal(ME)).isEqualTo(20L);
    }

    /** 두 요청을 같은 순간에 시작한다 — 결과는 응답 또는 던진 예외 */
    @SafeVarargs
    private static List<Object> runTogether(Callable<AvatarPurchaseResponse>... calls)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<AvatarPurchaseResponse>> futures = new ArrayList<>();
            for (Callable<AvatarPurchaseResponse> call : calls) {
                futures.add(
                        pool.submit(
                                () -> {
                                    start.await();
                                    return call.call();
                                }));
            }
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<AvatarPurchaseResponse> future : futures) {
                try {
                    results.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    results.add(e.getCause());
                }
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    // ---------- HTTP ----------

    @Test
    @DisplayName("HTTP — 목록은 비로그인으로도 계약의 모양으로 나가고, 구매는 로그인이 필요하다")
    void httpCatalogAndPurchase() throws Exception {
        MockMvc mockMvc = mockMvc();
        wallet(ME, 10, 35);
        Long skinId =
                paletteRepository
                        .saveAndFlush(new AvatarPalette(AvatarPaletteType.SKIN, "#f6d7c3", 0))
                        .getId();
        paletteRepository.saveAndFlush(new AvatarPalette(AvatarPaletteType.SKIN, "#e8b796", 1));

        mockMvc.perform(get("/api/v1/avatar/catalog").queryParam("slot", "TOP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(5))
                .andExpect(jsonPath("$.value.palettes.SKIN.length()").value(2))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].id").value(skinId))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].color").value("#f6d7c3"))
                .andExpect(jsonPath("$.value.palettes.SKIN[1].color").value("#e8b796"))
                .andExpect(jsonPath("$.value.canvas.width").value(391))
                .andExpect(jsonPath("$.value.defaults.MALE.length()").value(3))
                .andExpect(jsonPath("$.value.defaults.FEMALE[0].slot").value("BODY"))
                .andExpect(jsonPath("$.value.parts.length()").value(2))
                .andExpect(jsonPath("$.value.parts[0].id").value(top))
                .andExpect(jsonPath("$.value.parts[0].owned").value(true))
                .andExpect(jsonPath("$.value.parts[0]", hasKey("price")))
                .andExpect(jsonPath("$.value.parts[0].price").value(nullValue()))
                .andExpect(jsonPath("$.value.parts[1].length()").value(14))
                .andExpect(jsonPath("$.value.parts[1].id").value(hoodie))
                .andExpect(jsonPath("$.value.parts[1].slot").value("TOP"))
                .andExpect(jsonPath("$.value.parts[1].name").value("hoodie 한국어"))
                .andExpect(jsonPath("$.value.parts[1].description").value("hoodie 설명"))
                .andExpect(jsonPath("$.value.parts[1].acquire_type").value("PURCHASE"))
                .andExpect(jsonPath("$.value.parts[1].sale_status").value("ON_SALE"))
                .andExpect(jsonPath("$.value.parts[1].sort_order").value(0))
                .andExpect(jsonPath("$.value.parts[1].price").value(30))
                .andExpect(jsonPath("$.value.parts[1]", hasKey("required_level")))
                .andExpect(jsonPath("$.value.parts[1]", hasKey("acquire_level")))
                .andExpect(jsonPath("$.value.parts[1].owned").value(false))
                .andExpect(jsonPath("$.value.parts[1].locked").value(false))
                .andExpect(jsonPath("$.value.parts[1].purchasable").value(false))
                .andExpect(jsonPath("$.value.parts[1].layers.length()").value(2))
                .andExpect(jsonPath("$.value.parts[1].layers[0].length()").value(7))
                .andExpect(jsonPath("$.value.parts[1].layers[0].gender").value("UNISEX"))
                .andExpect(jsonPath("$.value.parts[1].layers[0].direction").value("FRONT"))
                .andExpect(jsonPath("$.value.parts[1].layers[0].layer_position").value("TOP"))
                .andExpect(jsonPath("$.value.parts[1].layers[0].z_order").value(90))
                .andExpect(jsonPath("$.value.parts[1].layers[0]", hasKey("tint")))
                .andExpect(jsonPath("$.value.parts[1].layers[0]", hasKey("content_bounds")))
                .andExpect(jsonPath("$.value.bundles").isArray())
                .andExpect(jsonPath("$.value.bundles").isEmpty());
        // 비로그인 구매는 401
        mockMvc.perform(post("/api/v1/avatar/parts/{partId}/purchase", hoodie))
                .andExpect(status().isUnauthorized());

        loginAs(ME);
        mockMvc.perform(get("/api/v1/avatar/catalog").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.parts[2].name").value("hoodie English"))
                .andExpect(jsonPath("$.value.parts[2].purchasable").value(true));
        mockMvc.perform(
                        post("/api/v1/avatar/parts/{partId}/purchase", hoodie)
                                .header("Idempotency-Key", KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("000000"))
                .andExpect(jsonPath("$.value.length()").value(5))
                .andExpect(jsonPath("$.value.part_id").value(hoodie))
                .andExpect(jsonPath("$.value.paid_price").value(30))
                .andExpect(jsonPath("$.value.blue_spent").value(10))
                .andExpect(jsonPath("$.value.pink_spent").value(20))
                .andExpect(jsonPath("$.value.balance.blue").value(0))
                .andExpect(jsonPath("$.value.balance.pink").value(15))
                .andExpect(jsonPath("$.value.balance.total").value(15));
    }

    @Test
    @DisplayName("HTTP — 구매 거절은 4xx·요청 언어 문구(숫자가 채워진다)·value 의 키로 나간다")
    void httpRejections() throws Exception {
        MockMvc mockMvc = mockMvc();
        wallet(ME, 5, 13);
        loginAs(ME);

        // 레벨 잠금 — 문구에 필요한 레벨
        mockMvc.perform(
                        post("/api/v1/avatar/parts/{partId}/purchase", crown)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("121156"))
                .andExpect(jsonPath("$.message").value("레벨 5부터 살 수 있습니다."))
                .andExpect(jsonPath("$.value.required_level").value(5))
                .andExpect(jsonPath("$.value.level").value(1));
        // 다이아 부족 — 문구에 모자란 개수
        mockMvc.perform(
                        post("/api/v1/avatar/parts/{partId}/purchase", hoodie)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121157"))
                .andExpect(jsonPath("$.message").value("다이아가 12개 모자랍니다."))
                .andExpect(jsonPath("$.value.shortage").value(12))
                .andExpect(jsonPath("$.value.price").value(30))
                .andExpect(jsonPath("$.value.balance").value(18));
        mockMvc.perform(
                        post("/api/v1/avatar/parts/{partId}/purchase", hoodie)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("You need 12 more diamonds."));
        // 이미 보유
        wallet(ME, 30, 0);
        mockMvc.perform(post("/api/v1/avatar/parts/{partId}/purchase", hoodie))
                .andExpect(status().isOk());
        mockMvc.perform(
                        post("/api/v1/avatar/parts/{partId}/purchase", hoodie)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("121155"))
                .andExpect(jsonPath("$.message").value("이미 가지고 있는 아이템입니다."))
                .andExpect(jsonPath("$.value.owned").value(true));
        // 없는 부위·키 형식·부위 ID 형식
        mockMvc.perform(post("/api/v1/avatar/parts/{partId}/purchase", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121152"));
        mockMvc.perform(
                        post("/api/v1/avatar/parts/{partId}/purchase", sneakers)
                                .header("Idempotency-Key", "bad key"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121150"));
        mockMvc.perform(post("/api/v1/avatar/parts/{partId}/purchase", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
        mockMvc.perform(get("/api/v1/avatar/catalog").queryParam("slot", "WING"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
    }
}
