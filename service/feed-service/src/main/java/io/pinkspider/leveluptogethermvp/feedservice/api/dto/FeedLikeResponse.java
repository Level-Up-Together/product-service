package io.pinkspider.leveluptogethermvp.feedservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 피드 좋아요 토글 응답.
 *
 * @param givenLike LUT-890 "좋아요 주기" 업적 진행도(추가 필드 — 구 클라이언트는 무시). 게이미피케이션 쪽 처리가 실패하면 null 이고 좋아요 자체는
 *     성공한다
 */
public record FeedLikeResponse(
        @JsonProperty("is_liked") boolean isLiked,
        @JsonProperty("like_count") int likeCount,
        @JsonProperty("given_like") GivenLikeResponse givenLike) {

    /** LUT-890 이전 모양 — 진행도 없이 */
    public FeedLikeResponse(boolean isLiked, int likeCount) {
        this(isLiked, likeCount, null);
    }
}
