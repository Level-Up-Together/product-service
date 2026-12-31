package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

/**
 * 아바타 그림이 겹치는 자리. 선언 순서가 뒤 → 앞이고, 겹치는 순서는 {@link #zOrder()}(작을수록 뒤)다. 화면은 이 숫자로 정렬해 그린다.
 *
 * <p>숫자는 10 단위로 띄워 둔다 — 나중에 사이에 자리를 끼워 넣을 수 있게. 이미 등록된 그림은 자리 이름으로 저장되므로 숫자를 바꿔도 DB 를 고칠 필요가 없다.
 */
public enum AvatarLayerPosition {
    /** 등 장식 뒤쪽 */
    BACK_BEHIND(10, null),
    /** 뒷머리 */
    HAIR_BACK(20, null),
    /** 몸 — 피부색을 입히는 자리 */
    BODY(30, AvatarLayerTint.SKIN),
    /** 몸 위에 얹는 얼굴 생김새·속옷 — 피부색을 입히지 않는다 */
    BODY_DETAIL(40, null),
    /** 양말 */
    SOCKS(50, null),
    /** 바지에 덮이는 신발 */
    SHOES(60, null),
    /** 하의 */
    BOTTOM(70, null),
    /** 바지를 덮는 부츠 */
    SHOES_OVER(80, null),
    /** 상의 */
    TOP(90, null),
    /** 겉옷 */
    OUTER(100, null),
    /** 목걸이 */
    NECKLACE(110, null),
    /** 장갑 */
    GLOVES(120, null),
    /** 반지 */
    RING(130, null),
    /** 귀걸이 */
    EARRINGS(140, null),
    /** 안경 */
    GLASSES(150, null),
    /** 앞머리 */
    HAIR_FRONT(160, null),
    /** 모자 */
    HAT(170, null),
    /** 손에 든 것 */
    HAND(180, null);

    private final int zOrder;
    private final AvatarLayerTint tint;

    AvatarLayerPosition(int zOrder, AvatarLayerTint tint) {
        this.zOrder = zOrder;
        this.tint = tint;
    }

    /** 겹치는 순서 — 작을수록 뒤에 그린다 */
    public int zOrder() {
        return zOrder;
    }

    /** 이 자리의 그림에 입히는 색. 색을 입히지 않는 자리는 null */
    public AvatarLayerTint tint() {
        return tint;
    }

    /** 피부색을 입히는 자리인가 */
    public boolean isSkinTinted() {
        return tint == AvatarLayerTint.SKIN;
    }
}
