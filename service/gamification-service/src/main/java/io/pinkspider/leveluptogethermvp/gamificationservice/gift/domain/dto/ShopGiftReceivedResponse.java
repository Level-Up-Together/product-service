package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.enums.ShopItemType;
import java.time.LocalDateTime;

/**
 * LUT-887: 받은 선물(아직 열지 않은 것) 한 건. 아이템 이름은 4개 언어를 그대로 내려 화면이 고른다(상점 응답과 같은 방식). 아이템이 그사이 지워졌으면 아이템
 * 필드는 null. LUT-905: {@code sender_country_code} = 보낸 사람 닉네임 옆 국기(국기 표시를 켠 유저만, 아니면 null).
 */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftReceivedResponse(
        Long giftId,
        String senderUserId,
        String senderNickname,
        Long itemId,
        String itemName,
        String itemNameEn,
        String itemNameJa,
        String itemNameZh,
        String itemNameAr,
        String itemImageUrl,
        ShopItemType itemType,
        TitleRarity itemRarity,
        String message,
        LocalDateTime createdAt,
        String senderCountryCode) {

    /** LUT-905 이전 모양 — 보낸 사람 국가 없음(null) */
    public ShopGiftReceivedResponse(
            Long giftId,
            String senderUserId,
            String senderNickname,
            Long itemId,
            String itemName,
            String itemNameEn,
            String itemNameJa,
            String itemNameZh,
            String itemNameAr,
            String itemImageUrl,
            ShopItemType itemType,
            TitleRarity itemRarity,
            String message,
            LocalDateTime createdAt) {
        this(
                giftId,
                senderUserId,
                senderNickname,
                itemId,
                itemName,
                itemNameEn,
                itemNameJa,
                itemNameZh,
                itemNameAr,
                itemImageUrl,
                itemType,
                itemRarity,
                message,
                createdAt,
                null);
    }

    /** LUT-905: {@code senderCountryCode} = 보낸 사람 공개 국가(국기 표시를 켠 경우에만, 아니면 null) */
    public static ShopGiftReceivedResponse of(
            ShopGift gift, String senderNickname, String senderCountryCode, ShopItem item) {
        return new ShopGiftReceivedResponse(
                gift.getId(),
                gift.getSenderId(),
                senderNickname,
                gift.getShopItemId(),
                item == null ? null : item.getName(),
                item == null ? null : item.getNameEn(),
                item == null ? null : item.getNameJa(),
                item == null ? null : item.getNameZh(),
                item == null ? null : item.getNameAr(),
                item == null ? null : item.getImageUrl(),
                item == null ? null : item.getItemType(),
                item == null ? null : item.getRarity(),
                gift.getMessage(),
                gift.getCreatedAt(),
                senderCountryCode);
    }
}
