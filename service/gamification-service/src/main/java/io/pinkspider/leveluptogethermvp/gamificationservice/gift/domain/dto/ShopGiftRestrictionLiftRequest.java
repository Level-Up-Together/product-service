package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** LUT-887: 운영자 제한 해제 요청 — 사유 필수 */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftRestrictionLiftRequest(
        @NotBlank(message = "reason is required")
                @Size(max = 255, message = "reason must be 255 characters or fewer")
                String reason) {}
