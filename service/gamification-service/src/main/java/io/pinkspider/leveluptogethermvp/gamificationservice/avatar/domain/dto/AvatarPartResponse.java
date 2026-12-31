package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/** 아바타 아이템(어드민 응답). {@code layers} 는 겹치는 순서({@code z_order}) → 방향 → 성별 → ID 순이다. */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPartResponse(
        Long id,
        AvatarSlot slot,
        String name,
        String nameEn,
        String nameAr,
        String nameJa,
        String nameZh,
        String description,
        String descriptionEn,
        String descriptionAr,
        String descriptionJa,
        String descriptionZh,
        AvatarAcquireType acquireType,
        Integer price,
        Integer requiredLevel,
        Integer acquireLevel,
        AvatarSaleStatus saleStatus,
        Integer sortOrder,
        List<AvatarPartLayerResponse> layers,
        LocalDateTime createdAt,
        LocalDateTime modifiedAt) {

    private static final Comparator<AvatarPartLayerResponse> LAYER_ORDER =
            Comparator.comparingInt(AvatarPartLayerResponse::zOrder)
                    .thenComparing(AvatarPartLayerResponse::direction)
                    .thenComparing(AvatarPartLayerResponse::gender)
                    .thenComparing(
                            AvatarPartLayerResponse::id, Comparator.nullsLast(Long::compareTo));

    public static AvatarPartResponse from(AvatarPart part) {
        return new AvatarPartResponse(
                part.getId(),
                part.getSlot(),
                part.getName(),
                part.getNameEn(),
                part.getNameAr(),
                part.getNameJa(),
                part.getNameZh(),
                part.getDescription(),
                part.getDescriptionEn(),
                part.getDescriptionAr(),
                part.getDescriptionJa(),
                part.getDescriptionZh(),
                part.getAcquireType(),
                part.getPrice(),
                part.getRequiredLevel(),
                part.getAcquireLevel(),
                part.getSaleStatus(),
                part.getSortOrder(),
                part.getLayers().stream()
                        .map(AvatarPartLayerResponse::from)
                        .sorted(LAYER_ORDER)
                        .toList(),
                part.getCreatedAt(),
                part.getModifiedAt());
    }
}
