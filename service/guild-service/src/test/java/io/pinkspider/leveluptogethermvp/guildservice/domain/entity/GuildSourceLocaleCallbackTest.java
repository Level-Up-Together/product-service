package io.pinkspider.leveluptogethermvp.guildservice.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * LUT-892·894: 저장·수정 때 원문 언어를 판정하는 엔티티 콜백 (실제 JPA 호출은 app {@code
 * SourceLocaleIntegrationTest}·{@code TranslationTargetIntegrationTest})
 */
@DisplayName("길드·길드 글·길드 댓글 원문 언어 판정 콜백 (LUT-892·894)")
class GuildSourceLocaleCallbackTest {

    @Test
    @DisplayName("길드 글은 제목+본문을 합쳐 판정하고, 고치면 다시 판정한다")
    void postDetectsFromTitleAndContent() {
        GuildPost post =
                GuildPost.builder().authorId("user-1").title("공지").content("이번 주 모임 안내").build();

        post.detectSourceLocale();
        assertThat(post.getSourceLocale()).isEqualTo("ko");

        post.update("Notice", "Weekly meeting schedule");
        post.detectSourceLocale();
        assertThat(post.getSourceLocale()).isNull();
    }

    @Test
    @DisplayName("길드 댓글은 내용으로 판정한다 (LUT-893: 짧아도 글자 2개면 판정, 이모지만이면 모름)")
    void commentDetectsFromContent() {
        GuildPostComment comment =
                GuildPostComment.builder().authorId("user-1").content("ありがとうございます！").build();

        comment.detectSourceLocale();
        assertThat(comment.getSourceLocale()).isEqualTo("ja");

        comment.update("좋아요");
        comment.detectSourceLocale();
        assertThat(comment.getSourceLocale()).isEqualTo("ko");

        comment.update("👍👍");
        comment.detectSourceLocale();
        assertThat(comment.getSourceLocale()).isNull();
    }

    @Test
    @DisplayName("LUT-894: 길드는 이름+소개를 합쳐 판정하고, 고치면 다시 판정한다 (소개가 없어도 이름으로)")
    void guildDetectsFromNameAndDescription() {
        Guild guild = Guild.builder().name("새벽 러닝 크루").description("매일 아침 같이 달려요").build();

        guild.detectSourceLocale();
        assertThat(guild.getSourceLocale()).isEqualTo("ko");

        guild.setName("朝活クラブ");
        guild.setDescription(null);
        guild.detectSourceLocale();
        assertThat(guild.getSourceLocale()).isEqualTo("ja");

        guild.setName("Morning Club");
        guild.setDescription("Let's run together");
        guild.detectSourceLocale();
        assertThat(guild.getSourceLocale()).isNull();
    }
}
