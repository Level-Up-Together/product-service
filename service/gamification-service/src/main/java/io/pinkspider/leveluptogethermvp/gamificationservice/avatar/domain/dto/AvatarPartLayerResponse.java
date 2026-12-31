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
 * 아바타 아이템의 그림 한 장(응답).
 *
 * <ul>
 *   <li>{@code z_order} — 겹치는 순서(작을수록 뒤). 화면은 이 값으로 정렬해 그린다.
 *   <li>{@code tint} — 그 자리가 피부색을 입히는 자리면 {@code "SKIN"}, 아니면 null. <b>키는 늘 싣는다</b>(화면이 키의 유무로 서버가
 *       이 값을 아는지 가를 수 있게 — NON_NULL 로 빼지 말 것).
 *   <li>{@code content_bounds} — 그 그림에서 보이는 픽셀의 범위({@code left·top·right·bottom}, 캔버스 좌표, 양끝 포함).
 *       서버가 저장할 때 그림을 읽어 채우고, 재지 못한 그림은 null 이다. <b>키는 늘 싣는다</b>. 요청에서는 받지 않는다.
 * </ul>
 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPartLayerResponse(
        Long id,
        AvatarGender gender,
        AvatarDirection direction,
        AvatarLayerPosition layerPosition,
        int zOrder,
        @JsonInclude(JsonInclude.Include.ALWAYS) AvatarLayerTint tint,
        String imageUrl,
        @JsonInclude(JsonInclude.Include.ALWAYS) AvatarContentBounds contentBounds) {

    /** 보이는 범위를 모르는 그림 */
    public AvatarPartLayerResponse(
            Long id,
            AvatarGender gender,
            AvatarDirection direction,
            AvatarLayerPosition layerPosition,
            int zOrder,
            AvatarLayerTint tint,
            String imageUrl) {
        this(id, gender, direction, layerPosition, zOrder, tint, imageUrl, null);
    }

    public static AvatarPartLayerResponse from(AvatarPartLayer layer) {
        AvatarLayerPosition position = layer.getLayerPosition();
        return new AvatarPartLayerResponse(
                layer.getId(),
                layer.getGender(),
                layer.getDirection(),
                position,
                position.zOrder(),
                position.tint(),
                layer.getImageUrl(),
                AvatarContentBounds.of(layer));
    }
}
