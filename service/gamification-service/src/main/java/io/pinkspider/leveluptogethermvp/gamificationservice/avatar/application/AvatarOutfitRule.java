package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 유저의 아바타 규칙(순수 함수 — DB 를 보지 않는다): 누가 어느 부위를 가졌는가, 성별별 기본 구성, "기본 구성이 준비됐는가", 고르지 않은 몸·머리카락 채우기,
 * 저장할 때의 검사. 어기면 {@link AvatarException}(4xx)이다.
 */
final class AvatarOutfitRule {

    /** 유저가 고를 수 있는 성별 — 그림의 {@code UNISEX} 는 유저의 성별이 아니다 */
    static final List<AvatarGender> USER_GENDERS = List.of(AvatarGender.MALE, AvatarGender.FEMALE);

    /** 기본 구성이 준비됐다고 보려면 남·녀 각각 기본 부위가 있어야 하는 슬롯 */
    static final Set<AvatarSlot> REQUIRED_DEFAULT_SLOTS =
            EnumSet.of(AvatarSlot.BODY, AvatarSlot.TOP, AvatarSlot.BOTTOM);

    /** 저장할 때 꼭 골라야 하는 슬롯 */
    static final Set<AvatarSlot> REQUIRED_SLOTS = EnumSet.of(AvatarSlot.TOP, AvatarSlot.BOTTOM);

    /** 고르지 않으면 그릴 때 그 성별의 기본 제공 부위로 채우는 슬롯 */
    static final Set<AvatarSlot> AUTO_FILLED_SLOTS = EnumSet.of(AvatarSlot.BODY, AvatarSlot.HAIR);

    private AvatarOutfitRule() {}

    /** 요청의 슬롯 하나 — 슬롯과 입을 부위 */
    record SlotChoice(AvatarSlot slot, Long partId) {}

    /**
     * 모든 유저가 가진 부위인가 — 기본 제공({@code DEFAULT})이고 판매 중이거나 판매 끝인 부위. 보유 행을 만들지 않는다. 판매가 끝나도 계속 입을 수
     * 있다.
     */
    static boolean ownedByEveryone(AvatarPart part) {
        return part.getAcquireType() == AvatarAcquireType.DEFAULT
                && part.getSaleStatus() != AvatarSaleStatus.DRAFT;
    }

    /** 그 성별이 입을 수 있는 그림이 있는가 — 정면·옆모습 둘 다, 그 성별 또는 공용 그림이 한 장 이상 */
    static boolean hasLayersFor(AvatarPart part, AvatarGender gender) {
        for (AvatarDirection direction : AvatarDirection.values()) {
            boolean found =
                    part.getLayers().stream()
                            .anyMatch(
                                    layer ->
                                            layer.getDirection() == direction
                                                    && (layer.getGender() == gender
                                                            || layer.getGender()
                                                                    == AvatarGender.UNISEX));
            if (!found) {
                return false;
            }
        }
        return true;
    }

    /**
     * 그 성별의 기본 구성 — 슬롯마다 <b>기본 제공 + 판매 중</b> 부위 가운데 {@code sort_order} 가 가장 작은 것(같으면 ID 가 작은 것). 그
     * 성별의 그림이 없는 부위는 후보가 아니다. 기본 부위가 없는 슬롯은 결과에 없다. 결과는 슬롯 순서다.
     */
    static Map<AvatarSlot, AvatarPart> defaults(Collection<AvatarPart> parts, AvatarGender gender) {
        Map<AvatarSlot, AvatarPart> defaults = new EnumMap<>(AvatarSlot.class);
        parts.stream()
                .filter(part -> part.getAcquireType() == AvatarAcquireType.DEFAULT)
                .filter(part -> part.getSaleStatus() == AvatarSaleStatus.ON_SALE)
                .filter(part -> hasLayersFor(part, gender))
                .sorted(
                        Comparator.comparing(AvatarPart::getSortOrder)
                                .thenComparing(AvatarPart::getId))
                .forEach(part -> defaults.putIfAbsent(part.getSlot(), part));
        return defaults;
    }

