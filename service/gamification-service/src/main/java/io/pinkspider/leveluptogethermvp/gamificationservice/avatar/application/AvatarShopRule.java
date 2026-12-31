package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import java.util.Comparator;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 아바타 상점 규칙(순수 함수 — DB 를 보지 않는다): 목록에 싣는 부위, 가졌는가·잠겼는가·살 수 있는가, 구매를 거절하는 사유. 목록의 표시와 구매의 판정이 같은 함수를
 * 쓴다 — 화면에 "살 수 있음"으로 보인 부위가 구매에서 다른 기준으로 거절되지 않게.
 */
final class AvatarShopRule {

    /** 비로그인의 잠금 판정에 쓰는 레벨 */
    static final int ANONYMOUS_LEVEL = 1;

    /** Idempotency-Key 형식 — 영숫자·하이픈 8~64자(선물하기와 같은 규칙) */
    static final Pattern IDEMPOTENCY_KEY = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

    /** 목록의 순서 — 슬롯 → 정렬 순서 → ID */
    static final Comparator<AvatarPart> PART_ORDER =
            Comparator.comparing(AvatarPart::getSlot)
                    .thenComparing(AvatarPart::getSortOrder)
                    .thenComparing(AvatarPart::getId);

    private AvatarShopRule() {}

    /** 가졌는가 — 기본 제공 부위(판매 중·판매 끝)는 모두가 가진 것이고, 그 밖은 보유 행이 있어야 한다 */
    static boolean owned(AvatarPart part, Set<Long> ownedPartIds) {
        return AvatarOutfitRule.ownedByEveryone(part) || ownedPartIds.contains(part.getId());
    }

    /** 목록에 싣는가 — 판매 중인 부위 전부와 가진 부위(판매가 끝났어도). 준비 중인 부위는 싣지 않는다 */
    static boolean listed(AvatarPart part, boolean owned) {
        if (part.getSaleStatus() == AvatarSaleStatus.DRAFT) {
            return false;
        }
        return part.getSaleStatus() == AvatarSaleStatus.ON_SALE || owned;
    }

    /** 잠겼는가 — 다이아 구매 부위이고 내 레벨이 필요한 레벨보다 낮다(필요한 레벨이 없으면 잠기지 않는다) */
    static boolean locked(AvatarPart part, int level) {
        return part.getAcquireType() == AvatarAcquireType.PURCHASE
                && part.getRequiredLevel() != null
                && level < part.getRequiredLevel();
    }

    /** 살 수 있는가 — 로그인했고·다이아 구매·판매 중·가지지 않음·잠기지 않음. 다이아가 모자란지는 보지 않는다(화면이 잔액과 견준다) */
    static boolean purchasable(boolean loggedIn, AvatarPart part, boolean owned, boolean locked) {
        return loggedIn
                && part.getAcquireType() == AvatarAcquireType.PURCHASE
                && part.getSaleStatus() == AvatarSaleStatus.ON_SALE
                && !owned
                && !locked;
    }

    /** 헤더가 없거나 비었으면 null(멱등 처리 없음), 형식이 틀리면 400 {@code 121150} */
    static String normalizeKey(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        String key = header.trim();
        if (!IDEMPOTENCY_KEY.matcher(key).matches()) {
            throw AvatarException.of(AvatarError.SHOP_KEY_INVALID);
        }
        return key;
    }

    /**
     * 살 수 있는 상품인가 — 없는 부위·준비 중 404 {@code 121152} → 판매가 끝남 400 {@code 121153} → 다이아로 사는 종류가 아님(기본
     * 제공·레벨 획득, 가격이 없는 경우 포함) 400 {@code 121154}.
     *
     * @param part 찾은 부위(없으면 null)
     * @return 가격
     */
    static int requireForSale(AvatarPart part) {
        if (part == null || part.getSaleStatus() == AvatarSaleStatus.DRAFT) {
            throw AvatarException.of(AvatarError.SHOP_PART_NOT_FOUND);
        }
        if (part.getSaleStatus() != AvatarSaleStatus.ON_SALE) {
            throw AvatarException.of(AvatarError.SHOP_NOT_ON_SALE);
        }
        if (part.getAcquireType() != AvatarAcquireType.PURCHASE || part.getPrice() == null) {
            throw AvatarException.of(AvatarError.SHOP_NOT_PURCHASABLE);
        }
        return part.getPrice();
    }

    /** 이미 가졌으면 409 {@code 121155} — {@code value.owned} */
    static void requireNotOwned(boolean owned) {
        if (owned) {
            throw alreadyOwned();
        }
    }

    static AvatarException alreadyOwned() {
        return AvatarException.of(AvatarError.SHOP_ALREADY_OWNED, null, "owned", true);
    }

    /** 내 레벨이 필요한 레벨보다 낮으면 403 {@code 121156} — {@code value.required_level}·{@code level} */
    static void requireLevel(AvatarPart part, int level) {
        if (locked(part, level)) {
            throw levelLocked(part.getRequiredLevel(), level);
        }
    }

    static AvatarException levelLocked(int requiredLevel, int level) {
        return AvatarException.of(
                AvatarError.SHOP_LEVEL_LOCKED,
                new Object[] {String.valueOf(requiredLevel)},
                "required_level",
                requiredLevel,
                "level",
                level);
    }

    /**
     * 블루 + 핑크가 가격보다 적으면 400 {@code 121157} — {@code value.shortage}·{@code price}·{@code balance}
     */
    static void requireAffordable(int price, int totalBalance) {
        if (totalBalance < price) {
            throw insufficient(price, totalBalance);
        }
    }

    static AvatarException insufficient(int price, int totalBalance) {
        int shortage = Math.max(price - totalBalance, 0);
        return AvatarException.of(
                AvatarError.SHOP_INSUFFICIENT_DIAMONDS,
                new Object[] {String.valueOf(shortage)},
                "shortage",
                shortage,
                "price",
                price,
                "balance",
                totalBalance);
    }
}
