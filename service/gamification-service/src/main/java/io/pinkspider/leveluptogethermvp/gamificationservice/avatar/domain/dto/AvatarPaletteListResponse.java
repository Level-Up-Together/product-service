package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import java.util.List;
import java.util.Map;

/**
 * 색 목록(어드민 응답) — {@code {"palettes": {"SKIN": [...], "HAIR": [], "EYE": []}}}. <b>모든 종류가 키로
 * 나간다</b>(쓰지 않는 종류·빈 목록도 빈 배열로). 종류마다 색은 보이는 순서대로다. 조회와 저장의 응답이 같은 모양이다.
 */
public record AvatarPaletteListResponse(
        Map<AvatarPaletteType, List<AvatarPaletteColorResponse>> palettes) {}
