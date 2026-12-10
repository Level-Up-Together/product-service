package io.pinkspider.leveluptogethermvp.userservice.terms.domain.response;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.userservice.terms.domain.policy.TermsLocalePolicy;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 최근 약관 목록 응답 DTO - Native Query 결과 매핑용 class-based DTO - Interface projection 대신 class 사용
 * (TupleBackedMap 버그 방지)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class RecentTermsResponseDto {

    private String termId;
    private String termTitle;
    private String code;
    private String type;
    private Boolean isRequired;
    private String versionId;
    private String version;
    private String createdAt;

    /** 한국어 정본 본문 (LUT-950 뒤에도 뜻을 바꾸지 않는다 — 화면에 보여 줄 본문은 {@link #localizedContent}) */
    private String content;

    /** LUT-950: 보여 줄 언어의 제목 — 요청 언어 → 영어 → 한국어 정본 순 */
    private String localizedTitle;

    /** LUT-950: 보여 줄 언어의 본문 — 요청 언어 → 영어 → 한국어 정본 순 */
    private String localizedContent;

    /** LUT-950: {@link #localizedContent} 의 실제 언어 (ko·en·ja·ar·zh) */
    private String contentLocale;

    /** LUT-950: {@link #localizedContent} 가 번역본인가 (한국어 정본이 아니면 true) */
    private Boolean isTranslation;

    // Native query 결과 매핑을 위한 생성자 (컬럼 순서대로)
    public RecentTermsResponseDto(
            Number termId,
            String termTitle,
            String code,
            String type,
            Boolean isRequired,
            Number versionId,
            String version,
            Object createdAt,
            String content) {
        this.termId = termId != null ? termId.toString() : null;
        this.termTitle = termTitle;
        this.code = code;
        this.type = type;
        this.isRequired = isRequired != null ? isRequired : false;
        this.versionId = versionId != null ? versionId.toString() : null;
        this.version = version;
        this.createdAt = createdAt != null ? createdAt.toString() : null;
        this.content = content;
        // 번역을 고르기 전에는 정본 그대로 (localize 가 바꾼다)
        this.localizedTitle = termTitle;
        this.localizedContent = content;
        this.contentLocale = TermsLocalePolicy.ORIGINAL;
        this.isTranslation = false;
    }

    /** LUT-950: 고른 언어의 제목·본문을 싣는다 */
    public void localize(TermsLocalePolicy.Localized title, TermsLocalePolicy.Localized content) {
        this.localizedTitle = title.text();
        this.localizedContent = content.text();
        this.contentLocale = content.locale();
        this.isTranslation = content.isTranslation();
    }
}
