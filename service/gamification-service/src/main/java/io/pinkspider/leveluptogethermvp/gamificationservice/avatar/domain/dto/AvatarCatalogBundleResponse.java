package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/**
 * 상점 목록의 묶음(한 벌) 한 건 — 부위 여러 개를 한 번에 사는 상품. 묶음 판매가 생기기 전에는 목록의 {@code bundles} 가 늘 빈 배열이라 이 모양은 아직
 * 채워지지 않는다(자리만 잡아 둔 것).
 *
 * <ul>
 *   <li>{@code price} — 묶음 가격. {@code my_price} — 내가 낼 값(가진 부위의 낱개 가격을 뺀 값, 0 이상).
 *   <li>{@code parts} — 묶음에 든 부위(그림은 목록의 {@code parts} 에서 {@code part_id} 로 찾는다).
 * </ul>
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarCatalogBundleResponse(
        Long id,
        String name,
        String description,
        int price,
        int myPrice,
        List<BundlePart> parts,
        boolean ownedAll,
        boolean locked,
        boolean purchasable) {

    /** 묶음에 든 부위 — 낱개 가격과 내가 가졌는가 */
    @JsonNaming(SnakeCaseStrategy.class)
    public record BundlePart(Long partId, int price, boolean owned) {}
}
