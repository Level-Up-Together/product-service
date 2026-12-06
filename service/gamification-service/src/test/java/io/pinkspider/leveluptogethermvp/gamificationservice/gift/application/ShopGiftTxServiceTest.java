package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.event.ShopGiftReceivedEvent;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.UserDiamondBalanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftFunding;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftFundingRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.application.ShopService;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.UserItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.enums.ShopItemType;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.UserItemRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/**
 * LUT-887: 선물 보내기 한 건 — 거절 조건마다 차감 전에 걸러지는지, 통과하면 핑크만 차감하고 선물·핑크 출처·인벤토리·알림 이벤트를 남기는지, 같은
 * Idempotency-Key 는 한 번만 처리하는지.
 */
@ExtendWith(MockitoExtension.class)
class ShopGiftTxServiceTest {

    private static final String SENDER = "sender-1";
    private static final String RECIPIENT = "recipient-1";
    private static final Long ITEM_ID = 7L;
    private static final int PRICE = 30;
    private static final String KEY = "2f1c9a7e-0b5d-4c3a-9e1f-6a7b8c9d0e1f";

    /** 레벨 1 = COMMON 등급, 레벨 106 = RARE 등급 */
    private static final int LEVEL_COMMON = 1;

    private static final int LEVEL_RARE = 106;

    @Mock private ShopGiftRepository giftRepository;
    @Mock private ShopGiftFundingRepository fundingRepository;
    @Mock private ShopItemRepository shopItemRepository;
    @Mock private UserItemRepository userItemRepository;
    @Mock private DiamondBundlePurchaseRepository purchaseRepository;
    @Mock private DiamondService diamondService;
    @Mock private ShopService shopService;
    @Mock private UserExperienceService userExperienceService;
    @Mock private ShopGiftRestrictionService restrictionService;
    @Mock private ShopGiftMessagePolicy messagePolicy;
    @Mock private UserQueryFacade userQueryFacade;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private ShopGiftTxService service;

    private ShopItem item(TitleRarity rarity, int price, boolean active) {
        ShopItem item =
                ShopItem.builder()
                        .name("별빛 날개")
                        .nameEn("Starlight Wings")
                        .nameAr("أجنحة")
                        .nameJa("星の翼")
                        .nameZh("星の翼")
                        .itemType(ShopItemType.BASIC)
                        .rarity(rarity)
                        .price(price)
                        .isActive(active)
                        .build();
        setId(item, ITEM_ID);
        return item;
    }

    private static ShopGiftSendRequest request(String message) {
        return new ShopGiftSendRequest(ITEM_ID, RECIPIENT, message);
    }

    private static DiamondBundlePurchase purchase(Long id, int diamondCount) {
        return purchase(id, diamondCount, DiamondPurchaseStatus.PAID);
    }

    /** 결제 시각은 ID 순(1분 간격)으로 둔다 — 순서를 바꿔야 하는 테스트만 따로 고친다 */
    private static DiamondBundlePurchase purchase(
            Long id, int diamondCount, DiamondPurchaseStatus status) {
        DiamondBundlePurchase purchase =
                DiamondBundlePurchase.builder()
                        .userId(SENDER)
                        .bundleId(1L)
                        .platform("ios")
                        .storeProductId("diamond_box_1")
                        .storeTransactionId("tx-" + id)
                        .diamondCount(diamondCount)
                        .status(status)
                        .build();
        setId(purchase, id);
        purchase.setCreatedAt(LocalDateTime.of(2026, 12, 1, 0, 0).plusMinutes(id));
        return purchase;
    }

