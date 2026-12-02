package io.pinkspider.leveluptogethermvp.towerservice.domain.enums;

/**
 * LUT-879: NPC 산책 범위 — RADIUS = 집 위치(NPC 자리)에서 {@code radius}(배경 원본 px) 안(기본), MASK = 칠한 영역
 * 마스크({@code mask_url}) 안.
 */
public enum TowerNpcWalkRangeType {
    RADIUS,
    MASK
}
