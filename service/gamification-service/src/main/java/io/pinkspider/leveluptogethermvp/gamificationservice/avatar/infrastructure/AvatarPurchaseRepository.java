package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AvatarPurchaseRepository extends JpaRepository<AvatarPurchase, Long> {

    /** 같은 유저·같은 Idempotency-Key 로 이미 처리한 구매 */
    Optional<AvatarPurchase> findByUserIdAndIdempotencyKey(String userId, String idempotencyKey);

    /**
     * 그 기간(UTC, 끝은 미포함)의 구매 — 통계 제외 유저를 뺀다. 통계는 이 줄들을 자바에서 날짜별로 묶는다(DB 의 날짜 함수를 쓰지 않는다 — H2 와
     * PostgreSQL 에서 결과가 같다).
     *
     * @param excluded 비어 있으면 안 된다({@code AvatarStatsExcludedUsers.sqlValues})
     */
    @Query(
            "SELECT p FROM AvatarPurchase p WHERE p.createdAt >= :start AND p.createdAt < :end"
                    + " AND p.userId NOT IN :excluded ORDER BY p.id")
    List<AvatarPurchase> findInPeriod(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("excluded") Collection<String> excluded);

    String HISTORY_WHERE =
            " WHERE p.createdAt >= :start AND p.createdAt < :end"
                    + " AND (:userId IS NULL OR p.userId = :userId)"
                    + " AND (:bundleId IS NULL OR p.bundleId = :bundleId)"
                    + " AND (:partId IS NULL OR p.partId = :partId OR EXISTS (SELECT up.id FROM"
                    + " UserAvatarPart up WHERE up.purchaseId = p.id AND up.partId = :partId))";

    /**
     * 어드민 구매 이력 — 최신 먼저. 거르기는 모두 선택이다(없으면 null). {@code partId} 는 <b>그 부위가 지급된 구매</b>다 — 낱개로 산 구매와
     * 그 부위를 받은 묶음 구매를 함께 준다. 통계 제외 유저도 그대로 나온다(목록이 표시만 한다).
     *
     * @param start·end 기간이 없으면 넓은 값({@code AvatarStatsPeriod.all})을 넘긴다
     */
    @Query(
            value = "SELECT p FROM AvatarPurchase p" + HISTORY_WHERE + " ORDER BY p.id DESC",
            countQuery = "SELECT COUNT(p) FROM AvatarPurchase p" + HISTORY_WHERE)
    Page<AvatarPurchase> searchHistory(
            @Param("userId") String userId,
            @Param("partId") Long partId,
            @Param("bundleId") Long bundleId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            Pageable pageable);
}
