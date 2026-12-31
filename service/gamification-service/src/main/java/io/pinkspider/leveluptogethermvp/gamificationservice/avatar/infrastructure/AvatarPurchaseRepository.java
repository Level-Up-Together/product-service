package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AvatarPurchaseRepository extends JpaRepository<AvatarPurchase, Long> {

    /** 같은 유저·같은 Idempotency-Key 로 이미 처리한 구매 */
    Optional<AvatarPurchase> findByUserIdAndIdempotencyKey(String userId, String idempotencyKey);
}
