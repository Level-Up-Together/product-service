package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

/**
 * 색 목록의 종류. 어드민이 종류마다 고를 수 있는 색을 순서대로 등록한다. 지금 쓰는 것은 피부색 하나다 — 나머지는 값만 잡아 둔 것이고 목록을 저장하려 하면 거절한다.
 * 조회 응답에는 모든 종류가 키로 나간다(쓰지 않는 종류는 빈 배열).
 */
public enum AvatarPaletteType {
    /** 피부색 — {@code tint: SKIN} 인 그림(몸)에 입힌다 */
    SKIN(true),
    /** 머리카락 색 (아직 쓰지 않는다) */
    HAIR(false),
    /** 눈 색 (아직 쓰지 않는다) */
    EYE(false);

    private final boolean open;

    AvatarPaletteType(boolean open) {
        this.open = open;
    }

    /** 지금 색 목록을 저장할 수 있는 종류인가 */
    public boolean isOpen() {
        return open;
    }
}
