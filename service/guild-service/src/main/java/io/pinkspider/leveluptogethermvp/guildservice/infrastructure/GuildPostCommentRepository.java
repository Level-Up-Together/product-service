package io.pinkspider.leveluptogethermvp.guildservice.infrastructure;

import io.pinkspider.global.translation.dto.SourceTextRow;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildPostComment;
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
public interface GuildPostCommentRepository extends JpaRepository<GuildPostComment, Long> {

    Optional<GuildPostComment> findByIdAndIsDeletedFalse(Long id);

    @Query(
            "SELECT c FROM GuildPostComment c WHERE c.post.id = :postId AND c.parent IS NULL AND"
                    + " c.isDeleted = false ORDER BY c.createdAt ASC")
    Page<GuildPostComment> findRootCommentsByPostId(
            @Param("postId") Long postId, Pageable pageable);

    @Query(
            "SELECT c FROM GuildPostComment c WHERE c.post.id = :postId AND c.isDeleted = false "
                    + "ORDER BY c.createdAt ASC")
    List<GuildPostComment> findAllByPostId(@Param("postId") Long postId);

    @Query(
            "SELECT c FROM GuildPostComment c WHERE c.parent.id = :parentId AND c.isDeleted = false"
                    + " ORDER BY c.createdAt ASC")
    List<GuildPostComment> findRepliesByParentId(@Param("parentId") Long parentId);

    @Query(
            "SELECT COUNT(c) FROM GuildPostComment c WHERE c.post.id = :postId AND c.isDeleted ="
                    + " false")
    long countByPostId(@Param("postId") Long postId);

    @Query(
            "SELECT c FROM GuildPostComment c WHERE c.authorId = :authorId AND c.isDeleted = false "
                    + "ORDER BY c.createdAt DESC")
    Page<GuildPostComment> findByAuthorId(@Param("authorId") String authorId, Pageable pageable);

    @Modifying
    @Transactional(transactionManager = "guildTransactionManager")
    @Query("UPDATE GuildPostComment c SET c.authorNickname = :nickname WHERE c.authorId = :userId")
    int updateAuthorNicknameByUserId(
            @Param("userId") String userId, @Param("nickname") String nickname);

    // ========== Admin Internal API 쿼리 ==========

    @Query("SELECT c FROM GuildPostComment c WHERE c.post.id = :postId ORDER BY c.createdAt ASC")
    Page<GuildPostComment> findByPostIdOrderByCreatedAtAsc(
            @Param("postId") Long postId, Pageable pageable);

    @Query(
            "SELECT c FROM GuildPostComment c WHERE c.post.id = :postId AND c.isDeleted = false"
                    + " ORDER BY c.createdAt ASC")
    Page<GuildPostComment> findByPostIdAndNotDeletedPaged(
            @Param("postId") Long postId, Pageable pageable);

    @Query(
            "SELECT c FROM GuildPostComment c WHERE c.post.id = :postId AND c.isDeleted = true"
                    + " ORDER BY c.deletedAt DESC")
    Page<GuildPostComment> findDeletedByPostId(@Param("postId") Long postId, Pageable pageable);

    @Query("SELECT c FROM GuildPostComment c WHERE c.post.id = :postId AND c.id = :commentId")
    Optional<GuildPostComment> findByIdAndPostId(
            @Param("commentId") Long commentId, @Param("postId") Long postId);

    @Query(
            "SELECT c FROM GuildPostComment c JOIN c.post p WHERE p.guild.id = :guildId ORDER BY"
                    + " c.createdAt DESC")
    Page<GuildPostComment> findAllByGuildId(@Param("guildId") Long guildId, Pageable pageable);

    @Query(
            "SELECT COUNT(c) FROM GuildPostComment c WHERE c.post.id = :postId AND c.isDeleted ="
                    + " false")
    long countByPostIdAndNotDeleted(@Param("postId") Long postId);

    @Query(
            "SELECT COUNT(c) FROM GuildPostComment c JOIN c.post p WHERE p.guild.id = :guildId AND"
                    + " c.isDeleted = false")
    long countByGuildIdAndNotDeleted(@Param("guildId") Long guildId);

    /** LUT-892 백필: 원문 언어가 비어 있는 길드 댓글을 ID 순으로 (삭제된 댓글 포함 — 내용이 그대로 남는다) */
    @Query(
            "SELECT new io.pinkspider.global.translation.dto.SourceTextRow(c.id, c.content) FROM"
                + " GuildPostComment c WHERE c.sourceLocale IS NULL AND c.id > :afterId ORDER BY"
                + " c.id ASC")
    List<SourceTextRow> findSourceLocaleBackfillRows(
            @Param("afterId") Long afterId, Pageable pageable);

    /** LUT-892 백필: 아직 비어 있는 행에만 원문 언어를 넣는다 (일괄 UPDATE — modified_at 그대로) */
    @Modifying
    @Transactional(transactionManager = "guildTransactionManager")
    @Query(
            "UPDATE GuildPostComment c SET c.sourceLocale = :sourceLocale WHERE c.id IN :ids AND"
                    + " c.sourceLocale IS NULL")
    int fillSourceLocale(@Param("sourceLocale") String sourceLocale, @Param("ids") List<Long> ids);

    /** LUT-947: ids 중 지워지지 않은 길드 댓글 ID — 원문 없는 번역문 정리 */
    @Query(
            "SELECT c.id FROM GuildPostComment c WHERE c.id IN :ids AND (c.isDeleted IS NULL OR"
                    + " c.isDeleted = false)")
    List<Long> findLiveIds(@Param("ids") Collection<Long> ids);
}
