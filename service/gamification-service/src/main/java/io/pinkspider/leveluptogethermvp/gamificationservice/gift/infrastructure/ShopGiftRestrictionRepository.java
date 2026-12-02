package io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestriction;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** LUT-887: 선물 제한(현재 상태) 저장소 */
@Repository
public interface ShopGiftRestrictionRepository extends JpaRepository<ShopGiftRestriction, Long> {

    Optional<ShopGiftRestriction> findByUserId(String userId);

    boolean existsByUserIdAndActiveTrue(String userId);

    Page<ShopGiftRestriction> findByActive(boolean active, Pageable pageable);

    /**
     * 유저의 제한 행이 없으면 빈 행(제한 아님)을 만든다. 자동 제한(환불 웹훅)과 운영자 제한이 같은 유저에 겹쳐도 유니크 위반 예외가 나지 않게 {@code ON
     * CONFLICT DO NOTHING} 으로 넣고, 호출한 쪽이 다시 조회해 그 행을 고친다(LUT-719 와 같은 방식).
     *
     * @return 새로 만든 행 수 (1 또는 0)
     */
    @Modifying
    @Query(
            value =
                    "INSERT INTO shop_gift_restriction (user_id, active, created_at, modified_at)"
                            + " VALUES (:userId, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"
                            + " ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(@Param("userId") String userId);
}
