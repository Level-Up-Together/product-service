package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;

/**
 * 그릴 그림 한 장. {@code z_order} 가 작은 것부터 그린다(뒤 → 앞, 같으면 {@code part_id} 가 작은 것부터). {@code tint} 가
 * {@code "SKIN"} 이면 유저의 피부색을 입히는 그림이고 아니면 null. {@code content_bounds} 는 그 그림에서 보이는 픽셀의 범위이고 재지 못한
 * 그림은 null 이다 — <b>두 키 모두 늘 싣는다</b>.
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarRenderLayerResponse(
        Long partId,
        AvatarSlot slot,
        AvatarLayerPosition layerPosition,
        int zOrder,
        String imageUrl,
        AvatarLayerTint tint,
        AvatarContentBounds contentBounds) {

    /** 보이는 범위를 모르는 그림 */
    public AvatarRenderLayerResponse(
            Long partId,
            AvatarSlot slot,
            AvatarLayerPosition layerPosition,
            int zOrder,
            String imageUrl,
            AvatarLayerTint tint) {
        this(partId, slot, layerPosition, zOrder, imageUrl, tint, null);
    }
}
