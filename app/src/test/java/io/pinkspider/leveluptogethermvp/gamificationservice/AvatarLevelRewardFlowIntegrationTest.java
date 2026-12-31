package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarLevelRewardBackfillService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarLevelRewardTxService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarShopService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarLevelRewardBackfillResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearablePartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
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
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.DiamondHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserDiamondRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.Notification;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums.UserStatus;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 아바타 레벨 달성 보상을 실제 DB(H2)·실제 빈으로 확인한다 — 레벨업 때 지급, 읽을 때 채우기, 이미 넘은 유저 채우기. Mockito 단위 테스트로는 보이지 않는
 * 것들이다:
 *
 * <ul>
 *   <li><b>실제 레벨업 흐름</b>: 경험치를 실제 서비스로 올리면 {@code UserLevelUpEvent} 가 그 트랜잭션의 커밋 뒤에 나가고, 리스너가 커밋 뒤
 *       콜백 안에서 새 트랜잭션으로 부위를 넣고, 그 커밋 뒤에 알림이 한 건 만들어지는지. 발행자를 가짜로 바꾸면 "커밋 뒤 콜백 안의 쓰기가 저장되지 않는다"·"다시
 *       낸 이벤트가 버려진다"를 잡지 못한다.
 *   <li>지급 쿼리(판매 중인 레벨 획득 부위 중 안 가진 것)와 "지금 레벨" 하위 쿼리, {@code ON CONFLICT DO NOTHING} 삽입.
 *   <li>읽을 때 채운 부위가 같은 요청의 응답에 들어가는지(읽기 전용 트랜잭션보다 먼저 따로 커밋).
 *   <li>이미 넘은 유저 채우기의 커서·활성 유저 거르기·두 번째 실행 0.
 * </ul>
 *
 * <p>기본 스프링 컨텍스트를 그대로 쓴다. 서비스가 스스로 커밋하는 것까지 보려고 테스트 트랜잭션을 걸지 않고, 만든 행은 테스트마다 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("아바타 레벨 보상 통합 테스트")
class AvatarLevelRewardFlowIntegrationTest {

    private static final String PREFIX = "lut994-";
    private static final AtomicLong SEQ = new AtomicLong(System.currentTimeMillis() % 100_000);

    @Autowired private UserExperienceService userExperienceService;
    @Autowired private UserAvatarService userAvatarService;
    @Autowired private AvatarShopService shopService;
    @Autowired private AvatarLevelRewardTxService levelRewardTxService;
    @Autowired private AvatarLevelRewardBackfillService backfillService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserExperienceRepository userExperienceRepository;
    @Autowired private AvatarPartRepository partRepository;
    @Autowired private AvatarBundleRepository bundleRepository;
    @Autowired private AvatarPurchaseRepository purchaseRepository;
    @Autowired private UserAvatarPartRepository userAvatarPartRepository;
    @Autowired private UserAvatarRepository userAvatarRepository;
    @Autowired private UserDiamondRepository userDiamondRepository;
    @Autowired private DiamondHistoryRepository diamondHistoryRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private WebApplicationContext webApplicationContext;

    /** 이 테스트가 만든 유저(유저 표에 있는 것)와 경험치 행만 만든 ID */
    private final List<String> users = new ArrayList<>();

    private final List<String> experienceOnly = new ArrayList<>();

    // 판매 중인 레벨 획득 부위
    private Long hat2; // 레벨 2
    private Long top3; // 레벨 3
    private Long shoes5; // 레벨 5
    // 주지 않는 부위
    private Long draft2; // 준비 중
    private Long ended2; // 판매 끝
    private Long paid; // 다이아 구매

    @BeforeEach
    void setUp() {
        clearAvatar();
        hat2 = seedLevel("hat", AvatarSlot.HAT, AvatarSaleStatus.ON_SALE, 2);
        top3 = seedLevel("top", AvatarSlot.TOP, AvatarSaleStatus.ON_SALE, 3);
        shoes5 = seedLevel("shoes", AvatarSlot.SHOES, AvatarSaleStatus.ON_SALE, 5);
        draft2 = seedLevel("draft", AvatarSlot.BOTTOM, AvatarSaleStatus.DRAFT, 2);
        ended2 = seedLevel("ended", AvatarSlot.BOTTOM, AvatarSaleStatus.ENDED, 2);
        paid =
                seed(
                        "paid",
                        AvatarSlot.BOTTOM,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE);
    }

