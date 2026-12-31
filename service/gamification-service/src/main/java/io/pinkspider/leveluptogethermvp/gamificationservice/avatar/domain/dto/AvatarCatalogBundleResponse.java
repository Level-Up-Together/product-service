package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/**
 * 상점 목록의 묶음(한 벌) 한 건 — 부위 여러 개를 한 번에 사는 상품. 판매 중인 묶음 중 든 부위가 모두 판매 중인 것만 실린다.
 *
 * <ul>
 *   <li>{@code price} — 묶음 가격. {@code my_price} — 내가 낼 값(가진 부위의 낱개 가격을 뺀 값, 0 이상. 비로그인은 묶음 가격).
 *   <li>{@code parts} — 묶음에 든 부위(그림은 목록의 {@code parts} 에서 {@code part_id} 로 찾는다).
 *   <li>{@code owned_all} — 모두 가졌다. {@code locked} — 든 부위 중 하나라도 내 레벨이 모자라다. {@code purchasable} —
 *       로그인했고·모두 가진 것이 아니고·잠기지 않았다.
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
