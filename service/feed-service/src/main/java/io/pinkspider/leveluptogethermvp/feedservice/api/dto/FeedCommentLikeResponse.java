package io.pinkspider.leveluptogethermvp.feedservice.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class FeedCommentLikeResponse {

    private boolean isLiked;
    private int likeCount;

    /**
     * LUT-890 "좋아요 주기" 업적 진행도(추가 필드 — 구 클라이언트는 무시). 게이미피케이션 쪽 처리가 실패하면 null 이고 좋아요 자체는 성공한다. 내 댓글에
     * 누른 좋아요는 세지 않는다({@code counted=false}).
     */
    private GivenLikeResponse givenLike;

    /** LUT-890 이전 모양 — 진행도 없이 */
    public FeedCommentLikeResponse(boolean isLiked, int likeCount) {
        this(isLiked, likeCount, null);
    }
}
