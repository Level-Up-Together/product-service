package io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.TermVersion;
import java.time.LocalDateTime;

/**
 * 어드민 약관 버전 응답. LUT-950: {@code content_en}·{@code content_ja}·{@code content_ar}·{@code
 * content_zh} = 본문 번역본(없으면 null, 목록용 {@link #fromSimple} 에서는 늘 null — 본문처럼).
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TermVersionAdminResponse(
        Long id,
        Long termsId,
        String termsCode,
        String termsTitle,
        String version,
        String content,
        String status,
        LocalDateTime publishedAt,
        String createdBy,
        LocalDateTime createdAt,
        LocalDateTime modifiedAt,
        String contentEn,
        String contentJa,
        String contentAr,
        String contentZh) {

    public static TermVersionAdminResponse from(TermVersion entity) {
        return new TermVersionAdminResponse(
                entity.getId(),
                entity.getTerms().getId(),
                entity.getTerms().getCode(),
                entity.getTerms().getTitle(),
                entity.getVersion(),
                entity.getContent(),
                entity.getStatus() != null ? entity.getStatus().name() : null,
                entity.getPublishedAt(),
                entity.getCreatedBy(),
                entity.getCreatedAt(),
                entity.getModifiedAt(),
                entity.getContentEn(),
                entity.getContentJa(),
                entity.getContentAr(),
                entity.getContentZh());
    }

    public static TermVersionAdminResponse fromSimple(TermVersion entity) {
        return new TermVersionAdminResponse(
                entity.getId(),
                null,
                null,
                null,
                entity.getVersion(),
                null,
                entity.getStatus() != null ? entity.getStatus().name() : null,
                entity.getPublishedAt(),
                entity.getCreatedBy(),
                entity.getCreatedAt(),
                null,
                null,
                null,
                null,
                null);
    }
}
