package io.pinkspider.leveluptogethermvp.userservice.terms.domain.dto.admin;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * 어드민 약관 생성·수정 요청.
 *
 * <p>LUT-950: {@code title_en}·{@code title_ja}·{@code title_ar}·{@code title_zh} = 제목 번역(선택, 한국어
 * {@code title} 이 정본). 수정 요청에서 null = 그대로(구 어드민 호환), 빈 문자열 = 지움. 영어 제목은 새 버전을 게시할 때 필요하다.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TermsAdminRequest(
        String code,
        String title,
        String description,
        String type,
        Boolean isRequired,
        String titleEn,
        String titleJa,
        String titleAr,
        String titleZh) {

    /** 번역 없는 요청 (LUT-950 이전 모양) */
    public TermsAdminRequest(
            String code, String title, String description, String type, Boolean isRequired) {
        this(code, title, description, type, isRequired, null, null, null, null);
    }
}
