package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarBundleAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarLevelRewardTxService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseHistoryService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarStatsExcludedUsers;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarStatsPeriod;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarStatsService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarCreator;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse.PartStat;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryResponse.GrantedPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse.Daily;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse.Totals;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.UserAvatarSaveRequest;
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
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPurchaseKind;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserDiamond;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.DiamondHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserDiamondRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 아바타 통계·구매 이력을 실제 DB(H2)·실제 빈으로 확인한다 — 구매·묶음 구매·레벨 보상·아바타 저장을 <b>실제 서비스로</b> 만든 뒤 세 API 의 수가 맞는지
 * 본다. Mockito 단위 테스트로는 보이지 않는 것들이다:
 *
 * <ul>
 *   <li>집계 쿼리(기간·통계 제외 유저 {@code NOT IN}·부위별 묶기·입은 유저 수)와 구매 이력의 거르기(그 부위가 지급된 구매 — 묶음 포함).
 *   <li>한국 시간 날짜 경계 — 자정 1초 전에 저장된 구매가 전날 줄에 들어가는지(구간은 자바에서 계산해 넘긴다).
 *   <li>테스트 결제로 산 핑크가 합계에서 빠지는지(결제 건·원장을 실제로 읽어 계산한다).
 *   <li>구매 이력의 닉네임(유저 서비스)·통계 제외 표시.
 * </ul>
 *
 * <p>기본 스프링 컨텍스트를 그대로 쓴다. 통계 제외 유저 목록은 설정 값이라 테스트 동안만 빈의 목록에 넣었다가 뺀다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("아바타 통계·구매 이력 통합 테스트")
class AvatarStatsFlowIntegrationTest {

    private static final String PREFIX = "lut996-";
    private static final AtomicLong SEQ = new AtomicLong(System.currentTimeMillis() % 100_000);

    @Autowired private AvatarStatsService statsService;
    @Autowired private AvatarPurchaseHistoryService historyService;
    @Autowired private AvatarPurchaseService purchaseService;
    @Autowired private AvatarBundleAdminService bundleAdminService;
    @Autowired private AvatarLevelRewardTxService levelRewardTxService;
    @Autowired private UserAvatarService userAvatarService;
    @Autowired private AvatarStatsExcludedUsers excludedUsers;
    @Autowired private UserAvatarCreator userAvatarCreator;
    @Autowired private UserRepository userRepository;
    @Autowired private AvatarPartRepository partRepository;
    @Autowired private AvatarBundleRepository bundleRepository;
    @Autowired private AvatarPurchaseRepository purchaseRepository;
    @Autowired private UserAvatarPartRepository userAvatarPartRepository;
    @Autowired private UserAvatarRepository userAvatarRepository;
    @Autowired private UserDiamondRepository userDiamondRepository;
    @Autowired private DiamondHistoryRepository diamondHistoryRepository;
    @Autowired private DiamondBundlePurchaseRepository diamondPurchaseRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private WebApplicationContext webApplicationContext;

    private final List<String> realUsers = new ArrayList<>();
    private final List<String> everyone = new ArrayList<>();

    // 유저
    private String alice; // 낱개 + 묶음 + 레벨 보상 + 아바타 저장
    private String bob; // 테스트 결제 핑크로 구매 + 아바타 저장
    private String carol; // 실결제 핑크로 구매
    private String team; // 통계 제외 유저
    private String dave; // 어제 23:59:59(한국 시간)에 산 유저 — 유저 표에 없다
    private String erin; // 그제 23:59:59 에 산 유저 — 유저 표에 없다

    // 부위
    private Long top; // 기본 제공
    private Long bottom; // 기본 제공
    private Long hoodie; // 다이아 구매 30
    private Long sneakers; // 다이아 구매 20
    private Long hat2; // 레벨 2 획득
    private Long bundleId; // 후드 + 운동화, 40

    private LocalDate today;

