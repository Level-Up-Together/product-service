package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums;

/** LUT-887: 선물 상태 */
public enum ShopGiftStatus {
    /** 전달됨 — 받는 사람 인벤토리에 아이템이 들어갔다 */
    DELIVERED,
    /** 회수됨 — 선물에 쓴 핑크 다이아의 원 결제가 환불되어 아이템을 회수했다 */
    REVOKED
}
