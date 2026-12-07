package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.event.ItemEquippedEvent;
import io.pinkspider.global.event.ShopGiftRevokedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRevokeResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRevokeReason;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.UserItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.enums.ShopItemType;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.UserItemRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

/** LUT-887: 결제 건 환불 → 그 핑크가 쓰인 선물 회수·장착 해제·알림 이벤트·보낸 사람 제한 판정. */
@ExtendWith(MockitoExtension.class)
class ShopGiftRevokeServiceTest {

    private static final Long PURCHASE_ID = 11L;
    private static final String SENDER = "sender-1";
    private static final String RECIPIENT = "recipient-1";
    private static final Long ITEM_ID = 7L;

    @Mock private ShopGiftRepository giftRepository;
    @Mock private UserItemRepository userItemRepository;
    @Mock private ShopItemRepository shopItemRepository;
    @Mock private ShopGiftRestrictionService restrictionService;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private ShopGiftRevokeService service;

    private static ShopItem item() {
        ShopItem item =
                ShopItem.builder()
                        .name("별빛 날개")
                        .nameEn("Starlight Wings")
                        .nameAr("أجنحة")
                        .nameJa("星の翼")
                        .nameZh("星の翼")
                        .itemType(ShopItemType.BASIC)
                        .rarity(TitleRarity.RARE)
                        .price(30)
                        .isActive(true)
                        .build();
        setId(item, ITEM_ID);
        return item;
    }

    private static ShopGift gift(Long id, String senderId, String recipientId) {
        ShopGift gift = ShopGift.deliver(senderId, recipientId, ITEM_ID, 30, null, null);
        setId(gift, id);
        return gift;
    }

    private static UserItem userItem(String userId, boolean equipped) {
        return UserItem.builder().userId(userId).shopItem(item()).isEquipped(equipped).build();
    }

    @Test
    @DisplayName("그 결제의 핑크가 쓰인 선물이 없으면 아무것도 하지 않는다")
    void noFundedGifts() {
        when(giftRepository.findFundedByPurchase(PURCHASE_ID)).thenReturn(List.of());

        ShopGiftRevokeResult result = service.revokeForRefundedPurchase(PURCHASE_ID);

        assertThat(result.revokedGiftIds()).isEmpty();
        assertThat(result.restrictedUserIds()).isEmpty();
        verifyNoInteractions(userItemRepository, restrictionService, eventPublisher);
    }

    @Test
    @DisplayName("전달된 선물을 회수한다 — 인벤토리에서 지우고, REVOKED 로 남기고, 받는 사람에게 알림 이벤트")
    void revokesDeliveredGift() {
        ShopGift gift = gift(501L, SENDER, RECIPIENT);
        UserItem owned = userItem(RECIPIENT, false);
        when(giftRepository.findFundedByPurchase(PURCHASE_ID)).thenReturn(List.of(gift));
        when(shopItemRepository.findAllById(any())).thenReturn(List.of(item()));
        when(userItemRepository.findByUserIdAndShopItemId(RECIPIENT, ITEM_ID))
                .thenReturn(Optional.of(owned));
        when(restrictionService.restrictIfRefundLimitReached(SENDER)).thenReturn(false);

        ShopGiftRevokeResult result = service.revokeForRefundedPurchase(PURCHASE_ID);

        assertThat(result.revokedGiftIds()).containsExactly(501L);
        assertThat(result.restrictedUserIds()).isEmpty();
        verify(userItemRepository).delete(owned);
        assertThat(gift.getStatus()).isEqualTo(ShopGiftStatus.REVOKED);
        assertThat(gift.getRevokeReason()).isEqualTo(ShopGiftRevokeReason.REFUND);
        assertThat(gift.getRevokedPurchaseId()).isEqualTo(PURCHASE_ID);
        assertThat(gift.getRevokedAt()).isNotNull();

        // 장착 중이 아니었으므로 해제 이벤트는 없고 회수 알림 이벤트만
        ArgumentCaptor<Object> events = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(events.capture());
        ShopGiftRevokedEvent event = (ShopGiftRevokedEvent) events.getValue();
        assertThat(event.userId()).isEqualTo(RECIPIENT);
        assertThat(event.giftId()).isEqualTo(501L);
        assertThat(event.shopItemId()).isEqualTo(ITEM_ID);
        assertThat(event.itemName()).isEqualTo("별빛 날개");
        assertThat(event.itemNameEn()).isEqualTo("Starlight Wings");
        assertThat(event.itemNameAr()).isEqualTo("أجنحة");
        assertThat(event.itemNameJa()).isEqualTo("星の翼");
    }

