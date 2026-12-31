package io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.ExperienceHistory;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ExperienceHistoryRepository extends JpaRepository<ExperienceHistory, Long> {

    Page<ExperienceHistory> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    List<ExperienceHistory> findByUserIdAndSourceType(String userId, ExpSourceType sourceType);

    @Query("SELECT SUM(eh.expAmount) FROM ExperienceHistory eh WHERE eh.userId = :userId")
    Long sumExpByUserId(@Param("userId") String userId);

    @Query(
            "SELECT SUM(eh.expAmount) FROM ExperienceHistory eh WHERE eh.userId = :userId AND"
                    + " eh.sourceType = :sourceType")
    Long sumExpByUserIdAndSourceType(
            @Param("userId") String userId, @Param("sourceType") ExpSourceType sourceType);

    /**
     * 특정 기간 동안 가장 많은 경험치를 획득한 사용자 목록 (Top N) 오늘의 플레이어 기능에 사용 (어제 00:00 ~ 23:59 기준) categoryName이 있는
     * 경험치만 포함 (모든 카테고리 MVP)
     */
    @Query(
            """
SELECT eh.userId, SUM(eh.expAmount) as totalExp
FROM ExperienceHistory eh
WHERE eh.createdAt >= :startDate AND eh.createdAt < :endDate
AND eh.categoryName IS NOT NULL
AND (eh.expAmount > 0 OR eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL, io.pinkspider.global.enums.ExpSourceType.DAILY_MISSION_MILESTONE))
GROUP BY eh.userId
HAVING SUM(eh.expAmount) > 0
ORDER BY totalExp DESC
""")
    List<Object[]> findTopExpGainersByPeriod(
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            Pageable pageable);

    /** 카테고리별 경험치 합계로 사용자 랭킹 조회 카테고리별 레벨 랭킹 기능에 사용 */
    @Query(
            """
SELECT eh.userId, SUM(eh.expAmount) as totalCategoryExp
FROM ExperienceHistory eh
WHERE eh.categoryName = :categoryName
AND (eh.expAmount > 0 OR eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL, io.pinkspider.global.enums.ExpSourceType.DAILY_MISSION_MILESTONE))
GROUP BY eh.userId
HAVING SUM(eh.expAmount) > 0
ORDER BY totalCategoryExp DESC
""")
    Page<Object[]> findUserExpRankingByCategory(
            @Param("categoryName") String categoryName, Pageable pageable);

    /**
     * LUT-297: 기간 내 획득 경험치 합계로 사용자 랭킹 조회 (주간/월간 랭킹용). 전체 소스(미션/출석/업적 등) 합산 — 전체 레벨
     * 랭킹(UserExperience.totalExp)과 동일한 범위.
     */
    @Query(
            """
SELECT eh.userId, SUM(eh.expAmount) as totalPeriodExp
FROM ExperienceHistory eh
WHERE eh.createdAt >= :startDate AND eh.createdAt < :endDate
AND (eh.expAmount > 0 OR eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL, io.pinkspider.global.enums.ExpSourceType.DAILY_MISSION_MILESTONE))
GROUP BY eh.userId
HAVING SUM(eh.expAmount) > 0
ORDER BY totalPeriodExp DESC
""")
    List<Object[]> findUserExpRankingByPeriod(
            @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    /**
     * LUT-833: 주어진 유저들의 기간 내 획득 경험치 합계 (친구 랭킹용). 그 기간에 얻은 것이 없는 유저는 행이 없다 — 호출하는 쪽이 0 으로 채운다. 합계
     * 기준은 {@link #findUserExpRankingByPeriod} 와 같다.
     */
    @Query(
            """
SELECT eh.userId, SUM(eh.expAmount)
FROM ExperienceHistory eh
WHERE eh.userId IN :userIds
AND eh.createdAt >= :startDate AND eh.createdAt < :endDate
AND (eh.expAmount > 0 OR eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL, io.pinkspider.global.enums.ExpSourceType.DAILY_MISSION_MILESTONE))
GROUP BY eh.userId
HAVING SUM(eh.expAmount) > 0
""")
    List<Object[]> findUserExpByPeriodAndUserIdIn(
            @Param("userIds") Collection<String> userIds,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /** 특정 카테고리의 전체 사용자 수 조회 */
    @Query(
            """
SELECT COUNT(DISTINCT eh.userId)
FROM ExperienceHistory eh
WHERE eh.categoryName = :categoryName
AND (eh.expAmount > 0 OR eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL, io.pinkspider.global.enums.ExpSourceType.DAILY_MISSION_MILESTONE))
""")
    long countUsersByCategory(@Param("categoryName") String categoryName);

    /** 특정 카테고리 + 기간 동안 가장 많은 경험치를 획득한 사용자 목록 (Top N) 카테고리별 오늘의 플레이어 기능에 사용 */
    @Query(
            """
SELECT eh.userId, SUM(eh.expAmount) as totalExp
FROM ExperienceHistory eh
WHERE eh.categoryName = :categoryName
AND eh.createdAt >= :startDate AND eh.createdAt < :endDate
AND (eh.expAmount > 0 OR eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL, io.pinkspider.global.enums.ExpSourceType.DAILY_MISSION_MILESTONE))
GROUP BY eh.userId
HAVING SUM(eh.expAmount) > 0
ORDER BY totalExp DESC
""")
    List<Object[]> findTopExpGainersByCategoryAndPeriod(
            @Param("categoryName") String categoryName,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            Pageable pageable);

    /** 특정 기간 동안 사용자의 총 경험치 합계 조회 */
    @Query(
            """
SELECT GREATEST(COALESCE(SUM(eh.expAmount), 0), 0)
FROM ExperienceHistory eh
WHERE eh.userId = :userId
AND eh.createdAt >= :startDate AND eh.createdAt < :endDate
AND (eh.expAmount > 0 OR eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL, io.pinkspider.global.enums.ExpSourceType.DAILY_MISSION_MILESTONE))
""")
    Long sumExpByUserIdAndPeriod(
            @Param("userId") String userId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /**
     * QA-217: 기간 내 사용자의 일별 획득 경험치 합계 (사용자 타임존 기준 날짜 버킷). 오늘의 MVP(findTopExpGainersByPeriod)와 동일 필터로
     * 캘린더 표기를 MVP와 일치시킨다. created_at 은 UTC 저장이므로 타임존 변환 후 날짜로 그룹핑한다.
     */
    @Query(
            value =
                    """
SELECT CAST(eh.created_at AT TIME ZONE 'UTC' AT TIME ZONE :timezone AS DATE) AS day,
       SUM(eh.exp_amount) AS total_exp
FROM experience_history eh
WHERE eh.user_id = :userId
AND eh.created_at >= :startDate AND eh.created_at < :endDate
AND eh.category_name IS NOT NULL
AND (eh.exp_amount > 0 OR eh.source_type IN ('MISSION_CANCEL', 'DAILY_MISSION_MILESTONE'))
GROUP BY day
HAVING SUM(eh.exp_amount) > 0
""",
            nativeQuery = true)
    List<Object[]> sumDailyExpByUserIdAndPeriod(
            @Param("userId") String userId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("timezone") String timezone);

    /**
     * LUT-568: 기간 내 사용자의 미션 외 보상 행 — (사용자 타임존 날짜, 출처, 출처 ID) 단위 순합. 출석(EVENT)과 일일 체크 미션
     * 마일스톤(DAILY_MISSION_MILESTONE)만 대상이며, saga 보상으로 환수된 건은 합이 0 이하가 되어 제외된다. 캘린더 날짜별 보상 행 표기용.
     */
    @Query(
            value =
                    """
SELECT CAST(eh.created_at AT TIME ZONE 'UTC' AT TIME ZONE :timezone AS DATE) AS day,
       eh.source_type AS source_type,
       eh.source_id AS source_id,
       SUM(eh.exp_amount) AS total_exp
FROM experience_history eh
WHERE eh.user_id = :userId
AND eh.created_at >= :startDate AND eh.created_at < :endDate
AND eh.source_type IN ('EVENT', 'DAILY_MISSION_MILESTONE')
GROUP BY day, eh.source_type, eh.source_id
HAVING SUM(eh.exp_amount) > 0
ORDER BY day, eh.source_type, eh.source_id
""",
            nativeQuery = true)
    List<Object[]> findDailyRewardsByUserIdAndPeriod(
            @Param("userId") String userId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("timezone") String timezone);

    /** 특정 기간 동안 사용자보다 경험치가 많은 사용자 수 조회 (순위 계산용) */
    @Query(
            value =
                    """
SELECT COUNT(*) FROM (
    SELECT eh.user_id, SUM(eh.exp_amount) as total_exp
    FROM experience_history eh
    WHERE eh.created_at >= :startDate AND eh.created_at < :endDate
    AND eh.category_name IS NOT NULL
    AND (eh.exp_amount > 0 OR eh.source_type IN ('MISSION_CANCEL', 'DAILY_MISSION_MILESTONE'))
    GROUP BY eh.user_id
    HAVING SUM(eh.exp_amount) > :myExp
) sub
""",
            nativeQuery = true)
    Long countUsersWithMoreExpByPeriod(
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("myExp") Long myExp);

    /** 특정 기간 + 카테고리 동안 사용자의 총 경험치 합계 조회 */
    @Query(
            """
SELECT GREATEST(COALESCE(SUM(eh.expAmount), 0), 0)
FROM ExperienceHistory eh
WHERE eh.userId = :userId
AND eh.categoryName = :categoryName
AND eh.createdAt >= :startDate AND eh.createdAt < :endDate
AND (eh.expAmount > 0 OR eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL, io.pinkspider.global.enums.ExpSourceType.DAILY_MISSION_MILESTONE))
""")
    Long sumExpByUserIdAndCategoryAndPeriod(
            @Param("userId") String userId,
            @Param("categoryName") String categoryName,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /** 특정 기간 + 카테고리 동안 사용자보다 경험치가 많은 사용자 수 조회 (순위 계산용) */
    @Query(
            value =
                    """
SELECT COUNT(*) FROM (
    SELECT eh.user_id, SUM(eh.exp_amount) as total_exp
    FROM experience_history eh
    WHERE eh.category_name = :categoryName
    AND eh.created_at >= :startDate AND eh.created_at < :endDate
    AND (eh.exp_amount > 0 OR eh.source_type IN ('MISSION_CANCEL', 'DAILY_MISSION_MILESTONE'))
    GROUP BY eh.user_id
    HAVING SUM(eh.exp_amount) > :myExp
) sub
""",
            nativeQuery = true)
    Long countUsersWithMoreExpByCategoryAndPeriod(
            @Param("categoryName") String categoryName,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("myExp") Long myExp);

    /** 특정 사용자의 카테고리별 경험치 통계 (기간) MVP 히스토리 저장 시 사용 */
    @Query(
            """
SELECT eh.categoryName, eh.categoryName as categoryId,
       SUM(eh.expAmount) as totalExp, SUM(CASE WHEN eh.expAmount > 0 THEN 1 ELSE -1 END) as activityCount
FROM ExperienceHistory eh
WHERE eh.userId = :userId
AND eh.createdAt >= :startDate AND eh.createdAt < :endDate
AND eh.categoryName IS NOT NULL
AND (eh.expAmount > 0 OR eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL, io.pinkspider.global.enums.ExpSourceType.DAILY_MISSION_MILESTONE))
GROUP BY eh.categoryName
HAVING SUM(eh.expAmount) > 0
ORDER BY totalExp DESC
""")
    List<Object[]> findUserCategoryExpByPeriod(
            @Param("userId") String userId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /** 경험치 Top N 사용자 (Admin - 전체 경험치, 카테고리 필터 없음) */
    @Query(
            """
            SELECT eh.userId, SUM(eh.expAmount) as totalExp
            FROM ExperienceHistory eh
            WHERE eh.createdAt >= :startDate AND eh.createdAt < :endDate
            GROUP BY eh.userId
            ORDER BY totalExp DESC
            """)
    List<Object[]> findTopExpGainersAllByPeriod(
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            Pageable pageable);

    /** 경험치 Top N 사용자 (Admin - 특정 사용자 제외) */
    @Query(
            """
            SELECT eh.userId, SUM(eh.expAmount) as totalExp
            FROM ExperienceHistory eh
            WHERE eh.createdAt >= :startDate AND eh.createdAt < :endDate
            AND eh.userId NOT IN :excludedUserIds
            GROUP BY eh.userId
            ORDER BY totalExp DESC
            """)
    List<Object[]> findTopExpGainersAllByPeriodExcluding(
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("excludedUserIds") List<String> excludedUserIds,
            Pageable pageable);

    /**
     * 카테고리별 미션 수행 통계 (Admin). LUT-860: 취소한 수행(MISSION_CANCEL 음수 행)은 건수와 경험치에서 뺀다 — 남은 건수가 없는 카테고리는
     * 목록에서 빠진다.
     */
    @Query(
            """
SELECT eh.categoryName,
       SUM(CASE WHEN eh.sourceType = io.pinkspider.global.enums.ExpSourceType.MISSION_EXECUTION
                THEN 1 ELSE -1 END) as executionCount,
       SUM(eh.expAmount) as totalExp
FROM ExperienceHistory eh
WHERE eh.createdAt >= :startDate AND eh.createdAt < :endDate
AND eh.sourceType IN (io.pinkspider.global.enums.ExpSourceType.MISSION_EXECUTION,
                      io.pinkspider.global.enums.ExpSourceType.MISSION_CANCEL)
AND eh.categoryName IS NOT NULL
GROUP BY eh.categoryName
HAVING SUM(CASE WHEN eh.sourceType = io.pinkspider.global.enums.ExpSourceType.MISSION_EXECUTION
                THEN 1 ELSE -1 END) > 0
ORDER BY executionCount DESC
""")
    List<Object[]> findCategoryMissionStatsByPeriod(
            @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    /** LUT-860: 기간 안에 그 출처·출처 ID 로 기록된 경험치 순합 (지급 − 회수) — 일일 마일스톤 보너스가 남아 있는지 볼 때 쓴다 */
    @Query(
            """
            SELECT COALESCE(SUM(eh.expAmount), 0)
            FROM ExperienceHistory eh
            WHERE eh.userId = :userId
            AND eh.sourceType = :sourceType
            AND eh.sourceId = :sourceId
            AND eh.createdAt >= :startDate AND eh.createdAt < :endDate
            """)
    Long sumExpByUserIdAndSourceAndPeriod(
            @Param("userId") String userId,
            @Param("sourceType") ExpSourceType sourceType,
            @Param("sourceId") Long sourceId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /** LUT-454: 특정 레벨(등급 문턱)에 처음 도달한 시각 — 등급 도달 이력용 */
    @Query(
            "SELECT MIN(eh.createdAt) FROM ExperienceHistory eh "
                    + "WHERE eh.userId = :userId AND eh.levelAfter >= :level")
    LocalDateTime findFirstReachedAt(@Param("userId") String userId, @Param("level") int level);

    /** 멱등 키로 지급한 행 — 같은 키로 이미 지급했는지 볼 때 쓴다 */
    Optional<ExperienceHistory> findByIdempotencyKey(String idempotencyKey);

    /**
     * 지급 행의 멱등 키를 "사용 끝" 값으로 바꾼다. 키가 아직 그대로일 때만 바뀐다 — 되돌리기가 동시에 두 번 와도 한쪽만 1행을 받는다.
     *
     * @return 바뀐 행 수(1 = 이번에 바꿈, 0 = 이미 바뀌었거나 없음)
     */
    @Modifying
    @Query(
            "UPDATE ExperienceHistory eh SET eh.idempotencyKey = :releasedKey "
                    + "WHERE eh.id = :id AND eh.idempotencyKey = :idempotencyKey")
    int releaseIdempotencyKey(
            @Param("id") Long id,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("releasedKey") String releasedKey);
}
