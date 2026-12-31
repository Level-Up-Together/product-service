package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.pinkspider.global.event.UserWithdrawnEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPaletteAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarStatsService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarRemover;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse.PartStat;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.PublicAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.UserAvatarSaveRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.DiamondHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserDiamond;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums.DiamondType;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.DiamondHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserDiamondRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import io.pinkspider.leveluptogethermvp.userservice.mypage.application.MyPageService;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums.UserStatus;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 회원 탈퇴 때의 아바타 정리를 실제 DB(H2)·실제 빈으로 확인한다 — <b>실제 탈퇴({@code MyPageService.withdrawUser})</b>를 부르면 탈퇴
 * 트랜잭션이 커밋된 뒤 리스너가 아바타 구성을 지우는지. Mockito 단위 테스트로는 보이지 않는 것들이다:
 *
 * <ul>
 *   <li>유저 DB 트랜잭션의 커밋 뒤 콜백 안에서 게이미피케이션 DB 의 삭제가 실제로 커밋되는지(삭제 JPQL 두 개 포함).
 *   <li>지우는 것(아바타 행·입은 부위)과 남기는 것(가진 부위·구매 기록·다이아 원장)의 경계.
 *   <li>그 결과 — 남의 아바타 조회가 {@code configured: false}, 색을 쓰는 유저 수·지금 착용한 유저 수·아바타를 만든 유저 수에서 빠지고, 보유
 *       유저 수에는 남는다.
 * </ul>
 *
 * <p>기본 스프링 컨텍스트를 그대로 쓴다. 가입 경로가 google 인 유저라 탈퇴의 소셜 연동 해제는 밖으로 나가지 않는다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("회원 탈퇴 아바타 정리 통합 테스트")
class AvatarWithdrawalFlowIntegrationTest {

    private static final String PREFIX = "lut997-";
    private static final AtomicLong SEQ = new AtomicLong(System.currentTimeMillis() % 100_000);

    @Autowired private MyPageService myPageService;
    @Autowired private UserAvatarService userAvatarService;
    @Autowired private UserAvatarRemover userAvatarRemover;
    @Autowired private AvatarPurchaseService purchaseService;
    @Autowired private AvatarPaletteAdminService paletteAdminService;
    @Autowired private AvatarStatsService statsService;
    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private UserRepository userRepository;
    @Autowired private AvatarPartRepository partRepository;
    @Autowired private AvatarPaletteRepository paletteRepository;
    @Autowired private AvatarBundleRepository bundleRepository;
    @Autowired private AvatarPurchaseRepository purchaseRepository;
    @Autowired private UserAvatarPartRepository userAvatarPartRepository;
    @Autowired private UserAvatarRepository userAvatarRepository;
    @Autowired private UserDiamondRepository userDiamondRepository;
    @Autowired private DiamondHistoryRepository diamondHistoryRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private WebApplicationContext webApplicationContext;

    private final List<String> users = new ArrayList<>();

    private Long top; // 기본 제공
    private Long bottom; // 기본 제공
    private Long hoodie; // 다이아 구매 30
    private Long skin; // 피부색

    @BeforeEach
    void setUp() {
        clearAvatar();
        seed("body", AvatarSlot.BODY, AvatarAcquireType.DEFAULT, null);
        top = seed("top", AvatarSlot.TOP, AvatarAcquireType.DEFAULT, null);
        bottom = seed("bottom", AvatarSlot.BOTTOM, AvatarAcquireType.DEFAULT, null);
        hoodie = seed("hoodie", AvatarSlot.TOP, AvatarAcquireType.PURCHASE, 30);
        skin =
                paletteRepository
                        .saveAndFlush(new AvatarPalette(AvatarPaletteType.SKIN, "#f6d7c3", 0))
                        .getId();
    }

