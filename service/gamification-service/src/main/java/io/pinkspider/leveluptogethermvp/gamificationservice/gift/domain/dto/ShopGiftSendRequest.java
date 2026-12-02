package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * LUT-887: 선물 보내기 요청.
 *
 * @param itemId 선물할 상점 아이템 ID
 * @param recipientUserId 받는 사람 유저 ID (수락된 친구)
 * @param message 한 줄 메시지 (선택, 40자) — 길이·금칙어는 서비스가 판정한다(121009·121008)
 */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftSendRequest(
        @NotNull(message = "item_id is required") Long itemId,
        @NotBlank(message = "recipient_user_id is required") String recipientUserId,
        String message) {}
