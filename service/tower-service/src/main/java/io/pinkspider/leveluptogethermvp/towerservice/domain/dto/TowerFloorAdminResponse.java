package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerFloor;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerFloorPixelArt;
import java.time.LocalDateTime;
import java.util.List;

/** LUT-629: 어드민 층 응답 */
@JsonNaming(SnakeCaseStrategy.class)
public record TowerFloorAdminResponse(
        Long id,
        Integer floorNumber,
        String name,
        String nameEn,
        String nameJa,
        String nameZh,
        String nameAr,
        Integer entryLevel,
        Boolean guestAllowed,
        String backgroundImageUrl,
        String floorMaskUrl,
        Integer entryPointX,
        Integer entryPointY,
        String bgmUrl,
        Integer instanceCapacity,
        Boolean isPublic,
        LocalDateTime createdAt,
        LocalDateTime modifiedAt,
        String occlusionMaskUrl,
        List<TowerFloorLightDto> lights,
        List<TowerFloorEffectLayerDto> effectLayers,
        TowerPixelArtAdminDto pixelArt,
        /** LUT-835: 계단 영역 마스크 (없으면 null) */
        String stairsMaskUrl) {

    public static TowerFloorAdminResponse from(TowerFloor f) {
        return from(f, null);
    }

    /** LUT-727: 픽셀아트 상태(행이 없으면 null) */
    public static TowerFloorAdminResponse from(TowerFloor f, TowerFloorPixelArt pixelArt) {
        return new TowerFloorAdminResponse(
                f.getId(),
                f.getFloorNumber(),
                f.getName(),
                f.getNameEn(),
                f.getNameJa(),
                f.getNameZh(),
                f.getNameAr(),
                f.getEntryLevel(),
                f.isGuestAllowed(),
                f.getBackgroundImageUrl(),
                f.getFloorMaskUrl(),
                f.getEntryPointX(),
                f.getEntryPointY(),
                f.getBgmUrl(),
                f.getInstanceCapacity(),
                f.isPublicFloor(),
                f.getCreatedAt(),
                f.getModifiedAt(),
                f.getOcclusionMaskUrl(),
                f.getLights().stream().map(TowerFloorLightDto::from).toList(),
                f.getEffectLayers().stream().map(TowerFloorEffectLayerDto::from).toList(),
                TowerPixelArtAdminDto.from(pixelArt, f.getBackgroundImageUrl()),
                f.getStairsMaskUrl());
    }
}
