package io.pinkspider.leveluptogethermvp.feedservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.LikeTargetType;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.GivenLikeBackfillItem;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin.FeedGivenLikeBackfillResponse;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentLikeRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedLikeRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.GivenLikeRow;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
@DisplayName("FeedGivenLikeBackfillService — 좋아요 주기 백필 (LUT-890)")
class FeedGivenLikeBackfillServiceTest {

    private static final Pageable PAGE = PageRequest.of(0, FeedGivenLikeBackfillService.PAGE_SIZE);

    @Mock private FeedLikeRepository feedLikeRepository;
    @Mock private FeedCommentLikeRepository feedCommentLikeRepository;
    @Mock private GamificationQueryFacade gamificationQueryFacade;

    @InjectMocks private FeedGivenLikeBackfillService service;

    @Test
    @DisplayName("좋아요가 하나도 없으면 아무것도 넘기지 않고 0 을 돌려준다")
    void emptyDatabase() {
        when(feedLikeRepository.findGivenLikesAfter(0L, PAGE)).thenReturn(List.of());
        when(feedCommentLikeRepository.findGivenLikesAfter(0L, PAGE)).thenReturn(List.of());

        FeedGivenLikeBackfillResponse result = service.backfill();

        assertThat(result).isEqualTo(new FeedGivenLikeBackfillResponse(0, 0, 0, 0));
        verify(gamificationQueryFacade, never()).backfillGivenLikes(any(), anyList());
        verify(gamificationQueryFacade, never()).syncGivenLikeTotals(anyCollection());
    }

    @Test
    @DisplayName("피드 좋아요·댓글 좋아요를 종류별로 넘기고, 등장한 유저를 한 번씩만 모아 누적 수를 맞춘다")
    void feedAndCommentLikes() {
        when(feedLikeRepository.findGivenLikesAfter(0L, PAGE))
                .thenReturn(
                        List.of(
                                new GivenLikeRow(11L, "user-a", 100L),
                                new GivenLikeRow(12L, "user-b", 100L),
                                new GivenLikeRow(15L, "user-a", 101L)));
        when(feedLikeRepository.findGivenLikesAfter(15L, PAGE)).thenReturn(List.of());
        when(feedCommentLikeRepository.findGivenLikesAfter(0L, PAGE))
                .thenReturn(List.of(new GivenLikeRow(7L, "user-a", 500L)));
        when(feedCommentLikeRepository.findGivenLikesAfter(7L, PAGE)).thenReturn(List.of());
        when(gamificationQueryFacade.backfillGivenLikes(eq(LikeTargetType.FEED), anyList()))
                .thenReturn(2); // 1건은 이미 기록이 있었다
        when(gamificationQueryFacade.backfillGivenLikes(eq(LikeTargetType.COMMENT), anyList()))
                .thenReturn(1);
        when(gamificationQueryFacade.syncGivenLikeTotals(List.of("user-a", "user-b")))
                .thenReturn(2);

        FeedGivenLikeBackfillResponse result = service.backfill();

        assertThat(result).isEqualTo(new FeedGivenLikeBackfillResponse(3, 1, 3, 2));
        verify(gamificationQueryFacade)
                .backfillGivenLikes(
                        LikeTargetType.FEED,
                        List.of(
                                new GivenLikeBackfillItem("user-a", 100L),
                                new GivenLikeBackfillItem("user-b", 100L),
                                new GivenLikeBackfillItem("user-a", 101L)));
        verify(gamificationQueryFacade)
                .backfillGivenLikes(
                        LikeTargetType.COMMENT, List.of(new GivenLikeBackfillItem("user-a", 500L)));
        // 업적 판정·진행도 조회 같은 다른 호출은 없다
        verify(gamificationQueryFacade).syncGivenLikeTotals(List.of("user-a", "user-b"));
        verifyNoMoreInteractions(gamificationQueryFacade);
    }

