package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarPart;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * 사지 않고 얻은 부위의 보유 행을 "없으면" 넣는다 — 낸 값·구매 기록은 NULL. 이미 가졌으면(유니크 {@code uk_user_avatar_part}) 아무것도
     * 하지 않는다. 같은 지급이 겹쳐도(레벨업 처리와 읽을 때 채우기) 오류가 나지 않고, 실제로 넣은 쪽만 1 을 받는다.
     *
     * @param acquireSource {@code AvatarAcquireSource} 의 이름(예: {@code LEVEL})
     * @return 새로 넣었으면 1, 이미 가졌으면 0
     */
    @Modifying
    @Query(
            value =
                    "INSERT INTO user_avatar_part (user_id, part_id, acquire_source, acquired_at)"
                            + " VALUES (:userId, :partId, :acquireSource, :acquiredAt)"
                            + " ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(
            @Param("userId") String userId,
            @Param("partId") Long partId,
            @Param("acquireSource") String acquireSource,
            @Param("acquiredAt") LocalDateTime acquiredAt);

    String SOURCE =
            "io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums"
                    + ".AvatarAcquireSource.";

    /**
     * 그 기간(UTC, 끝은 미포함)에 레벨 보상으로 지급된 부위 수를 지급 시각마다 — 통계가 자바에서 날짜별로 묶는다(한 번의 지급은 같은 시각으로 들어가 줄이
     * 줄어든다).
     *
     * @return 줄마다 [지급 시각(LocalDateTime), 부위 수(Long)]
     */
    @Query(
            "SELECT up.acquiredAt, COUNT(up) FROM UserAvatarPart up WHERE up.acquireSource = "
                    + SOURCE
                    + "LEVEL AND up.acquiredAt >= :start AND up.acquiredAt < :end"
                    + " AND up.userId NOT IN :excluded GROUP BY up.acquiredAt")
    List<Object[]> countLevelGrantsByAcquiredAt(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("excluded") Collection<String> excluded);

    /** 그 기간에 레벨 보상을 하나라도 받은 유저 수 */
    @Query(
            "SELECT COUNT(DISTINCT up.userId) FROM UserAvatarPart up WHERE up.acquireSource = "
                    + SOURCE
                    + "LEVEL AND up.acquiredAt >= :start AND up.acquiredAt < :end"
                    + " AND up.userId NOT IN :excluded")
    long countLevelGrantUsers(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("excluded") Collection<String> excluded);

    /**
     * 부위마다 — 지금 가진 유저 수(기간과 상관없다)와 그 기간에 구매로(낱개·묶음)·레벨 보상으로 지급된 수. 가진 유저가 없는 부위는 결과에 없다.
     *
     * @return 줄마다 [부위 ID(Long), 가진 유저 수(Long), 기간 안 구매 지급 수(Long), 기간 안 레벨 보상 수(Long)]
     */
    @Query(
            "SELECT up.partId, COUNT(up),"
                    + " SUM(CASE WHEN up.acquireSource IN ("
                    + SOURCE
                    + "PURCHASE, "
                    + SOURCE
                    + "BUNDLE) AND up.acquiredAt >= :start AND up.acquiredAt < :end"
                    + " THEN 1 ELSE 0 END),"
                    + " SUM(CASE WHEN up.acquireSource = "
                    + SOURCE
                    + "LEVEL AND up.acquiredAt >= :start AND up.acquiredAt < :end"
                    + " THEN 1 ELSE 0 END)"
                    + " FROM UserAvatarPart up WHERE up.userId NOT IN :excluded"
                    + " GROUP BY up.partId")
    List<Object[]> summarizeByPart(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            @Param("excluded") Collection<String> excluded);

    /**
     * 그 구매들로 얻은 부위 — 구매 이력의 "받은 부위".
     *
     * @return 줄마다 [구매 기록 ID(Long), 부위 ID(Long)] — 구매 → 부위 ID 순
     */
    @Query(
            "SELECT up.purchaseId, up.partId FROM UserAvatarPart up"
                    + " WHERE up.purchaseId IN :purchaseIds ORDER BY up.purchaseId, up.partId")
    List<Object[]> findGrantedByPurchaseIds(@Param("purchaseIds") Collection<Long> purchaseIds);
}
