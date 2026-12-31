package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarBundleAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarShopService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogBundleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse.Balance;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearablePartResponse;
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
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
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
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 아바타 묶음(한 벌)을 실제 DB(H2)·실제 빈으로 확인한다 — 어드민 등록·판매, 상점 목록의 {@code bundles}, 묶음 구매. Mockito 단위 테스트로는
 * 보이지 않는 것들이다:
 *
 * <ul>
 *   <li>든 부위를 통째로 바꿀 때 유니크 제약({@code uk_avatar_bundle_part})에 걸리지 않는지, 목록 JPQL(판매 상태·이름 검색·정렬)과 "그
 *       부위가 든 묶음" 조회.
 *   <li>묶음 구매 한 건이 구매 기록·차감·원장·보유 행(안 가진 부위만)을 한 트랜잭션으로 남기는지, 같은 키 재요청이 그때 받은 부위를 그대로 돌려주는지.
 *   <li>묶음과 그 안의 낱개를 동시에 사도 한 부위를 두 번 사지 않는지(보유 행의 유니크 제약 → 다시 계산).
 *   <li>든 부위의 판매가 끝나면 묶음이 목록에서 빠지고 살 수 없게 되는지, 묶음에 든 부위를 지울 수 없는지.
 * </ul>
 *
 * <p>기본 스프링 컨텍스트를 그대로 쓴다. 서비스가 스스로 커밋하는 것까지 보려고 테스트 트랜잭션을 걸지 않고, 만든 행은 테스트마다 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("아바타 묶음 통합 테스트")
class AvatarBundleFlowIntegrationTest {

    private static final String ME = "lut993-me";
    private static final String KEY = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";

    @Autowired private AvatarBundleAdminService bundleAdminService;
    @Autowired private AvatarPartAdminService partAdminService;
    @Autowired private AvatarShopService shopService;
    @Autowired private AvatarPurchaseService purchaseService;
    @Autowired private UserAvatarService userAvatarService;
    @Autowired private DiamondService diamondService;
    @Autowired private AvatarBundleRepository bundleRepository;
    @Autowired private AvatarPartRepository partRepository;
    @Autowired private AvatarPurchaseRepository purchaseRepository;
    @Autowired private UserAvatarPartRepository userAvatarPartRepository;
    @Autowired private UserAvatarRepository userAvatarRepository;
    @Autowired private UserDiamondRepository userDiamondRepository;
    @Autowired private DiamondHistoryRepository diamondHistoryRepository;
    @Autowired private UserExperienceRepository userExperienceRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private WebApplicationContext webApplicationContext;

    // 다이아 구매 부위(판매 중)
    private Long hoodie; // 상의 30
    private Long jeans; // 하의 40
    private Long sneakers; // 신발 20

    @BeforeEach
    void setUp() {
        clear();
        hoodie = seed("hoodie", AvatarSlot.TOP, AvatarSaleStatus.ON_SALE, 30, null);
        jeans = seed("jeans", AvatarSlot.BOTTOM, AvatarSaleStatus.ON_SALE, 40, null);
        sneakers = seed("sneakers", AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, 20, null);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        clear();
    }

    private void clear() {
        notificationRepository.deleteAll(
                notificationRepository
                        .findByUserIdOrderByCreatedAtDesc(ME, PageRequest.of(0, 100))
                        .getContent());
        diamondHistoryRepository.deleteAll(histories());
        userDiamondRepository.findByUserId(ME).ifPresent(userDiamondRepository::delete);
        userExperienceRepository.findByUserId(ME).ifPresent(userExperienceRepository::delete);
        userAvatarPartRepository.deleteAll();
        purchaseRepository.deleteAll();
        userAvatarRepository.deleteAll();
        bundleRepository.deleteAll();
        partRepository.deleteAll();
    }

    // ---------- 도우미 ----------

    private Long seed(
            String name, AvatarSlot slot, AvatarSaleStatus status, Integer price, Integer level) {
        return seed(name, slot, AvatarAcquireType.PURCHASE, status, price, level);
    }

