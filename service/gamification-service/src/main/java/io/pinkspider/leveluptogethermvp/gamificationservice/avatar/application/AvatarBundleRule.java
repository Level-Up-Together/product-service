package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarBundleSaleRequirement;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 아바타 묶음 규칙(순수 함수 — DB 를 보지 않는다): 묶음에 담을 수 있는 부위, 판매 조건, 판매 상태 전환, 그리고 유저가 낼 값. 어드민 저장과 상점 목록·묶음
 * 구매가 같은 함수를 쓴다.
 */
final class AvatarBundleRule {

    /** 한 묶음에 담을 수 있는 부위 수의 상한 */
    static final int MAX_PARTS = 10;

    /** 판매 중이 되려면 든 부위가 이만큼은 있어야 한다 */
    static final int MIN_PARTS_FOR_SALE = 2;

    private AvatarBundleRule() {}

    /**
     * 묶음에 담을 부위를 검사한다(저장할 때). 순서: ① 10개 초과 400 {@code 121161} ② 같은 부위 두 번 {@code 121162} ③ 없는 부위
     * {@code 121163} ④ 다이아 구매 부위가 아님 {@code 121164} ⑤ 같은 슬롯의 부위가 둘 이상 {@code 121165}. 준비 중인 부위도 담을
     * 수 있다. 든 부위가 2개 미만인 것은 여기서 막지 않고 판매 조건({@link #missingForSale})이 본다.
     *
     * @param partsById 요청에 나온 부위 중 있는 것
     */
    static void validateParts(List<Long> partIds, Map<Long, AvatarPart> partsById) {
        if (partIds.size() > MAX_PARTS) {
            throw AvatarException.of(
                    AvatarError.BUNDLE_TOO_MANY_PARTS,
                    new Object[] {String.valueOf(MAX_PARTS)},
                    "max",
                    MAX_PARTS,
                    "count",
                    partIds.size());
        }
        Set<Long> seen = new LinkedHashSet<>();
        Set<Long> duplicated = new LinkedHashSet<>();
        for (Long partId : partIds) {
            if (!seen.add(partId)) {
                duplicated.add(partId);
            }
        }
        requireNone(AvatarError.BUNDLE_PART_DUPLICATE, duplicated);
        requireNone(
                AvatarError.BUNDLE_PART_NOT_FOUND,
                partIds.stream().filter(partId -> !partsById.containsKey(partId)).toList());
        requireNone(
                AvatarError.BUNDLE_PART_NOT_PURCHASE,
                partIds.stream()
                        .filter(
                                partId ->
                                        partsById.get(partId).getAcquireType()
                                                != AvatarAcquireType.PURCHASE)
                        .toList());
        Map<AvatarSlot, List<Long>> bySlot = new EnumMap<>(AvatarSlot.class);
        for (Long partId : partIds) {
            bySlot.computeIfAbsent(partsById.get(partId).getSlot(), slot -> new ArrayList<>())
                    .add(partId);
        }
        for (Map.Entry<AvatarSlot, List<Long>> entry : bySlot.entrySet()) {
            if (entry.getValue().size() > 1) {
                throw AvatarException.of(
                        AvatarError.BUNDLE_PART_SLOT_DUPLICATE,
                        new Object[] {entry.getKey().name()},
                        "part_ids",
                        entry.getValue(),
                        "slot",
                        entry.getKey().name());
            }
        }
    }

    private static void requireNone(AvatarError error, Collection<Long> offendingPartIds) {
        if (!offendingPartIds.isEmpty()) {
            throw AvatarException.of(
                    error,
                    new Object[] {
                        offendingPartIds.stream()
                                .map(String::valueOf)
                                .collect(Collectors.joining(", "))
                    },
                    "part_ids",
                    List.copyOf(offendingPartIds));
        }
    }

    /** 판매 상태 전환 — {@code DRAFT → ON_SALE}, {@code ON_SALE ↔ ENDED} 만. 같은 상태는 호출하는 쪽이 먼저 걸러 낸다 */
    static void requireTransition(AvatarSaleStatus from, AvatarSaleStatus to) {
        if (!from.canChangeTo(to)) {
            throw AvatarException.of(
                    AvatarError.BUNDLE_INVALID_STATUS_TRANSITION,
                    new Object[] {from.name(), to.name()},
                    "from",
                    from.name(),
                    "to",
                    to.name());
        }
    }

    /**
     * 묶음에 든 채로 팔 수 있는 부위인가 — 판매 중인 다이아 구매 부위. 판매가 끝났거나, 묶음에 담은 뒤 얻는 방법이 바뀐 부위는 아니다(그런 부위가 든 묶음은 상점
     * 목록에서 빠지고 살 수 없다).
     */
    static boolean sellable(AvatarPart part) {
        return part.getSaleStatus() == AvatarSaleStatus.ON_SALE
                && part.getAcquireType() == AvatarAcquireType.PURCHASE
                && part.getPrice() != null;
    }

