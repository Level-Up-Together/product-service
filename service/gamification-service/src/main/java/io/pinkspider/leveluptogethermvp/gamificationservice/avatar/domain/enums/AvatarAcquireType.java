package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

/** 아바타 아이템을 얻는 방법 */
public enum AvatarAcquireType {
    /** 기본 제공 */
    DEFAULT,
    /** 레벨 획득 — 정해진 레벨이 되면 받는다 */
    LEVEL,
    /** 다이아 구매 */
    PURCHASE;

    /** 돈을 내지 않고 얻는가 (기본 제공·레벨 획득) */
    public boolean isFree() {
        return this != PURCHASE;
    }
}
