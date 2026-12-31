package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPartLayer;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;

/** 입을 수 있는 부위의 그림 한 장 — 화면이 입어 보는 모습을 직접 포갤 때 쓴다. {@code tint} 키는 늘 싣는다 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarWearableLayerResponse(
        AvatarGender gender,
        AvatarDirection direction,
        AvatarLayerPosition layerPosition,
        int zOrder,
        String imageUrl,
        AvatarLayerTint tint) {

    public static AvatarWearableLayerResponse from(AvatarPartLayer layer) {
        AvatarLayerPosition position = layer.getLayerPosition();
        return new AvatarWearableLayerResponse(
                layer.getGender(),
                layer.getDirection(),
                position,
                position.zOrder(),
                layer.getImageUrl(),
                position.tint());
    }
}