    private Long seed(
            String name,
            AvatarSlot slot,
            AvatarAcquireType acquireType,
            AvatarSaleStatus status,
            Integer price,
            Integer level) {
        AvatarPart part = AvatarPart.builder().slot(slot).saleStatus(status).sortOrder(0).build();
        part.changeTexts(
                new AvatarPartTexts(
                        name + " 한국어",
                        name + " English",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null));
        part.changeAcquire(acquireType, price, level, null);
        AvatarLayerPosition position =
                switch (slot) {
                    case TOP -> AvatarLayerPosition.TOP;
                    case BOTTOM -> AvatarLayerPosition.BOTTOM;
                    case SHOES -> AvatarLayerPosition.SHOES;
                    default -> AvatarLayerPosition.HAT;
                };
        List<AvatarPartLayerSpec> specs = new ArrayList<>();
        for (AvatarDirection direction : AvatarDirection.values()) {
            specs.add(
                    new AvatarPartLayerSpec(
                            AvatarGender.UNISEX,
                            direction,
                            position,
                            "https://cdn.test/avatar/part/" + name + "-" + direction + ".png"));
        }
        part.replaceLayers(specs);
        return partRepository.saveAndFlush(part).getId();
    }

    private static AvatarBundleRequest request(
            String name, String nameEn, int price, Integer sortOrder, Long... partIds) {
        return new AvatarBundleRequest(
                name,
                nameEn,
                null,
                null,
                null,
                "한 벌 설명",
                null,
                null,
                null,
                null,
                price,
                sortOrder,
                List.of(partIds));
    }

