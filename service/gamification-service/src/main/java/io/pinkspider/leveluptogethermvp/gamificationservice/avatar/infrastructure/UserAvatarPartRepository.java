package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarPart;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserAvatarPartRepository extends JpaRepository<UserAvatarPart, Long> {

    /** 유저가 가진 부위의 ID — 기본 제공 부위는 보유 행이 없어 여기에 없다 */
    @Query("SELECT up.partId FROM UserAvatarPart up WHERE up.userId = :userId")
    List<Long> findPartIdsByUserId(@Param("userId") String userId);

    /** 그 구매로 얻은 부위의 ID(작은 것부터) — 같은 키의 재요청에 "그때 새로 받은 부위"를 돌려준다 */
    @Query(
            "SELECT up.partId FROM UserAvatarPart up WHERE up.purchaseId = :purchaseId ORDER BY"
                    + " up.partId")
    List<Long> findPartIdsByPurchaseId(@Param("purchaseId") Long purchaseId);

    /** 그 유저가 그 부위의 보유 행을 가졌는가 (기본 제공 부위는 행이 없다) */
    boolean existsByUserIdAndPartId(String userId, Long partId);
}
