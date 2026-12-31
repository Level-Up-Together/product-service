package io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure;

import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserExperienceRepository extends JpaRepository<UserExperience, Long> {

    Optional<UserExperience> findByUserId(String userId);

    boolean existsByUserId(String userId);

    /** 레벨 기준 랭킹 조회 (레벨 내림차순, 동일 레벨 시 총 경험치 내림차순) */
    Page<UserExperience> findAllByOrderByCurrentLevelDescTotalExpDesc(Pageable pageable);

    /** QA-206: 레벨 기준 전체 랭킹(페이징 없음). 탈퇴자 제외 + 동점 공동순위를 전체 모수 기준으로 계산하기 위해 사용한다. */
    List<UserExperience> findAllByOrderByCurrentLevelDescTotalExpDesc();

    /** 특정 사용자의 레벨 기준 랭킹 순위 계산 */
    @Query(
            """
            SELECT COUNT(ue) + 1 FROM UserExperience ue
            WHERE ue.currentLevel > :level
               OR (ue.currentLevel = :level AND ue.totalExp > :totalExp)
            """)
    long calculateLevelRank(@Param("level") int level, @Param("totalExp") int totalExp);

    /** 활성 사용자만 대상으로 레벨 기준 랭킹 순위 계산 */
    @Query(
            """
            SELECT COUNT(ue) + 1 FROM UserExperience ue
            WHERE ue.userId IN :activeUserIds
              AND (ue.currentLevel > :level
                   OR (ue.currentLevel = :level AND ue.totalExp > :totalExp))
            """)
    long calculateLevelRankAmongActiveUsers(
            @Param("level") int level,
            @Param("totalExp") int totalExp,
            @Param("activeUserIds") List<String> activeUserIds);

    /** 전체 사용자 수 (경험치 테이블 기준) */
    @Query("SELECT COUNT(ue) FROM UserExperience ue")
    long countTotalUsers();

    /** 여러 사용자의 경험치 정보 배치 조회 (N+1 방지) */
    @Query("SELECT ue FROM UserExperience ue WHERE ue.userId IN :userIds")
    List<UserExperience> findByUserIdIn(@Param("userIds") List<String> userIds);

    /**
     * 그 레벨 이상인 유저를 유저 ID 순으로 이어서 읽는다(커서) — 아바타 레벨 보상 채우기가 쓴다. 처음에는 {@code afterUserId} 에 빈 문자열을
     * 넘기고, 다음부터는 앞에서 읽은 마지막 유저 ID 를 넘긴다.
     */
    @Query(
            "SELECT ue FROM UserExperience ue WHERE ue.currentLevel >= :minLevel"
                    + " AND ue.userId > :afterUserId ORDER BY ue.userId")
    List<UserExperience> findAtLeastLevelAfter(
            @Param("minLevel") int minLevel,
            @Param("afterUserId") String afterUserId,
            Pageable pageable);
}