    /** 든 부위 가운데 지금 팔 수 없는 부위의 ID */
    static List<Long> unsellablePartIds(Collection<AvatarPart> parts) {
        return parts.stream().filter(part -> !sellable(part)).map(AvatarPart::getId).toList();
    }

    /**
     * 판매 중이 되려면 갖춰야 하는데 모자란 항목 — ① 한국어·영어 이름 ② 가격 1 이상 ③ 든 부위 2개 이상 ④ 든 부위가 모두 팔 수 있는 부위. 다 갖췄으면 빈
     * 목록.
     */
    static List<AvatarBundleSaleRequirement> missingForSale(
            String name, String nameEn, Integer price, Collection<AvatarPart> parts) {
        List<AvatarBundleSaleRequirement> missing = new ArrayList<>();
        if (isBlank(name)) {
            missing.add(AvatarBundleSaleRequirement.NAME_KO);
        }
        if (isBlank(nameEn)) {
            missing.add(AvatarBundleSaleRequirement.NAME_EN);
        }
        if (price == null || price < 1) {
            missing.add(AvatarBundleSaleRequirement.PRICE);
        }
        if (parts.size() < MIN_PARTS_FOR_SALE) {
            missing.add(AvatarBundleSaleRequirement.PARTS);
        }
        if (!unsellablePartIds(parts).isEmpty()) {
            missing.add(AvatarBundleSaleRequirement.PARTS_ON_SALE);
        }
        return missing;
    }

    /**
     * 모자란 항목이 있으면 400 {@code 121167} — {@code value.missing} 에 항목 이름, 판매 중이 아닌 부위가 있으면 {@code
     * value.part_ids} 에 그 부위들을 싣는다.
     */
    static void requireReadyForSale(
            String name, String nameEn, Integer price, Collection<AvatarPart> parts) {
        List<AvatarBundleSaleRequirement> missing = missingForSale(name, nameEn, price, parts);
        if (missing.isEmpty()) {
            return;
        }
        List<String> names = missing.stream().map(Enum::name).toList();
        Object[] args = {String.join(", ", names)};
        if (missing.contains(AvatarBundleSaleRequirement.PARTS_ON_SALE)) {
            throw AvatarException.of(
                    AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                    args,
                    "missing",
                    names,
                    "part_ids",
                    unsellablePartIds(parts));
        }
        throw AvatarException.of(AvatarError.BUNDLE_NOT_READY_FOR_SALE, args, "missing", names);
    }

    /** 든 부위의 낱개 가격 합 — 가격이 없는 부위는 0 으로 센다 */
    static int partsPriceTotal(Collection<AvatarPart> parts) {
        return parts.stream().mapToInt(AvatarBundleRule::priceOf).sum();
    }

    /**
     * 유저가 낼 값 — 묶음 가격에서 <b>이미 가진 부위의 낱개 가격</b>을 뺀 값. 0 아래로는 내려가지 않는다(가진 부위의 낱개 합이 묶음 가격보다 크면 0 — 남은
     * 부위를 그냥 받는다).
     */
    static int myPrice(int bundlePrice, Collection<AvatarPart> parts, Set<Long> ownedPartIds) {
        int ownedTotal =
                parts.stream()
                        .filter(part -> AvatarShopRule.owned(part, ownedPartIds))
                        .mapToInt(AvatarBundleRule::priceOf)
                        .sum();
        return Math.max(bundlePrice - ownedTotal, 0);
    }

    /** 든 부위를 모두 가졌는가 */
    static boolean ownedAll(Collection<AvatarPart> parts, Set<Long> ownedPartIds) {
        return parts.stream().allMatch(part -> AvatarShopRule.owned(part, ownedPartIds));
    }

    /** 든 부위 중 하나라도 내 레벨이 모자라 잠겼는가 */
    static boolean locked(Collection<AvatarPart> parts, int level) {
        return parts.stream().anyMatch(part -> AvatarShopRule.locked(part, level));
    }

    /** 든 부위 중 내 레벨이 모자란 것이 있으면 403 {@code 121156} — {@code value.required_level} 은 그중 가장 높은 레벨이다 */
    static void requireLevel(Collection<AvatarPart> parts, int level) {
        parts.stream()
                .filter(part -> AvatarShopRule.locked(part, level))
                .map(AvatarPart::getRequiredLevel)
                .max(Integer::compare)
                .ifPresent(
                        requiredLevel -> {
                            throw AvatarShopRule.levelLocked(requiredLevel, level);
                        });
    }

    private static int priceOf(AvatarPart part) {
        return Objects.requireNonNullElse(part.getPrice(), 0);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
