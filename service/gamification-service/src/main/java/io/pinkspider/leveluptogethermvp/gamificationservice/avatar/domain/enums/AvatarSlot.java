package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 아바타 부위. 어드민이 등록할 수 있는 것은 "열린" 부위뿐이다 — 나머지는 자리만 잡아 둔 값이고 등록하면 거절한다. 부위마다 그림을 둘 수 있는 자리({@link
 * AvatarLayerPosition})가 정해져 있다.
 *
 * <p>선언 순서가 어드민 목록의 정렬 순서다({@code AvatarPartRepository.SLOT_ORDER} 가 이 순서를 그대로 옮긴다 — 값을 더하면 그 상수도
 * 함께 고친다).
 */
public enum AvatarSlot {
    /** 몸 — 피부색을 입히는 몸과, 그 위에 얹는 얼굴 생김새·속옷 */
    BODY(true, AvatarLayerPosition.BODY, AvatarLayerPosition.BODY_DETAIL),
    /** 머리카락 — 뒷머리와 앞머리 */
    HAIR(true, AvatarLayerPosition.HAIR_BACK, AvatarLayerPosition.HAIR_FRONT),
    /** 상의 */
    TOP(true, AvatarLayerPosition.TOP),
    /** 하의 */
    BOTTOM(true, AvatarLayerPosition.BOTTOM),
    /** 신발 — 바지에 덮이는 신발과 바지를 덮는 부츠 */
    SHOES(true, AvatarLayerPosition.SHOES, AvatarLayerPosition.SHOES_OVER),
    /** 모자 */
    HAT(true, AvatarLayerPosition.HAT),

    // ---- 아래는 자리만 잡아 둔 부위(등록 불가) ----
    /** 한 벌 옷 */
    FULL_BODY(false, AvatarLayerPosition.BOTTOM, AvatarLayerPosition.TOP),
    /** 양말 */
    SOCKS(false, AvatarLayerPosition.SOCKS),
    /** 장갑 */
    GLOVES(false, AvatarLayerPosition.GLOVES),
    /** 귀걸이 */
    EARRINGS(false, AvatarLayerPosition.EARRINGS),
    /** 목걸이 */
    NECKLACE(false, AvatarLayerPosition.NECKLACE),
    /** 반지 */
    RING(false, AvatarLayerPosition.RING),
    /** 등 장식 */
    BACK(false, AvatarLayerPosition.BACK_BEHIND),
    /** 겉옷 */
    OUTER(false, AvatarLayerPosition.OUTER),
    /** 손에 든 것 */
    HAND(false, AvatarLayerPosition.HAND),
    /** 안경 */
    GLASSES(false, AvatarLayerPosition.GLASSES);

    private final boolean open;
    private final Set<AvatarLayerPosition> allowedPositions;

    AvatarSlot(boolean open, AvatarLayerPosition... allowedPositions) {
        this.open = open;
        this.allowedPositions =
                Collections.unmodifiableSet(EnumSet.copyOf(Arrays.asList(allowedPositions)));
    }

    /** 어드민이 지금 등록할 수 있는 부위인가 */
    public boolean isOpen() {
        return open;
    }

    /** 이 부위의 그림을 둘 수 있는 자리 (뒤 → 앞 순) */
    public Set<AvatarLayerPosition> allowedPositions() {
        return allowedPositions;
    }

    public boolean allows(AvatarLayerPosition position) {
        return allowedPositions.contains(position);
    }
}
