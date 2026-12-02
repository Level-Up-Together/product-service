package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRevokeReason;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import java.time.LocalDateTime;

/**
 * LUT-887: 어드민 선물 내역 한 건. 환불로 회수된 선물이면 그 결제 건의 {@code platform}·{@code store_transaction_id}·{@code
 * refunded_at} 이 채워진다(아니면 null).
 */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftAdminResponse(
        Long giftId,
        String senderId,
        String senderNickname,
        String recipientId,
        String recipientNickname,
        Long itemId,
        String itemName,
        Integer pricePink,
        String message,
        ShopGiftStatus status,
        LocalDateTime createdAt,
        LocalDateTime openedAt,
        LocalDateTime revokedAt,
        ShopGiftRevokeReason revokeReason,
        Long revokedPurchaseId,
        String platform,
        String storeTransactionId,
        LocalDateTime refundedAt) {

    public static ShopGiftAdminResponse of(
            ShopGift gift,
            String senderNickname,
            String recipientNickname,
            String itemName,
            DiamondBundlePurchase revokedPurchase) {
        return new ShopGiftAdminResponse(
                gift.getId(),
                gift.getSenderId(),
                senderNickname,
                gift.getRecipientId(),
                recipientNickname,
                gift.getShopItemId(),
                itemName,
                gift.getPricePink(),
                gift.getMessage(),
                gift.getStatus(),
                gift.getCreatedAt(),
                gift.getOpenedAt(),
                gift.getRevokedAt(),
                gift.getRevokeReason(),
                gift.getRevokedPurchaseId(),
                revokedPurchase == null ? null : revokedPurchase.getPlatform(),
                revokedPurchase == null ? null : revokedPurchase.getStoreTransactionId(),
                revokedPurchase == null ? null : revokedPurchase.getRefundedAt());
    }
}
