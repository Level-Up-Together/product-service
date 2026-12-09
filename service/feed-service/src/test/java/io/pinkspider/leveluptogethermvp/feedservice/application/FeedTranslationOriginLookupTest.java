package io.pinkspider.leveluptogethermvp.feedservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-947: 원문 없는 번역문 정리가 묻는 원문 확인 */
@ExtendWith(MockitoExtension.class)
class FeedTranslationOriginLookupTest {

    @Mock private ActivityFeedRepository activityFeedRepository;
    @Mock private FeedCommentRepository feedCommentRepository;

    @InjectMocks private FeedTranslationOriginLookup lookup;

    @Test
    @DisplayName("답하는 종류")
    void contentTypes() {
        assertThat(lookup.contentTypes())
                .containsExactlyInAnyOrder(ContentType.FEED, ContentType.FEED_COMMENT);
    }

    @Test
    @DisplayName("FEED: 저장소가 돌려준 ID 만 원문이 있다")
    void live_feed() {
        when(activityFeedRepository.findExistingIds(List.of(1L, 2L))).thenReturn(List.of(2L));

        assertThat(lookup.findLiveIds(ContentType.FEED, List.of(1L, 2L))).containsExactly(2L);
    }

    @Test
    @DisplayName("FEED_COMMENT: 저장소가 돌려준 ID 만 원문이 있다")
    void live_feed_comment() {
        when(feedCommentRepository.findLiveIds(List.of(1L, 2L))).thenReturn(List.of(2L));

        assertThat(lookup.findLiveIds(ContentType.FEED_COMMENT, List.of(1L, 2L)))
                .containsExactly(2L);
    }

    @Test
    @DisplayName("빈 목록이면 저장소를 부르지 않는다")
    void emptyIds() {
        assertThat(lookup.findLiveIds(ContentType.FEED, List.of())).isEmpty();
        assertThat(lookup.findLiveIds(ContentType.FEED, null)).isEmpty();
        verifyNoInteractions(activityFeedRepository, feedCommentRepository);
    }

    @Test
    @DisplayName("답하지 않는 종류는 거절한다")
    void rejectsOtherType() {
        assertThatThrownBy(() -> lookup.findLiveIds(ContentType.GUILD, List.of(1L)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
