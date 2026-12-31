package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

/**
 * 아바타 아이템의 판매 상태. 바꿀 수 있는 길은 {@code DRAFT → ON_SALE}, {@code ON_SALE ↔ ENDED} 뿐이다 — 한 번 판매한 아이템은 준비
 * 중으로 되돌릴 수 없다.
 */
public enum AvatarSaleStatus {
    /** 준비 중 — 등록하면 늘 여기서 시작한다 */
    DRAFT,
    /** 판매 중 */
    ON_SALE,
    /** 판매 끝 */
    ENDED;

    /** 이 상태에서 {@code next} 로 바꿀 수 있는가 (같은 상태는 여기서 다루지 않는다 — 호출하는 쪽이 그대로 성공시킨다) */
    public boolean canChangeTo(AvatarSaleStatus next) {
        return switch (this) {
            case DRAFT -> next == ON_SALE;
            case ON_SALE -> next == ENDED;
            case ENDED -> next == ON_SALE;
        };
    }

    /** 한 번이라도 판매한 적이 있는가 (판매 중·판매 끝) */
    public boolean everOnSale() {
        return this != DRAFT;
    }
}
