package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.ArrayList;
import java.util.List;

/** 테스트용 부위 — 그림 주소는 {@code /img/{부위 ID}-{성별}-{방향}-{자리}.png} 로 지어 어느 그림이 골라졌는지 주소로 알 수 있다 */
public final class AvatarTestParts {

    private AvatarTestParts() {}

    /** 그림의 (성별, 방향, 자리) — 주소는 {@link #part} 가 붙인다 */
    public record Layer(
            AvatarGender gender, AvatarDirection direction, AvatarLayerPosition position) {}

    public static Layer layer(
            AvatarGender gender, AvatarDirection direction, AvatarLayerPosition position) {
        return new Layer(gender, direction, position);
    }

    /** 남·녀 × 정면·옆모습 네 장 */
    public static Layer[] gendered(AvatarLayerPosition position) {
        return new Layer[] {
            layer(AvatarGender.MALE, AvatarDirection.FRONT, position),
            layer(AvatarGender.MALE, AvatarDirection.SIDE, position),
            layer(AvatarGender.FEMALE, AvatarDirection.FRONT, position),
            layer(AvatarGender.FEMALE, AvatarDirection.SIDE, position)
        };
    }

    /** 공용 × 정면·옆모습 두 장 */
    public static Layer[] unisex(AvatarLayerPosition position) {
        return only(AvatarGender.UNISEX, position);
    }

    /** 한 성별 × 정면·옆모습 두 장 */
    public static Layer[] only(AvatarGender gender, AvatarLayerPosition position) {
        return new Layer[] {
            layer(gender, AvatarDirection.FRONT, position),
            layer(gender, AvatarDirection.SIDE, position)
        };
    }

    public static Layer[] concat(Layer[]... groups) {
        List<Layer> all = new ArrayList<>();
        for (Layer[] group : groups) {
            all.addAll(List.of(group));
        }
        return all.toArray(Layer[]::new);
    }

    public static String url(
            long partId,
            AvatarGender gender,
            AvatarDirection direction,
            AvatarLayerPosition position) {
        return "/img/" + partId + "-" + gender + "-" + direction + "-" + position + ".png";
    }

    public static AvatarPart part(
            long id,
            AvatarSlot slot,
            AvatarAcquireType acquireType,
            AvatarSaleStatus saleStatus,
            int sortOrder,
            Layer... layers) {
        AvatarPart part =
                AvatarPart.builder().slot(slot).saleStatus(saleStatus).sortOrder(sortOrder).build();
        TestReflectionUtils.setId(part, id);
        part.changeTexts(
                new AvatarPartTexts(
                        "부위" + id,
                        "Part " + id,
                        "جزء " + id,
                        "パーツ" + id,
                        "部件" + id,
                        null,
                        null,
                        null,
                        null,
                        null));
        part.changeAcquire(
                acquireType,
                acquireType == AvatarAcquireType.PURCHASE ? 30 : null,
                null,
                acquireType == AvatarAcquireType.LEVEL ? 5 : null);
        List<AvatarPartLayerSpec> specs = new ArrayList<>();
        for (Layer layer : layers) {
            specs.add(
                    new AvatarPartLayerSpec(
                            layer.gender(),
                            layer.direction(),
                            layer.position(),
                            url(id, layer.gender(), layer.direction(), layer.position())));
        }
        part.replaceLayers(specs);
        return part;
    }

    /** 기본 제공 + 판매 중 부위 */
    public static AvatarPart defaultPart(long id, AvatarSlot slot, int sortOrder, Layer... layers) {
        return part(
                id, slot, AvatarAcquireType.DEFAULT, AvatarSaleStatus.ON_SALE, sortOrder, layers);
    }
}
