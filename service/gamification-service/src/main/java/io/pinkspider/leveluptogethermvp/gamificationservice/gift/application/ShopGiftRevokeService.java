package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import io.pinkspider.global.event.ItemEquippedEvent;
import io.pinkspider.global.event.ShopGiftRevokedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRevokeResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.UserItemRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-887: 결제 건 환불에 따른 선물 회수.
 *
 * <p>환불된 결제 건의 핑크 다이아가 쓰인 선물({@code shop_gift_funding}) 가운데 아직 전달 상태인 것을 모두 회수한다 — 받는 사람 인벤토리에서
 * 아이템을 지우고(장착 중이었으면 해제 이벤트로 홈·시즌 캐시와 탑 아바타를 갱신, 관리자 회수 {@code ItemGrantAdminService.revokeItem} 과
 * 같은 방식), 선물을 {@code REVOKED} 로 남기고, 받는 사람에게 {@code GIFT_REVOKED} 알림을 보낸다. 받는 사람에게 그 밖의 불이익은 없고 보낸
 * 사람의 다이아도 건드리지 않는다. 그 뒤 보낸 사람의 선물 관련 환불 건수를 다시 세어 기준 이상이면 선물을 제한한다.
 *
 * <p>호출하는 쪽({@code DiamondRefundService})의 트랜잭션 안에서 돈다 — 환불 표시·회수·제한이 한 번에 커밋된다. 알림은 커밋 뒤에 나간다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ShopGiftRevokeService {

    private final ShopGiftRepository giftRepository;
    private final UserItemRepository userItemRepository;
    private final ShopItemRepository shopItemRepository;
    private final ShopGiftRestrictionService restrictionService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(transactionManager = "gamificationTransactionManager")
    public ShopGiftRevokeResult revokeForRefundedPurchase(Long purchaseId) {
        List<ShopGift> funded = giftRepository.findFundedByPurchase(purchaseId);
        if (funded.isEmpty()) {
            return ShopGiftRevokeResult.none();
        }
        Map<Long, ShopItem> items =
                shopItemRepository
                        .findAllById(
                                funded.stream()
                                        .map(ShopGift::getShopItemId)
                                        .collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(ShopItem::getId, Function.identity()));

        LocalDateTime now = LocalDateTime.now();
        List<Long> revokedGiftIds = new ArrayList<>();
        Set<String> senderIds = new LinkedHashSet<>();
        for (ShopGift gift : funded) {
            senderIds.add(gift.getSenderId());
            if (!gift.isDelivered()) {
                continue; // 다른 결제 건 환불로 이미 회수된 선물
            }
            removeFromInventory(gift);
            gift.revokeByRefund(purchaseId, now);
            revokedGiftIds.add(gift.getId());
            publishRevoked(gift, items.get(gift.getShopItemId()));
            log.info(
                    "선물 회수(환불): giftId={}, purchaseId={}, senderId={}, recipientId={},"
                            + " shopItemId={}",
                    gift.getId(),
                    purchaseId,
                    gift.getSenderId(),
                    gift.getRecipientId(),
                    gift.getShopItemId());
        }

        List<String> restrictedUserIds = new ArrayList<>();
        for (String senderId : senderIds) {
            if (restrictionService.restrictIfRefundLimitReached(senderId)) {
                restrictedUserIds.add(senderId);
            }
        }
        return new ShopGiftRevokeResult(revokedGiftIds, restrictedUserIds);
    }

    private void removeFromInventory(ShopGift gift) {
        userItemRepository
                .findByUserIdAndShopItemId(gift.getRecipientId(), gift.getShopItemId())
                .ifPresent(
                        userItem -> {
                            boolean wasEquipped = Boolean.TRUE.equals(userItem.getIsEquipped());
                            userItemRepository.delete(userItem);
                            if (wasEquipped) {
                                eventPublisher.publishEvent(
                                        new ItemEquippedEvent(
                                                gift.getRecipientId(),
                                                gift.getShopItemId(),
                                                false));
                            }
                        });
    }

    private void publishRevoked(ShopGift gift, ShopItem item) {
        eventPublisher.publishEvent(
                new ShopGiftRevokedEvent(
                        gift.getRecipientId(),
                        gift.getId(),
                        gift.getShopItemId(),
                        item == null ? null : item.getName(),
                        item == null ? null : item.getNameEn(),
                        item == null ? null : item.getNameAr(),
                        item == null ? null : item.getNameJa(),
                        item == null ? null : item.getNameZh()));
    }
}
