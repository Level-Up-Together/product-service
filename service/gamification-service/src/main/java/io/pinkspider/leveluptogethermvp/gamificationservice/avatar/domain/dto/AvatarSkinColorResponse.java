package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;

/** 색 하나(유저 응답) — {@code {"id": 3, "color": "#e8b796"}} */
public record AvatarSkinColorResponse(Long id, String color) {

    public static AvatarSkinColorResponse from(AvatarPalette palette) {
        return new AvatarSkinColorResponse(palette.getId(), palette.getColor());
    }
}
