package io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.pinkspider.global.translation.dto.SourceLocaleBackfillTally;

/**
 * LUT-892: 피드 원문 언어 백필 결과.
 *
 * @param feeds 피드 (제목+설명으로 판정)
 * @param comments 피드 댓글 (삭제된 댓글 제외)
 */
public record FeedSourceLocaleBackfillResponse(
        @JsonProperty("feeds") SourceLocaleBackfillTally feeds,
        @JsonProperty("comments") SourceLocaleBackfillTally comments) {}
