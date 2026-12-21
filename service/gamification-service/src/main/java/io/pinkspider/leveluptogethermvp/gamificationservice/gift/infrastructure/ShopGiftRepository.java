package io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** LUT-887: 선물 원장 저장소. 어드민 목록은 조건이 여러 개라 {@link JpaSpecificationExecutor} 로 조립한다. */
@Repository
public interface ShopGiftRepository
        extends JpaRepository<ShopGift, Long>, JpaSpecificationExecutor<ShopGift> {

    /** 같은 보낸 사람·같은 Idempotency-Key 로 이미 처리한 선물 */
    Optional<ShopGift> findBySenderIdAndIdempotencyKey(String senderId, String idempotencyKey);

    /** 받는 사람이 아직 열지 않은 선물 — 최신 먼저 */
    @Query(
            "SELECT g FROM ShopGift g WHERE g.recipientId = :recipientId AND g.status = :status"
                    + " AND g.openedAt IS NULL ORDER BY g.createdAt DESC, g.id DESC")
    List<ShopGift> findUnopened(
            @Param("recipientId") String recipientId,
            @Param("status") ShopGiftStatus status,
            Pageable pageable);

    /** 이 결제 건의 핑크 다이아가 쓰인 선물 전부(상태 무관) — 환불 회수·제한 판정 대상 */
    @Query(
            "SELECT DISTINCT g FROM ShopGift g, ShopGiftFunding f WHERE f.giftId = g.id AND"
                    + " f.purchaseId = :purchaseId ORDER BY g.id ASC")
    List<ShopGift> findFundedByPurchase(@Param("purchaseId") Long purchaseId);

    /** LUT-939: ids 중 있는 선물 ID — 원문 없는 번역문 정리 */
    @Query("SELECT g.id FROM ShopGift g WHERE g.id IN :ids")
    List<Long> findExistingIds(@Param("ids") Collection<Long> ids);
}
