package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.towerservice.application.visitor.TowerVisitorTag;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpcEntry;
import java.time.LocalDateTime;

/**
 * LUT-760: 공개 글 하나 (제출 응답·공개 조회). 이메일은 절대 들어가지 않는다. 작성자 표시: 로그인 유저 = {@code author_name}(제출 때 닉네임)
 * · 방문객 = {@code visitor_no}(클라이언트가 locale 로 "방문객 4821" 조립) · 시드 = {@code is_seed=true}(클라이언트가 NPC
 * 이름을 쓴다). {@code user_id}·{@code visitor_tag} 는 차단 유저·숨긴 방문객 글을 클라이언트가 빼는 데 쓴다(채팅 {@code
 * visibleChat} 과 같은 규칙). {@code author_country_code}(LUT-905) = 로그인 작성자 닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO
 * alpha-2(방문객·시드·숨김은 null). 이름처럼 제출 때 찍지 않고 응답을 만들 때 작성자 ID 로 읽는다.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TowerNpcEntryView(
        Long entryId,
        String body,
        String authorName,
        Integer visitorNo,
        String visitorTag,
        String userId,
        Boolean isSeed,
        LocalDateTime createdAt,
        String authorCountryCode,
        /** LUT-940: 공개 조회에서만 — 글을 읽는 사람 언어로 번역한 결과(번역하지 않았으면 필드가 없다) */
        @JsonInclude(JsonInclude.Include.NON_NULL) TranslationInfo translation) {

    /** LUT-940 이전 모양 — 번역 없음(null) */
    public TowerNpcEntryView(
            Long entryId,
            String body,
            String authorName,
            Integer visitorNo,
            String visitorTag,
            String userId,
            Boolean isSeed,
            LocalDateTime createdAt,
            String authorCountryCode) {
        this(
                entryId,
                body,
                authorName,
                visitorNo,
                visitorTag,
                userId,
                isSeed,
                createdAt,
                authorCountryCode,
                null);
    }

    /** LUT-940: 번역을 실은 사본 */
    public TowerNpcEntryView withTranslation(TranslationInfo translation) {
        return new TowerNpcEntryView(
                entryId,
                body,
                authorName,
                visitorNo,
                visitorTag,
                userId,
                isSeed,
                createdAt,
                authorCountryCode,
                translation);
    }

    /** LUT-905: 작성자 공개 국가(국기 표시를 켠 로그인 작성자만, 아니면 null)까지 */
    public static TowerNpcEntryView from(TowerNpcEntry e, String authorCountryCode) {
        return new TowerNpcEntryView(
                e.getId(),
                e.getBody(),
                e.getAuthorName(),
                e.getVisitorNo(),
                TowerVisitorTag.of(e.getVisitorKey()),
                e.getUserId(),
                e.isSeedEntry(),
                e.getCreatedAt(),
                authorCountryCode);
    }
}