    @Test
    @DisplayName("장착 중이던 아이템이면 해제 이벤트도 낸다 (홈·시즌 캐시와 탑 아바타 갱신)")
    void unequipsWhenEquipped() {
        ShopGift gift = gift(501L, SENDER, RECIPIENT);
        when(giftRepository.findFundedByPurchase(PURCHASE_ID)).thenReturn(List.of(gift));
        when(shopItemRepository.findAllById(any())).thenReturn(List.of(item()));
        when(userItemRepository.findByUserIdAndShopItemId(RECIPIENT, ITEM_ID))
                .thenReturn(Optional.of(userItem(RECIPIENT, true)));

        service.revokeForRefundedPurchase(PURCHASE_ID);

        ArgumentCaptor<Object> events = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, times(2)).publishEvent(events.capture());
        ItemEquippedEvent unequipped = (ItemEquippedEvent) events.getAllValues().get(0);
        assertThat(unequipped.userId()).isEqualTo(RECIPIENT);
        assertThat(unequipped.shopItemId()).isEqualTo(ITEM_ID);
        assertThat(unequipped.equipped()).isFalse();
        assertThat(events.getAllValues().get(1)).isInstanceOf(ShopGiftRevokedEvent.class);
    }

    @Test
    @DisplayName("받는 사람 인벤토리에 이미 없어도 선물은 회수로 남기고 알림을 보낸다 — 아이템이 지워졌으면 이름은 null")
    void itemAlreadyGone() {
        ShopGift gift = gift(501L, SENDER, RECIPIENT);
        when(giftRepository.findFundedByPurchase(PURCHASE_ID)).thenReturn(List.of(gift));
        when(shopItemRepository.findAllById(any())).thenReturn(List.of());
        when(userItemRepository.findByUserIdAndShopItemId(RECIPIENT, ITEM_ID))
                .thenReturn(Optional.empty());

        ShopGiftRevokeResult result = service.revokeForRefundedPurchase(PURCHASE_ID);

        assertThat(result.revokedGiftIds()).containsExactly(501L);
        verify(userItemRepository, never()).delete(any(UserItem.class));
        ArgumentCaptor<Object> events = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(events.capture());
        ShopGiftRevokedEvent event = (ShopGiftRevokedEvent) events.getValue();
        assertThat(event.itemName()).isNull();
        assertThat(event.itemNameEn()).isNull();
    }

    @Test
    @DisplayName("이미 회수된 선물은 건너뛰되(처음 기록 유지) 보낸 사람 제한 판정은 한다 — 2건째 환불이면 제한")
    void skipsAlreadyRevokedButEvaluatesRestriction() {
        ShopGift revoked = gift(501L, SENDER, RECIPIENT);
        LocalDateTime firstRevokedAt = LocalDateTime.of(2026, 12, 1, 0, 0);
        revoked.revokeByRefund(10L, firstRevokedAt);
        ShopGift delivered = gift(502L, SENDER, "recipient-2");
        when(giftRepository.findFundedByPurchase(PURCHASE_ID))
                .thenReturn(List.of(revoked, delivered));
        when(shopItemRepository.findAllById(any())).thenReturn(List.of(item()));
        when(userItemRepository.findByUserIdAndShopItemId("recipient-2", ITEM_ID))
                .thenReturn(Optional.of(userItem("recipient-2", false)));
        when(restrictionService.restrictIfRefundLimitReached(SENDER)).thenReturn(true);

        ShopGiftRevokeResult result = service.revokeForRefundedPurchase(PURCHASE_ID);

        assertThat(result.revokedGiftIds()).containsExactly(502L);
        assertThat(result.restrictedUserIds()).containsExactly(SENDER);
        // 먼저 회수된 선물의 기록은 바뀌지 않는다
        assertThat(revoked.getRevokedPurchaseId()).isEqualTo(10L);
        assertThat(revoked.getRevokedAt()).isEqualTo(firstRevokedAt);
        verify(userItemRepository, never()).findByUserIdAndShopItemId(RECIPIENT, ITEM_ID);
        // 보낸 사람은 한 명 — 제한 판정도 한 번
        verify(restrictionService, times(1)).restrictIfRefundLimitReached(SENDER);
    }

    @Test
    @DisplayName("전부 이미 회수된 선물뿐이어도 제한 판정은 한다 (선물 하나가 결제 두 건에 걸친 경우의 두 번째 환불)")
    void allAlreadyRevoked() {
        ShopGift revoked = gift(501L, SENDER, RECIPIENT);
        revoked.revokeByRefund(10L, LocalDateTime.of(2026, 12, 1, 0, 0));
        when(giftRepository.findFundedByPurchase(PURCHASE_ID)).thenReturn(List.of(revoked));
        when(shopItemRepository.findAllById(any())).thenReturn(List.of(item()));
        when(restrictionService.restrictIfRefundLimitReached(SENDER)).thenReturn(true);

        ShopGiftRevokeResult result = service.revokeForRefundedPurchase(PURCHASE_ID);

        assertThat(result.revokedGiftIds()).isEmpty();
        assertThat(result.restrictedUserIds()).containsExactly(SENDER);
        verifyNoInteractions(userItemRepository, eventPublisher);
    }
}
