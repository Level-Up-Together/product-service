package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 아바타 아이템의 그림 한 장(요청). {@code image_url} 은 그림 올리기 API({@code POST
 * /api/internal/avatar/parts/images})가 준 주소만 받는다. 응답에만 있는 값({@code id}·{@code z_order}·{@code
 * tint})은 보내도 무시한다.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPartLayerRequest(
        @NotNull AvatarGender gender,
        @NotNull AvatarDirection direction,
        @NotNull AvatarLayerPosition layerPosition,
        @NotBlank @Size(max = 500) String imageUrl) {}
