package io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserStatsRepository extends JpaRepository<UserStats, Long> {

    Optional<UserStats> findByUserId(String userId);

    // 랭킹 포인트 기준 정렬
    Page<UserStats> findAllByOrderByRankingPointsDesc(Pageable pageable);

    // 미션 완료 횟수 기준 정렬
    Page<UserStats> findAllByOrderByTotalMissionCompletionsDesc(Pageable pageable);

    // 최대 연속일 기준 정렬
    Page<UserStats> findAllByOrderByMaxStreakDesc(Pageable pageable);

    // 업적 완료 수 기준 정렬
    Page<UserStats> findAllByOrderByTotalAchievementsCompletedDesc(Pageable pageable);

    // 유저의 랭킹 순위 조회
    @Query(
            "SELECT COUNT(us) + 1 FROM UserStats us WHERE us.rankingPoints > (SELECT"
                    + " us2.rankingPoints FROM UserStats us2 WHERE us2.userId = :userId)")
    Long findUserRank(@Param("userId") String userId);

    /**
     * 랭킹 포인트 기준으로 사용자의 순위 계산
     *
     * @param rankingPoints 기준 랭킹 포인트
     * @return 해당 포인트보다 높은 사용자 수 + 1
     */
    @Query("SELECT COUNT(us) + 1 FROM UserStats us WHERE us.rankingPoints > :rankingPoints")
    long calculateRank(@Param("rankingPoints") long rankingPoints);

    /** 전체 사용자 수 조회 (랭킹 퍼센타일 계산용) */
    @Query("SELECT COUNT(us) FROM UserStats us")
    long countTotalUsers();

    /**
     * LUT-890: "준 좋아요" 누적 수를 원자적으로 +1 한다. 읽고-더하고-쓰기(엔티티 변경 감지)로 하면 같은 유저가 서로 다른 대상에 동시에 눌렀을 때 한 건을
     * 잃는다.
     *
     * @return 바뀐 행 수 — 0 이면 그 유저의 user_stats 행이 아직 없다(만든 뒤 다시 부른다)
     */
    @Modifying
    @Query(
            value =
                    "UPDATE user_stats SET total_likes_given = total_likes_given + 1,"
                            + " modified_at = CURRENT_TIMESTAMP WHERE user_id = :userId",
            nativeQuery = true)
    int incrementLikesGiven(@Param("userId") String userId);

    /** LUT-890: "준 좋아요" 누적 수 — 엔티티(1차 캐시)를 거치지 않고 방금 UPDATE 한 값을 읽는다. 행이 없으면 empty */
    @Query(
            value = "SELECT total_likes_given FROM user_stats WHERE user_id = :userId",
            nativeQuery = true)
    Optional<Long> findTotalLikesGiven(@Param("userId") String userId);

    /**
     * LUT-890 백필: 주어진 유저들의 "준 좋아요" 누적 수를 기록(like_given_log) 수로 맞춘다. 이미 같은 유저는 건드리지 않아 다시 돌리면 0 이
     * 나온다.
     *
     * @return 누적 수가 바뀐 유저 수
     */
    @Modifying
    @Query(
            value =
                    "UPDATE user_stats SET total_likes_given = (SELECT COUNT(*) FROM like_given_log"
                        + " l WHERE l.user_id = user_stats.user_id), modified_at ="
                        + " CURRENT_TIMESTAMP WHERE user_id IN (:userIds) AND total_likes_given <>"
                        + " (SELECT COUNT(*) FROM like_given_log l WHERE l.user_id ="
                        + " user_stats.user_id)",
            nativeQuery = true)
    int syncLikesGivenToLog(@Param("userIds") Collection<String> userIds);
}
