package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondRefundService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondRefundResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.UserDiamondBalanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.DiamondHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserDiamond;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums.DiamondType;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftRestrictionAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftRestrictionService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftAdminResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftReceivedResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionLogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftFunding;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionAction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRevokeReason;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftFundingRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.DiamondHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserDiamondRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.UserItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.enums.ShopItemType;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.UserItemRepository;
import io.pinkspider.leveluptogethermvp.userservice.profile.application.UserQueryFacadeService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-887: 선물하기 전체 흐름을 실제 DB(H2)로 확인한다 — 보내기(핑크만 차감·핑크 출처 계산·인벤토리 지급) → 같은 키 재요청 → 받은 선물 조회·열기 → 결제
 * 건 환불(선물 회수·장착 해제) → 환불 2건째 자동 제한 → 제한된 계정 거절 → 어드민 내역·제한 목록·해제·이력.
 *
 * <p>쓰인 핑크 합계·핑크 출처·선물 관련 환불 건수·내역 검색 조건·행 잠금·{@code ON CONFLICT} 는 모두 쿼리 안에 있어 Mockito 단위 테스트로는
 * 검증되지 않는다. 친구·차단·유저 존재(user_db)만 가짜로 두고 gamification_db 쪽은 전부 실제로 돈다. 한 트랜잭션에서 돌리고 끝나면 되돌린다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "gamificationTransactionManager")
class ShopGiftFlowIntegrationTest {

    private static final String SENDER = "lut887-sender";
    private static final String FRIEND_A = "lut887-friend-a";
    private static final String FRIEND_B = "lut887-friend-b";
    private static final String KEY = "2f1c9a7e-0b5d-4c3a-9e1f-6a7b8c9d0e1f";

    @MockitoBean private UserQueryFacadeService userQueryFacade;

    @Autowired private ShopGiftService giftService;
    @Autowired private ShopGiftAdminService giftAdminService;
    @Autowired private ShopGiftRestrictionService restrictionService;
    @Autowired private ShopGiftRestrictionAdminService restrictionAdminService;
    @Autowired private DiamondRefundService refundService;
    @Autowired private DiamondService diamondService;
    @Autowired private AvatarPurchaseService avatarPurchaseService;
    @Autowired private AvatarPartRepository avatarPartRepository;

    @Autowired private ShopGiftRepository giftRepository;
    @Autowired private ShopGiftFundingRepository fundingRepository;
    @Autowired private ShopItemRepository shopItemRepository;
    @Autowired private UserItemRepository userItemRepository;
    @Autowired private UserDiamondRepository userDiamondRepository;
    @Autowired private DiamondHistoryRepository diamondHistoryRepository;
    @Autowired private DiamondBundlePurchaseRepository purchaseRepository;

    @PersistenceContext(unitName = "gamification")
    private EntityManager entityManager;

    private Long wingsId;
    private Long hatId;
    private Long firstPurchaseId;
    private Long secondPurchaseId;

