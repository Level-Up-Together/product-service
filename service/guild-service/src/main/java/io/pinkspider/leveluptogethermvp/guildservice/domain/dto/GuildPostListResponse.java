package io.pinkspider.leveluptogethermvp.guildservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildPost;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildPostType;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class GuildPostListResponse {

    private Long id;
    private Long guildId;
    private String guildName;
    private String authorId;
    private String authorNickname;

    /** LUT-905: 작성자 닉네임 옆 국기 — 국기 표시를 켠 작성자만 ISO alpha-2, 아니면 null(응답을 만들 때 작성자 ID 로 읽는다) */
    private String authorCountryCode;

    private String title;
    private GuildPostType postType;
    private Boolean isPinned;
    private Integer viewCount;
    private Integer commentCount;
    private LocalDateTime createdAt;

    // 번역 정보 (다국어 지원)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private TranslationInfo translation;

    // 신고 처리중 여부
    private Boolean isUnderReview;

    public static GuildPostListResponse from(GuildPost post) {
        return from(post, null);
    }

    public static GuildPostListResponse from(GuildPost post, TranslationInfo translation) {
        return GuildPostListResponse.builder()
                .id(post.getId())
                .guildId(post.getGuild().getId())
                .guildName(post.getGuild().getName())
                .authorId(post.getAuthorId())
                .authorNickname(post.getAuthorNickname())
                .title(post.getTitle())
                .postType(post.getPostType())
                .isPinned(post.getIsPinned())
                .viewCount(post.getViewCount())
                .commentCount(post.getCommentCount())
                .createdAt(post.getCreatedAt())
                .translation(translation)
                .build();
    }
}