    @AfterEach
    void cleanUp() throws InterruptedException {
        // 구매·탈퇴가 낸 비동기 처리(알림·길드 정리)가 끝난 뒤에 지운다
        Thread.sleep(300);
        for (String userId : users) {
            notificationRepository.deleteAll(
                    notificationRepository
                            .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 100))
                            .getContent());
            diamondHistoryRepository.deleteAll(histories(userId));
            userDiamondRepository.findByUserId(userId).ifPresent(userDiamondRepository::delete);
        }
        clearAvatar();
        userRepository.deleteAll(userRepository.findAllById(users));
    }

    private void clearAvatar() {
        userAvatarPartRepository.deleteAll();
        purchaseRepository.deleteAll();
        userAvatarRepository.deleteAll();
        bundleRepository.deleteAll();
        partRepository.deleteAll();
        paletteRepository.deleteAll();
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
        users.add(id);
        return id;
    }

    private Long seed(String name, AvatarSlot slot, AvatarAcquireType acquireType, Integer price) {
        AvatarPart part =
                AvatarPart.builder()
                        .slot(slot)
                        .saleStatus(AvatarSaleStatus.ON_SALE)
                        .sortOrder(0)
                        .build();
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
        part.changeAcquire(acquireType, price, null, null);
        AvatarLayerPosition position =
                switch (slot) {
                    case BODY -> AvatarLayerPosition.BODY;
                    case TOP -> AvatarLayerPosition.TOP;
                    default -> AvatarLayerPosition.BOTTOM;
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

    private void wallet(String userId, int blue) {
        UserDiamond diamond =
                userDiamondRepository
                        .findByUserId(userId)
                        .orElseGet(() -> UserDiamond.create(userId));
        diamond.setBalance(blue);
        userDiamondRepository.saveAndFlush(diamond);
    }

    private void wear(String userId, Long topPart) {
        userAvatarService.save(
                userId,
                new UserAvatarSaveRequest(
                        "FEMALE",
                        skin,
                        List.of(
                                new AvatarSlotRequest(AvatarSlot.TOP, topPart),
                                new AvatarSlotRequest(AvatarSlot.BOTTOM, bottom))),
                "ko");
    }

    /** 후드를 사서 입고 저장한 유저 */
    private String buyerWearingHoodie(String name) {
        String userId = user(name);
        wallet(userId, 100);
        purchaseService.purchasePart(userId, hoodie, null);
        wear(userId, hoodie);
        return userId;
    }

    private List<DiamondHistory> histories(String userId) {
        return diamondHistoryRepository
                .findByUserIdOrderByIdDesc(userId, PageRequest.of(0, 100))
                .getContent();
    }

    private long skinInUseCount() {
        return paletteAdminService.list().palettes().get(AvatarPaletteType.SKIN).stream()
                .filter(color -> color.id().equals(skin))
                .mapToLong(AvatarPaletteColorResponse::inUseCount)
                .sum();
    }

    private PartStat hoodieStat() {
        return statsService.parts(null, null, AvatarSlot.TOP).parts().stream()
                .filter(part -> part.partId().equals(hoodie))
                .findFirst()
                .orElseThrow();
    }

    private long avatarUserTotal() {
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        return statsService
                .summary(today.minusDays(1), today.plusDays(1))
                .totals()
                .avatarUserTotal();
    }

    // ---------- 탈퇴 ----------

    @Test
    @DisplayName(
            "실제 탈퇴 — 커밋 뒤 아바타 구성(아바타 행·입은 부위)이 지워지고, 가진 부위·구매 기록·다이아 원장은 남는다. 남의 아바타 조회는"
                    + " configured false, 색을 쓰는 유저 수·착용 수·만든 유저 수에서 빠진다")
    void withdrawalRemovesTheAvatarConfiguration() throws Exception {
        String alice = buyerWearingHoodie("alice");
        String keep = user("keep");
        wear(keep, top);
        // 탈퇴 전
        assertThat(userAvatarService.getPublic(null, alice).configured()).isTrue();
        assertThat(skinInUseCount()).isEqualTo(2);
        assertThat(hoodieStat().wearingCount()).isEqualTo(1);
        assertThat(hoodieStat().ownerCount()).isEqualTo(1);
        assertThat(avatarUserTotal()).isEqualTo(2);

        myPageService.withdrawUser(alice);

        // 탈퇴가 돌아온 시점에 이미 지워져 있다 — 리스너는 커밋 뒤 같은 스레드에서 돈다
        assertThat(userRepository.findById(alice).orElseThrow().getStatus())
                .isEqualTo(UserStatus.WITHDRAWN);
        assertThat(userAvatarRepository.findWithSlots(alice)).isEmpty();
        assertThat(userAvatarRepository.countWearingByPart(List.of("__none__")))
                .extracting(row -> (Long) row[0])
                .containsExactlyInAnyOrder(top, bottom);
        // 남는 것: 가진 부위, 구매 기록, 다이아 원장
        assertThat(userAvatarPartRepository.findPartIdsByUserId(alice)).containsExactly(hoodie);
        List<AvatarPurchase> purchases =
                purchaseRepository.findAll().stream()
                        .filter(purchase -> purchase.getUserId().equals(alice))
                        .toList();
        assertThat(purchases).hasSize(1);
        assertThat(histories(alice))
                .extracting(DiamondHistory::getType)
                .contains(DiamondType.AVATAR_SHOP);
        assertThat(userAvatarPartRepository.findAll())
                .extracting(UserAvatarPart::getPurchaseId)
                .containsExactly(purchases.get(0).getId());

        // 남의 아바타 조회 — 아바타가 없는 유저로 답한다
        PublicAvatarResponse gone = userAvatarService.getPublic(null, alice);
        assertThat(gone.configured()).isFalse();
        assertThat(gone.render()).isNull();
        assertThat(gone.version()).isZero();
        MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .build()
                .perform(get("/api/v1/avatars/{userId}", alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.configured").value(false))
                .andExpect(jsonPath("$.value.version").value(0));
        // 색을 쓰는 유저 수·지금 착용한 유저 수·아바타를 만든 유저 수에서 빠진다. 보유 유저 수에는 남는다
        assertThat(skinInUseCount()).isEqualTo(1);
        assertThat(hoodieStat().wearingCount()).isZero();
        assertThat(hoodieStat().ownerCount()).isEqualTo(1);
        assertThat(avatarUserTotal()).isEqualTo(1);
        // 다른 유저의 아바타는 그대로다
        assertThat(userAvatarService.getPublic(null, keep).configured()).isTrue();

        // 다시 지워도, 탈퇴 이벤트가 한 번 더 와도 아무 일 없다
        assertThat(userAvatarRemover.removeConfiguration(alice)).isFalse();
        assertThatCode(() -> eventPublisher.publishEvent(new UserWithdrawnEvent(alice)))
                .doesNotThrowAnyException();
        assertThat(userAvatarPartRepository.findPartIdsByUserId(alice)).containsExactly(hoodie);
    }

    @Test
    @DisplayName("어드민 즉시 탈퇴도 같은 이벤트라 아바타 구성이 지워진다. 아바타를 만든 적이 없는 유저의 탈퇴는 그대로 지나간다")
    void adminWithdrawalAndNoAvatar() {
        String bob = buyerWearingHoodie("bob");
        String plain = user("plain");
        assertThat(userAvatarRepository.findWithSlots(bob)).isPresent();

        myPageService.withdrawUserByAdmin(bob, 1L, "lut997");
        myPageService.withdrawUser(plain);

        assertThat(userAvatarRepository.findWithSlots(bob)).isEmpty();
        assertThat(userAvatarPartRepository.findPartIdsByUserId(bob)).containsExactly(hoodie);
        assertThat(userRepository.findById(plain).orElseThrow().getStatus())
                .isEqualTo(UserStatus.WITHDRAWN);
        assertThat(skinInUseCount()).isZero();
    }
}
