package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * LUT-887: 선물 보내기 결과.
 *
 * @param pinkSpent 이 선물로 차감한 핑크 다이아
 * @param balance 보낸 사람의 남은 다이아 합계(블루+핑크)
 */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftSendResponse(
        Long giftId,
        Long itemId,
        String recipientUserId,
        Integer pinkSpent,
        Integer balance,
        Integer blueBalance,
        Integer pinkBalance) {}
