package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

/** 묶음이 판매 중이 되려면 갖춰야 하는 항목 — 모자란 것이 응답 {@code value.missing} 에 이름으로 나간다 */
public enum AvatarBundleSaleRequirement {
    NAME_KO,
    NAME_EN,
    /** 묶음 가격 1 이상 */
    PRICE,
    /** 든 부위 2개 이상 */
    PARTS,
    /** 든 부위가 모두 판매 중(다이아 구매 부위) — 아닌 부위가 {@code value.part_ids} 에 나간다 */
    PARTS_ON_SALE
}
