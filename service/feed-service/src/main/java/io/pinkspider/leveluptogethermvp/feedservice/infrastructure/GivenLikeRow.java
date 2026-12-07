package io.pinkspider.leveluptogethermvp.feedservice.infrastructure;

/**
 * LUT-890 백필: 지금 켜져 있는 좋아요 한 건 — 남의 게시물·남의 댓글에 누른 것만.
 *
 * @param likeId 좋아요 행 ID (다음 페이지의 시작점)
 * @param userId 좋아요를 누른 유저 ID
 * @param targetId 게시물 ID 또는 댓글 ID
 */
public record GivenLikeRow(Long likeId, String userId, Long targetId) {}
