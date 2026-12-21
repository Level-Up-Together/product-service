package io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * 어드민 약관 버전 생성·수정 요청.
 *
 * <p>LUT-950: {@code content_en}·{@code content_ja}·{@code content_ar}·{@code content_zh} = 본문
 * 번역본(선택, 한국어 {@code content} 가 정본). 수정 요청에서 null = 그대로(구 어드민 호환), 빈 문자열 = 지움. 수정은 지금처럼 게시
 * 전(DRAFT)만, 게시에는 영어 본문이 필요하다.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TermVersionAdminRequest(
        String version,
        String content,
        String contentEn,
        String contentJa,
        String contentAr,
        String contentZh) {

    /** 번역 없는 요청 (LUT-950 이전 모양) */
    public TermVersionAdminRequest(String version, String content) {
        this(version, content, null, null, null, null);
    }
}
