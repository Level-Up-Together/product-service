package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

/**
 * LUT-887: 선물에 쓰인 핑크 다이아가 어느 결제 건에서 왔는가. 선물 한 건이 결제 여러 건에 걸칠 수 있어 행이 여러 개일 수 있다. {@code
 * purchase_id} 가 null 인 행은 결제 건으로 추적되지 않는 핑크(운영 지급 등)다. 결제 건이 환불되면 이 표로 회수할 선물을 찾는다.
 */
@Entity
@Getter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "shop_gift_funding",
        indexes = {
            @Index(name = "idx_shop_gift_funding_purchase", columnList = "purchase_id"),
            @Index(name = "idx_shop_gift_funding_gift", columnList = "gift_id")
        })
@Comment("선물에 쓰인 핑크 다이아의 결제 건")
public class ShopGiftFunding extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("ID")
    private Long id;

    @NotNull
    @Column(name = "gift_id", nullable = false)
    @Comment("선물 ID")
    private Long giftId;

    @Column(name = "purchase_id")
    @Comment("결제 건 ID (diamond_bundle_purchase.id), NULL = 추적되지 않는 핑크")
    private Long purchaseId;

    @NotNull
    @Column(name = "pink_amount", nullable = false)
    @Comment("그 결제 건에서 이 선물에 쓰인 핑크 다이아 수")
    private Integer pinkAmount;

    public static ShopGiftFunding of(Long giftId, Long purchaseId, int pinkAmount) {
        return ShopGiftFunding.builder()
                .giftId(giftId)
                .purchaseId(purchaseId)
                .pinkAmount(pinkAmount)
                .build();
    }
}
