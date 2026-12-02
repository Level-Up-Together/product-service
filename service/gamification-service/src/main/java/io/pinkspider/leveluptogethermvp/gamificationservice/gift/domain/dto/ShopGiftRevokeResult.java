package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import java.util.List;

/**
 * LUT-887: 결제 건 환불로 일어난 선물 회수 결과(서비스 사이 전달용).
 *
 * @param revokedGiftIds 이번에 회수한 선물 ID
 * @param restrictedUserIds 이번에 새로 선물 제한이 걸린 보낸 사람 ID
 */
public record ShopGiftRevokeResult(List<Long> revokedGiftIds, List<String> restrictedUserIds) {

    public static ShopGiftRevokeResult none() {
        return new ShopGiftRevokeResult(List.of(), List.of());
    }
}
