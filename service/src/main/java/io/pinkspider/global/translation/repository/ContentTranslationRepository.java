package io.pinkspider.global.translation.repository;

import io.pinkspider.global.translation.entity.ContentTranslation;
import io.pinkspider.global.translation.enums.ContentType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** 번역 캐시 Repository */
@Repository
public interface ContentTranslationRepository extends JpaRepository<ContentTranslation, Long> {

    /** 특정 콘텐츠의 특정 필드 번역 조회 */
    Optional<ContentTranslation> findByContentTypeAndContentIdAndFieldNameAndTargetLocale(
            ContentType contentType, Long contentId, String fieldName, String targetLocale);

    /** 특정 콘텐츠의 모든 번역 조회 */
    List<ContentTranslation> findByContentTypeAndContentIdAndTargetLocale(
            ContentType contentType, Long contentId, String targetLocale);

    /** 여러 콘텐츠의 모든 대상 언어 번역 (LUT-895·947: 삭제 때 기본 언어 밖 대상 언어의 Redis 키도 지우려고) */
    List<ContentTranslation> findByContentTypeAndContentIdIn(
            ContentType contentType, Collection<Long> contentIds);

    /** 특정 콘텐츠의 모든 번역 삭제 */
    @Modifying
    @Query(
            "DELETE FROM ContentTranslation ct WHERE ct.contentType = :contentType AND ct.contentId"
                    + " = :contentId")
    void deleteByContentTypeAndContentId(
            @Param("contentType") ContentType contentType, @Param("contentId") Long contentId);

    /** LUT-947: 여러 콘텐츠의 모든 번역 삭제 (원문 삭제·수정, 원문 없는 번역문 정리) */
    @Modifying
    @Query(
            "DELETE FROM ContentTranslation ct WHERE ct.contentType = :contentType AND ct.contentId"
                    + " IN :contentIds")
    int deleteByContentTypeAndContentIdIn(
            @Param("contentType") ContentType contentType,
            @Param("contentIds") Collection<Long> contentIds);

    /** LUT-947: 이 종류에서 {@code before} 보다 먼저 만든 번역 삭제 (탑 채팅 번역문 정리) */
    @Modifying
    @Query(
            "DELETE FROM ContentTranslation ct WHERE ct.contentType = :contentType AND ct.createdAt"
                    + " < :before")
    int deleteByContentTypeAndCreatedAtBefore(
            @Param("contentType") ContentType contentType, @Param("before") LocalDateTime before);

    /**
     * LUT-947: 번역문이 있는 글 ID 를 {@code afterId} 다음부터 오름차순으로 — 원문 없는 번역문 정리가 커서처럼 넘기며 읽는다(글 하나에 행이
     * 여럿이라 중복은 뺀다).
     */
    @Query(
            "SELECT DISTINCT ct.contentId FROM ContentTranslation ct WHERE ct.contentType ="
                    + " :contentType AND ct.contentId > :afterId ORDER BY ct.contentId")
    List<Long> findContentIdsAfter(
            @Param("contentType") ContentType contentType,
            @Param("afterId") Long afterId,
            Pageable pageable);

    /**
     * LUT-892: 원문 언어를 모르는 글의 감지값 조회 — 다른 대상 언어로 번역하며 Google 이 감지해 둔 원문 언어가 있는 행들. 호출부가 원문 해시로 지금 글과
     * 같은 행만 고른다.
     */
    List<ContentTranslation> findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
            ContentType contentType, String fieldName, Collection<Long> contentIds);

    /** 원문 해시로 번역 조회 (캐시 유효성 검증용) */
    Optional<ContentTranslation>
            findByContentTypeAndContentIdAndFieldNameAndTargetLocaleAndOriginalHash(
                    ContentType contentType,
                    Long contentId,
                    String fieldName,
                    String targetLocale,
                    String originalHash);
}