    /**
     * 기본 구성이 준비됐는가 — 남·녀 각각의 기본 구성에 몸·상의·하의가 모두 있다. <b>"새로 만들 수 있는가"만 뜻한다</b>: 준비되지 않았으면 화면이 아바타
     * 입구를 보여 주지 않는다. 이미 만든 아바타를 보여 주는 것과 저장할 때의 검사는 이 값과 상관없다.
     */
    static boolean available(Collection<AvatarPart> parts) {
        for (AvatarGender gender : USER_GENDERS) {
            if (!defaults(parts, gender).keySet().containsAll(REQUIRED_DEFAULT_SLOTS)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 고르지 않은 몸·머리카락을 채울 부위 — 슬롯마다 그 성별의 그림이 있는 <b>기본 제공</b> 부위 가운데 <b>판매 중을 먼저</b>, 없으면 판매 끝난 것에서
     * {@code sort_order} 가 가장 작은 것(같으면 ID 가 작은 것). 채울 부위가 없는 슬롯은 결과에 없다.
     *
     * <p>{@link #defaults}(새로 만들 때의 기본 구성 — 판매 중만)와 다르다: 이미 만든 아바타는 기본 부위의 판매가 끝난 뒤에도 몸 없이 그려지면 안
     * 된다.
     */
    static Map<AvatarSlot, AvatarPart> fills(Collection<AvatarPart> parts, AvatarGender gender) {
        Map<AvatarSlot, AvatarPart> onSale = defaults(parts, gender);
        Map<AvatarSlot, AvatarPart> fills = new EnumMap<>(AvatarSlot.class);
        for (AvatarSlot slot : AUTO_FILLED_SLOTS) {
            AvatarPart part = onSale.get(slot);
            if (part == null) {
                part =
                        parts.stream()
                                .filter(candidate -> candidate.getSlot() == slot)
                                .filter(AvatarOutfitRule::ownedByEveryone)
                                .filter(candidate -> hasLayersFor(candidate, gender))
                                .min(
                                        Comparator.comparing(AvatarPart::getSortOrder)
                                                .thenComparing(AvatarPart::getId))
                                .orElse(null);
            }
            if (part != null) {
                fills.put(slot, part);
            }
        }
        return fills;
    }

    /**
     * 그릴 부위 — 저장한 부위에, 고르지 않은 몸·머리카락을 채운 것({@link #fills}). 채울 부위가 없는 슬롯은 그리지 않는다. 결과는 슬롯 순서다.
     *
     * @param saved 저장한 슬롯 → 부위
     * @param fills 그 성별의 몸·머리카락 채울 부위
     */
    static List<AvatarPart> partsToDraw(
            Map<AvatarSlot, AvatarPart> saved, Map<AvatarSlot, AvatarPart> fills) {
        Map<AvatarSlot, AvatarPart> drawn = new EnumMap<>(AvatarSlot.class);
        drawn.putAll(saved);
        for (AvatarSlot slot : AUTO_FILLED_SLOTS) {
            if (!drawn.containsKey(slot) && fills.containsKey(slot)) {
                drawn.put(slot, fills.get(slot));
            }
        }
        return List.copyOf(drawn.values());
    }

    /** 요청의 성별 — {@code MALE}·{@code FEMALE} 만. 없거나 그 밖의 값이면 400 {@code 121141} */
    static AvatarGender parseGender(String raw) {
        for (AvatarGender gender : USER_GENDERS) {
            if (gender.name().equals(raw)) {
                return gender;
            }
        }
        throw AvatarException.of(AvatarError.ME_GENDER_INVALID, null, "gender", raw);
    }

    /**
     * 입으려는 부위를 검사한다. 하나라도 걸리면 전체를 거절한다. 순서: ① 같은 슬롯 두 번 ② 열리지 않은 슬롯 ③ 상의·하의가 빠짐 → 슬롯마다 ④ 없는 부위·준비 중
     * 부위 ⑤ 그 슬롯용이 아님 ⑥ 가지지 않음 ⑦ 그 성별의 그림이 없음.
     *
     * @param partsById 요청에 나온 부위(그림 포함). 없는 ID 는 맵에 없다
     * @param ownedPartIds 유저의 보유 행이 있는 부위 ID
     * @return 슬롯 → 부위 ID (슬롯 순서)
     */
    static Map<AvatarSlot, Long> validateOutfit(
            AvatarGender gender,
            List<SlotChoice> choices,
            Map<Long, AvatarPart> partsById,
            Set<Long> ownedPartIds) {
        Map<AvatarSlot, Long> worn = new EnumMap<>(AvatarSlot.class);
        for (SlotChoice choice : choices) {
            if (worn.put(choice.slot(), choice.partId()) != null) {
                throw AvatarException.of(
                        AvatarError.ME_SLOT_DUPLICATE,
                        new Object[] {choice.slot().name()},
                        "slot",
                        choice.slot().name());
            }
        }
        for (AvatarSlot slot : worn.keySet()) {
            if (!slot.isOpen()) {
                throw AvatarException.of(
                        AvatarError.ME_SLOT_NOT_OPEN,
                        new Object[] {slot.name()},
                        "slot",
                        slot.name());
            }
        }
        List<String> missing =
                REQUIRED_SLOTS.stream()
                        .filter(slot -> !worn.containsKey(slot))
                        .map(Enum::name)
                        .toList();
        if (!missing.isEmpty()) {
            throw AvatarException.of(
                    AvatarError.ME_REQUIRED_SLOT_MISSING, null, "missing_slots", missing);
        }
        worn.forEach(
                (slot, partId) ->
                        validatePart(gender, slot, partId, partsById.get(partId), ownedPartIds));
        return worn;
    }

    private static void validatePart(
            AvatarGender gender,
            AvatarSlot slot,
            Long partId,
            AvatarPart part,
            Set<Long> ownedPartIds) {
        if (part == null || part.getSaleStatus() == AvatarSaleStatus.DRAFT) {
            throw AvatarException.of(
                    AvatarError.ME_PART_NOT_FOUND, null, "slot", slot.name(), "part_id", partId);
        }
        if (part.getSlot() != slot) {
            throw AvatarException.of(
                    AvatarError.ME_PART_SLOT_MISMATCH,
                    null,
                    "slot",
                    slot.name(),
                    "part_id",
                    partId,
                    "part_slot",
                    part.getSlot().name());
        }
        if (!ownedByEveryone(part) && !ownedPartIds.contains(partId)) {
            throw AvatarException.of(
                    AvatarError.ME_PART_NOT_OWNED, null, "slot", slot.name(), "part_id", partId);
        }
        if (!hasLayersFor(part, gender)) {
            throw AvatarException.of(
                    AvatarError.ME_PART_GENDER_UNAVAILABLE,
                    null,
                    "slot",
                    slot.name(),
                    "part_id",
                    partId,
                    "gender",
                    gender.name());
        }
    }
}