    @BeforeEach
    void setUp() {
        // 자정(한국 시간) 직전에는 만든 구매가 두 날짜에 걸칠 수 있어 돌리지 않는다
        LocalDateTime nowKst = LocalDateTime.now(AvatarStatsPeriod.KST);
        assumeTrue(nowKst.toLocalTime().isBefore(LocalTime.of(23, 58)));
        today = nowKst.toLocalDate();
        clearAvatar();

        seed(
                "body",
                AvatarSlot.BODY,
                AvatarAcquireType.DEFAULT,
                AvatarSaleStatus.ON_SALE,
                null,
                null);
        top =
                seed(
                        "top",
                        AvatarSlot.TOP,
                        AvatarAcquireType.DEFAULT,
                        AvatarSaleStatus.ON_SALE,
                        null,
                        null);
        bottom =
                seed(
                        "bottom",
                        AvatarSlot.BOTTOM,
                        AvatarAcquireType.DEFAULT,
                        AvatarSaleStatus.ON_SALE,
                        null,
                        null);
        hoodie =
                seed(
                        "hoodie",
                        AvatarSlot.TOP,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE,
                        30,
                        null);
        sneakers =
                seed(
                        "sneakers",
                        AvatarSlot.SHOES,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE,
                        20,
                        null);
        hat2 =
                seed(
                        "hat",
                        AvatarSlot.HAT,
                        AvatarAcquireType.LEVEL,
                        AvatarSaleStatus.ON_SALE,
                        null,
                        2);
        // 준비 중인 부위는 통계에 나오지 않는다
        seed(
                "draft-cap",
                AvatarSlot.HAT,
                AvatarAcquireType.PURCHASE,
                AvatarSaleStatus.DRAFT,
                10,
                null);
        bundleId =
                bundleAdminService
                        .create(
                                new AvatarBundleRequest(
                                        "봄 한 벌",
                                        "Spring outfit",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        40,
                                        null,
                                        List.of(hoodie, sneakers)))
                        .id();
        bundleAdminService.changeStatus(
                bundleId, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE));

