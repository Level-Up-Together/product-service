package io.pinkspider.leveluptogethermvp.guildservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildPostComment;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class GuildPostCommentResponse {

    private Long id;
    private Long postId;
    private String authorId;
    private String authorNickname;

    /** LUT-905: 댓글 작성자 닉네임 옆 국기 — 국기 표시를 켠 작성자만 ISO alpha-2, 아니면 null(응답을 만들 때 작성자 ID 로 읽는다) */
    @Setter private String authorCountryCode;

    private String content;
    private Long parentId;
    private List<GuildPostCommentResponse> replies;
    private Boolean isDeleted;
    private LocalDateTime createdAt;
    private LocalDateTime modifiedAt;

    // 번역 정보 (다국어 지원)
    private TranslationInfo translation;

    public static GuildPostCommentResponse from(GuildPostComment comment) {
        return from(comment, null);
    }

    public static GuildPostCommentResponse from(
            GuildPostComment comment, TranslationInfo translation) {
        return GuildPostCommentResponse.builder()
                .id(comment.getId())
                .postId(comment.getPost().getId())
                .authorId(comment.getAuthorId())
                .authorNickname(comment.getAuthorNickname())
                .content(comment.getIsDeleted() ? "삭제된 댓글입니다." : comment.getContent())
                .parentId(comment.getParent() != null ? comment.getParent().getId() : null)
                .isDeleted(comment.getIsDeleted())
                .createdAt(comment.getCreatedAt())
                .modifiedAt(comment.getModifiedAt())
                .translation(translation)
                .build();
    }

    public static GuildPostCommentResponse fromWithReplies(
            GuildPostComment comment, List<GuildPostCommentResponse> replies) {
        return fromWithReplies(comment, replies, null);
    }

    public static GuildPostCommentResponse fromWithReplies(
            GuildPostComment comment,
            List<GuildPostCommentResponse> replies,
            TranslationInfo translation) {
        return GuildPostCommentResponse.builder()
                .id(comment.getId())
                .postId(comment.getPost().getId())
                .authorId(comment.getAuthorId())
                .authorNickname(comment.getAuthorNickname())
                .content(comment.getIsDeleted() ? "삭제된 댓글입니다." : comment.getContent())
                .parentId(comment.getParent() != null ? comment.getParent().getId() : null)
                .replies(replies)
                .isDeleted(comment.getIsDeleted())
                .createdAt(comment.getCreatedAt())
                .modifiedAt(comment.getModifiedAt())
                .translation(translation)
                .build();
    }
}
