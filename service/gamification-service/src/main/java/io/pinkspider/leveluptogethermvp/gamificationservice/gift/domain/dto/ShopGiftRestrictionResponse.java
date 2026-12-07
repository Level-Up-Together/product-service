package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestriction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionSource;
import java.time.LocalDateTime;

/**
 * LUT-887: 선물 제한 한 건(유저의 지금 상태).
 *
 * @param refundCount 선물 관련 환불 건수 — 그 유저의 선물에 쓰인 결제 건 중 환불된 것(중복 없이)
 */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftRestrictionResponse(
        String userId,
        String nickname,
        boolean active,
        ShopGiftRestrictionSource source,
        String reason,
        Long adminId,
        LocalDateTime restrictedAt,
        LocalDateTime liftedAt,
        long refundCount) {

    public static ShopGiftRestrictionResponse of(
            ShopGiftRestriction restriction, String nickname, long refundCount) {
        return new ShopGiftRestrictionResponse(
                restriction.getUserId(),
                nickname,
                restriction.isActive(),
                restriction.getSource(),
                restriction.getReason(),
                restriction.getAdminId(),
                restriction.getRestrictedAt(),
                restriction.getLiftedAt(),
                refundCount);
    }
}
