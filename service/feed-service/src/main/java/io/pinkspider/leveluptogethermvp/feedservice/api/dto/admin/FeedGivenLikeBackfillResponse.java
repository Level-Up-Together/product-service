package io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * LUT-890: "좋아요 주기" 백필 결과.
 *
 * @param feedLikes 읽은 피드 좋아요 수 (내 피드에 누른 것 제외)
 * @param commentLikes 읽은 댓글 좋아요 수 (내 댓글에 누른 것 제외)
 * @param inserted 새로 넣은 기록 수 — 다시 돌리면 0
 * @param usersUpdated 누적 수가 바뀐 유저 수 — 다시 돌리면 0
 */
public record FeedGivenLikeBackfillResponse(
        @JsonProperty("feed_likes") long feedLikes,
        @JsonProperty("comment_likes") long commentLikes,
        @JsonProperty("inserted") long inserted,
        @JsonProperty("users_updated") long usersUpdated) {}