    @AfterEach
    void cleanUp() throws InterruptedException {
        SecurityContextHolder.clearContext();
        // 레벨업이 낸 비동기 알림이 다 들어온 뒤에 지운다(늦게 들어온 행이 남지 않게)
        Thread.sleep(300);
        List<String> everyone = new ArrayList<>(users);
        everyone.addAll(experienceOnly);
        for (String userId : everyone) {
            notificationRepository.deleteAll(
                    notificationRepository
                            .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 200))
                            .getContent());
            diamondHistoryRepository.deleteAll(
                    diamondHistoryRepository
                            .findByUserIdOrderByIdDesc(userId, PageRequest.of(0, 200))
                            .getContent());
            userDiamondRepository.findByUserId(userId).ifPresent(userDiamondRepository::delete);
            userExperienceRepository
                    .findByUserId(userId)
                    .ifPresent(userExperienceRepository::delete);
        }
        clearAvatar();
        userRepository.deleteAll(userRepository.findAllById(users));
        users.clear();
        experienceOnly.clear();
    }

    private void clearAvatar() {
        userAvatarPartRepository.deleteAll();
        purchaseRepository.deleteAll();
        userAvatarRepository.deleteAll();
        bundleRepository.deleteAll();
        partRepository.deleteAll();
    }

    // ---------- 도우미 ----------

    /** 유저 표에 있는 활성 유저 — 알림 언어는 한국어 */
    private String user(String name) {
        long seq = SEQ.incrementAndGet();
        Users user =
                Users.builder()
                        .nickname(PREFIX + name + "-" + seq)
                        .email(PREFIX + name + "-" + seq + "@test.com")
                        .provider("google")
                        .build();
        user.updatePreferredLocale("ko");
        String id = userRepository.saveAndFlush(user).getId();
        users.add(id);
        return id;
    }

    /** 경험치 행을 그 레벨로 만든다 — 레벨업 이벤트 없이 */
    private void setLevel(String userId, int level) {
        UserExperience experience =
                userExperienceRepository
                        .findByUserId(userId)
                        .orElseGet(() -> UserExperience.builder().userId(userId).build());
        experience.setCurrentLevel(level);
        experience.setCurrentExp(0);
        userExperienceRepository.saveAndFlush(experience);
    }

    /**
     * 그 레벨에서 다음 레벨로 가는 데 필요한 경험치 — 레벨 설정이 있든 없든(기본 공식) 서비스가 보는 값 그대로. 경험치 행만 있는 가짜 ID 로 읽는다(레벨업 이벤트
     * 없음).
     */
    private int requiredFrom(int level) {
        String probe = PREFIX + "probe";
        if (!experienceOnly.contains(probe)) {
            experienceOnly.add(probe);
        }
        setLevel(probe, level);
        return userExperienceService.getUserExperience(probe).getNextLevelRequiredExp();
    }

    private Long seedLevel(String name, AvatarSlot slot, AvatarSaleStatus status, int level) {
        Long id = seed(name, slot, AvatarAcquireType.LEVEL, status);
        AvatarPart part = partRepository.findById(id).orElseThrow();
        part.changeAcquire(AvatarAcquireType.LEVEL, null, null, level);
        partRepository.saveAndFlush(part);
        return id;
    }

    private Long seed(
            String name, AvatarSlot slot, AvatarAcquireType acquireType, AvatarSaleStatus status) {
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
        part.changeAcquire(
                acquireType,
                acquireType == AvatarAcquireType.PURCHASE ? 30 : null,
                null,
                acquireType == AvatarAcquireType.LEVEL ? 1 : null);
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

    private List<UserAvatarPart> ownedRows(String userId) {
        return userAvatarPartRepository.findAll().stream()
                .filter(row -> row.getUserId().equals(userId))
                .toList();
    }

    private List<Long> ownedPartIds(String userId) {
        return userAvatarPartRepository.findPartIdsByUserId(userId).stream().sorted().toList();
    }

    private List<Notification> notifications(String userId, NotificationType type) {
        return notificationRepository.findUnreadByUserId(userId).stream()
                .filter(n -> n.getNotificationType() == type)
                .toList();
    }

    /** 그 종류의 알림이 {@code count} 건이 될 때까지 기다린다 */
    private List<Notification> awaitNotifications(String userId, NotificationType type, int count)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10_000;
        List<Notification> found = notifications(userId, type);
        while (found.size() < count && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
            found = notifications(userId, type);
        }
        assertThat(found).as("%s 알림 %d건", type, count).hasSize(count);
        return found;
    }

    private static void loginAs(String userId) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(userId, null, List.of()));
    }

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    // ---------- 레벨업 때 ----------

    @Test
    @DisplayName(
            "실제 레벨업 — 경험치 한 번에 레벨 1 → 3: 레벨 2·3 부위를 함께 받고 알림은 한 건. 다음 레벨업(→ 5)에 남은 부위, 받을 것이"
                    + " 없는 레벨업(→ 6)에는 알림이 없다")
    void levelUpGrantsPartsAndOneNotification() throws InterruptedException {
        String me = user("me");
        int toLevel3 = requiredFrom(1) + requiredFrom(2);
        int toLevel5 = requiredFrom(3) + requiredFrom(4);
        int toLevel6 = requiredFrom(5);

        // ① 1 → 3 (한 번의 지급으로 두 레벨)
        assertThat(
                        userExperienceService
                                .addExperience(me, toLevel3, ExpSourceType.EVENT, null, "lut994")
                                .getCurrentLevel())
                .isEqualTo(3);

        // 지급이 돌아온 시점에 이미 들어가 있다 — 리스너는 커밋 뒤 같은 스레드에서 돈다
        assertThat(ownedPartIds(me)).containsExactly(hat2, top3);
        assertThat(ownedRows(me))
                .allSatisfy(
                        row -> {
                            assertThat(row.getAcquireSource()).isEqualTo(AvatarAcquireSource.LEVEL);
                            assertThat(row.getPaidPrice()).isNull();
                            assertThat(row.getPurchaseId()).isNull();
                            assertThat(row.getAcquiredAt()).isNotNull();
                        });
        // 알림 한 건 — 대표는 획득 레벨이 가장 높은 부위(레벨 3), 나머지 1개. 받는 사람 언어(한국어)의 이름
        Notification first = awaitNotifications(me, NotificationType.AVATAR_PART_GRANTED, 1).get(0);
        assertThat(first.getTitle()).isEqualTo("아바타 아이템이 도착했습니다!");
        assertThat(first.getMessage()).isEqualTo("'top 한국어' 외 1개 아이템을 받았어요. 지금 입어 보세요!");
        assertThat(first.getReferenceId()).isEqualTo(top3);
        assertThat(first.getReferenceType()).isEqualTo("AVATAR_PART");
        assertThat(first.getActionUrl()).isEqualTo("/profile/" + me + "?tab=avatar");

        // ② 3 → 5: 레벨 5 부위 하나 — 이미 받은 부위는 다시 주지 않는다
        assertThat(
                        userExperienceService
                                .addExperience(me, toLevel5, ExpSourceType.EVENT, null, "lut994")
                                .getCurrentLevel())
                .isEqualTo(5);
        assertThat(ownedPartIds(me)).containsExactly(hat2, top3, shoes5);
        List<Notification> two = awaitNotifications(me, NotificationType.AVATAR_PART_GRANTED, 2);
        assertThat(two)
                .filteredOn(n -> n.getReferenceId().equals(shoes5))
                .singleElement()
                .satisfies(
                        n ->
                                assertThat(n.getMessage())
                                        .isEqualTo("'shoes 한국어' 아이템을 받았어요. 지금 입어 보세요!"));

        // ③ 5 → 6: 받을 것이 없다 — 레벨업 알림이 올 때까지 기다려도 아바타 알림은 그대로 두 건
        userExperienceService.addExperience(me, toLevel6, ExpSourceType.EVENT, null, "lut994");
        awaitNotifications(me, NotificationType.LEVEL_UP, 3);
        assertThat(notifications(me, NotificationType.AVATAR_PART_GRANTED)).hasSize(2);
        assertThat(ownedPartIds(me)).containsExactly(hat2, top3, shoes5);
        // 준비 중·판매 끝·다이아 구매 부위는 주지 않았다
        assertThat(ownedPartIds(me)).doesNotContain(draft2, ended2, paid);
    }

    @Test
    @DisplayName("지급 규칙 — 같은 지급이 동시에 겹쳐도 부위마다 한쪽만 새로 받은 것으로 돌려받는다(오류 없음, 보유 행은 하나씩)")
    void concurrentGrantsDoNotDuplicate() throws Exception {
        String me = user("racer");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Long> granted = new ArrayList<>();
        try {
            List<Future<List<Long>>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(
                        pool.submit(
                                () -> {
                                    start.await();
                                    return levelRewardTxService.grantMissing(me, 5, false);
                                }));
            }
            start.countDown();
            for (Future<List<Long>> future : futures) {
                granted.addAll(future.get(30, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(granted).containsExactlyInAnyOrder(hat2, top3, shoes5);
        assertThat(ownedPartIds(me)).containsExactly(hat2, top3, shoes5);
        // 다시 불러도 받을 것이 없다
        assertThat(levelRewardTxService.grantMissing(me, 5, true)).isEmpty();
        // 레벨이 모자라면 그 레벨까지만
        String low = user("low");
        assertThat(levelRewardTxService.grantMissing(low, 2, false)).containsExactly(hat2);
        assertThat(levelRewardTxService.grantMissing(low, 1, false)).isEmpty();
    }

    // ---------- 읽을 때 채우기 ----------

    @Test
    @DisplayName(
            "읽을 때 채우기 — 레벨업 처리를 놓친 유저가 내 아바타를 열면 그 응답에 이미 들어 있다. 어드민이 나중에 판매 중으로 바꾼 부위는 상점 목록을 열 때."
                    + " 알림은 없다")
    void fillsOnRead() throws InterruptedException {
        String me = user("reader");
        setLevel(me, 3);
        assertThat(ownedPartIds(me)).isEmpty();

        // ① 내 아바타 — 레벨 2·3 부위가 채워져 입을 수 있는 부위로 나온다
        assertThat(userAvatarService.getMine(me, "ko").parts())
                .extracting(AvatarWearablePartResponse::id)
                .containsExactlyInAnyOrder(hat2, top3);
        assertThat(ownedRows(me))
                .extracting(UserAvatarPart::getAcquireSource)
                .containsOnly(AvatarAcquireSource.LEVEL);

        // ② 어드민이 나중에 레벨 1 부위를 판매 중으로 — 상점 목록을 열 때 채워져 가진 것으로 보인다
        Long late1 = seedLevel("late", AvatarSlot.HAT, AvatarSaleStatus.ON_SALE, 1);
        AvatarCatalogResponse catalog = shopService.getCatalog(me, null, "ko");
        assertThat(catalogPart(catalog, late1).owned()).isTrue();
        assertThat(catalogPart(catalog, hat2).owned()).isTrue();
        // 아직 못 미친 레벨의 부위는 받기 전이다 — 획득 레벨을 보여 주고 살 수는 없다
        AvatarCatalogPartResponse notYet = catalogPart(catalog, shoes5);
        assertThat(notYet.owned()).isFalse();
        assertThat(notYet.acquireLevel()).isEqualTo(5);
        assertThat(notYet.purchasable()).isFalse();
        assertThat(ownedPartIds(me)).containsExactlyInAnyOrder(hat2, top3, late1);

        // ③ 비로그인 목록은 아무것도 채우지 않는다
        long rowsBefore = userAvatarPartRepository.count();
        assertThat(catalogPart(shopService.getCatalog(null, null, "ko"), hat2).owned()).isFalse();
        assertThat(userAvatarPartRepository.count()).isEqualTo(rowsBefore);

        // ④ 경험치 행이 없는 유저(레벨 1)도 획득 레벨 1 부위는 받는다
        String fresh = user("fresh");
        assertThat(userAvatarService.getMine(fresh, "ko").parts())
                .extracting(AvatarWearablePartResponse::id)
                .containsExactly(late1);
        // 다시 열어도 그대로다
        userAvatarService.getMine(fresh, "ko");
        assertThat(ownedPartIds(fresh)).containsExactly(late1);

        // 알림은 내지 않았다
        Thread.sleep(500);
        assertThat(notifications(me, NotificationType.AVATAR_PART_GRANTED)).isEmpty();
        assertThat(notifications(fresh, NotificationType.AVATAR_PART_GRANTED)).isEmpty();
    }

    private static AvatarCatalogPartResponse catalogPart(AvatarCatalogResponse catalog, Long id) {
        return catalog.parts().stream()
                .filter(part -> part.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("HTTP — 로그인한 사람의 내 아바타·상점 목록 요청이 빠진 보상을 채운 응답을 준다")
    void fillsOnReadOverHttp() throws Exception {
        String me = user("http");
        setLevel(me, 2);
        loginAs(me);
        MockMvc mockMvc = mockMvc();

        mockMvc.perform(get("/api/v1/avatar/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.parts.length()").value(1))
                .andExpect(jsonPath("$.value.parts[0].id").value(hat2));
        assertThat(ownedPartIds(me)).containsExactly(hat2);

        setLevel(me, 3);
        mockMvc.perform(get("/api/v1/avatar/catalog").queryParam("slot", "TOP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.parts[0].id").value(top3))
                .andExpect(jsonPath("$.value.parts[0].acquire_type").value("LEVEL"))
                .andExpect(jsonPath("$.value.parts[0].acquire_level").value(3))
                .andExpect(jsonPath("$.value.parts[0].owned").value(true));
        assertThat(ownedPartIds(me)).containsExactly(hat2, top3);
    }

    // ---------- 이미 넘은 유저 채우기 ----------

    @Test
    @DisplayName(
            "이미 넘은 유저 채우기 — 가장 낮은 획득 레벨 이상인 활성 유저에게 준다. 탈퇴 유저·레벨이 모자란 유저는 받지 않고, 두 번째 실행은 0, 알림은"
                    + " 없다")
    void backfillTwice() throws Exception {
        String level3 = user("level3");
        String level6 = user("level6");
        String level1 = user("level1");
        String withdrawn = user("withdrawn");
        setLevel(level3, 3);
        setLevel(level6, 6);
        setLevel(level1, 1);
        setLevel(withdrawn, 5);
        Users gone = userRepository.findById(withdrawn).orElseThrow();
        gone.updateStatus(UserStatus.WITHDRAWN);
        userRepository.saveAndFlush(gone);
        // 유저 표에 없는 ID 의 경험치 행 — 활성 유저가 아니다
        String ghost = PREFIX + "ghost";
        experienceOnly.add(ghost);
        setLevel(ghost, 9);

        AvatarLevelRewardBackfillResponse first = backfillService.backfill();

        assertThat(first.lowestAcquireLevel()).isEqualTo(2);
        // 다른 테스트가 남긴 경험치 행이 있을 수 있어 "이상"으로 본다
        assertThat(first.scannedUsers()).isGreaterThanOrEqualTo(4);
        assertThat(first.skippedUsers()).isGreaterThanOrEqualTo(2);
        assertThat(first.grantedUsers()).isGreaterThanOrEqualTo(2);
        assertThat(first.grantedParts()).isGreaterThanOrEqualTo(5);
        assertThat(ownedPartIds(level3)).containsExactly(hat2, top3);
        assertThat(ownedPartIds(level6)).containsExactly(hat2, top3, shoes5);
        assertThat(ownedPartIds(level1)).isEmpty();
        assertThat(ownedPartIds(withdrawn)).isEmpty();
        assertThat(ownedPartIds(ghost)).isEmpty();
        assertThat(ownedRows(level6))
                .extracting(UserAvatarPart::getAcquireSource)
                .containsOnly(AvatarAcquireSource.LEVEL);

        // 다시 부르면 같은 유저를 훑고 아무것도 주지 않는다
        AvatarLevelRewardBackfillResponse second = backfillService.backfill();
        assertThat(second.scannedUsers()).isEqualTo(first.scannedUsers());
        assertThat(second.skippedUsers()).isEqualTo(first.skippedUsers());
        assertThat(second.grantedUsers()).isZero();
        assertThat(second.grantedParts()).isZero();

        // HTTP — 응답의 키 다섯 개
        mockMvc()
                .perform(post("/api/internal/avatar/level-rewards/backfill"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(5))
                .andExpect(jsonPath("$.value.lowest_acquire_level").value(2))
                .andExpect(jsonPath("$.value.scanned_users").value((int) first.scannedUsers()))
                .andExpect(jsonPath("$.value.skipped_users").value((int) first.skippedUsers()))
                .andExpect(jsonPath("$.value.granted_users").value(0))
                .andExpect(jsonPath("$.value.granted_parts").value(0));

        // 알림은 보내지 않는다
        Thread.sleep(500);
        assertThat(notifications(level3, NotificationType.AVATAR_PART_GRANTED)).isEmpty();
        assertThat(notifications(level6, NotificationType.AVATAR_PART_GRANTED)).isEmpty();
    }

    @Test
    @DisplayName("이미 넘은 유저 채우기 — 판매 중인 레벨 획득 부위가 없으면 아무도 훑지 않는다")
    void backfillWithoutLevelRewards() {
        clearAvatar();
        seed("paid-only", AvatarSlot.TOP, AvatarAcquireType.PURCHASE, AvatarSaleStatus.ON_SALE);
        seedLevel("draft-only", AvatarSlot.HAT, AvatarSaleStatus.DRAFT, 2);
        String level9 = user("level9");
        setLevel(level9, 9);

        assertThat(backfillService.backfill())
                .isEqualTo(new AvatarLevelRewardBackfillResponse(null, 0, 0, 0, 0));
        assertThat(ownedPartIds(level9)).isEmpty();
    }
}
