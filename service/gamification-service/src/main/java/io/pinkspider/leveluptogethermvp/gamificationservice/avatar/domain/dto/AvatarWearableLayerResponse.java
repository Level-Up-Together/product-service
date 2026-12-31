package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPartLayer;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;

/**
 * 입을 수 있는 부위의 그림 한 장 — 화면이 입어 보는 모습을 직접 포갤 때 쓴다. {@code tint}·{@code content_bounds} 키는 늘 싣는다(값이
 * null 이어도). {@code content_bounds} 는 그 그림에서 보이는 픽셀의 범위이고, 재지 못한 그림은 null 이다(화면은 캔버스 전체로 본다).
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarWearableLayerResponse(
        AvatarGender gender,
        AvatarDirection direction,
        AvatarLayerPosition layerPosition,
        int zOrder,
        String imageUrl,
        AvatarLayerTint tint,
        AvatarContentBounds contentBounds) {

    /** 보이는 범위를 모르는 그림 */
    public AvatarWearableLayerResponse(
            AvatarGender gender,
            AvatarDirection direction,
            AvatarLayerPosition layerPosition,
            int zOrder,
            String imageUrl,
            AvatarLayerTint tint) {
        this(gender, direction, layerPosition, zOrder, imageUrl, tint, null);
    }

    public static AvatarWearableLayerResponse from(AvatarPartLayer layer) {
        AvatarLayerPosition position = layer.getLayerPosition();
        return new AvatarWearableLayerResponse(
                layer.getGender(),
                layer.getDirection(),
                position,
                position.zOrder(),
                layer.getImageUrl(),
                position.tint(),
                AvatarContentBounds.of(layer));
    }
}
