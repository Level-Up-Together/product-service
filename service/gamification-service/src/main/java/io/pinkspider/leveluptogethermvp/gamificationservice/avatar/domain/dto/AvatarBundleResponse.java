package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 아바타 묶음(어드민 응답). <b>키는 늘 모두 싣는다</b>(값이 null 이어도).
 *
 * <ul>
 *   <li>{@code parts} — 든 부위(부위 → 정렬 순서 → ID 순). 부위의 지금 값이다 — 묶음에 담은 뒤 부위의 판매 상태·가격이 바뀌면 여기에 보인다.
 *   <li>{@code parts_price_total} — 든 부위의 낱개 가격 합(묶음 가격과 견줘 보라고 준다).
 * </ul>
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarBundleResponse(
        Long id,
        String name,
        String nameEn,
        String nameAr,
        String nameJa,
        String nameZh,
        String description,
        String descriptionEn,
        String descriptionAr,
        String descriptionJa,
        String descriptionZh,
        int price,
        int sortOrder,
        AvatarSaleStatus saleStatus,
        List<Long> partIds,
        List<BundlePart> parts,
        int partsPriceTotal,
        LocalDateTime createdAt,
        LocalDateTime modifiedAt) {

    /** 묶음에 든 부위 한 개 — 어드민이 묶음을 고를 때 보는 값만 */
    @JsonNaming(SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record BundlePart(
            Long partId,
            AvatarSlot slot,
            String name,
            String nameEn,
            AvatarAcquireType acquireType,
            Integer price,
            Integer requiredLevel,
            AvatarSaleStatus saleStatus) {

        public static BundlePart from(AvatarPart part) {
            return new BundlePart(
                    part.getId(),
                    part.getSlot(),
                    part.getName(),
                    part.getNameEn(),
                    part.getAcquireType(),
                    part.getPrice(),
                    part.getRequiredLevel(),
                    part.getSaleStatus());
        }
    }

    /**
     * @param parts 든 부위(보여 줄 순서대로)
     * @param partsPriceTotal 든 부위의 낱개 가격 합
     */
    public static AvatarBundleResponse of(
            AvatarBundle bundle, List<AvatarPart> parts, int partsPriceTotal) {
        return new AvatarBundleResponse(
                bundle.getId(),
                bundle.getName(),
                bundle.getNameEn(),
                bundle.getNameAr(),
                bundle.getNameJa(),
                bundle.getNameZh(),
                bundle.getDescription(),
                bundle.getDescriptionEn(),
                bundle.getDescriptionAr(),
                bundle.getDescriptionJa(),
                bundle.getDescriptionZh(),
                bundle.getPrice(),
                bundle.getSortOrder(),
                bundle.getSaleStatus(),
                parts.stream().map(AvatarPart::getId).toList(),
                parts.stream().map(BundlePart::from).toList(),
                partsPriceTotal,
                bundle.getCreatedAt(),
                bundle.getModifiedAt());
    }
}
