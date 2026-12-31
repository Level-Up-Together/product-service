package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

/**
 * 그림에 입히는 색의 종류. 응답의 {@code layers[].tint} 로 나간다 — 색을 입히지 않는 자리는 null 이다. 요청에서는 받지 않는다(자리에서 서버가
 * 정한다).
 */
public enum AvatarLayerTint {
    /** 피부색을 입힌다 */
    SKIN
}
