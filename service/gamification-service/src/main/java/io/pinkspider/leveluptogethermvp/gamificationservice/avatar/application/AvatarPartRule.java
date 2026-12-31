package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleRequirement;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 아바타 아이템 저장 규칙(순수 함수 — DB·저장소를 보지 않는다). 어기면 {@link AvatarException}(400)이다. 그림 주소가 이 서버가 발급한 것인지는
 * 저장소를 봐야 해서 서비스가 본다.
 */
final class AvatarPartRule {

    private AvatarPartRule() {}

    /** 자리만 잡아 둔 부위로는 등록할 수 없다 */
    static void requireOpenSlot(AvatarSlot slot) {
        if (!slot.isOpen()) {
            throw AvatarException.of(
                    AvatarError.SLOT_NOT_OPEN, new Object[] {slot.name()}, "slot", slot.name());
        }
    }

    /** 부위는 등록한 뒤 바꿀 수 없다 */
    static void requireSameSlot(AvatarSlot current, AvatarSlot requested) {
        if (current != requested) {
            throw AvatarException.of(
                    AvatarError.SLOT_IMMUTABLE,
                    null,
                    "slot",
                    current.name(),
                    "requested_slot",
                    requested.name());
        }
    }

    /**
     * 숫자 범위 — 가격·정렬 순서는 0 이상, 레벨은 1 이상. 얻는 방법 때문에 버려질 값도 같이 본다(음수는 어느 경우에도 받지 않는다). 비운 값(null)은 통과.
     */
    static void validateNumbers(
            Integer price, Integer requiredLevel, Integer acquireLevel, Integer sortOrder) {
        requireAtLeast("price", price, 0);
        requireAtLeast("required_level", requiredLevel, 1);
        requireAtLeast("acquire_level", acquireLevel, 1);
        requireAtLeast("sort_order", sortOrder, 0);
    }

    private static void requireAtLeast(String field, Integer value, int min) {
        if (value != null && value < min) {
            throw AvatarException.of(
                    AvatarError.INVALID_NUMBER, new Object[] {field}, "field", field, "min", min);
        }
    }

    /**
     * 한 번이라도 판매한 아이템(판매 중·판매 끝)은 무료(기본 제공·레벨 획득)에서 유료(다이아 구매)로 바꿀 수 없다 — 이미 무료로 받은 사람이 있다. 준비 중에는
     * 자유롭게 바꾼다.
     */
    static void requireNotFreeToPaid(
            AvatarSaleStatus status, AvatarAcquireType current, AvatarAcquireType requested) {
        if (status.everOnSale() && current.isFree() && !requested.isFree()) {
            throw AvatarException.of(AvatarError.FREE_TO_PAID);
        }
    }

    /**
     * 그림 목록 — ① 부위에 허용된 자리만 ② 같은 (성별, 방향, 자리)는 한 장 ③ 같은 (방향, 자리)에 공용 그림과 남·녀 그림을 함께 두지 않는다(어느 쪽을
     * 그릴지 정할 수 없다).
     */
    static void validateLayers(AvatarSlot slot, List<AvatarPartLayerSpec> layers) {
        Set<AvatarPartLayerSpec> keys = new HashSet<>();
        for (AvatarPartLayerSpec layer : layers) {
            AvatarLayerPosition position = layer.layerPosition();
            if (!slot.allows(position)) {
                throw AvatarException.of(
                        AvatarError.LAYER_POSITION_NOT_ALLOWED,
                        new Object[] {position.name()},
                        "layer_position",
                        position.name(),
                        "allowed_positions",
                        slot.allowedPositions().stream().map(Enum::name).toList());
            }
            // 주소를 뺀 (성별, 방향, 자리)만 견준다
            if (!keys.add(
                    new AvatarPartLayerSpec(layer.gender(), layer.direction(), position, null))) {
                throw AvatarException.of(
                        AvatarError.LAYER_DUPLICATE,
                        null,
                        "gender",
                        layer.gender().name(),
                        "direction",
                        layer.direction().name(),
                        "layer_position",
                        position.name());
            }
        }
        for (AvatarPartLayerSpec layer : layers) {
            if (layer.gender() != AvatarGender.UNISEX) {
                continue;
            }
            boolean gendered =
                    layers.stream()
                            .anyMatch(
                                    other ->
                                            other.gender() != AvatarGender.UNISEX
                                                    && other.direction() == layer.direction()
                                                    && other.layerPosition()
                                                            == layer.layerPosition());
            if (gendered) {
                throw AvatarException.of(
                        AvatarError.LAYER_UNISEX_CONFLICT,
                        null,
                        "direction",
                        layer.direction().name(),
                        "layer_position",
                        layer.layerPosition().name());
            }
        }
    }

