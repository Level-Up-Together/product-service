package io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftFunding;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** LUT-887: 선물에 쓰인 핑크 다이아의 결제 건 저장소 */
@Repository
public interface ShopGiftFundingRepository extends JpaRepository<ShopGiftFunding, Long> {

    /**
     * 보낸 사람의 "선물 관련 환불 건수" — 그 사람의 선물에 쓰인 결제 건 중 이 상태(환불)인 것을 중복 없이 센다. 결제 한 건이 선물 여러 개에 걸쳐도 1건이다.
     */
    @Query(
            "SELECT COUNT(DISTINCT f.purchaseId) FROM ShopGiftFunding f, ShopGift g,"
                    + " DiamondBundlePurchase p WHERE f.giftId = g.id AND p.id = f.purchaseId AND"
                    + " g.senderId = :senderId AND p.status = :status")
    long countGiftFundingPurchases(
            @Param("senderId") String senderId, @Param("status") DiamondPurchaseStatus status);

    /** 여러 보낸 사람의 선물 관련 환불 건수 — {@code [senderId, 건수]} (건수 0 인 유저는 결과에 없다) */
    @Query(
            "SELECT g.senderId, COUNT(DISTINCT f.purchaseId) FROM ShopGiftFunding f, ShopGift g,"
                    + " DiamondBundlePurchase p WHERE f.giftId = g.id AND p.id = f.purchaseId AND"
                    + " g.senderId IN :senderIds AND p.status = :status GROUP BY g.senderId")
    List<Object[]> countGiftFundingPurchasesBySender(
            @Param("senderIds") Collection<String> senderIds,
            @Param("status") DiamondPurchaseStatus status);
}
