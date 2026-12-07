package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestrictionLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionAction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionSource;
import java.time.LocalDateTime;

/** LUT-887: 선물 제한·해제 이력 한 건 */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftRestrictionLogResponse(
        Long id,
        String userId,
        ShopGiftRestrictionAction action,
        ShopGiftRestrictionSource source,
        String reason,
        Long adminId,
        LocalDateTime createdAt) {

    public static ShopGiftRestrictionLogResponse from(ShopGiftRestrictionLog log) {
        return new ShopGiftRestrictionLogResponse(
                log.getId(),
                log.getUserId(),
                log.getAction(),
                log.getSource(),
                log.getReason(),
                log.getAdminId(),
                log.getCreatedAt());
    }
}
