package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** LUT-887: 운영자 수동 제한 요청 — 사유 필수. 운영자 ID 는 {@code X-Admin-Id} 헤더(아이템 지급 내부 API 와 같은 방식) */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftRestrictRequest(
        @NotBlank(message = "user_id is required") String userId,
        @NotBlank(message = "reason is required")
                @Size(max = 255, message = "reason must be 255 characters or fewer")
                String reason) {}
