package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarRenderLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPartLayer;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * 입은 부위 → 그릴 그림 목록(순수 함수). <b>화면이 입어 보는 모습을 직접 포갤 때 쓰는 규칙과 같은 결과가 나와야 한다</b>:
 *
 * <p>성별 G·방향 D 에서, 입은 부위마다 {@code direction == D} 이고 {@code gender} 가 G 또는 {@code UNISEX} 인 그림을
 * 모은다(같은 부위·같은 자리에 G 와 {@code UNISEX} 가 둘 다 있으면 G 것만) → {@code z_order} 오름차순(같으면 부위 ID 가 작은 것부터)으로
 * 그린다.
 */
final class AvatarRenderer {

    private static final Comparator<AvatarRenderLayerResponse> DRAW_ORDER =
            Comparator.comparingInt(AvatarRenderLayerResponse::zOrder)
                    .thenComparing(AvatarRenderLayerResponse::partId);

    private AvatarRenderer() {}

    /**
     * @param worn 입은 부위(그림 포함) — 저장한 부위와, 고르지 않아 기본 부위로 채운 몸·머리카락
     * @return 뒤 → 앞 순서의 그림 목록
     */
    static List<AvatarRenderLayerResponse> render(
            AvatarGender gender, AvatarDirection direction, Collection<AvatarPart> worn) {
        List<AvatarRenderLayerResponse> layers = new ArrayList<>();
        for (AvatarPart part : worn) {
            for (AvatarPartLayer layer : part.getLayers()) {
                if (layer.getDirection() == direction && isDrawn(part, layer, gender)) {
                    AvatarLayerPosition position = layer.getLayerPosition();
                    layers.add(
                            new AvatarRenderLayerResponse(
                                    part.getId(),
                                    part.getSlot(),
                                    position,
                                    position.zOrder(),
                                    layer.getImageUrl(),
                                    position.tint(),
                                    AvatarContentBounds.of(layer)));
                }
            }
        }
        layers.sort(DRAW_ORDER);
        return layers;
    }

    /** 그 성별의 그림은 그린다. 공용 그림은 같은 방향·같은 자리에 그 성별의 그림이 없을 때만 그린다 */
    private static boolean isDrawn(AvatarPart part, AvatarPartLayer layer, AvatarGender gender) {
        if (layer.getGender() == gender) {
            return true;
        }
        if (layer.getGender() != AvatarGender.UNISEX) {
            return false;
        }
        return part.getLayers().stream()
                .noneMatch(
                        other ->
                                other.getGender() == gender
                                        && other.getDirection() == layer.getDirection()
                                        && other.getLayerPosition() == layer.getLayerPosition());
    }
}