        alice = user("alice");
        bob = user("bob");
        carol = user("carol");
        team = user("team");
        dave = PREFIX + "dave";
        erin = PREFIX + "erin";
        everyone.addAll(List.of(dave, erin));
        excludedUsers.getExcludedUserIds().add(team);
    }

    @AfterEach
    void cleanUp() throws InterruptedException {
        excludedUsers.getExcludedUserIds().remove(team);
        // 구매가 낸 비동기 알림이 들어온 뒤에 지운다
        Thread.sleep(300);
        for (String userId : everyone) {
            notificationRepository.deleteAll(
                    notificationRepository
                            .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 100))
                            .getContent());
            diamondHistoryRepository.deleteAll(
                    diamondHistoryRepository
                            .findByUserIdOrderByIdDesc(userId, PageRequest.of(0, 100))
                            .getContent());
            userDiamondRepository.findByUserId(userId).ifPresent(userDiamondRepository::delete);
        }
        diamondPurchaseRepository.deleteAll(diamondPurchaseRepository.findByUserIdIn(everyone));
        clearAvatar();
        userRepository.deleteAll(userRepository.findAllById(realUsers));
    }

    private void clearAvatar() {
        userAvatarPartRepository.deleteAll();
        purchaseRepository.deleteAll();
        userAvatarRepository.deleteAll();
        bundleRepository.deleteAll();
        partRepository.deleteAll();
    }

    // ---------- 도우미 ----------

    private String user(String name) {
        long seq = SEQ.incrementAndGet();
        String id =
                userRepository
                        .saveAndFlush(
                                Users.builder()
                                        .nickname(PREFIX + name + "-" + seq)
                                        .email(PREFIX + name + "-" + seq + "@test.com")
                                        .provider("google")
                                        .build())
                        .getId();
        realUsers.add(id);
        everyone.add(id);
        return id;
    }

    private String nicknameOf(String userId) {
        return userRepository.findById(userId).orElseThrow().getNickname();
    }

    private Long seed(
            String name,
            AvatarSlot slot,
            AvatarAcquireType acquireType,
            AvatarSaleStatus status,
            Integer price,
            Integer acquireLevel) {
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
        part.changeAcquire(acquireType, price, null, acquireLevel);
        AvatarLayerPosition position =
                switch (slot) {
                    case BODY -> AvatarLayerPosition.BODY;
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

    private void wallet(String userId, int blue, int pink) {
        UserDiamond diamond =
                userDiamondRepository
                        .findByUserId(userId)
                        .orElseGet(() -> UserDiamond.create(userId));
        diamond.setBalance(blue);
        diamond.setPinkBalance(pink);
        userDiamondRepository.saveAndFlush(diamond);
    }

    /** 다이아 결제 건 — 핑크가 들어온 기록 */
    private void payment(String userId, int diamonds, boolean test) {
        diamondPurchaseRepository.saveAndFlush(
                DiamondBundlePurchase.builder()
                        .userId(userId)
                        .bundleId(1L)
                        .platform("ios")
                        .storeProductId("diamond_box")
                        .storeTransactionId(PREFIX + SEQ.incrementAndGet())
                        .diamondCount(diamonds)
                        .testPurchase(test)
                        .build());
    }

    /** 그 시각에 후드를 블루 30 으로 산 기록을 직접 넣는다(구매 기록 + 보유 행) — 날짜 경계를 보려는 것 */
    private void purchasedAt(String userId, LocalDateTime utc) {
        AvatarPurchase purchase = AvatarPurchase.beginPart(userId, hoodie, 30, null);
        purchase.settle(30, 0);
        ReflectionTestUtils.setField(purchase, "createdAt", utc);
        Long id = purchaseRepository.saveAndFlush(purchase).getId();
        userAvatarPartRepository.saveAndFlush(
                new UserAvatarPart(userId, hoodie, AvatarAcquireSource.PURCHASE, 30, utc, id));
    }

    private void wear(String userId, String gender, AvatarSlotRequest... slots) {
        userAvatarService.save(
                userId, new UserAvatarSaveRequest(gender, null, List.of(slots)), "ko");
    }

    /** 실제 서비스로 만든다: 구매·묶음 구매·레벨 보상·아바타 저장 */
    private void play() {
        // alice — 블루 100: 후드(30) → 묶음(40 − 후드 30 = 10, 운동화만 받음) → 레벨 2 보상(모자) → 입고 저장
        wallet(alice, 100, 0);
        purchaseService.purchasePart(alice, hoodie, null);
        purchaseService.purchaseBundle(alice, bundleId, null);
        assertThat(levelRewardTxService.grantMissing(alice, 2, false)).containsExactly(hat2);
        wear(
                alice,
                "FEMALE",
                new AvatarSlotRequest(AvatarSlot.TOP, hoodie),
                new AvatarSlotRequest(AvatarSlot.BOTTOM, bottom),
                new AvatarSlotRequest(AvatarSlot.HAT, hat2));
        // bob — 핑크 50 이 모두 테스트 결제에서 왔다: 운동화(핑크 20) → 기본 상의를 입고 저장
        payment(bob, 50, true);
        wallet(bob, 0, 50);
        purchaseService.purchasePart(bob, sneakers, null);
        wear(
                bob,
                "MALE",
                new AvatarSlotRequest(AvatarSlot.TOP, top),
                new AvatarSlotRequest(AvatarSlot.BOTTOM, bottom));
        // carol — 실결제 30 이 먼저, 테스트 결제 20 이 나중: 후드(핑크 30)는 모두 실결제 핑크다. 아바타는 만들지 않았다
        payment(carol, 30, false);
        payment(carol, 20, true);
        wallet(carol, 0, 50);
        purchaseService.purchasePart(carol, hoodie, null);
        // team(통계 제외) — 후드를 사고 입고 저장했다
        wallet(team, 100, 0);
        purchaseService.purchasePart(team, hoodie, null);
        wear(
                team,
                "MALE",
                new AvatarSlotRequest(AvatarSlot.TOP, hoodie),
                new AvatarSlotRequest(AvatarSlot.BOTTOM, bottom));
        // dave — 어제의 마지막 1초, erin — 그제의 마지막 1초(한국 시간)
        purchasedAt(dave, AvatarStatsPeriod.utcStartOf(today).minusSeconds(1));
        purchasedAt(erin, AvatarStatsPeriod.utcStartOf(today.minusDays(1)).minusSeconds(1));
    }

    private static PartStat stat(AvatarPartStatsResponse response, Long partId) {
        return response.parts().stream()
                .filter(part -> part.partId().equals(partId))
                .findFirst()
                .orElseThrow();
    }

    // ---------- 요약 ----------

    @Test
    @DisplayName(
            "요약 — 구매 4건(낱개 3·묶음 1) + 어제 23:59:59 의 1건, 통계 제외 유저는 빠지고, 테스트 결제 핑크 20 은 합계에서 빠진다."
                    + " 날짜별 줄은 구매가 없는 날도 0 으로 나온다")
    void summary() {
        play();

        AvatarStatsSummaryResponse result =
                statsService.summary(today.minusDays(1), today.plusDays(1));

        assertThat(result.from()).isEqualTo(today.minusDays(1));
        assertThat(result.to()).isEqualTo(today.plusDays(1));
        // 구매: alice 낱개(블루 30)·alice 묶음(블루 10)·bob 낱개(핑크 20 — 테스트)·carol 낱개(핑크 30)·dave 낱개(블루 30)
        // erin 은 기간 밖, team 은 통계 제외. 핑크 = 20 + 30 − 테스트 20 = 30
        assertThat(result.totals()).isEqualTo(new Totals(5, 4, 1, 100, 70, 30, 4, 1, 1, 2, 2));
        assertThat(result.daily())
                .containsExactly(
                        new Daily(today.minusDays(1), 1, 30, 30, 0, 1, 0, 0),
                        new Daily(today, 4, 70, 40, 30, 3, 1, 2),
                        new Daily(today.plusDays(1), 0, 0, 0, 0, 0, 0, 0));
        assertThat(result.notes()).hasSize(3);
        // 그제의 마지막 1초까지 넣으면 erin 의 구매가 그날 줄에 들어온다
        AvatarStatsSummaryResponse wider = statsService.summary(today.minusDays(2), today);
        assertThat(wider.totals().purchaseCount()).isEqualTo(6);
        assertThat(wider.daily().get(0))
                .isEqualTo(new Daily(today.minusDays(2), 1, 30, 30, 0, 1, 0, 0));
        // 오늘 하루만
        assertThat(statsService.summary(today, today).totals())
                .isEqualTo(new Totals(4, 3, 1, 70, 40, 30, 3, 1, 1, 2, 2));
        // 저장을 끝내지 못한 빈 아바타 행(version 0)은 "아바타를 만든 유저"가 아니다
        assertThat(userAvatarCreator.createIfAbsent(carol, AvatarGender.MALE)).isTrue();
        assertThat(statsService.summary(today, today).totals())
                .isEqualTo(new Totals(4, 3, 1, 70, 40, 30, 3, 1, 1, 2, 2));
    }

    @Test
    @DisplayName("요약 — 통계 제외 목록에서 빼면 그 유저의 구매·아바타가 수에 들어온다(목록은 설정 값 — 요청 때마다 읽는다)")
    void summaryWithoutExclusion() {
        play();
        excludedUsers.getExcludedUserIds().remove(team);

        Totals totals = statsService.summary(today, today).totals();

        // team 의 후드 구매(블루 30)와 아바타가 더해진다
        assertThat(totals).isEqualTo(new Totals(5, 4, 1, 100, 70, 30, 4, 1, 1, 3, 3));
    }

    // ---------- 아이템별 ----------

    @Test
    @DisplayName(
            "아이템별 — 판매 수(낱개 + 묶음으로 받은 것)·레벨 보상 수는 기간, 가진 유저 수·입은 유저 수는 지금. 기본 제공 부위는 가진 유저 수가"
                    + " null, 준비 중인 부위는 없다")
    void parts() {
        play();

        // 전체 기간
        AvatarPartStatsResponse all = statsService.parts(null, null, null);

        assertThat(all.from()).isNull();
        assertThat(all.to()).isNull();
        assertThat(all.parts())
                .extracting(PartStat::name)
                .containsExactly(
                        "body 한국어",
                        "top 한국어",
                        "hoodie 한국어",
                        "bottom 한국어",
                        "sneakers 한국어",
                        "hat 한국어");
        // 후드: alice·carol·dave·erin 이 샀고(team 제외) alice 만 입었다
        PartStat hoodieStat = stat(all, hoodie);
        assertThat(hoodieStat.purchaseCount()).isEqualTo(4);
        assertThat(hoodieStat.levelGrantCount()).isZero();
        assertThat(hoodieStat.ownerCount()).isEqualTo(4);
        assertThat(hoodieStat.wearingCount()).isEqualTo(1);
        assertThat(hoodieStat.wearRate()).isEqualTo(0.25);
        assertThat(hoodieStat.price()).isEqualTo(30);
        assertThat(hoodieStat.acquireType()).isEqualTo(AvatarAcquireType.PURCHASE);
        assertThat(hoodieStat.saleStatus()).isEqualTo(AvatarSaleStatus.ON_SALE);
        assertThat(hoodieStat.slot()).isEqualTo(AvatarSlot.TOP);
        // 운동화: bob 은 낱개로, alice 는 묶음으로 받았다 — 아무도 입지 않았다
        PartStat sneakersStat = stat(all, sneakers);
        assertThat(sneakersStat.purchaseCount()).isEqualTo(2);
        assertThat(sneakersStat.ownerCount()).isEqualTo(2);
        assertThat(sneakersStat.wearingCount()).isZero();
        assertThat(sneakersStat.wearRate()).isEqualTo(0.0);
        // 레벨 2 모자: alice 가 레벨 보상으로 받아 입었다
        PartStat hatStat = stat(all, hat2);
        assertThat(hatStat.purchaseCount()).isZero();
        assertThat(hatStat.levelGrantCount()).isEqualTo(1);
        assertThat(hatStat.ownerCount()).isEqualTo(1);
        assertThat(hatStat.wearingCount()).isEqualTo(1);
        assertThat(hatStat.wearRate()).isEqualTo(1.0);
        assertThat(hatStat.price()).isNull();
        // 기본 제공 상의: 가진 유저 수가 없다. bob 이 입었다(team 은 후드를 입었고 통계 제외)
        PartStat topStat = stat(all, top);
        assertThat(topStat.ownerCount()).isNull();
        assertThat(topStat.wearRate()).isNull();
        assertThat(topStat.wearingCount()).isEqualTo(1);
        // 기본 제공 하의: alice·bob 이 입었다
        assertThat(stat(all, bottom).wearingCount()).isEqualTo(2);

        // 오늘 하루 — 판매 수만 기간을 따른다(dave·erin 의 구매는 빠진다), 가진 유저 수는 그대로
        AvatarPartStatsResponse onlyToday = statsService.parts(today, today, null);
        assertThat(onlyToday.from()).isEqualTo(today);
        assertThat(stat(onlyToday, hoodie).purchaseCount()).isEqualTo(2);
        assertThat(stat(onlyToday, hoodie).ownerCount()).isEqualTo(4);
        assertThat(stat(onlyToday, hat2).levelGrantCount()).isEqualTo(1);
        // 어제 하루 — dave 의 구매 하나, 레벨 보상은 없다
        AvatarPartStatsResponse yesterday =
                statsService.parts(today.minusDays(1), today.minusDays(1), null);
        assertThat(stat(yesterday, hoodie).purchaseCount()).isEqualTo(1);
        assertThat(stat(yesterday, hat2).levelGrantCount()).isZero();

        // 부위로 거르기
        assertThat(statsService.parts(null, null, AvatarSlot.HAT).parts())
                .extracting(PartStat::partId)
                .containsExactly(hat2);
    }

    // ---------- 구매 이력 ----------

    @Test
    @DisplayName("구매 이력 — 최신 먼저. 유저·부위(그 부위가 지급된 구매 — 묶음 포함)·묶음·기간으로 거른다. 닉네임과 통계 제외 표시가 붙는다")
    void purchases() {
        play();

        // 전체 — alice 2 · bob 1 · carol 1 · team 1 · dave 1 · erin 1
        AvatarPurchaseHistoryPageResponse all =
                historyService.search(null, null, null, null, null, 0, 20);
        assertThat(all.totalElements()).isEqualTo(7);
        assertThat(all.content())
                .extracting(AvatarPurchaseHistoryResponse::id)
                .isSortedAccordingTo((a, b) -> Long.compare(b, a));
        // 통계 제외 유저의 구매도 나온다 — 표시만 한다
        assertThat(all.content())
                .filteredOn(row -> row.userId().equals(team))
                .singleElement()
                .satisfies(
                        row -> {
                            assertThat(row.excluded()).isTrue();
                            assertThat(row.nickname()).isEqualTo(nicknameOf(team));
                        });
        // 유저 표에 없는 유저도 줄은 그대로 나온다 — 닉네임은 유저 서비스가 주는 값 그대로다(없는 유저의 기본 표기)
        assertThat(all.content())
                .filteredOn(row -> row.userId().equals(dave))
                .singleElement()
                .satisfies(
                        row -> {
                            assertThat(row.excluded()).isFalse();
                            assertThat(row.nickname()).isNotEqualTo(nicknameOf(alice));
                        });

        // 유저로 — alice 의 묶음(나중)과 낱개(먼저)
        List<AvatarPurchaseHistoryResponse> ofAlice =
                historyService.search(alice, null, null, null, null, 0, 20).content();
        assertThat(ofAlice).hasSize(2);
        AvatarPurchaseHistoryResponse bundleRow = ofAlice.get(0);
        assertThat(bundleRow.kind()).isEqualTo(AvatarPurchaseKind.BUNDLE);
        assertThat(bundleRow.bundleId()).isEqualTo(bundleId);
        assertThat(bundleRow.partId()).isNull();
        assertThat(bundleRow.itemName()).isEqualTo("봄 한 벌");
        assertThat(bundleRow.price()).isEqualTo(10);
        assertThat(bundleRow.blueSpent()).isEqualTo(10);
        assertThat(bundleRow.pinkSpent()).isZero();
        // 묶음으로는 아직 안 가진 운동화만 받았다
        assertThat(bundleRow.grantedParts())
                .containsExactly(new GrantedPart(sneakers, AvatarSlot.SHOES, "sneakers 한국어"));
        assertThat(bundleRow.nickname()).isEqualTo(nicknameOf(alice));
        assertThat(bundleRow.excluded()).isFalse();
        assertThat(bundleRow.createdAt()).isNotNull();
        AvatarPurchaseHistoryResponse partRow = ofAlice.get(1);
        assertThat(partRow.kind()).isEqualTo(AvatarPurchaseKind.PART);
        assertThat(partRow.partId()).isEqualTo(hoodie);
        assertThat(partRow.bundleId()).isNull();
        assertThat(partRow.itemName()).isEqualTo("hoodie 한국어");
        assertThat(partRow.price()).isEqualTo(30);
        assertThat(partRow.grantedParts())
                .containsExactly(new GrantedPart(hoodie, AvatarSlot.TOP, "hoodie 한국어"));

        // 부위로 — 운동화가 지급된 구매: bob 의 낱개 + alice 의 묶음
        assertThat(historyService.search(null, sneakers, null, null, null, 0, 20).content())
                .extracting(AvatarPurchaseHistoryResponse::userId)
                .containsExactlyInAnyOrder(alice, bob);
        // 후드는 alice 가 낱개로 샀다 — alice 의 묶음 구매(운동화만 받음)는 들지 않는다
        assertThat(historyService.search(alice, hoodie, null, null, null, 0, 20).content())
                .extracting(AvatarPurchaseHistoryResponse::kind)
                .containsExactly(AvatarPurchaseKind.PART);
        // 묶음으로
        assertThat(historyService.search(null, null, bundleId, null, null, 0, 20).content())
                .extracting(AvatarPurchaseHistoryResponse::userId)
                .containsExactly(alice);
        // 기간으로 — 오늘(dave·erin 은 빠진다), 어제(dave 만)
        assertThat(historyService.search(null, null, null, today, today, 0, 20).totalElements())
                .isEqualTo(5);
        assertThat(
                        historyService
                                .search(
                                        null,
                                        null,
                                        null,
                                        today.minusDays(1),
                                        today.minusDays(1),
                                        0,
                                        20)
                                .content())
                .extracting(AvatarPurchaseHistoryResponse::userId)
                .containsExactly(dave);
        // 쪽 — 크기 3 이면 세 쪽
        AvatarPurchaseHistoryPageResponse secondPage =
                historyService.search(null, null, null, null, null, 1, 3);
        assertThat(secondPage.content()).hasSize(3);
        assertThat(secondPage.totalPages()).isEqualTo(3);
        assertThat(secondPage.first()).isFalse();
        assertThat(secondPage.last()).isFalse();
    }

    // ---------- HTTP ----------

    @Test
    @DisplayName("HTTP — 세 API 가 계약의 모양으로 나가고, 형식·기간 오류는 400 이다")
    void httpContract() throws Exception {
        play();
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        mockMvc.perform(
                        get("/api/internal/avatar/stats/summary")
                                .queryParam("from", today.minusDays(1).toString())
                                .queryParam("to", today.toString())
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(5))
                .andExpect(jsonPath("$.value.from").value(today.minusDays(1).toString()))
                .andExpect(jsonPath("$.value.totals.length()").value(11))
                .andExpect(jsonPath("$.value.totals.purchase_count").value(5))
                .andExpect(jsonPath("$.value.totals.diamonds_spent").value(100))
                .andExpect(jsonPath("$.value.totals.pink_spent").value(30))
                .andExpect(jsonPath("$.value.daily.length()").value(2))
                .andExpect(jsonPath("$.value.daily[0].length()").value(8))
                .andExpect(jsonPath("$.value.daily[1].date").value(today.toString()))
                .andExpect(jsonPath("$.value.daily[1].purchase_count").value(4))
                .andExpect(
                        jsonPath("$.value.notes[0]")
                                .value("날짜는 한국 시간(KST) 기준입니다. 통계 제외 유저 1명은 모든 수에서 뺐습니다."))
                .andExpect(
                        jsonPath("$.value.notes[1]")
                                .value(
                                        org.hamcrest.Matchers.startsWith(
                                                "핑크 합계는 테스트 결제로 산 핑크 20개를 뺀 값입니다.")));
        mockMvc.perform(get("/api/internal/avatar/stats/parts").queryParam("slot", "SHOES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.from").doesNotExist())
                .andExpect(jsonPath("$.value.parts.length()").value(1))
                .andExpect(jsonPath("$.value.parts[0].length()").value(11))
                .andExpect(jsonPath("$.value.parts[0].part_id").value(sneakers))
                .andExpect(jsonPath("$.value.parts[0].purchase_count").value(2))
                .andExpect(jsonPath("$.value.parts[0].owner_count").value(2))
                .andExpect(jsonPath("$.value.parts[0].wear_rate").value(0.0));
        mockMvc.perform(
                        get("/api/internal/avatar/purchases")
                                .queryParam("user_id", alice)
                                .queryParam("bundle_id", String.valueOf(bundleId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(7))
                .andExpect(jsonPath("$.value.total_elements").value(1))
                .andExpect(jsonPath("$.value.content[0].length()").value(13))
                .andExpect(jsonPath("$.value.content[0].kind").value("BUNDLE"))
                .andExpect(jsonPath("$.value.content[0].item_name").value("봄 한 벌"))
                .andExpect(jsonPath("$.value.content[0].granted_parts[0].part_id").value(sneakers))
                .andExpect(jsonPath("$.value.content[0].granted_parts[0].slot").value("SHOES"))
                .andExpect(jsonPath("$.value.content[0].nickname").value(nicknameOf(alice)))
                .andExpect(jsonPath("$.value.content[0].excluded").value(false));

        // 기간 없음·한쪽만·400일 초과·날짜 형식 — 문구는 요청 언어
        mockMvc.perform(
                        get("/api/internal/avatar/stats/summary")
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121181"))
                .andExpect(jsonPath("$.message").value("조회할 기간을 넣어 주세요."));
        mockMvc.perform(
                        get("/api/internal/avatar/purchases")
                                .queryParam("to", today.toString())
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121180"))
                .andExpect(jsonPath("$.value.field").value("from"))
                .andExpect(jsonPath("$.message").value("기간은 시작 날짜와 끝 날짜를 함께 넣어 주세요. (from 없음)"));
        mockMvc.perform(
                        get("/api/internal/avatar/stats/summary")
                                .queryParam("from", today.minusDays(400).toString())
                                .queryParam("to", today.toString())
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121182"))
                .andExpect(jsonPath("$.value.max_days").value(400))
                .andExpect(jsonPath("$.value.days").value(401))
                .andExpect(jsonPath("$.message").value("기간은 최대 400일까지 조회할 수 있습니다."));
        mockMvc.perform(get("/api/internal/avatar/stats/parts").queryParam("from", "어제"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.value.field").value("from"));
    }
}