    /** 모든 확인을 통과하는 기본 상태 — 각 테스트가 한 조건만 바꾼다 */
    private ShopItem givenAllChecksPass() {
        ShopItem item = item(TitleRarity.COMMON, PRICE, true);
        lenient()
                .when(userQueryFacade.getActiveUserIds(List.of(RECIPIENT)))
                .thenReturn(List.of(RECIPIENT));
        lenient().when(restrictionService.isRestricted(SENDER)).thenReturn(false);
        lenient().when(userQueryFacade.isBlockedBetween(SENDER, RECIPIENT)).thenReturn(false);
        lenient().when(userQueryFacade.areFriends(SENDER, RECIPIENT)).thenReturn(true);
        lenient().when(shopItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));
        lenient().when(messagePolicy.prepare(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient()
                .when(userItemRepository.existsByUserIdAndShopItemId(RECIPIENT, ITEM_ID))
                .thenReturn(false);
        lenient().when(shopService.rankInSection(item)).thenReturn(0);
        lenient().when(userExperienceService.getUserLevel(SENDER)).thenReturn(LEVEL_COMMON);
        lenient().when(userExperienceService.getUserLevel(RECIPIENT)).thenReturn(LEVEL_COMMON);
        lenient()
                .when(diamondService.getBalances(SENDER))
                .thenReturn(UserDiamondBalanceResponse.of(5, 100));
        lenient().when(diamondService.getSpentPinkTotal(SENDER)).thenReturn(0L);
        lenient()
                .when(purchaseRepository.findByUserIdForUpdate(SENDER))
                .thenReturn(List.of(purchase(11L, 100)));
        lenient()
                .when(diamondService.spendPinkForGift(SENDER, PRICE, ITEM_ID, "별빛 날개"))
                .thenReturn(UserDiamondBalanceResponse.of(5, 70));
        lenient()
                .when(giftRepository.saveAndFlush(any(ShopGift.class)))
                .thenAnswer(
                        inv -> {
                            ShopGift gift = inv.getArgument(0);
                            setId(gift, 501L);
                            return gift;
                        });
        lenient().when(userQueryFacade.getUserNickname(SENDER)).thenReturn("보낸이");
        return item;
    }

    private void assertRejected(Runnable call, ShopGiftError expected) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        ShopGiftException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(expected);
                            assertThat(e.getCode()).isEqualTo(expected.code());
                            assertThat(e.getStatus()).isEqualTo(expected.status());
                        });
    }

    /** 거절은 전부 차감 전 — 다이아·선물·인벤토리·이벤트에 아무것도 쓰지 않는다 */
    private void verifyNothingWritten() {
        verify(diamondService, never()).spendPinkForGift(anyString(), anyInt(), anyLong(), any());
        verify(giftRepository, never()).saveAndFlush(any());
        verify(fundingRepository, never()).save(any());
        verify(userItemRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher);
    }

    @Nested
    @DisplayName("거절 — 차감 전에 걸러진다")
    class Rejections {

        @Test
        @DisplayName("자기 자신에게는 선물할 수 없다 — 121010 (400)")
        void selfGift() {
            givenAllChecksPass();

            assertRejected(
                    () ->
                            service.send(
                                    SENDER, new ShopGiftSendRequest(ITEM_ID, SENDER, null), null),
                    ShopGiftError.SELF_GIFT);
            verifyNothingWritten();
            verify(userQueryFacade, never()).getActiveUserIds(any());
        }

        @Test
        @DisplayName("받는 사람이 없거나 탈퇴·정지 상태면 121011 (404)")
        void recipientNotFound() {
            givenAllChecksPass();
            when(userQueryFacade.getActiveUserIds(List.of(RECIPIENT))).thenReturn(List.of());

            assertRejected(
                    () -> service.send(SENDER, request(null), null), ShopGiftError.USER_NOT_FOUND);
            verifyNothingWritten();
        }

        @Test
        @DisplayName("선물이 제한된 계정은 보낼 수 없다 — 121007 (403)")
        void senderRestricted() {
            givenAllChecksPass();
            when(restrictionService.isRestricted(SENDER)).thenReturn(true);

            assertRejected(
                    () -> service.send(SENDER, request(null), null),
                    ShopGiftError.SENDER_RESTRICTED);
            verifyNothingWritten();
        }

        @Test
        @DisplayName("어느 쪽이든 차단 관계면 121002 (403) — 친구 여부보다 먼저 본다")
        void blocked() {
            givenAllChecksPass();
            when(userQueryFacade.isBlockedBetween(SENDER, RECIPIENT)).thenReturn(true);

            assertRejected(() -> service.send(SENDER, request(null), null), ShopGiftError.BLOCKED);
            verifyNothingWritten();
            verify(userQueryFacade, never()).areFriends(anyString(), anyString());
        }

        @Test
        @DisplayName("수락된 친구가 아니면 121001 (403)")
        void notFriend() {
            givenAllChecksPass();
            when(userQueryFacade.areFriends(SENDER, RECIPIENT)).thenReturn(false);

            assertRejected(
                    () -> service.send(SENDER, request(null), null), ShopGiftError.NOT_FRIEND);
            verifyNothingWritten();
        }

        @Test
        @DisplayName("없는 아이템·판매 중이 아닌 아이템은 121015 (404)")
        void itemNotAvailable() {
            givenAllChecksPass();
            when(shopItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());
            assertRejected(
                    () -> service.send(SENDER, request(null), null),
                    ShopGiftError.ITEM_NOT_AVAILABLE);

            when(shopItemRepository.findById(ITEM_ID))
                    .thenReturn(Optional.of(item(TitleRarity.COMMON, PRICE, false)));
            assertRejected(
                    () -> service.send(SENDER, request(null), null),
                    ShopGiftError.ITEM_NOT_AVAILABLE);
            verifyNothingWritten();
        }

        @Test
        @DisplayName("메시지가 40자를 넘으면 121009 (400), 금칙어(HIGH)면 121008 (400)")
        void messageRejected() {
            givenAllChecksPass();
            when(messagePolicy.prepare("너무 긴 메시지"))
                    .thenThrow(new ShopGiftException(ShopGiftError.MESSAGE_TOO_LONG));
            when(messagePolicy.prepare("나쁜 말"))
                    .thenThrow(new ShopGiftException(ShopGiftError.MESSAGE_PROFANITY));

            assertRejected(
                    () -> service.send(SENDER, request("너무 긴 메시지"), null),
                    ShopGiftError.MESSAGE_TOO_LONG);
            assertRejected(
                    () -> service.send(SENDER, request("나쁜 말"), null),
                    ShopGiftError.MESSAGE_PROFANITY);
            verifyNothingWritten();
            // 메시지는 받는 사람 보유 확인보다 먼저 본다
            verify(userItemRepository, never()).existsByUserIdAndShopItemId(anyString(), anyLong());
        }

        @Test
        @DisplayName("받는 사람이 이미 가진 아이템이면 121003 (409)")
        void recipientAlreadyOwns() {
            givenAllChecksPass();
            when(userItemRepository.existsByUserIdAndShopItemId(RECIPIENT, ITEM_ID))
                    .thenReturn(true);

            assertRejected(
                    () -> service.send(SENDER, request(null), null),
                    ShopGiftError.RECIPIENT_ALREADY_OWNS);
            verifyNothingWritten();
        }

        @Test
        @DisplayName("보내는 사람에게 잠긴 아이템이면 121004 (403) — 받는 사람에게 열려 있어도")
        void senderLocked() {
            ShopItem epic = item(TitleRarity.EPIC, PRICE, true);
            givenAllChecksPass();
            when(shopItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(epic));
            when(shopService.rankInSection(epic)).thenReturn(5); // 싼 3개 밖
            when(userExperienceService.getUserLevel(SENDER)).thenReturn(LEVEL_COMMON);
            lenient().when(userExperienceService.getUserLevel(RECIPIENT)).thenReturn(300);

            assertRejected(
                    () -> service.send(SENDER, request(null), null), ShopGiftError.SENDER_LOCKED);
            verifyNothingWritten();
        }

        @Test
        @DisplayName("받는 사람에게 잠긴 아이템이면 121005 (403) — 보내는 사람에게 열려 있어도")
        void recipientLocked() {
            ShopItem rare = item(TitleRarity.RARE, PRICE, true);
            givenAllChecksPass();
            when(shopItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(rare));
            when(shopService.rankInSection(rare)).thenReturn(4);
            when(userExperienceService.getUserLevel(SENDER)).thenReturn(LEVEL_RARE);
            when(userExperienceService.getUserLevel(RECIPIENT)).thenReturn(LEVEL_COMMON);

            assertRejected(
                    () -> service.send(SENDER, request(null), null),
                    ShopGiftError.RECIPIENT_LOCKED);
            verifyNothingWritten();
        }

        @Test
        @DisplayName("높은 등급이어도 섹션에서 가장 싼 3개 안이면 둘 다에게 열려 있어 통과한다")
        void unlockedCheapestInHigherRarity() {
            ShopItem epic = item(TitleRarity.EPIC, PRICE, true);
            givenAllChecksPass();
            when(shopItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(epic));
            when(shopService.rankInSection(epic)).thenReturn(2);

            ShopGiftSendResponse response = service.send(SENDER, request(null), null);

            assertThat(response.giftId()).isEqualTo(501L);
        }

        @Test
        @DisplayName("핑크 다이아가 모자라면 121006 (400) — 블루가 많아도 쓰지 않는다")
        void insufficientPink() {
            givenAllChecksPass();
            when(diamondService.getBalances(SENDER))
                    .thenReturn(UserDiamondBalanceResponse.of(9_999, PRICE - 1));

            assertRejected(
                    () -> service.send(SENDER, request(null), null),
                    ShopGiftError.INSUFFICIENT_PINK);
            verifyNothingWritten();
        }
    }

    @Nested
    @DisplayName("전달")
    class Delivery {

        @Test
        @DisplayName("핑크만 차감하고 선물·핑크 출처·받는 사람 인벤토리·알림 이벤트를 남긴다")
        void delivers() {
            ShopItem item = givenAllChecksPass();
            when(messagePolicy.prepare("생일 축하해")).thenReturn("생일 축하해");

            ShopGiftSendResponse response = service.send(SENDER, request("생일 축하해"), KEY);

            assertThat(response.giftId()).isEqualTo(501L);
            assertThat(response.itemId()).isEqualTo(ITEM_ID);
            assertThat(response.recipientUserId()).isEqualTo(RECIPIENT);
            assertThat(response.pinkSpent()).isEqualTo(PRICE);
            assertThat(response.balance()).isEqualTo(75);
            assertThat(response.blueBalance()).isEqualTo(5);
            assertThat(response.pinkBalance()).isEqualTo(70);

            // 차감은 핑크 전용 경로 — 일반 구매(블루 먼저)를 타지 않는다
            verify(diamondService).spendPinkForGift(SENDER, PRICE, ITEM_ID, "별빛 날개");
            verify(diamondService, never()).spendDiamonds(anyString(), anyInt(), anyLong(), any());

            ArgumentCaptor<ShopGift> giftCaptor = ArgumentCaptor.forClass(ShopGift.class);
            verify(giftRepository).saveAndFlush(giftCaptor.capture());
            ShopGift gift = giftCaptor.getValue();
            assertThat(gift.getSenderId()).isEqualTo(SENDER);
            assertThat(gift.getRecipientId()).isEqualTo(RECIPIENT);
            assertThat(gift.getShopItemId()).isEqualTo(ITEM_ID);
            assertThat(gift.getPricePink()).isEqualTo(PRICE);
            assertThat(gift.getMessage()).isEqualTo("생일 축하해");
            assertThat(gift.getIdempotencyKey()).isEqualTo(KEY);
            assertThat(gift.getStatus()).isEqualTo(ShopGiftStatus.DELIVERED);

            ArgumentCaptor<ShopGiftFunding> fundingCaptor =
                    ArgumentCaptor.forClass(ShopGiftFunding.class);
            verify(fundingRepository).save(fundingCaptor.capture());
            assertThat(fundingCaptor.getValue().getGiftId()).isEqualTo(501L);
            assertThat(fundingCaptor.getValue().getPurchaseId()).isEqualTo(11L);
            assertThat(fundingCaptor.getValue().getPinkAmount()).isEqualTo(PRICE);

            ArgumentCaptor<UserItem> userItemCaptor = ArgumentCaptor.forClass(UserItem.class);
            verify(userItemRepository).saveAndFlush(userItemCaptor.capture());
            assertThat(userItemCaptor.getValue().getUserId()).isEqualTo(RECIPIENT);
            assertThat(userItemCaptor.getValue().getShopItem()).isSameAs(item);
            assertThat(userItemCaptor.getValue().getIsEquipped()).isFalse();

            ArgumentCaptor<ShopGiftReceivedEvent> eventCaptor =
                    ArgumentCaptor.forClass(ShopGiftReceivedEvent.class);
            verify(eventPublisher).publishEvent(eventCaptor.capture());
            ShopGiftReceivedEvent event = eventCaptor.getValue();
            assertThat(event.userId()).isEqualTo(RECIPIENT);
            assertThat(event.giftId()).isEqualTo(501L);
            assertThat(event.senderId()).isEqualTo(SENDER);
            assertThat(event.senderNickname()).isEqualTo("보낸이");
            assertThat(event.shopItemId()).isEqualTo(ITEM_ID);
            assertThat(event.itemName()).isEqualTo("별빛 날개");
            assertThat(event.itemNameEn()).isEqualTo("Starlight Wings");
            assertThat(event.itemNameAr()).isEqualTo("أجنحة");
            assertThat(event.itemNameJa()).isEqualTo("星の翼");
            assertThat(event.message()).isEqualTo("생일 축하해");
        }

        @Test
        @DisplayName("결제 건을 잠근 뒤 핑크 출처를 차감 전에 계산하고, 차감 → 선물 → 출처 → 인벤토리 순서로 쓴다")
        void writeOrder() {
            givenAllChecksPass();

            service.send(SENDER, request(null), null);

            InOrder order =
                    inOrder(
                            purchaseRepository,
                            diamondService,
                            giftRepository,
                            fundingRepository,
                            userItemRepository);
            // 결제 건을 먼저 잠근 뒤(환불 처리와 줄 세우기) 쓴 양을 읽어 출처를 계산한다
            order.verify(purchaseRepository).findByUserIdForUpdate(SENDER);
            order.verify(diamondService).getSpentPinkTotal(SENDER);
            order.verify(diamondService).spendPinkForGift(SENDER, PRICE, ITEM_ID, "별빛 날개");
            order.verify(giftRepository).saveAndFlush(any(ShopGift.class));
            order.verify(fundingRepository).save(any(ShopGiftFunding.class));
            order.verify(userItemRepository).saveAndFlush(any(UserItem.class));
        }

        @Test
        @DisplayName("결제 두 건에 걸친 핑크는 출처 행이 두 개, 결제 건을 넘는 몫은 purchase_id 없는 행")
        void fundingAcrossPurchases() {
            givenAllChecksPass();
            // 결제 1번 20개(15개 이미 씀) + 2번 10개 → 가격 30 = 1번 5 + 2번 10 + 추적 불가 15
            when(purchaseRepository.findByUserIdForUpdate(SENDER))
                    .thenReturn(List.of(purchase(11L, 20), purchase(12L, 10)));
            when(diamondService.getSpentPinkTotal(SENDER)).thenReturn(15L);

            service.send(SENDER, request(null), null);

            ArgumentCaptor<ShopGiftFunding> captor = ArgumentCaptor.forClass(ShopGiftFunding.class);
            verify(fundingRepository, times(3)).save(captor.capture());
            assertThat(captor.getAllValues())
                    .extracting(ShopGiftFunding::getPurchaseId, ShopGiftFunding::getPinkAmount)
                    .containsExactly(tuple(11L, 5), tuple(12L, 10), tuple(null, 15));
        }

        @Test
        @DisplayName("가격 0 인 아이템도 선물할 수 있다 — 원장은 남기고 핑크 출처 행은 없다")
        void freeItem() {
            ShopItem free = item(TitleRarity.COMMON, 0, true);
            givenAllChecksPass();
            when(shopItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(free));
            when(shopService.rankInSection(free)).thenReturn(0);
            when(diamondService.getBalances(SENDER))
                    .thenReturn(UserDiamondBalanceResponse.of(0, 0));
            when(diamondService.spendPinkForGift(SENDER, 0, ITEM_ID, "별빛 날개"))
                    .thenReturn(UserDiamondBalanceResponse.of(0, 0));

            ShopGiftSendResponse response = service.send(SENDER, request(null), null);

            assertThat(response.pinkSpent()).isZero();
            verify(diamondService).spendPinkForGift(SENDER, 0, ITEM_ID, "별빛 날개");
            verify(fundingRepository, never()).save(any());
            verify(purchaseRepository, never()).findByUserIdForUpdate(anyString());
        }

        @Test
        @DisplayName("받는 사람 ID 앞뒤 공백은 떼고 처리한다")
        void trimsRecipientId() {
            givenAllChecksPass();

            ShopGiftSendResponse response =
                    service.send(
                            SENDER,
                            new ShopGiftSendRequest(ITEM_ID, " " + RECIPIENT + " ", null),
                            null);

            assertThat(response.recipientUserId()).isEqualTo(RECIPIENT);
        }
    }

    @Nested
    @DisplayName("환불된 결제의 핑크 — 출처에 환불된 결제 건이 걸리면 선물할 수 없다 (121019)")
    class RefundedPink {

        @Test
        @DisplayName("이 선물의 핑크가 환불된 결제 건에서 나오면 121019 (403) — 차감·선물·지급·알림 없음")
        void fundedByRefundedPurchase() {
            givenAllChecksPass();
            // 결제 1번(환불됨) 100개 중 아직 하나도 안 썼다 → 가격 30 은 전부 1번에서 나온다
            when(purchaseRepository.findByUserIdForUpdate(SENDER))
                    .thenReturn(List.of(purchase(11L, 100, DiamondPurchaseStatus.REFUNDED)));

            assertRejected(
                    () -> service.send(SENDER, request(null), KEY), ShopGiftError.REFUNDED_PINK);
            verifyNothingWritten();
        }

        @Test
        @DisplayName("출처가 환불된 결제 건과 정상 결제 건에 걸쳐 있어도(하나라도) 거절한다")
        void partlyFundedByRefundedPurchase() {
            givenAllChecksPass();
            // 1번(환불됨) 20개 중 10개 씀 → 가격 30 = 1번 남은 10 + 2번 20
            when(purchaseRepository.findByUserIdForUpdate(SENDER))
                    .thenReturn(
                            List.of(
                                    purchase(11L, 20, DiamondPurchaseStatus.REFUNDED),
                                    purchase(12L, 50)));
            when(diamondService.getSpentPinkTotal(SENDER)).thenReturn(10L);

            assertRejected(
                    () -> service.send(SENDER, request(null), null), ShopGiftError.REFUNDED_PINK);
            verifyNothingWritten();
        }

        @Test
        @DisplayName("환불된 결제 건의 핑크를 이미 다 썼으면(출처가 다음 결제 건으로 넘어감) 선물할 수 있다")
        void refundedPurchaseAlreadyConsumed() {
            givenAllChecksPass();
            // 1번(환불됨) 20개를 본인 구매에 다 썼다 → 가격 30 은 전부 2번(정상)에서 나온다
            when(purchaseRepository.findByUserIdForUpdate(SENDER))
                    .thenReturn(
                            List.of(
                                    purchase(11L, 20, DiamondPurchaseStatus.REFUNDED),
                                    purchase(12L, 50)));
            when(diamondService.getSpentPinkTotal(SENDER)).thenReturn(20L);

            ShopGiftSendResponse response = service.send(SENDER, request(null), null);

            assertThat(response.giftId()).isEqualTo(501L);
            ArgumentCaptor<ShopGiftFunding> captor = ArgumentCaptor.forClass(ShopGiftFunding.class);
            verify(fundingRepository).save(captor.capture());
            assertThat(captor.getValue().getPurchaseId()).isEqualTo(12L);
            assertThat(captor.getValue().getPinkAmount()).isEqualTo(PRICE);
        }

        @Test
        @DisplayName("이 선물 뒤쪽에 있는 결제 건이 환불됐어도(아직 그 핑크 차례가 아님) 선물할 수 있다")
        void laterRefundedPurchaseNotReached() {
            givenAllChecksPass();
            when(purchaseRepository.findByUserIdForUpdate(SENDER))
                    .thenReturn(
                            List.of(
                                    purchase(11L, 100),
                                    purchase(12L, 50, DiamondPurchaseStatus.REFUNDED)));

            ShopGiftSendResponse response = service.send(SENDER, request(null), null);

            assertThat(response.giftId()).isEqualTo(501L);
        }

        @Test
        @DisplayName("결제 건으로 추적되지 않는 핑크(결제 건 없음)는 통과한다 — 출처 행은 purchase_id 없이 남는다")
        void untrackedPinkPasses() {
            givenAllChecksPass();
            when(purchaseRepository.findByUserIdForUpdate(SENDER)).thenReturn(List.of());

            ShopGiftSendResponse response = service.send(SENDER, request(null), null);

            assertThat(response.giftId()).isEqualTo(501L);
            ArgumentCaptor<ShopGiftFunding> captor = ArgumentCaptor.forClass(ShopGiftFunding.class);
            verify(fundingRepository).save(captor.capture());
            assertThat(captor.getValue().getPurchaseId()).isNull();
            assertThat(captor.getValue().getPinkAmount()).isEqualTo(PRICE);
        }

        @Test
        @DisplayName("환불된 결제 건을 다 쓰고 남은 몫이 추적되지 않는 핑크뿐이어도 통과한다")
        void refundedConsumedThenUntracked() {
            givenAllChecksPass();
            when(purchaseRepository.findByUserIdForUpdate(SENDER))
                    .thenReturn(List.of(purchase(11L, 20, DiamondPurchaseStatus.REFUNDED)));
            when(diamondService.getSpentPinkTotal(SENDER)).thenReturn(25L);

            service.send(SENDER, request(null), null);

            ArgumentCaptor<ShopGiftFunding> captor = ArgumentCaptor.forClass(ShopGiftFunding.class);
            verify(fundingRepository).save(captor.capture());
            assertThat(captor.getValue().getPurchaseId()).isNull();
        }

        @Test
        @DisplayName("핑크가 들어온 순서는 결제 시각 순이다 — 잠금용 조회(ID 순)와 달라도 결제 시각으로 다시 줄 세운다")
        void fifoByPaidTimeNotId() {
            givenAllChecksPass();
            // ID 는 12 가 크지만 결제 시각은 12 가 먼저 → 가격 30 은 12번(40개)에서 나온다
            DiamondBundlePurchase later = purchase(11L, 100);
            DiamondBundlePurchase earlier = purchase(12L, 40);
            earlier.setCreatedAt(LocalDateTime.of(2026, 11, 1, 0, 0));
            when(purchaseRepository.findByUserIdForUpdate(SENDER))
                    .thenReturn(List.of(later, earlier));

            service.send(SENDER, request(null), null);

            ArgumentCaptor<ShopGiftFunding> captor = ArgumentCaptor.forClass(ShopGiftFunding.class);
            verify(fundingRepository).save(captor.capture());
            assertThat(captor.getValue().getPurchaseId()).isEqualTo(12L);
        }

        @Test
        @DisplayName("핑크 부족을 먼저 본다 — 잔액이 모자라면 결제 건을 잠그지도 않고 121006")
        void insufficientPinkCheckedFirst() {
            givenAllChecksPass();
            when(diamondService.getBalances(SENDER))
                    .thenReturn(UserDiamondBalanceResponse.of(0, PRICE - 1));

            assertRejected(
                    () -> service.send(SENDER, request(null), null),
                    ShopGiftError.INSUFFICIENT_PINK);
            verify(purchaseRepository, never()).findByUserIdForUpdate(anyString());
        }
    }

    @Nested
    @DisplayName("확인과 쓰기 사이에 상태가 바뀐 경우 — 예외로 트랜잭션 전체를 되돌린다")
    class Races {

        @Test
        @DisplayName("차감 순간 핑크가 모자라면 121006")
        void pinkGoneAtSpend() {
            givenAllChecksPass();
            when(diamondService.spendPinkForGift(SENDER, PRICE, ITEM_ID, "별빛 날개"))
                    .thenThrow(new IllegalStateException("핑크 다이아 잔액이 부족합니다."));

            assertRejected(
                    () -> service.send(SENDER, request(null), null),
                    ShopGiftError.INSUFFICIENT_PINK);
            verify(giftRepository, never()).saveAndFlush(any());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("지급 순간 받는 사람이 이미 가졌으면(유니크 위반) 121003 — 알림 이벤트 없음")
        void recipientOwnsAtGrant() {
            givenAllChecksPass();
            when(userItemRepository.saveAndFlush(any(UserItem.class)))
                    .thenThrow(new DataIntegrityViolationException("uk_user_item"));

            assertRejected(
                    () -> service.send(SENDER, request(null), null),
                    ShopGiftError.RECIPIENT_ALREADY_OWNS);
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("같은 키 요청이 동시에 오면 유니크 제약에 진 쪽은 121013 (409) — 지급·알림 없음")
        void sameKeyConcurrently() {
            givenAllChecksPass();
            when(giftRepository.saveAndFlush(any(ShopGift.class)))
                    .thenThrow(new DataIntegrityViolationException("uk_shop_gift_sender_key"));

            assertRejected(
                    () -> service.send(SENDER, request(null), KEY), ShopGiftError.IN_PROGRESS);
            verify(userItemRepository, never()).saveAndFlush(any());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("키 없는 요청의 무결성 오류는 감추지 않고 그대로 올린다")
        void integrityErrorWithoutKey() {
            givenAllChecksPass();
            when(giftRepository.saveAndFlush(any(ShopGift.class)))
                    .thenThrow(new DataIntegrityViolationException("other"));

            assertThatThrownBy(() -> service.send(SENDER, request(null), null))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("다이아 낙관적 락 충돌은 그대로 올린다 — 바깥 서비스가 처음부터 다시 돌린다")
        void optimisticLockPropagates() {
            givenAllChecksPass();
            when(giftRepository.saveAndFlush(any(ShopGift.class)))
                    .thenThrow(new ObjectOptimisticLockingFailureException("UserDiamond", 1L));

            assertThatThrownBy(() -> service.send(SENDER, request(null), KEY))
                    .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        }
    }

    @Nested
    @DisplayName("같은 Idempotency-Key 재요청")
    class Replay {

        @Test
        @DisplayName("저장된 선물로 같은 응답을 준다 — 확인·차감·지급·알림 없이, 잔액은 지금 값")
        void replaysStoredGift() {
            ShopGift stored = ShopGift.deliver(SENDER, RECIPIENT, ITEM_ID, PRICE, "축하", KEY);
            setId(stored, 501L);
            when(giftRepository.findBySenderIdAndIdempotencyKey(SENDER, KEY))
                    .thenReturn(Optional.of(stored));
            when(diamondService.getBalances(SENDER))
                    .thenReturn(UserDiamondBalanceResponse.of(3, 40));

            ShopGiftSendResponse response = service.send(SENDER, request("다른 메시지"), KEY);

            assertThat(response.giftId()).isEqualTo(501L);
            assertThat(response.itemId()).isEqualTo(ITEM_ID);
            assertThat(response.recipientUserId()).isEqualTo(RECIPIENT);
            assertThat(response.pinkSpent()).isEqualTo(PRICE);
            assertThat(response.balance()).isEqualTo(43);
            assertThat(response.pinkBalance()).isEqualTo(40);
            verifyNothingWritten();
            verifyNoInteractions(userQueryFacade, restrictionService, shopItemRepository);
        }

        @Test
        @DisplayName("처음 보는 키면 정상 처리하고 그 키를 선물에 남긴다")
        void firstTimeKey() {
            givenAllChecksPass();
            when(giftRepository.findBySenderIdAndIdempotencyKey(SENDER, KEY))
                    .thenReturn(Optional.empty());

            ShopGiftSendResponse response = service.send(SENDER, request(null), KEY);

            assertThat(response.giftId()).isEqualTo(501L);
            verify(diamondService).spendPinkForGift(SENDER, PRICE, ITEM_ID, "별빛 날개");
        }

        @Test
        @DisplayName("키가 없으면 저장된 선물을 찾지 않는다")
        void noKeySkipsLookup() {
            givenAllChecksPass();

            service.send(SENDER, request(null), null);

            verify(giftRepository, never()).findBySenderIdAndIdempotencyKey(anyString(), any());
        }
    }
}
