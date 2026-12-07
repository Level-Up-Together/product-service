package io.pinkspider.leveluptogethermvp.feedservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class FeedCommentLikeResponse {

    /**
     * 응답에는 두 이름으로 나간다. Lombok 게터 {@code isLiked()} 는 Jackson 에서 {@code liked} 가 되고(LUT-890 이전부터 나가던
     * 구 필드 — 하위호환을 위해 지우지 않는다), 웹이 읽는 {@code is_liked} 는 {@link #isLikedForClient()} 가 낸다(LUT-897).
     * 이 필드에 {@code @JsonProperty("is_liked")} 를 달지 말 것 — Lombok 이 그 어노테이션을 게터에 복사해 {@code liked} 가
     * {@code is_liked} 로 바뀌고 구 필드가 사라진다.
     */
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

    /**
     * LUT-897 {@code is_liked} — {@code liked} 와 같은 값. 웹은 피드 좋아요 응답({@code FeedLikeResponse})과 같은
     * 이름 {@code is_liked} 를 읽는데 이 응답에는 {@code liked} 만 있어 서버 값으로 화면을 맞추지 못했다. 이름이 {@code
     * getIsLiked} 이면 Lombok 이 {@code isLiked()} 를 만들지 않아 {@code liked} 가 사라지므로 다른 이름을 쓴다.
     */
    @JsonProperty("is_liked")
    public boolean isLikedForClient() {
        return isLiked;
    }
}
