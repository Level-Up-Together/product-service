package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("아바타 enum 규칙")
class AvatarEnumsTest {

    @Test
    @DisplayName("겹치는 자리 — 선언 순서가 뒤 → 앞이고 순서 숫자는 10 단위로 띄워 둔다")
    void layerPositionOrder() {
        List<AvatarLayerPosition> positions = Arrays.asList(AvatarLayerPosition.values());

        assertThat(positions)
                .containsExactly(
                        AvatarLayerPosition.BACK_BEHIND,
                        AvatarLayerPosition.HAIR_BACK,
                        AvatarLayerPosition.BODY,
                        AvatarLayerPosition.BODY_DETAIL,
                        AvatarLayerPosition.SOCKS,
                        AvatarLayerPosition.SHOES,
                        AvatarLayerPosition.BOTTOM,
                        AvatarLayerPosition.SHOES_OVER,
                        AvatarLayerPosition.TOP,
                        AvatarLayerPosition.OUTER,
                        AvatarLayerPosition.NECKLACE,
                        AvatarLayerPosition.GLOVES,
                        AvatarLayerPosition.RING,
                        AvatarLayerPosition.EARRINGS,
                        AvatarLayerPosition.GLASSES,
                        AvatarLayerPosition.HAIR_FRONT,
                        AvatarLayerPosition.HAT,
                        AvatarLayerPosition.HAND);
        for (int i = 0; i < positions.size(); i++) {
            assertThat(positions.get(i).zOrder()).isEqualTo((i + 1) * 10);
        }
    }

    @Test
    @DisplayName("몸 위에 얹는 그림(BODY_DETAIL)은 몸 바로 위, 양말 아래에 겹친다")
    void bodyDetailSitsRightAboveBody() {
        assertThat(AvatarLayerPosition.BODY_DETAIL.zOrder())
                .isGreaterThan(AvatarLayerPosition.BODY.zOrder())
                .isLessThan(AvatarLayerPosition.SOCKS.zOrder());
        assertThat(AvatarLayerPosition.BODY_DETAIL.ordinal())
                .isEqualTo(AvatarLayerPosition.BODY.ordinal() + 1);
    }

    @Test
    @DisplayName("피부색을 입히는 자리는 몸(BODY) 하나뿐이다 — 그 위에 얹는 그림에는 입히지 않는다")
    void onlyBodyIsSkinTinted() {
        for (AvatarLayerPosition position : AvatarLayerPosition.values()) {
            boolean body = position == AvatarLayerPosition.BODY;
            assertThat(position.isSkinTinted()).as(position.name()).isEqualTo(body);
            assertThat(position.tint())
                    .as(position.name())
                    .isEqualTo(body ? AvatarLayerTint.SKIN : null);
        }
    }

    @Test
    @DisplayName("부위 — 지금 등록할 수 있는 것은 여섯 가지이고 나머지는 자리만 잡아 둔 값이다")
    void openSlots() {
        Set<AvatarSlot> open = EnumSet.noneOf(AvatarSlot.class);
        for (AvatarSlot slot : AvatarSlot.values()) {
            if (slot.isOpen()) {
                open.add(slot);
            }
        }

        assertThat(open)
                .containsExactly(
                        AvatarSlot.BODY,
                        AvatarSlot.HAIR,
                        AvatarSlot.TOP,
                        AvatarSlot.BOTTOM,
                        AvatarSlot.SHOES,
                        AvatarSlot.HAT);
        assertThat(AvatarSlot.values()).hasSize(16);
    }