    /** 판매 중인 묶음을 만든다 */
    private Long bundleOnSale(String name, int price, Long... partIds) {
        Long id = bundleAdminService.create(request(name, name + " EN", price, null, partIds)).id();
        bundleAdminService.changeStatus(id, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE));
        return id;
    }

    private void endPart(Long partId) {
        AvatarPart part = partRepository.findById(partId).orElseThrow();
        part.changeSaleStatus(AvatarSaleStatus.ENDED);
        partRepository.saveAndFlush(part);
    }

    private void wallet(int blue, int pink) {
        UserDiamond diamond =
                userDiamondRepository.findByUserId(ME).orElseGet(() -> UserDiamond.create(ME));
        diamond.setBalance(blue);
        diamond.setPinkBalance(pink);
        userDiamondRepository.saveAndFlush(diamond);
    }

    private void level(int level) {
        UserExperience experience =
                userExperienceRepository
                        .findByUserId(ME)
                        .orElseGet(() -> UserExperience.builder().userId(ME).build());
        experience.setCurrentLevel(level);
        userExperienceRepository.saveAndFlush(experience);
    }

    private Balance balance() {
        var balances = diamondService.getBalances(ME);
        return Balance.of(balances.getBlueBalance(), balances.getPinkBalance());
    }

    private List<DiamondHistory> histories() {
        return diamondHistoryRepository
                .findByUserIdOrderByIdDesc(ME, PageRequest.of(0, 100))
                .getContent();
    }

    private List<Long> ownedPartIds() {
        return userAvatarPartRepository.findPartIdsByUserId(ME).stream().sorted().toList();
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

    private static void loginAs(String userId) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(userId, null, List.of()));
    }

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    // ---------- 어드민 ----------

    @Test
    @DisplayName("어드민 — 등록(준비 중) → 수정(든 부위 통째로) → 판매 조건 → 판매 중 → 목록·검색 → 삭제 규칙")
    void adminFlow() {
        Long draftHat = seed("draft-hat", AvatarSlot.HAT, AvatarSaleStatus.DRAFT, 10, null);
        Long basicTop =
                seed(
                        "basic",
                        AvatarSlot.TOP,
                        AvatarAcquireType.DEFAULT,
                        AvatarSaleStatus.ON_SALE,
                        null,
                        null);

        // 등록 — 준비 중인 부위도 담을 수 있고, 든 부위는 부위 순서로 나온다
        AvatarBundleResponse created =
                bundleAdminService.create(
                        request("봄 한 벌", null, 80, null, sneakers, hoodie, draftHat));
        assertThat(created.saleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
        assertThat(created.partIds()).containsExactly(hoodie, sneakers, draftHat);
        assertThat(created.partsPriceTotal()).isEqualTo(60);
        assertThat(created.createdAt()).isNotNull();
        Long id = created.id();

        // 담을 수 없는 부위
        assertThat(
                        rejected(
                                        AvatarError.BUNDLE_PART_NOT_PURCHASE,
                                        () ->
                                                bundleAdminService.update(
                                                        id,
                                                        request(
                                                                "봄 한 벌", null, 80, null, jeans,
                                                                basicTop)))
                                .getDetail())
                .isEqualTo(Map.of("part_ids", List.of(basicTop)));
        rejected(
                AvatarError.BUNDLE_PART_NOT_FOUND,
                () -> bundleAdminService.update(id, request("봄 한 벌", null, 80, null, 999_999L)));

        // 판매 조건 — 영어 이름이 없고 준비 중인 부위가 들었다
        AvatarException notReady =
                rejected(
                        AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                        () ->
                                bundleAdminService.changeStatus(
                                        id, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE)));
        assertThat(notReady.getDetail())
                .isEqualTo(
                        Map.of(
                                "missing",
                                List.of("NAME_EN", "PARTS_ON_SALE"),
                                "part_ids",
                                List.of(draftHat)));

        // 수정 — 든 부위를 통째로 바꾼다(그대로인 부위·빠진 부위·새 부위가 섞여도 유니크 제약에 걸리지 않는다)
        AvatarBundleResponse updated =
                bundleAdminService.update(
                        id, request("봄 한 벌", "Spring outfit", 70, 2, jeans, hoodie, sneakers));
        assertThat(updated.partIds()).containsExactly(hoodie, jeans, sneakers);
        assertThat(updated.partsPriceTotal()).isEqualTo(90);
        assertThat(updated.sortOrder()).isEqualTo(2);
        assertThat(bundleAdminService.get(id).partIds()).containsExactly(hoodie, jeans, sneakers);

        // 판매 중으로 — 그 뒤의 수정도 판매 조건을 지켜야 한다
        assertThat(
                        bundleAdminService
                                .changeStatus(
                                        id, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE))
                                .saleStatus())
                .isEqualTo(AvatarSaleStatus.ON_SALE);
        assertThat(
                        rejected(
                                        AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                                        () ->
                                                bundleAdminService.update(
                                                        id,
                                                        request(
                                                                "봄 한 벌",
                                                                "Spring outfit",
                                                                70,
                                                                2,
                                                                hoodie)))
                                .getDetail())
                .isEqualTo(Map.of("missing", List.of("PARTS")));

        // 목록 — 판매 상태·이름(5개 언어, 대소문자 무시), 정렬 순서 → ID
        Long other = bundleAdminService.create(request("여름 한 벌", null, 50, 0)).id();
        assertThat(
                        bundleAdminService.search(null, null, 0, 20).content().stream()
                                .map(AvatarBundleResponse::id))
                .containsExactly(other, id);
        assertThat(bundleAdminService.search(AvatarSaleStatus.ON_SALE, null, 0, 20).content())
                .extracting(AvatarBundleResponse::id)
                .containsExactly(id);
        assertThat(bundleAdminService.search(null, "spring OUT", 0, 20).content())
                .extracting(AvatarBundleResponse::id)
                .containsExactly(id);
        assertThat(bundleAdminService.search(null, "여름", 0, 20).totalElements()).isEqualTo(1);
        assertThat(bundleAdminService.search(AvatarSaleStatus.ENDED, null, 0, 20).content())
                .isEmpty();

        // 삭제 — 판매한 적이 있는 묶음은 지울 수 없고, 준비 중인 묶음은 지워진다
        assertThat(
                        rejected(
                                        AvatarError.BUNDLE_DELETE_NOT_DRAFT,
                                        () -> {
                                            bundleAdminService.delete(id);
                                            return null;
                                        })
                                .getStatus()
                                .value())
                .isEqualTo(409);
        bundleAdminService.delete(other);
        assertThat(bundleRepository.existsById(other)).isFalse();
        rejected(AvatarError.BUNDLE_NOT_FOUND, () -> bundleAdminService.get(other));
    }

    @Test
    @DisplayName("묶음에 든 부위는 지울 수 없다(409) — 묶음에서 빼면 지워진다")
    void partInBundleCannotBeDeleted() {
        Long draftHat = seed("draft-hat", AvatarSlot.HAT, AvatarSaleStatus.DRAFT, 10, null);
        Long bundleId =
                bundleAdminService.create(request("모자 한 벌", null, 30, null, hoodie, draftHat)).id();

        AvatarException e =
                rejected(
                        AvatarError.PART_IN_BUNDLE,
                        () -> {
                            partAdminService.delete(draftHat);
                            return null;
                        });

        assertThat(e.getStatus().value()).isEqualTo(409);
        assertThat(e.getDetail()).isEqualTo(Map.of("bundle_ids", List.of(bundleId)));
        assertThat(partRepository.existsById(draftHat)).isTrue();

        bundleAdminService.update(bundleId, request("모자 한 벌", null, 30, null, hoodie));
        partAdminService.delete(draftHat);
        assertThat(partRepository.existsById(draftHat)).isFalse();
    }

    // ---------- 상점 목록·구매 ----------

    @Test
    @DisplayName("묶음 판매 → 목록에 나옴 → 부위 하나를 낱개로 삼 → 낼 값이 줄어듦 → 묶음 구매(나머지 부위만) → 다시 사면 409")
    void purchaseFlow() {
        Long bundleId = bundleOnSale("봄 한 벌", 80, hoodie, jeans, sneakers);
        wallet(40, 60);

        // ① 목록 — 아무것도 안 가졌다: 낼 값 = 묶음 가격
        AvatarCatalogBundleResponse listed =
                shopService.getCatalog(ME, null, "ko").bundles().get(0);
        assertThat(listed.id()).isEqualTo(bundleId);
        assertThat(listed.name()).isEqualTo("봄 한 벌");
        assertThat(listed.description()).isEqualTo("한 벌 설명");
        assertThat(listed.price()).isEqualTo(80);
        assertThat(listed.myPrice()).isEqualTo(80);
        assertThat(listed.parts())
                .containsExactly(
                        new AvatarCatalogBundleResponse.BundlePart(hoodie, 30, false),
                        new AvatarCatalogBundleResponse.BundlePart(jeans, 40, false),
                        new AvatarCatalogBundleResponse.BundlePart(sneakers, 20, false));
        assertThat(listed.ownedAll()).isFalse();
        assertThat(listed.locked()).isFalse();
        assertThat(listed.purchasable()).isTrue();
        // 비로그인 — 낼 값은 묶음 가격, 살 수 없다. slot 으로 걸러도 묶음에 든 부위는 parts 에 실린다
        AvatarCatalogResponse anonymous = shopService.getCatalog(null, AvatarSlot.SHOES, "en");
        assertThat(anonymous.bundles().get(0).name()).isEqualTo("봄 한 벌 EN");
        assertThat(anonymous.bundles().get(0).myPrice()).isEqualTo(80);
        assertThat(anonymous.bundles().get(0).purchasable()).isFalse();
        assertThat(anonymous.parts())
                .extracting(AvatarCatalogPartResponse::id)
                .containsExactly(hoodie, jeans, sneakers);

        // ② 상의를 먼저 낱개로 산다(블루 30) → 묶음에서 낼 값이 50 으로 줄어든다
        purchaseService.purchasePart(ME, hoodie, null);
        AvatarCatalogBundleResponse afterPart =
                shopService.getCatalog(ME, null, "ko").bundles().get(0);
        assertThat(afterPart.myPrice()).isEqualTo(50);
        assertThat(afterPart.parts().get(0).owned()).isTrue();
        assertThat(afterPart.purchasable()).isTrue();

        // ③ 묶음 구매 — 블루 10 을 먼저 다 쓰고 핑크 40, 나머지 부위(하의·신발)만 받는다
        AvatarBundlePurchaseResponse bought = purchaseService.purchaseBundle(ME, bundleId, KEY);

        assertThat(bought)
                .isEqualTo(
                        new AvatarBundlePurchaseResponse(
                                bundleId,
                                List.of(jeans, sneakers),
                                50,
                                10,
                                40,
                                new Balance(0, 20, 20)));
        assertThat(balance()).isEqualTo(new Balance(0, 20, 20));
        assertThat(ownedPartIds()).containsExactly(hoodie, jeans, sneakers);
        // 구매 기록 — 묶음 ID 로, 낸 값 50
        AvatarPurchase purchase =
                purchaseRepository.findByUserIdAndIdempotencyKey(ME, KEY).orElseThrow();
        assertThat(purchase.getBundleId()).isEqualTo(bundleId);
        assertThat(purchase.getPartId()).isNull();
        assertThat(purchase.getPrice()).isEqualTo(50);
        assertThat(purchase.getBlueSpent()).isEqualTo(10);
        assertThat(purchase.getPinkSpent()).isEqualTo(40);
        // 보유 행 — 묶음으로 얻은 부위는 BUNDLE·낸 값 없음·그 구매 기록을 가리킨다
        List<UserAvatarPart> bundled =
                userAvatarPartRepository.findAll().stream()
                        .filter(row -> row.getAcquireSource() == AvatarAcquireSource.BUNDLE)
                        .toList();
        assertThat(bundled)
                .extracting(UserAvatarPart::getPartId)
                .containsExactlyInAnyOrder(jeans, sneakers);
        assertThat(bundled)
                .allSatisfy(
                        row -> {
                            assertThat(row.getPaidPrice()).isNull();
                            assertThat(row.getPurchaseId()).isEqualTo(purchase.getId());
                        });
        // 원장 — AVATAR_SHOP, source_id = 구매 기록 ID, 핑크에서 나간 양만 음수
        DiamondHistory history = histories().get(0);
        assertThat(history.getType()).isEqualTo(DiamondType.AVATAR_SHOP);
        assertThat(history.getSourceId()).isEqualTo(purchase.getId());
        assertThat(history.getAmount()).isEqualTo(-50);
        assertThat(history.getPinkAmount()).isEqualTo(-40);
        assertThat(history.getBalanceAfter()).isEqualTo(20);
        assertThat(history.getDescription()).isEqualTo("봄 한 벌 구매");
        assertThat(diamondService.getSpentPinkTotal(ME)).isEqualTo(40L);
        // 산 부위는 내 아바타에서 입을 수 있는 부위로 나온다
        assertThat(userAvatarService.getMine(ME, "ko").parts())
                .extracting(AvatarWearablePartResponse::id)
                .containsExactly(hoodie, jeans, sneakers);

        // ④ 같은 키로 다시 — 차감·지급 없이 그때 받은 부위와 지금 잔액
        assertThat(purchaseService.purchaseBundle(ME, bundleId, KEY)).isEqualTo(bought);
        assertThat(purchaseRepository.count()).isEqualTo(2);
        assertThat(histories()).hasSize(2);
        // 그 키로 부위를 사려 하면 400
        rejected(AvatarError.SHOP_KEY_INVALID, () -> purchaseService.purchasePart(ME, jeans, KEY));

        // ⑤ 다시 사면 모두 가졌다 409 — 목록에서도 살 수 없다
        AvatarException again =
                rejected(
                        AvatarError.SHOP_BUNDLE_ALL_OWNED,
                        () -> purchaseService.purchaseBundle(ME, bundleId, null));
        assertThat(again.getStatus().value()).isEqualTo(409);
        assertThat(again.getDetail()).isEqualTo(Map.of("owned", true));
        AvatarCatalogBundleResponse ownedAll =
                shopService.getCatalog(ME, null, "ko").bundles().get(0);
        assertThat(ownedAll.ownedAll()).isTrue();
        assertThat(ownedAll.myPrice()).isZero();
        assertThat(ownedAll.purchasable()).isFalse();
        assertThat(balance()).isEqualTo(new Balance(0, 20, 20));
    }

    @Test
    @DisplayName("구매 알림 — 묶음 이름으로 한 번 온다")
    void purchaseNotification() throws Exception {
        Long bundleId = bundleOnSale("봄 한 벌", 80, hoodie, jeans);
        wallet(80, 0);

        purchaseService.purchaseBundle(ME, bundleId, null);

        Long purchaseId = purchaseRepository.findAll().get(0).getId();
        long deadline = System.currentTimeMillis() + 10_000;
        List<Notification> found = List.of();
        while (found.isEmpty() && System.currentTimeMillis() < deadline) {
            found =
                    notificationRepository.findUnreadByUserId(ME).stream()
                            .filter(
                                    n ->
                                            n.getNotificationType()
                                                    == NotificationType.AVATAR_PART_PURCHASED)
                            .toList();
            if (found.isEmpty()) {
                Thread.sleep(100);
            }
        }
        assertThat(found).hasSize(1);
        // 테스트 유저는 유저 표에 없어 기본 언어(영어) — 묶음의 영어 이름
        assertThat(found.get(0).getMessage())
                .isEqualTo("You bought the '봄 한 벌 EN' item. Try it on now!");
        assertThat(found.get(0).getReferenceId()).isEqualTo(purchaseId);
        assertThat(found.get(0).getActionUrl()).isEqualTo("/profile/" + ME + "?tab=avatar");
    }

    @Test
    @DisplayName("낼 값이 0 이면(가진 부위의 낱개 합이 묶음 가격 이상) 잔액이 없어도 남은 부위를 받는다 — 원장에는 0 인 행이 남는다")
    void freeWhenOwnedPartsCoverThePrice() {
        // 낱개 합 90, 묶음 60 — 상의·하의(70)를 가졌으면 낼 값 0
        Long bundleId = bundleOnSale("봄 한 벌", 60, hoodie, jeans, sneakers);
        wallet(70, 0);
        purchaseService.purchasePart(ME, hoodie, null);
        purchaseService.purchasePart(ME, jeans, null);
        assertThat(balance()).isEqualTo(new Balance(0, 0, 0));
        assertThat(shopService.getCatalog(ME, null, "ko").bundles().get(0).myPrice()).isZero();

        AvatarBundlePurchaseResponse bought = purchaseService.purchaseBundle(ME, bundleId, null);

        assertThat(bought)
                .isEqualTo(
                        new AvatarBundlePurchaseResponse(
                                bundleId, List.of(sneakers), 0, 0, 0, new Balance(0, 0, 0)));
        assertThat(ownedPartIds()).containsExactly(hoodie, jeans, sneakers);
        DiamondHistory history = histories().get(0);
        assertThat(history.getType()).isEqualTo(DiamondType.AVATAR_SHOP);
        assertThat(history.getAmount()).isZero();
        assertThat(history.getPinkAmount()).isZero();
    }

    @Test
    @DisplayName("거절 — 없는 묶음·준비 중 404 → 판매 중이 아님 400 → 레벨 403(가장 높은 레벨) → 다이아 부족 400(price = 낼 값)")
    void rejections() {
        Long crown = seed("crown", AvatarSlot.HAT, AvatarSaleStatus.ON_SALE, 10, 7);
        Long lockedBundle = bundleOnSale("왕관 한 벌", 50, hoodie, crown);
        Long draft =
                bundleAdminService.create(request("준비 중", "Draft", 50, null, hoodie, jeans)).id();
        wallet(5, 10);

        assertThat(
                        rejected(
                                        AvatarError.SHOP_BUNDLE_NOT_FOUND,
                                        () -> purchaseService.purchaseBundle(ME, 999_999L, null))
                                .getStatus()
                                .value())
                .isEqualTo(404);
        rejected(
                AvatarError.SHOP_BUNDLE_NOT_FOUND,
                () -> purchaseService.purchaseBundle(ME, draft, null));

        // 레벨 1 — 왕관(레벨 7 부터)이 잠겨 있다. 다이아가 모자라도 레벨 사유가 먼저다
        AvatarException locked =
                rejected(
                        AvatarError.SHOP_LEVEL_LOCKED,
                        () -> purchaseService.purchaseBundle(ME, lockedBundle, null));
        assertThat(locked.getStatus().value()).isEqualTo(403);
        assertThat(locked.getDetail()).isEqualTo(Map.of("required_level", 7, "level", 1));
        assertThat(shopService.getCatalog(ME, null, "ko").bundles().get(0).locked()).isTrue();
        assertThat(shopService.getCatalog(ME, null, "ko").bundles().get(0).purchasable()).isFalse();

        level(7);
        AvatarException shortage =
                rejected(
                        AvatarError.SHOP_INSUFFICIENT_DIAMONDS,
                        () -> purchaseService.purchaseBundle(ME, lockedBundle, null));
        assertThat(shortage.getDetail())
                .isEqualTo(Map.of("shortage", 35, "price", 50, "balance", 15));

        // 묶음의 판매가 끝났다
        bundleAdminService.changeStatus(
                lockedBundle, new AvatarPartStatusRequest(AvatarSaleStatus.ENDED));
        assertThat(
                        rejected(
                                        AvatarError.SHOP_BUNDLE_NOT_ON_SALE,
                                        () ->
                                                purchaseService.purchaseBundle(
                                                        ME, lockedBundle, null))
                                .getStatus()
                                .value())
                .isEqualTo(400);

        assertThat(purchaseRepository.count()).isZero();
        assertThat(userAvatarPartRepository.count()).isZero();
        assertThat(histories()).isEmpty();
        assertThat(balance()).isEqualTo(new Balance(5, 10, 15));
    }

    @Test
    @DisplayName("든 부위의 판매가 끝나면 — 묶음의 판매 상태 값은 그대로인데 목록에서 빠지고 살 수 없다(400)")
    void partEndedHidesTheBundle() {
        Long bundleId = bundleOnSale("봄 한 벌", 80, hoodie, jeans, sneakers);
        wallet(100, 0);
        assertThat(shopService.getCatalog(ME, null, "ko").bundles()).hasSize(1);

        endPart(sneakers);

        assertThat(shopService.getCatalog(ME, null, "ko").bundles()).isEmpty();
        assertThat(shopService.getCatalog(null, null, "ko").bundles()).isEmpty();
        assertThat(bundleAdminService.get(bundleId).saleStatus())
                .isEqualTo(AvatarSaleStatus.ON_SALE);
        assertThat(bundleAdminService.get(bundleId).parts())
                .filteredOn(part -> part.partId().equals(sneakers))
                .singleElement()
                .satisfies(part -> assertThat(part.saleStatus()).isEqualTo(AvatarSaleStatus.ENDED));
        rejected(
                AvatarError.SHOP_BUNDLE_NOT_ON_SALE,
                () -> purchaseService.purchaseBundle(ME, bundleId, null));
        assertThat(balance()).isEqualTo(new Balance(100, 0, 100));
        // 판매가 끝난 부위가 든 채로는 묶음을 다시 판매 중으로 돌릴 수도 없다
        bundleAdminService.changeStatus(
                bundleId, new AvatarPartStatusRequest(AvatarSaleStatus.ENDED));
        assertThat(
                        rejected(
                                        AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                                        () ->
                                                bundleAdminService.changeStatus(
                                                        bundleId,
                                                        new AvatarPartStatusRequest(
                                                                AvatarSaleStatus.ON_SALE)))
                                .getDetail())
                .isEqualTo(
                        Map.of("missing", List.of("PARTS_ON_SALE"), "part_ids", List.of(sneakers)));
    }

    @Test
    @DisplayName("묶음과 그 안의 낱개를 동시에 사도 한 부위를 두 번 사지 않는다 — 어느 쪽이 먼저든 낸 값의 합이 맞다")
    void concurrentBundleAndPartPurchase() throws Exception {
        Long bundleId = bundleOnSale("봄 한 벌", 80, hoodie, jeans, sneakers);
        wallet(200, 0);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Object> results = new ArrayList<>();
        try {
            List<Future<Object>> futures = new ArrayList<>();
            futures.add(
                    pool.submit(
                            () -> {
                                start.await();
                                return purchaseService.purchaseBundle(ME, bundleId, null);
                            }));
            futures.add(
                    pool.submit(
                            () -> {
                                start.await();
                                return purchaseService.purchasePart(ME, hoodie, null);
                            }));
            start.countDown();
            for (Future<Object> future : futures) {
                try {
                    results.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    results.add(e.getCause());
                }
            }
        } finally {
            pool.shutdownNow();
        }

        // 묶음 구매는 늘 성공한다. 낱개 구매는 성공했거나(먼저 끝남) 이미 보유로 거절됐다(묶음이 먼저 끝남)
        assertThat(results.get(0)).isInstanceOf(AvatarBundlePurchaseResponse.class);
        AvatarBundlePurchaseResponse bundle = (AvatarBundlePurchaseResponse) results.get(0);
        assertThat(ownedPartIds()).containsExactly(hoodie, jeans, sneakers);
        if (results.get(1) instanceof AvatarException rejectedPart) {
            assertThat(rejectedPart.getError()).isEqualTo(AvatarError.SHOP_ALREADY_OWNED);
            assertThat(bundle.paidPrice()).isEqualTo(80);
            assertThat(bundle.grantedPartIds()).containsExactly(hoodie, jeans, sneakers);
            assertThat(balance()).isEqualTo(new Balance(120, 0, 120));
            assertThat(purchaseRepository.count()).isEqualTo(1);
        } else {
            // 낱개(30)가 먼저 — 묶음은 그 부위를 뺀 값(50)으로 나머지만 받았다
            assertThat(bundle.paidPrice()).isEqualTo(50);
            assertThat(bundle.grantedPartIds()).containsExactly(jeans, sneakers);
            assertThat(balance()).isEqualTo(new Balance(120, 0, 120));
            assertThat(purchaseRepository.count()).isEqualTo(2);
        }
        assertThat(histories().stream().mapToInt(DiamondHistory::getAmount).sum()).isEqualTo(-80);
        assertThat(userAvatarPartRepository.count()).isEqualTo(3);
    }

    // ---------- HTTP ----------

    @Test
    @DisplayName("HTTP — 어드민 등록·판매 → 상점 목록의 bundles → 묶음 구매 → 거절이 계약의 모양으로 나간다")
    void httpContract() throws Exception {
        MockMvc mockMvc = mockMvc();
        wallet(40, 60);
        String body =
                """
                {"name": "봄 한 벌", "name_en": "Spring outfit", "description": "한 벌 설명",
                 "price": 80, "part_ids": [%d, %d]}
                """
                        .formatted(jeans, hoodie);

        mockMvc.perform(
                        post("/api/internal/avatar/bundles")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(19))
                .andExpect(jsonPath("$.value.sale_status").value("DRAFT"))
                .andExpect(jsonPath("$.value.sort_order").value(0))
                .andExpect(jsonPath("$.value.part_ids[0]").value(hoodie))
                .andExpect(jsonPath("$.value.parts[0].length()").value(8))
                .andExpect(jsonPath("$.value.parts[0].part_id").value(hoodie))
                .andExpect(jsonPath("$.value.parts[0].slot").value("TOP"))
                .andExpect(jsonPath("$.value.parts[0].name").value("hoodie 한국어"))
                .andExpect(jsonPath("$.value.parts[0].name_en").value("hoodie English"))
                .andExpect(jsonPath("$.value.parts[0].acquire_type").value("PURCHASE"))
                .andExpect(jsonPath("$.value.parts[0].price").value(30))
                .andExpect(jsonPath("$.value.parts[0].sale_status").value("ON_SALE"))
                .andExpect(jsonPath("$.value.parts_price_total").value(70));
        Long bundleId = bundleRepository.findAll().get(0).getId();
        mockMvc.perform(
                        put("/api/internal/avatar/bundles/{id}/status", bundleId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"sale_status\": \"ON_SALE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.sale_status").value("ON_SALE"));
        mockMvc.perform(get("/api/internal/avatar/bundles").queryParam("sale_status", "ON_SALE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.content.length()").value(1))
                .andExpect(jsonPath("$.value.total_elements").value(1));
        // 판매한 묶음은 지울 수 없다 — 문구는 요청 언어
        mockMvc.perform(
                        delete("/api/internal/avatar/bundles/{id}", bundleId)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("121168"))
                .andExpect(
                        jsonPath("$.message")
                                .value("판매한 적이 있는 묶음은 지울 수 없습니다. 판매 상태를 판매 끝으로 바꿔 주세요."));
        // 요청 형식 오류는 400 121102
        mockMvc.perform(
                        post("/api/internal/avatar/bundles")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\": \"한 벌\", \"price\": 80}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.value.field").value("part_ids"));

        // 상점 목록 — 비로그인
        mockMvc.perform(get("/api/v1/avatar/catalog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.bundles.length()").value(1))
                .andExpect(jsonPath("$.value.bundles[0].length()").value(9))
                .andExpect(jsonPath("$.value.bundles[0].id").value(bundleId))
                .andExpect(jsonPath("$.value.bundles[0].name").value("봄 한 벌"))
                .andExpect(jsonPath("$.value.bundles[0].description").value("한 벌 설명"))
                .andExpect(jsonPath("$.value.bundles[0].price").value(80))
                .andExpect(jsonPath("$.value.bundles[0].my_price").value(80))
                .andExpect(jsonPath("$.value.bundles[0].parts[0].part_id").value(hoodie))
                .andExpect(jsonPath("$.value.bundles[0].parts[0].price").value(30))
                .andExpect(jsonPath("$.value.bundles[0].parts[0].owned").value(false))
                .andExpect(jsonPath("$.value.bundles[0].owned_all").value(false))
                .andExpect(jsonPath("$.value.bundles[0].locked").value(false))
                .andExpect(jsonPath("$.value.bundles[0].purchasable").value(false));
        // 비로그인 묶음 구매는 401
        mockMvc.perform(post("/api/v1/avatar/bundles/{bundleId}/purchase", bundleId))
                .andExpect(status().isUnauthorized());

        loginAs(ME);
        mockMvc.perform(
                        post("/api/v1/avatar/bundles/{bundleId}/purchase", bundleId)
                                .header("Idempotency-Key", KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(6))
                .andExpect(jsonPath("$.value.bundle_id").value(bundleId))
                .andExpect(jsonPath("$.value.granted_part_ids.length()").value(2))
                .andExpect(jsonPath("$.value.paid_price").value(80))
                .andExpect(jsonPath("$.value.blue_spent").value(40))
                .andExpect(jsonPath("$.value.pink_spent").value(40))
                .andExpect(jsonPath("$.value.balance.blue").value(0))
                .andExpect(jsonPath("$.value.balance.pink").value(20))
                .andExpect(jsonPath("$.value.balance.total").value(20));
        mockMvc.perform(
                        post("/api/v1/avatar/bundles/{bundleId}/purchase", bundleId)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("121172"))
                .andExpect(jsonPath("$.message").value("묶음의 아이템을 이미 모두 가지고 있습니다."))
                .andExpect(jsonPath("$.value.owned").value(true));
        mockMvc.perform(post("/api/v1/avatar/bundles/{bundleId}/purchase", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121170"));
    }
}
