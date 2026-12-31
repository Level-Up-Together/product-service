package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

/**
 * 판매 중이 되려면 갖춰야 하는 항목. 모자란 항목이 있으면 400 {@code 121112} 이고 응답 {@code value.missing} 에 이 이름들이 실린다 —
 * 어드민 화면이 이 값으로 무엇을 채워야 하는지 보여 준다.
 */
public enum AvatarSaleRequirement {
    /** 한국어 이름 */
    NAME_KO,
    /** 영어 이름 */
    NAME_EN,
    /** 남 · 정면 그림 (남 또는 공용) */
    LAYER_MALE_FRONT,
    /** 남 · 옆모습 그림 (남 또는 공용) */
    LAYER_MALE_SIDE,
    /** 녀 · 정면 그림 (녀 또는 공용) */
    LAYER_FEMALE_FRONT,
    /** 녀 · 옆모습 그림 (녀 또는 공용) */
    LAYER_FEMALE_SIDE,
    /** 다이아 구매 아이템의 가격 (1 이상) */
    PRICE,
    /** 레벨 획득 아이템의 획득 레벨 */
    ACQUIRE_LEVEL
}
