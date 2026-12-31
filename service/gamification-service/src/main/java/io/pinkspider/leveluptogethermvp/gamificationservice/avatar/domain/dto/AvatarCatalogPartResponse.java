package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.List;

/**
 * 상점 목록의 부위 한 건. <b>키는 늘 모두 싣는다</b>(값이 null 이어도).
 *
 * <ul>
 *   <li>{@code price}·{@code required_level} — 다이아 구매({@code PURCHASE}) 부위만, 그 밖은 null. {@code
 *       required_level} null = 레벨 제한 없음. {@code acquire_level} — 레벨 획득({@code LEVEL}) 부위만.
 *   <li>{@code owned} — 가졌는가(기본 제공 부위는 늘 true). {@code locked} — 다이아 구매 부위이고 내 레벨이 필요한 레벨보다
 *       낮다(비로그인은 레벨 1). {@code purchasable} — 로그인했고·다이아 구매·판매 중·가지지 않음·잠기지 않음(다이아가 모자란지는 넣지 않는다).
 * </ul>
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarCatalogPartResponse(
        Long id,
        AvatarSlot slot,
        String name,
        String description,
        AvatarAcquireType acquireType,
        AvatarSaleStatus saleStatus,
        int sortOrder,
        Integer price,
        Integer requiredLevel,
        Integer acquireLevel,
        boolean owned,
        boolean locked,
        boolean purchasable,
        List<AvatarWearableLayerResponse> layers) {}
