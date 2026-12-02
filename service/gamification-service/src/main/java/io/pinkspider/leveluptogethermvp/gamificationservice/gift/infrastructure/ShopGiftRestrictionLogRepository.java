package io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestrictionLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** LUT-887: 선물 제한·해제 이력 저장소 */
@Repository
public interface ShopGiftRestrictionLogRepository
        extends JpaRepository<ShopGiftRestrictionLog, Long> {

    /** 한 유저의 제한·해제 이력 — 최신 먼저 */
    List<ShopGiftRestrictionLog> findByUserIdOrderByIdDesc(String userId);
}