    @Test
    @DisplayName("한 묶음이 가득 차면 마지막으로 읽은 좋아요 ID 다음부터 이어 읽는다")
    void continuesAfterLastId() {
        List<GivenLikeRow> firstPage = new ArrayList<>();
        for (long id = 1; id <= FeedGivenLikeBackfillService.PAGE_SIZE; id++) {
            firstPage.add(new GivenLikeRow(id * 2, "user-" + id, id));
        }
        long lastId = FeedGivenLikeBackfillService.PAGE_SIZE * 2L;
        when(feedLikeRepository.findGivenLikesAfter(0L, PAGE)).thenReturn(firstPage);
        when(feedLikeRepository.findGivenLikesAfter(lastId, PAGE))
                .thenReturn(List.of(new GivenLikeRow(lastId + 5, "user-1", 9_999L)));
        when(feedLikeRepository.findGivenLikesAfter(lastId + 5, PAGE)).thenReturn(List.of());
        when(feedCommentLikeRepository.findGivenLikesAfter(0L, PAGE)).thenReturn(List.of());
        when(gamificationQueryFacade.backfillGivenLikes(eq(LikeTargetType.FEED), anyList()))
                .thenAnswer(inv -> ((List<?>) inv.getArgument(1)).size());
        when(gamificationQueryFacade.syncGivenLikeTotals(anyCollection()))
                .thenAnswer(inv -> ((Collection<?>) inv.getArgument(0)).size());

        FeedGivenLikeBackfillResponse result = service.backfill();

        long total = FeedGivenLikeBackfillService.PAGE_SIZE + 1L;
        // 유저는 PAGE_SIZE 명(user-1 은 두 번 등장) — 한 묶음으로 맞춘다
        assertThat(result)
                .isEqualTo(
                        new FeedGivenLikeBackfillResponse(
                                total, 0, total, FeedGivenLikeBackfillService.PAGE_SIZE));
        verify(feedLikeRepository, times(3)).findGivenLikesAfter(anyLong(), eq(PAGE));
        verify(gamificationQueryFacade, times(2))
                .backfillGivenLikes(eq(LikeTargetType.FEED), anyList());
        verify(gamificationQueryFacade, times(1)).syncGivenLikeTotals(anyCollection());
    }

    @Test
    @DisplayName("유저가 한 묶음보다 많으면 누적 수 맞추기를 묶음으로 나눠 부른다")
    void syncsInChunks() {
        int users = FeedGivenLikeBackfillService.PAGE_SIZE + 3;
        List<GivenLikeRow> firstPage = new ArrayList<>();
        for (long id = 1; id <= FeedGivenLikeBackfillService.PAGE_SIZE; id++) {
            firstPage.add(new GivenLikeRow(id, "user-" + id, 1L));
        }
        List<GivenLikeRow> secondPage = new ArrayList<>();
        for (long id = FeedGivenLikeBackfillService.PAGE_SIZE + 1L; id <= users; id++) {
            secondPage.add(new GivenLikeRow(id, "user-" + id, 1L));
        }
        when(feedLikeRepository.findGivenLikesAfter(0L, PAGE)).thenReturn(firstPage);
        when(feedLikeRepository.findGivenLikesAfter(
                        (long) FeedGivenLikeBackfillService.PAGE_SIZE, PAGE))
                .thenReturn(secondPage);
        when(feedLikeRepository.findGivenLikesAfter((long) users, PAGE)).thenReturn(List.of());
        when(feedCommentLikeRepository.findGivenLikesAfter(0L, PAGE)).thenReturn(List.of());
        when(gamificationQueryFacade.backfillGivenLikes(eq(LikeTargetType.FEED), anyList()))
                .thenReturn(0); // 다시 돌린 경우 — 새로 넣은 기록 없음
        when(gamificationQueryFacade.syncGivenLikeTotals(anyCollection())).thenReturn(0);

        FeedGivenLikeBackfillResponse result = service.backfill();

        assertThat(result).isEqualTo(new FeedGivenLikeBackfillResponse(users, 0, 0, 0));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> chunks = ArgumentCaptor.forClass(Collection.class);
        verify(gamificationQueryFacade, times(2)).syncGivenLikeTotals(chunks.capture());
        assertThat(chunks.getAllValues().get(0)).hasSize(FeedGivenLikeBackfillService.PAGE_SIZE);
        assertThat(chunks.getAllValues().get(1)).hasSize(3);
    }
}
