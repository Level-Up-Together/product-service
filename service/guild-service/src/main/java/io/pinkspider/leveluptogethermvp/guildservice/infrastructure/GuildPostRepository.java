package io.pinkspider.leveluptogethermvp.guildservice.infrastructure;

import io.pinkspider.global.translation.dto.SourceTextRow;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildPost;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildPostType;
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
public interface GuildPostRepository extends JpaRepository<GuildPost, Long> {

    Optional<GuildPost> findByIdAndIsDeletedFalse(Long id);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.isDeleted = false "
                    + "ORDER BY p.isPinned DESC, p.createdAt DESC")
    Page<GuildPost> findByGuildIdOrderByPinnedAndCreatedAt(
            @Param("guildId") Long guildId, Pageable pageable);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.postType = :postType AND"
                    + " p.isDeleted = false ORDER BY p.isPinned DESC, p.createdAt DESC")
    Page<GuildPost> findByGuildIdAndPostType(
            @Param("guildId") Long guildId,
            @Param("postType") GuildPostType postType,
            Pageable pageable);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.isPinned = true AND"
                    + " p.isDeleted = false ORDER BY p.createdAt DESC")
    List<GuildPost> findPinnedPosts(@Param("guildId") Long guildId);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.postType = 'NOTICE' AND"
                    + " p.isDeleted = false ORDER BY p.isPinned DESC, p.createdAt DESC")
    List<GuildPost> findNotices(@Param("guildId") Long guildId);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.isDeleted = false AND "
                    + "(LOWER(p.title) LIKE LOWER(CONCAT('%', :keyword, '%')) OR "
                    + "LOWER(p.content) LIKE LOWER(CONCAT('%', :keyword, '%'))) "
                    + "ORDER BY p.createdAt DESC")
    Page<GuildPost> searchPosts(
            @Param("guildId") Long guildId, @Param("keyword") String keyword, Pageable pageable);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.authorId = :authorId AND p.isDeleted = false "
                    + "ORDER BY p.createdAt DESC")
    Page<GuildPost> findByAuthorId(@Param("authorId") String authorId, Pageable pageable);

    @Query("SELECT COUNT(p) FROM GuildPost p WHERE p.guild.id = :guildId AND p.isDeleted = false")
    long countByGuildId(@Param("guildId") Long guildId);

    @Modifying
    @Transactional(transactionManager = "guildTransactionManager")
    @Query("UPDATE GuildPost p SET p.authorNickname = :nickname WHERE p.authorId = :userId")
    int updateAuthorNicknameByUserId(
            @Param("userId") String userId, @Param("nickname") String nickname);

    // ========== Admin Internal API 쿼리 ==========

    @Query("SELECT p FROM GuildPost p WHERE p.guild.id = :guildId ORDER BY p.createdAt DESC")
    Page<GuildPost> findByGuildIdOrderByCreatedAtDesc(
            @Param("guildId") Long guildId, Pageable pageable);

    @Query("SELECT p FROM GuildPost p WHERE p.guild.id = :guildId ORDER BY p.createdAt DESC")
    List<GuildPost> findAllByGuildId(@Param("guildId") Long guildId);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.isDeleted = false "
                    + "ORDER BY p.isPinned DESC, p.createdAt DESC")
    List<GuildPost> findByGuildIdAndNotDeleted(@Param("guildId") Long guildId);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.isDeleted = false "
                    + "ORDER BY p.isPinned DESC, p.createdAt DESC")
    Page<GuildPost> findByGuildIdAndNotDeletedPaged(
            @Param("guildId") Long guildId, Pageable pageable);

    @Query("SELECT p FROM GuildPost p WHERE p.id = :id AND p.guild.id = :guildId")
    Optional<GuildPost> findByIdAndGuildId(@Param("id") Long id, @Param("guildId") Long guildId);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.postType = :postType "
                    + "AND p.isDeleted = false ORDER BY p.createdAt DESC")
    Page<GuildPost> findByGuildIdAndPostTypeForAdmin(
            @Param("guildId") Long guildId,
            @Param("postType") GuildPostType postType,
            Pageable pageable);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.isDeleted = true "
                    + "ORDER BY p.deletedAt DESC")
    Page<GuildPost> findDeletedByGuildId(@Param("guildId") Long guildId, Pageable pageable);

    @Query(
            "SELECT p FROM GuildPost p WHERE p.guild.id = :guildId AND p.isDeleted = false AND "
                    + "(LOWER(p.title) LIKE LOWER(CONCAT('%', :keyword, '%')) OR "
                    + "LOWER(p.content) LIKE LOWER(CONCAT('%', :keyword, '%'))) "
                    + "ORDER BY p.isPinned DESC, p.createdAt DESC")
    Page<GuildPost> searchPostsForAdmin(
            @Param("guildId") Long guildId, @Param("keyword") String keyword, Pageable pageable);

    @Query("SELECT COUNT(p) FROM GuildPost p WHERE p.guild.id = :guildId AND p.isDeleted = false")
    long countByGuildIdAndNotDeleted(@Param("guildId") Long guildId);

    /** LUT-892 백필: 원문 언어가 비어 있는 길드 글을 ID 순으로 (제목·본문만, 삭제된 글 포함) */
    @Query(
            "SELECT new io.pinkspider.global.translation.dto.SourceTextRow(p.id, p.title,"
                + " p.content) FROM GuildPost p WHERE p.sourceLocale IS NULL AND p.id > :afterId"
                + " ORDER BY p.id ASC")
    List<SourceTextRow> findSourceLocaleBackfillRows(
            @Param("afterId") Long afterId, Pageable pageable);

    /** LUT-892 백필: 아직 비어 있는 행에만 원문 언어를 넣는다 (일괄 UPDATE — modified_at 그대로) */
    @Modifying
    @Transactional(transactionManager = "guildTransactionManager")
    @Query(
            "UPDATE GuildPost p SET p.sourceLocale = :sourceLocale WHERE p.id IN :ids AND"
                    + " p.sourceLocale IS NULL")
    int fillSourceLocale(@Param("sourceLocale") String sourceLocale, @Param("ids") List<Long> ids);

    /** LUT-947: ids 중 지워지지 않은 길드 글 ID — 원문 없는 번역문 정리 */
    @Query(
            "SELECT p.id FROM GuildPost p WHERE p.id IN :ids AND (p.isDeleted IS NULL OR"
                    + " p.isDeleted = false)")
    List<Long> findLiveIds(@Param("ids") Collection<Long> ids);
}
