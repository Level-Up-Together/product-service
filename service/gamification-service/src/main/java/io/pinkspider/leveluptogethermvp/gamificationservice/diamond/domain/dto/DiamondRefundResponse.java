package io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/**
 * LUT-887: 다이아 결제 건 환불 처리 결과.
 *
 * @param alreadyRefunded 이미 환불 처리된 건이라 아무것도 하지 않았는가(멱등)
 * @param revokedGiftIds 이번에 회수한 선물 ID
 * @param restrictedUserIds 이번에 새로 선물 제한이 걸린 유저 ID
 */
@JsonNaming(SnakeCaseStrategy.class)
public record DiamondRefundResponse(
        Long purchaseId,
        boolean alreadyRefunded,
        List<Long> revokedGiftIds,
        List<String> restrictedUserIds) {

    public static DiamondRefundResponse alreadyRefunded(Long purchaseId) {
        return new DiamondRefundResponse(purchaseId, true, List.of(), List.of());
    }
}