    /** 판매 상태 전환 — {@code DRAFT → ON_SALE}, {@code ON_SALE ↔ ENDED} 만. 같은 상태는 호출하는 쪽이 먼저 걸러 낸다 */
    static void requireTransition(AvatarSaleStatus from, AvatarSaleStatus to) {
        if (!from.canChangeTo(to)) {
            throw AvatarException.of(
                    AvatarError.INVALID_STATUS_TRANSITION,
                    new Object[] {from.name(), to.name()},
                    "from",
                    from.name(),
                    "to",
                    to.name());
        }
    }

    /**
     * 판매 중이 되려면 갖춰야 하는데 모자란 항목 — ① 한국어·영어 이름 ② (남·녀) × (정면·옆모습) 네 조합마다 그 성별 또는 공용 그림 한 장 이상 ③ 다이아
     * 구매면 가격 1 이상 ④ 레벨 획득이면 획득 레벨. 다 갖췄으면 빈 목록.
     */
    static List<AvatarSaleRequirement> missingForSale(
            String name,
            String nameEn,
            AvatarAcquireType acquireType,
            Integer price,
            Integer acquireLevel,
            Collection<AvatarPartLayerSpec> layers) {
        List<AvatarSaleRequirement> missing = new ArrayList<>();
        if (isBlank(name)) {
            missing.add(AvatarSaleRequirement.NAME_KO);
        }
        if (isBlank(nameEn)) {
            missing.add(AvatarSaleRequirement.NAME_EN);
        }
        if (!hasLayer(layers, AvatarGender.MALE, AvatarDirection.FRONT)) {
            missing.add(AvatarSaleRequirement.LAYER_MALE_FRONT);
        }
        if (!hasLayer(layers, AvatarGender.MALE, AvatarDirection.SIDE)) {
            missing.add(AvatarSaleRequirement.LAYER_MALE_SIDE);
        }
        if (!hasLayer(layers, AvatarGender.FEMALE, AvatarDirection.FRONT)) {
            missing.add(AvatarSaleRequirement.LAYER_FEMALE_FRONT);
        }
        if (!hasLayer(layers, AvatarGender.FEMALE, AvatarDirection.SIDE)) {
            missing.add(AvatarSaleRequirement.LAYER_FEMALE_SIDE);
        }
        if (acquireType == AvatarAcquireType.PURCHASE && (price == null || price < 1)) {
            missing.add(AvatarSaleRequirement.PRICE);
        }
        if (acquireType == AvatarAcquireType.LEVEL && acquireLevel == null) {
            missing.add(AvatarSaleRequirement.ACQUIRE_LEVEL);
        }
        return missing;
    }

    /** 모자란 항목이 있으면 400 {@code 121112} — 응답 {@code value.missing} 에 항목 이름을 싣는다 */
    static void requireReadyForSale(List<AvatarSaleRequirement> missing) {
        if (missing.isEmpty()) {
            return;
        }
        List<String> names = missing.stream().map(Enum::name).toList();
        throw AvatarException.of(
                AvatarError.NOT_READY_FOR_SALE,
                new Object[] {names.stream().collect(Collectors.joining(", "))},
                "missing",
                names);
    }

    private static boolean hasLayer(
            Collection<AvatarPartLayerSpec> layers,
            AvatarGender gender,
            AvatarDirection direction) {
        return layers.stream()
                .anyMatch(
                        layer ->
                                layer.direction() == direction
                                        && (layer.gender() == gender
                                                || layer.gender() == AvatarGender.UNISEX));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
