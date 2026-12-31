package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;

/** 색 목록의 색 하나(어드민 응답). {@code in_use_count} = 그 색을 쓰는 유저 수 — 0 이 아니면 지울 수 없다. */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPaletteColorResponse(Long id, String color, int sortOrder, long inUseCount) {

    public static AvatarPaletteColorResponse of(AvatarPalette palette, long inUseCount) {
        return new AvatarPaletteColorResponse(
                palette.getId(), palette.getColor(), palette.getSortOrder(), inUseCount);
    }
}
