package io.pinkspider.leveluptogethermvp.feedservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.backfill.SourceLocaleBackfill;
import io.pinkspider.global.translation.dto.SourceTextRow;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin.FeedSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
@DisplayName("FeedSourceLocaleBackfillService — 피드 원문 언어 백필 (LUT-892)")
class FeedSourceLocaleBackfillServiceTest {

    private static final Pageable PAGE = PageRequest.of(0, SourceLocaleBackfill.PAGE_SIZE);

    @Mock private ActivityFeedRepository activityFeedRepository;
    @Mock private FeedCommentRepository feedCommentRepository;

    @InjectMocks private FeedSourceLocaleBackfillService service;

    @Test
    @DisplayName("피드는 제목+설명, 댓글은 내용으로 판정해 언어별로 채운다")
    void fillsFeedsAndComments() {
        when(activityFeedRepository.findSourceLocaleBackfillRows(0L, PAGE))
                .thenReturn(
                        List.of(
                                new SourceTextRow(1L, "아침 운동", "오늘도 30분 달리기 완료"),
                                new SourceTextRow(2L, "Morning run", "Finished my run")));
        when(activityFeedRepository.findSourceLocaleBackfillRows(2L, PAGE)).thenReturn(List.of());
        when(activityFeedRepository.fillSourceLocale("ko", List.of(1L))).thenReturn(1);
        when(feedCommentRepository.findSourceLocaleBackfillRows(0L, PAGE))
                .thenReturn(List.of(new SourceTextRow(7L, "今日も頑張りましたね")));
        when(feedCommentRepository.findSourceLocaleBackfillRows(7L, PAGE)).thenReturn(List.of());
        when(feedCommentRepository.fillSourceLocale("ja", List.of(7L))).thenReturn(1);

        FeedSourceLocaleBackfillResponse result = service.backfill();

        assertThat(result.feeds().read()).isEqualTo(2);
        assertThat(result.feeds().filled()).isEqualTo(1);
        assertThat(result.feeds().byLocale()).containsExactly(Map.entry("ko", 1L));
        assertThat(result.comments().read()).isEqualTo(1);
        assertThat(result.comments().filled()).isEqualTo(1);
        assertThat(result.comments().byLocale()).containsExactly(Map.entry("ja", 1L));
    }

    @Test
    @DisplayName("비어 있는 행이 없으면 쓰지 않는다")
    void nothingToFill() {
        when(activityFeedRepository.findSourceLocaleBackfillRows(0L, PAGE)).thenReturn(List.of());
        when(feedCommentRepository.findSourceLocaleBackfillRows(0L, PAGE)).thenReturn(List.of());

        FeedSourceLocaleBackfillResponse result = service.backfill();

        assertThat(result.feeds().read()).isZero();
        assertThat(result.comments().filled()).isZero();
        verify(activityFeedRepository, never()).fillSourceLocale(anyString(), anyList());
        verify(feedCommentRepository, never()).fillSourceLocale(anyString(), anyList());
    }
}
