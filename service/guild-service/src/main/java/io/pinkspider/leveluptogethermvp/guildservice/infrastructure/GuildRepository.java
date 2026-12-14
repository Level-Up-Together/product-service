package io.pinkspider.leveluptogethermvp.guildservice.infrastructure;

import io.pinkspider.global.translation.dto.SourceTextRow;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.domain.policy.GuildOrderKey;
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
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface GuildRepository extends JpaRepository<Guild, Long> {

    Optional<Guild> findByIdAndIsActiveTrue(Long id);

    @Query("SELECT g FROM Guild g WHERE g.visibility = :visibility AND g.isActive = true")
    Page<Guild> findByVisibilityAndIsActiveTrue(
            @Param("visibility") GuildVisibility visibility, Pageable pageable);

    @Query(
            "SELECT g FROM Guild g WHERE g.isActive = true AND "
                    + "(g.visibility = 'PUBLIC' OR g.masterId = :userId)")
    Page<Guild> findAccessibleGuilds(@Param("userId") String userId, Pageable pageable);

    @Query("SELECT g FROM Guild g WHERE g.visibility = 'PUBLIC' AND g.isActive = true")
    Page<Guild> findPublicGuilds(Pageable pageable);

    // LUT-853: 길드 홈 추천 길드 — 공개·활성 길드의 정렬 값만 읽는다. 순서(최근 활동 → 레벨 → 포인트)는
    // GuildHomeOrderPolicy 가 정하고, 그 페이지에 든 길드만 findAllById 로 조립한다(정렬한 뒤 페이지를 나눈다).
    @Query(
            "SELECT new io.pinkspider.leveluptogethermvp.guildservice.domain.policy.GuildOrderKey("
                    + "g.id, g.masterId, g.currentLevel, g.totalPoint) "
                    + "FROM Guild g WHERE g.visibility = 'PUBLIC' AND g.isActive = true")
    List<GuildOrderKey> findPublicGuildOrderKeys();

    // LUT-483: 길드 랭킹 — 누적 활동 포인트 내림차순. 동점은 먼저 도달한 길드(lastPointAt 오름차순,
    // 미적립 길드는 뒤로) → 길드 ID 순으로 안정 정렬한다. 랭킹은 서버가 정렬해 내려준다 —
    // 프론트가 앞 페이지만 받아 클라이언트 정렬하면 길드 수가 페이지를 넘는 순간 부정확해진다.
    @Query(
            "SELECT g FROM Guild g WHERE g.visibility = 'PUBLIC' AND g.isActive = true "
                    + "ORDER BY g.totalPoint DESC, "
                    + "CASE WHEN g.lastPointAt IS NULL THEN 1 ELSE 0 END ASC, "
                    + "g.lastPointAt ASC, g.id ASC")
    Page<Guild> findGuildRanking(Pageable pageable);

    @Query("SELECT g FROM Guild g WHERE g.masterId = :userId AND g.isActive = true")
    List<Guild> findByMasterId(@Param("userId") String userId);

    /** 여러 길드 ID로 활성 길드 배치 조회 (N+1 방지) */
    @Query("SELECT g FROM Guild g WHERE g.id IN :guildIds AND g.isActive = true")
    List<Guild> findByIdInAndIsActiveTrue(@Param("guildIds") List<Long> guildIds);

    boolean existsByIdAndIsActiveTrue(Long id);

    boolean existsByNameAndIsActiveTrue(String name);

    // LUT-519: 초대 링크 코드로 길드 조회 (코드는 길드당 1개·불변)
    Optional<Guild> findByInviteCode(String inviteCode);

    boolean existsByInviteCode(String inviteCode);

    @Query(
            "SELECT g FROM Guild g WHERE g.isActive = true AND "
                    + "(LOWER(g.name) LIKE LOWER(CONCAT('%', :keyword, '%')) OR "
                    + "LOWER(g.description) LIKE LOWER(CONCAT('%', :keyword, '%'))) AND "
                    + "g.visibility = 'PUBLIC'")
    Page<Guild> searchPublicGuilds(@Param("keyword") String keyword, Pageable pageable);

    /** 거점이 설정된 모든 활성 길드 조회 (거점 검증용) */
    @Query(
            "SELECT g FROM Guild g WHERE g.isActive = true "
                    + "AND g.baseLatitude IS NOT NULL AND g.baseLongitude IS NOT NULL")
    List<Guild> findAllWithHeadquarters();

    /** 특정 길드 제외, 거점이 설정된 모든 활성 길드 조회 */
    @Query(
            "SELECT g FROM Guild g WHERE g.isActive = true "
                    + "AND g.baseLatitude IS NOT NULL AND g.baseLongitude IS NOT NULL "
                    + "AND g.id != :excludeGuildId")
    List<Guild> findAllWithHeadquartersExcluding(@Param("excludeGuildId") Long excludeGuildId);

    /** 카테고리별 공개 길드 조회 (멤버 수 기준 정렬) 서브쿼리로 멤버 수 계산하여 정렬 */
    @Query(
            """
            SELECT g FROM Guild g
            WHERE g.categoryId = :categoryId
            AND g.visibility = 'PUBLIC'
            AND g.isActive = true
            ORDER BY (SELECT COUNT(m) FROM GuildMember m
                      WHERE m.guild = g AND m.status = 'ACTIVE') DESC
            """)
    List<Guild> findPublicGuildsByCategoryOrderByMemberCount(
            @Param("categoryId") Long categoryId, Pageable pageable);

    // ========== Admin Internal API 쿼리 ==========

    @Query(
            "SELECT g FROM Guild g WHERE (:keyword IS NULL OR :keyword = '' OR LOWER(g.name) LIKE"
                + " LOWER(CONCAT('%', :keyword, '%')) OR LOWER(g.description) LIKE"
                + " LOWER(CONCAT('%', :keyword, '%'))) AND (:hasCategoryFilter = false OR"
                + " g.categoryId IN :categoryIds) AND (:isActive IS NULL OR g.isActive = :isActive)"
                + " AND (:visibility IS NULL OR g.visibility = :visibility)")
    Page<Guild> searchGuildsForAdmin(
            @Param("keyword") String keyword,
            @Param("hasCategoryFilter") boolean hasCategoryFilter,
            @Param("categoryIds") List<Long> categoryIds,
            @Param("isActive") Boolean isActive,
            @Param("visibility") GuildVisibility visibility,
            Pageable pageable);

    long countByIsActiveTrue();

    long countByIsActiveFalse();

    long countByVisibility(GuildVisibility visibility);

    @Query("SELECT COUNT(g) FROM Guild g WHERE g.createdAt >= :date")
    long countByCreatedAtAfter(@Param("date") LocalDateTime date);

    @Query(
            "SELECT g.categoryId, COUNT(g) FROM Guild g WHERE g.isActive = true GROUP BY"
                    + " g.categoryId")
    List<Object[]> countGuildsByCategory();

    @Query(
            "SELECT CAST(g.createdAt AS date), COUNT(g) FROM Guild g "
                    + "WHERE g.createdAt BETWEEN :startDate AND :endDate "
                    + "GROUP BY CAST(g.createdAt AS date) "
                    + "ORDER BY CAST(g.createdAt AS date)")
    List<Object[]> countDailyNewGuilds(
            @Param("startDate") LocalDateTime startDate, @Param("endDate") LocalDateTime endDate);

    /** LUT-894 백필: 원문 언어가 비어 있는 길드를 ID 순으로 (이름·소개만, 비활성 길드 포함) */
    @Query(
            "SELECT new io.pinkspider.global.translation.dto.SourceTextRow(g.id, g.name,"
                    + " g.description) FROM Guild g WHERE g.sourceLocale IS NULL AND g.id >"
                    + " :afterId ORDER BY g.id ASC")
    List<SourceTextRow> findSourceLocaleBackfillRows(
            @Param("afterId") Long afterId, Pageable pageable);

    /** LUT-894 백필: 아직 비어 있는 행에만 원문 언어를 넣는다 (일괄 UPDATE — modified_at 그대로) */
    @Modifying
    @Transactional(transactionManager = "guildTransactionManager")
    @Query(
            "UPDATE Guild g SET g.sourceLocale = :sourceLocale WHERE g.id IN :ids AND"
                    + " g.sourceLocale IS NULL")
    int fillSourceLocale(@Param("sourceLocale") String sourceLocale, @Param("ids") List<Long> ids);

    /** LUT-947: ids 중 해체되지 않은(활성) 길드 ID — 원문 없는 번역문 정리 */
    @Query("SELECT g.id FROM Guild g WHERE g.id IN :ids AND g.isActive = true")
    List<Long> findActiveIds(@Param("ids") Collection<Long> ids);

    /**
     * LUT-969: 활성 길드의 [길드 ID, 마스터 ID] — 길드 마스터 자동 승계 배치가 오래 출석하지 않은 마스터를 찾을 때 쓴다. 신고로 정지된 길드는
     * 뺀다(운영자가 따로 처리한다).
     */
    @Query(
            "SELECT g.id, g.masterId FROM Guild g "
                    + "WHERE g.isActive = true AND g.isBanned = false ORDER BY g.id ASC")
    List<Object[]> findActiveGuildMasters();
}