    @Test
    @DisplayName("부위마다 그림을 둘 수 있는 자리가 정해져 있다")
    void allowedPositions() {
        assertThat(AvatarSlot.BODY.allowedPositions())
                .containsExactly(AvatarLayerPosition.BODY, AvatarLayerPosition.BODY_DETAIL);
        assertThat(AvatarSlot.HAIR.allowedPositions())
                .containsExactly(AvatarLayerPosition.HAIR_BACK, AvatarLayerPosition.HAIR_FRONT);
        assertThat(AvatarSlot.TOP.allowedPositions()).containsExactly(AvatarLayerPosition.TOP);
        assertThat(AvatarSlot.BOTTOM.allowedPositions())
                .containsExactly(AvatarLayerPosition.BOTTOM);
        assertThat(AvatarSlot.SHOES.allowedPositions())
                .containsExactly(AvatarLayerPosition.SHOES, AvatarLayerPosition.SHOES_OVER);
        assertThat(AvatarSlot.HAT.allowedPositions()).containsExactly(AvatarLayerPosition.HAT);

        assertThat(AvatarSlot.BODY.allows(AvatarLayerPosition.BODY_DETAIL)).isTrue();
        assertThat(AvatarSlot.BODY.allows(AvatarLayerPosition.TOP)).isFalse();
        assertThat(AvatarSlot.SHOES.allows(AvatarLayerPosition.SHOES_OVER)).isTrue();
        assertThat(AvatarSlot.HAT.allows(AvatarLayerPosition.HAIR_FRONT)).isFalse();
    }

    @Test
    @DisplayName("자리만 잡아 둔 부위에도 맞는 자리가 이어져 있고, 모든 자리는 어느 부위엔가 속한다")
    void reservedSlotsHavePositions() {
        Set<AvatarLayerPosition> used = EnumSet.noneOf(AvatarLayerPosition.class);
        for (AvatarSlot slot : AvatarSlot.values()) {
            assertThat(slot.allowedPositions()).as(slot.name()).isNotEmpty();
            used.addAll(slot.allowedPositions());
        }

        assertThat(used).containsExactlyInAnyOrder(AvatarLayerPosition.values());
        assertThat(AvatarSlot.BACK.allowedPositions())
                .containsExactly(AvatarLayerPosition.BACK_BEHIND);
        assertThat(AvatarSlot.FULL_BODY.allowedPositions())
                .containsExactly(AvatarLayerPosition.BOTTOM, AvatarLayerPosition.TOP);
    }

    @Test
    @DisplayName("판매 상태 — 준비 중 → 판매 중, 판매 중 ↔ 판매 끝만 된다")
    void saleStatusTransitions() {
        assertThat(AvatarSaleStatus.DRAFT.canChangeTo(AvatarSaleStatus.ON_SALE)).isTrue();
        assertThat(AvatarSaleStatus.DRAFT.canChangeTo(AvatarSaleStatus.ENDED)).isFalse();
        assertThat(AvatarSaleStatus.DRAFT.canChangeTo(AvatarSaleStatus.DRAFT)).isFalse();
        assertThat(AvatarSaleStatus.ON_SALE.canChangeTo(AvatarSaleStatus.ENDED)).isTrue();
        assertThat(AvatarSaleStatus.ON_SALE.canChangeTo(AvatarSaleStatus.DRAFT)).isFalse();
        assertThat(AvatarSaleStatus.ON_SALE.canChangeTo(AvatarSaleStatus.ON_SALE)).isFalse();
        assertThat(AvatarSaleStatus.ENDED.canChangeTo(AvatarSaleStatus.ON_SALE)).isTrue();
        assertThat(AvatarSaleStatus.ENDED.canChangeTo(AvatarSaleStatus.DRAFT)).isFalse();
        assertThat(AvatarSaleStatus.ENDED.canChangeTo(AvatarSaleStatus.ENDED)).isFalse();

        assertThat(AvatarSaleStatus.DRAFT.everOnSale()).isFalse();
        assertThat(AvatarSaleStatus.ON_SALE.everOnSale()).isTrue();
        assertThat(AvatarSaleStatus.ENDED.everOnSale()).isTrue();
    }

    @Test
    @DisplayName("얻는 방법 — 기본 제공·레벨 획득은 무료, 다이아 구매만 유료다")
    void acquireTypeFree() {
        assertThat(AvatarAcquireType.DEFAULT.isFree()).isTrue();
        assertThat(AvatarAcquireType.LEVEL.isFree()).isTrue();
        assertThat(AvatarAcquireType.PURCHASE.isFree()).isFalse();
    }
}
