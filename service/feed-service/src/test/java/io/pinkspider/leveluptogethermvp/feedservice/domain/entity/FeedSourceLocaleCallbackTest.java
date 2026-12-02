package io.pinkspider.leveluptogethermvp.feedservice.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.ActivityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** LUT-892: 저장·수정 때 원문 언어를 판정하는 엔티티 콜백 (실제 JPA 호출은 app {@code SourceLocaleIntegrationTest}) */
@DisplayName("피드·피드 댓글 원문 언어 판정 콜백 (LUT-892)")
class FeedSourceLocaleCallbackTest {

    private static ActivityFeed feed(String title, String description) {
        return ActivityFeed.builder()
                .userId("user-1")
                .activityType(ActivityType.MISSION_SHARED)
                .title(title)
                .description(description)
                .build();
    }

    @Test
    @DisplayName("피드는 제목+설명을 합쳐 판정하고, 고치면 다시 판정한다")
    void feedDetectsFromTitleAndDescription() {
        ActivityFeed feed = feed("아침 운동", "오늘도 30분 달리기 완료");

        feed.detectSourceLocale();
        assertThat(feed.getSourceLocale()).isEqualTo("ko");

        feed.setDescription("今日も朝のランニングを頑張りました");
        feed.setTitle("朝のランニング");
        feed.detectSourceLocale();
        assertThat(feed.getSourceLocale()).isEqualTo("ja");

        feed.setTitle("Morning run");
        feed.setDescription("Finished my morning run");
        feed.detectSourceLocale();
        assertThat(feed.getSourceLocale()).isNull();
    }

    @Test
    @DisplayName("피드 댓글은 내용으로 판정하고, 삭제되면 안내 문구로 다시 판정하지 않는다")
    void commentKeepsSourceLocaleWhenDeleted() {
        FeedComment comment =
                FeedComment.builder()
                        .feed(feed("아침 운동", null))
                        .userId("user-1")
                        .content("أكملت مهمتي اليوم بنجاح")
                        .build();

        comment.detectSourceLocale();
        assertThat(comment.getSourceLocale()).isEqualTo("ar");

        comment.delete();
        comment.detectSourceLocale();
        assertThat(comment.getSourceLocale()).isEqualTo("ar");

        comment.setIsDeleted(false);
        comment.update("한국어로 고친 댓글입니다");
        comment.detectSourceLocale();
        assertThat(comment.getSourceLocale()).isEqualTo("ko");
    }
}