    @BeforeEach
    void setUp() {
        when(userQueryFacade.getActiveUserIds(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(userQueryFacade.userExistsById(anyString())).thenReturn(true);
        when(userQueryFacade.isBlockedBetween(anyString(), anyString())).thenReturn(false);
        when(userQueryFacade.areFriends(anyString(), anyString())).thenReturn(true);
        when(userQueryFacade.getUserNickname(SENDER)).thenReturn("보낸이");

        wingsId = saveItem("lut887 날개", 30);
        hatId = saveItem("lut887 모자", 20);

        // 결제 두 건으로 핑크 100개(60 + 40)를 받았고, 그중 50개는 이미 일반 구매에 썼다 → 남은 핑크 50, 블루 50
        firstPurchaseId = savePurchase("lut887-tx-1", 60);
        secondPurchaseId = savePurchase("lut887-tx-2", 40);
        saveHistory(DiamondType.PINK_PURCHASE, 60, 60);
        saveHistory(DiamondType.PINK_PURCHASE, 40, 40);
        saveHistory(DiamondType.SHOP, -70, -50); // 블루 20 + 핑크 50
        saveHistory(DiamondType.LEVEL_UP, 1, 0);
        UserDiamond diamond = UserDiamond.create(SENDER);
        diamond.setBalance(50);
        diamond.setPinkBalance(50);
        userDiamondRepository.saveAndFlush(diamond);
    }

    private Long saveItem(String name, int price) {
        return shopItemRepository
                .saveAndFlush(
                        ShopItem.builder()
                                .name(name)
                                .nameEn(name + " EN")
                                .itemType(ShopItemType.BASIC)
                                .rarity(TitleRarity.COMMON)
                                .imageUrl("https://images.level-up-together.com/shop-items/x.png")
                                .price(price)
                                .isActive(true)
                                .build())
                .getId();
    }

    private Long savePurchase(String transactionId, int diamondCount) {
        return purchaseRepository
                .saveAndFlush(
                        DiamondBundlePurchase.builder()
                                .userId(SENDER)
                                .bundleId(1L)
                                .platform("ios")
                                .storeProductId("diamond_box")
                                .storeTransactionId(transactionId)
                                .diamondCount(diamondCount)
                                .build())
                .getId();
    }

    private void saveHistory(DiamondType type, int amount, int pinkAmount) {
        diamondHistoryRepository.saveAndFlush(
                DiamondHistory.builder()
                        .userId(SENDER)
                        .type(type)
                        .sourceId(1L)
                        .amount(amount)
                        .pinkAmount(pinkAmount)
                        .balanceAfter(0)
                        .description("lut887")
                        .build());
    }

    private List<org.assertj.core.groups.Tuple> fundingOf(Long giftId) {
        entityManager.flush();
        return fundingRepository.findAll().stream()
                .filter(f -> f.getGiftId().equals(giftId))
                .map(f -> tuple(f.getPurchaseId(), f.getPinkAmount()))
                .toList();
    }

    @Test
    @DisplayName("선물 → 재요청 → 열기 → 결제 환불 회수 → 2건째 자동 제한 → 어드민 조회·해제")
    void giftRefundRestrictFlow() {
        assertThat(diamondService.getSpentPinkTotal(SENDER)).isEqualTo(50L);

        // ---- 1. 선물: 핑크만 30 차감, 블루는 그대로 ----
        ShopGiftSendResponse first =
                giftService.send(SENDER, new ShopGiftSendRequest(wingsId, FRIEND_A, null), KEY);

        assertThat(first.pinkSpent()).isEqualTo(30);
        assertThat(first.blueBalance()).isEqualTo(50);
        assertThat(first.pinkBalance()).isEqualTo(20);
        assertThat(first.balance()).isEqualTo(70);
        // 핑크 출처: 이미 50 을 썼으므로 이번 30 은 [50,80) — 1번 결제(60개)의 남은 10 + 2번 결제의 20
        assertThat(fundingOf(first.giftId()))
                .containsExactlyInAnyOrder(tuple(firstPurchaseId, 10), tuple(secondPurchaseId, 20));
        assertThat(userItemRepository.existsByUserIdAndShopItemId(FRIEND_A, wingsId)).isTrue();
        assertThat(userItemRepository.existsByUserIdAndShopItemId(SENDER, wingsId)).isFalse();
        // 원장은 GIFT — 구매(SHOP)로 남지 않는다
        DiamondHistory giftHistory =
                diamondHistoryRepository.findAll().stream()
                        .filter(h -> h.getUserId().equals(SENDER))
                        .filter(h -> h.getType() == DiamondType.GIFT)
                        .findFirst()
                        .orElseThrow();
        assertThat(giftHistory.getAmount()).isEqualTo(-30);
        assertThat(giftHistory.getPinkAmount()).isEqualTo(-30);
        assertThat(giftHistory.getSourceId()).isEqualTo(wingsId);
        assertThat(giftHistory.getBalanceAfter()).isEqualTo(70);
        assertThat(diamondService.getSpentPinkTotal(SENDER)).isEqualTo(80L);

        // ---- 2. 같은 키로 다시: 차감·지급 없이 같은 선물 ----
        ShopGiftSendResponse replay =
                giftService.send(SENDER, new ShopGiftSendRequest(wingsId, FRIEND_A, null), KEY);
        assertThat(replay.giftId()).isEqualTo(first.giftId());
        assertThat(replay.pinkBalance()).isEqualTo(20);
        assertThat(giftRepository.findBySenderIdAndIdempotencyKey(SENDER, KEY)).isPresent();
        assertThat(fundingOf(first.giftId())).hasSize(2);

        // ---- 3. 받는 사람이 이미 가진 아이템은 거절(차감 없음) ----
        assertThatThrownBy(
                        () ->
                                giftService.send(
                                        SENDER,
                                        new ShopGiftSendRequest(wingsId, FRIEND_A, null),
                                        null))
                .isInstanceOfSatisfying(
                        ShopGiftException.class,
                        e ->
                                assertThat(e.getError())
                                        .isEqualTo(ShopGiftError.RECIPIENT_ALREADY_OWNS));
        assertThat(diamondService.getBalances(SENDER).getPinkBalance()).isEqualTo(20);

        // ---- 4. 두 번째 선물(키 없음): 남은 핑크 20 전부, 2번 결제에서만 나온다 ----
        ShopGiftSendResponse second =
                giftService.send(SENDER, new ShopGiftSendRequest(hatId, FRIEND_B, null), null);
        assertThat(second.pinkBalance()).isZero();
        assertThat(second.blueBalance()).isEqualTo(50);
        assertThat(fundingOf(second.giftId())).containsExactly(tuple(secondPurchaseId, 20));

        // 블루가 50 남았어도 핑크가 없으면 선물할 수 없다
        Long ringId = saveItem("lut887 반지", 5);
        assertThatThrownBy(
                        () ->
                                giftService.send(
                                        SENDER,
                                        new ShopGiftSendRequest(ringId, FRIEND_B, null),
                                        null))
                .isInstanceOfSatisfying(
                        ShopGiftException.class,
                        e -> assertThat(e.getError()).isEqualTo(ShopGiftError.INSUFFICIENT_PINK));

        // ---- 5. 받은 선물(안 연 것) 조회 → 열기 ----
        List<ShopGiftReceivedResponse> unopened = giftService.getUnopened(FRIEND_A, null);
        assertThat(unopened).hasSize(1);
        assertThat(unopened.get(0).giftId()).isEqualTo(first.giftId());
        assertThat(unopened.get(0).senderUserId()).isEqualTo(SENDER);
        assertThat(unopened.get(0).itemName()).isEqualTo("lut887 날개");
        assertThat(unopened.get(0).itemNameEn()).isEqualTo("lut887 날개 EN");
        assertThat(giftService.open(FRIEND_A, first.giftId()).openedAt()).isNotNull();
        entityManager.flush();
        assertThat(giftService.getUnopened(FRIEND_A, null)).isEmpty();
        assertThatThrownBy(() -> giftService.open(FRIEND_B, first.giftId()))
                .isInstanceOf(ShopGiftException.class);

        // 받는 사람이 선물받은 모자를 장착한 상태에서 환불이 일어난다
        UserItem hat = userItemRepository.findByUserIdAndShopItemId(FRIEND_B, hatId).orElseThrow();
        hat.equip();
        entityManager.flush();

        // ---- 6. 1번 결제 환불: 그 핑크가 쓰인 첫 선물만 회수, 아직 제한은 아니다(환불 1건) ----
        DiamondRefundResponse refund1 =
                refundService.refundByPurchaseId(firstPurchaseId, "test").orElseThrow();
        entityManager.flush();
        assertThat(refund1.alreadyRefunded()).isFalse();
        assertThat(refund1.revokedGiftIds()).containsExactly(first.giftId());
        assertThat(refund1.restrictedUserIds()).isEmpty();
        assertThat(userItemRepository.existsByUserIdAndShopItemId(FRIEND_A, wingsId)).isFalse();
        assertThat(userItemRepository.existsByUserIdAndShopItemId(FRIEND_B, hatId)).isTrue();
        ShopGift revokedFirst = giftRepository.findById(first.giftId()).orElseThrow();
        assertThat(revokedFirst.getStatus()).isEqualTo(ShopGiftStatus.REVOKED);
        assertThat(revokedFirst.getRevokeReason()).isEqualTo(ShopGiftRevokeReason.REFUND);
        assertThat(revokedFirst.getRevokedPurchaseId()).isEqualTo(firstPurchaseId);
        assertThat(purchaseRepository.findById(firstPurchaseId).orElseThrow().getStatus())
                .isEqualTo(DiamondPurchaseStatus.REFUNDED);
        assertThat(restrictionService.isRestricted(SENDER)).isFalse();
        // 환불해도 보낸 사람의 다이아는 그대로다(추가 차감 없음)
        UserDiamondBalanceResponse afterRefund = diamondService.getBalances(SENDER);
        assertThat(afterRefund.getBlueBalance()).isEqualTo(50);
        assertThat(afterRefund.getPinkBalance()).isZero();

        // 같은 건을 다시 처리해도 아무 일도 없다
        assertThat(refundService.refundByPurchaseId(firstPurchaseId, "test").orElseThrow())
                .isEqualTo(DiamondRefundResponse.alreadyRefunded(firstPurchaseId));

        // ---- 7. 2번 결제 환불(스토어 거래 ID 로): 둘째 선물 회수 + 환불 2건째라 자동 제한 ----
        DiamondRefundResponse refund2 =
                refundService
                        .refundByStoreTransactionId(
                                "lut887-tx-2", LocalDateTime.of(2026, 12, 2, 3, 0), "apple")
                        .orElseThrow();
        entityManager.flush();
        assertThat(refund2.revokedGiftIds()).containsExactly(second.giftId());
        assertThat(refund2.restrictedUserIds()).containsExactly(SENDER);
        assertThat(userItemRepository.existsByUserIdAndShopItemId(FRIEND_B, hatId)).isFalse();
        assertThat(purchaseRepository.findById(secondPurchaseId).orElseThrow().getRefundedAt())
                .isEqualTo(LocalDateTime.of(2026, 12, 2, 3, 0));
        // 먼저 회수된 첫 선물의 기록은 그대로(1번 결제)
        assertThat(giftRepository.findById(first.giftId()).orElseThrow().getRevokedPurchaseId())
                .isEqualTo(firstPurchaseId);
        assertThat(restrictionService.isRestricted(SENDER)).isTrue();
        assertThat(refundService.refundByStoreTransactionId("lut887-unknown", null, "apple"))
                .isEmpty();
        assertThat(refundService.refundByPurchaseId(-1L, "test")).isEmpty();

        // ---- 8. 제한된 계정은 선물할 수 없다 ----
        assertThatThrownBy(
                        () ->
                                giftService.send(
                                        SENDER,
                                        new ShopGiftSendRequest(ringId, FRIEND_A, null),
                                        null))
                .isInstanceOfSatisfying(
                        ShopGiftException.class,
                        e -> assertThat(e.getError()).isEqualTo(ShopGiftError.SENDER_RESTRICTED));

        // ---- 9. 어드민: 선물 내역 ----
        ShopGiftPageResponse<ShopGiftAdminResponse> bySender =
                giftAdminService.search(SENDER, null, null, null, null, null, null, 0, 20);
        assertThat(bySender.totalElements()).isEqualTo(2);
        assertThat(bySender.content())
                .extracting(
                        ShopGiftAdminResponse::giftId,
                        ShopGiftAdminResponse::recipientId,
                        ShopGiftAdminResponse::itemName,
                        ShopGiftAdminResponse::pricePink,
                        ShopGiftAdminResponse::status,
                        ShopGiftAdminResponse::revokedPurchaseId,
                        ShopGiftAdminResponse::storeTransactionId)
                .containsExactlyInAnyOrder(
                        tuple(
                                first.giftId(),
                                FRIEND_A,
                                "lut887 날개",
                                30,
                                ShopGiftStatus.REVOKED,
                                firstPurchaseId,
                                "lut887-tx-1"),
                        tuple(
                                second.giftId(),
                                FRIEND_B,
                                "lut887 모자",
                                20,
                                ShopGiftStatus.REVOKED,
                                secondPurchaseId,
                                "lut887-tx-2"));
        // 유저 = 보낸 사람이거나 받는 사람
        assertThat(
                        giftAdminService
                                .search(FRIEND_A, null, null, null, null, null, null, 0, 20)
                                .content())
                .extracting(ShopGiftAdminResponse::giftId)
                .containsExactly(first.giftId());
        assertThat(
                        giftAdminService
                                .search(null, SENDER, FRIEND_B, null, null, null, null, 0, 20)
                                .content())
                .extracting(ShopGiftAdminResponse::giftId)
                .containsExactly(second.giftId());
        assertThat(
                        giftAdminService
                                .search(
                                        SENDER,
                                        null,
                                        null,
                                        null,
                                        ShopGiftStatus.DELIVERED,
                                        null,
                                        null,
                                        0,
                                        20)
                                .totalElements())
                .isZero();
        // 닉네임 검색 = 그 닉네임의 유저가 보낸 사람이거나 받는 사람
        when(userQueryFacade.findUserIdsByNicknameContaining("friend-b"))
                .thenReturn(List.of(FRIEND_B));
        assertThat(
                        giftAdminService
                                .search(null, null, null, "friend-b", null, null, null, 0, 20)
                                .content())
                .extracting(ShopGiftAdminResponse::giftId)
                .containsExactly(second.giftId());
        // 기간(KST 날짜, 양끝 포함) — 오늘은 들고 내일부터는 없다
        LocalDate todayKst = LocalDate.now(ZoneId.of("Asia/Seoul"));
        assertThat(
                        giftAdminService
                                .search(SENDER, null, null, null, null, todayKst, todayKst, 0, 20)
                                .totalElements())
                .isEqualTo(2);
        assertThat(
                        giftAdminService
                                .search(
                                        SENDER,
                                        null,
                                        null,
                                        null,
                                        null,
                                        todayKst.plusDays(1),
                                        todayKst.plusDays(2),
                                        0,
                                        20)
                                .totalElements())
                .isZero();

        // ---- 10. 어드민: 제한 목록 → 해제 → 이력 ----
        ShopGiftRestrictionResponse restricted =
                restrictionAdminService.list(true, 0, 200).content().stream()
                        .filter(r -> r.userId().equals(SENDER))
                        .findFirst()
                        .orElseThrow();
        assertThat(restricted.source()).isEqualTo(ShopGiftRestrictionSource.AUTO_REFUND);
        assertThat(restricted.refundCount()).isEqualTo(2);
        assertThat(restricted.adminId()).isNull();

        ShopGiftRestrictionResponse lifted = restrictionAdminService.lift(SENDER, "소명 확인", 9L);
        entityManager.flush();
        assertThat(lifted.active()).isFalse();
        assertThat(lifted.refundCount()).isEqualTo(2);
        assertThat(restrictionService.isRestricted(SENDER)).isFalse();
        assertThat(restrictionAdminService.list(false, 0, 200).content())
                .extracting(ShopGiftRestrictionResponse::userId)
                .contains(SENDER);
        assertThat(restrictionAdminService.list(null, 0, 200).content())
                .extracting(ShopGiftRestrictionResponse::userId)
                .contains(SENDER);

        // 운영자가 다시 제한할 수 있다(행이 이미 있어도)
        assertThat(restrictionAdminService.restrict(SENDER, "재확인", 9L).source())
                .isEqualTo(ShopGiftRestrictionSource.ADMIN);
        entityManager.flush();
        assertThat(restrictionAdminService.logs(SENDER))
                .extracting(
                        ShopGiftRestrictionLogResponse::action,
                        ShopGiftRestrictionLogResponse::source)
                .containsExactly(
                        tuple(ShopGiftRestrictionAction.RESTRICT, ShopGiftRestrictionSource.ADMIN),
                        tuple(ShopGiftRestrictionAction.LIFT, ShopGiftRestrictionSource.ADMIN),
                        tuple(
                                ShopGiftRestrictionAction.RESTRICT,
                                ShopGiftRestrictionSource.AUTO_REFUND));
    }

    @Test
    @DisplayName("아바타 상점 구매에 쓴 핑크도 쓴 핑크로 센다 — 그 뒤 선물의 핑크 출처가 그만큼 뒤로 밀린다")
    void avatarPurchasePinkCountsTowardGiftFunding() {
        // 블루 50 · 핑크 50, 이미 쓴 핑크 50(1번 결제 60개 중 50)
        AvatarPart hoodie =
                AvatarPart.builder()
                        .slot(AvatarSlot.TOP)
                        .saleStatus(AvatarSaleStatus.ON_SALE)
                        .sortOrder(0)
                        .build();
        hoodie.changeTexts(
                new AvatarPartTexts(
                        "lut887 후드", null, null, null, null, null, null, null, null, null));
        hoodie.changeAcquire(AvatarAcquireType.PURCHASE, 60, null, null);
        Long hoodieId = avatarPartRepository.saveAndFlush(hoodie).getId();

        // 아바타 부위(60): 블루 50 을 먼저 다 쓰고 핑크 10
        AvatarPurchaseResponse bought = avatarPurchaseService.purchasePart(SENDER, hoodieId, null);
        assertThat(bought.blueSpent()).isEqualTo(50);
        assertThat(bought.pinkSpent()).isEqualTo(10);
        assertThat(diamondService.getSpentPinkTotal(SENDER)).isEqualTo(60L);

        // 선물 30: 쓴 핑크가 60 이라 이번 30 은 [60,90) — 1번 결제(60개)는 다 썼고 전부 2번 결제에서 나온다.
        // 아바타 구매의 핑크를 세지 않으면 [50,80) 이 되어 1번 결제 10 + 2번 결제 20 으로 어긋난다
        ShopGiftSendResponse gift =
                giftService.send(SENDER, new ShopGiftSendRequest(wingsId, FRIEND_A, null), null);
        assertThat(gift.pinkSpent()).isEqualTo(30);
        assertThat(gift.blueBalance()).isZero();
        assertThat(gift.pinkBalance()).isEqualTo(10);
        assertThat(fundingOf(gift.giftId())).containsExactly(tuple(secondPurchaseId, 30));
        assertThat(diamondService.getSpentPinkTotal(SENDER)).isEqualTo(90L);
    }

    @Test
    @DisplayName("환불된 결제의 핑크로는 선물할 수 없다 — 그 핑크를 본인 구매에 다 쓴 뒤에는 다음 결제 건의 핑크로 선물할 수 있다")
    void refundedPinkCannotBeGifted() {
        // 1번 결제(60개, 50개 사용)가 선물 없이 먼저 환불됐다 — 핑크 50개는 그대로 남아 있다(회수하지 않는다)
        DiamondRefundResponse refund =
                refundService.refundByPurchaseId(firstPurchaseId, "test").orElseThrow();
        entityManager.flush();
        assertThat(refund.revokedGiftIds()).isEmpty();
        assertThat(diamondService.getBalances(SENDER).getPinkBalance()).isEqualTo(50);

        // 가격 30 의 출처 [50,80) 에 환불된 1번 결제의 남은 10 개가 걸린다 → 거절, 아무것도 바뀌지 않는다
        long giftsBefore = giftRepository.count();
        assertThatThrownBy(
                        () ->
                                giftService.send(
                                        SENDER,
                                        new ShopGiftSendRequest(wingsId, FRIEND_A, null),
                                        KEY))
                .isInstanceOfSatisfying(
                        ShopGiftException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(ShopGiftError.REFUNDED_PINK);
                            assertThat(e.getCode()).isEqualTo("121019");
                            assertThat(e.getStatus().value()).isEqualTo(403);
                        });
        assertThat(giftRepository.count()).isEqualTo(giftsBefore);
        assertThat(giftRepository.findBySenderIdAndIdempotencyKey(SENDER, KEY)).isEmpty();
        assertThat(userItemRepository.existsByUserIdAndShopItemId(FRIEND_A, wingsId)).isFalse();
        assertThat(diamondService.getBalances(SENDER).getPinkBalance()).isEqualTo(50);
        assertThat(diamondService.getSpentPinkTotal(SENDER)).isEqualTo(50L);

        // 본인 구매로 환불된 결제의 남은 핑크 10 개를 쓴다(블루 50 을 먼저 쓰고 핑크 10) → 쓴 핑크 60 = 1번 결제를 다 썼다
        diamondService.spendDiamonds(SENDER, 60, hatId, "lut887 본인 구매");
        entityManager.flush();
        assertThat(diamondService.getSpentPinkTotal(SENDER)).isEqualTo(60L);

        // 이제 출처 [60,80) 는 정상인 2번 결제에서만 나온다 → 선물할 수 있다
        ShopGiftSendResponse sent =
                giftService.send(SENDER, new ShopGiftSendRequest(hatId, FRIEND_B, null), null);
        assertThat(sent.pinkSpent()).isEqualTo(20);
        assertThat(sent.pinkBalance()).isEqualTo(20);
        assertThat(fundingOf(sent.giftId())).containsExactly(tuple(secondPurchaseId, 20));

        // 그 2번 결제가 환불되면 방금 선물은 회수된다(보내기가 먼저였으므로 환불이 출처를 본다)
        DiamondRefundResponse refund2 =
                refundService.refundByPurchaseId(secondPurchaseId, "test").orElseThrow();
        entityManager.flush();
        assertThat(refund2.revokedGiftIds()).containsExactly(sent.giftId());
        assertThat(userItemRepository.existsByUserIdAndShopItemId(FRIEND_B, hatId)).isFalse();
    }

    @Test
    @DisplayName("결제 건 없이 받은 핑크(운영 지급 등)로 한 선물은 추적되지 않는 핑크로 남고, 처음 제한하는 유저는 행을 만들어 제한한다")
    void untrackedPinkAndFirstRestriction() {
        String other = "lut887-untracked";
        UserDiamond diamond = UserDiamond.create(other);
        diamond.setPinkBalance(40);
        userDiamondRepository.saveAndFlush(diamond);

        ShopGiftSendResponse sent =
                giftService.send(other, new ShopGiftSendRequest(wingsId, FRIEND_B, "축하해"), null);

        assertThat(fundingOf(sent.giftId())).containsExactly(tuple(null, 30));
        assertThat(giftRepository.findById(sent.giftId()).orElseThrow().getMessage())
                .isEqualTo("축하해");
        List<ShopGiftFunding> untracked =
                fundingRepository.findAll().stream()
                        .filter(f -> f.getGiftId().equals(sent.giftId()))
                        .toList();
        assertThat(untracked).allMatch(f -> f.getPurchaseId() == null);
        // 결제 건에 걸리지 않았으므로 환불 건수도 0
        assertThat(giftRepository.findFundedByPurchase(firstPurchaseId)).isEmpty();

        // 제한 행이 없던 유저 — 빈 행을 만든 뒤 제한한다. 두 번 불러도 행은 하나
        ShopGiftRestrictionResponse restricted = restrictionAdminService.restrict(other, "테스트", 1L);
        entityManager.flush();
        assertThat(restricted.active()).isTrue();
        assertThat(restricted.refundCount()).isZero();
        assertThatThrownBy(() -> restrictionAdminService.restrict(other, "또", 1L))
                .isInstanceOfSatisfying(
                        ShopGiftException.class,
                        e -> assertThat(e.getError()).isEqualTo(ShopGiftError.ALREADY_RESTRICTED));
    }
}
