package io.pinkspider.global.translation.origin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.repository.ContentTranslationRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

/** LUT-947: 원문 없는 번역문 정리 */
@ExtendWith(MockitoExtension.class)
class TranslationOrphanCleanupServiceTest {

    @Mock private ContentTranslationRepository translationRepository;
    @Mock private TranslationService translationService;

    private TranslationOriginLookup feedLookup;
    private TranslationOrphanCleanupService service;

    @BeforeEach
    void setUp() {
        feedLookup = mock(TranslationOriginLookup.class);
        when(feedLookup.contentTypes()).thenReturn(Set.of(ContentType.FEED));
        service =
                new TranslationOrphanCleanupService(
                        translationRepository, translationService, List.of(feedLookup));
    }

    @Test
    @DisplayName("원문이 있다고 답하지 않은 글의 번역문만 지운다")
    void deletesOnlyOrphans() {
        when(translationRepository.findContentIdsAfter(
                        ContentType.FEED, 0L, PageRequest.of(0, 500)))
                .thenReturn(List.of(1L, 2L, 3L));
        when(feedLookup.findLiveIds(ContentType.FEED, List.of(1L, 2L, 3L))).thenReturn(Set.of(2L));
        when(translationService.deleteTranslationCaches(ContentType.FEED, List.of(1L, 3L)))
                .thenReturn(5);

        TranslationOrphanCleanupService.Result result =
                service.cleanup(LocalDateTime.of(2026, 12, 9, 4, 30));

        assertThat(result.deletedRows()).containsEntry(ContentType.FEED, 5);
        assertThat(result.failedTypes()).isEmpty();
    }

    @Test
    @DisplayName("모두 원문이 있으면 지우지 않는다")
    void keepsLiveOnes() {
        when(translationRepository.findContentIdsAfter(eq(ContentType.FEED), eq(0L), any()))
                .thenReturn(List.of(1L));
        when(feedLookup.findLiveIds(ContentType.FEED, List.of(1L))).thenReturn(Set.of(1L));

        TranslationOrphanCleanupService.Result result = service.cleanup();

        assertThat(result.deletedRows()).containsEntry(ContentType.FEED, 0);
        verify(translationService, never())
                .deleteTranslationCaches(eq(ContentType.FEED), anyCollection());
    }

    @Test
    @DisplayName("500개를 다 채우면 마지막 ID 다음부터 이어서 읽는다")
    void pagesByCursor() {
        List<Long> firstPage = LongStream.rangeClosed(1, 500).boxed().toList();
        when(translationRepository.findContentIdsAfter(
                        ContentType.FEED, 0L, PageRequest.of(0, 500)))
                .thenReturn(firstPage);
        when(translationRepository.findContentIdsAfter(
                        ContentType.FEED, 500L, PageRequest.of(0, 500)))
                .thenReturn(List.of());
        when(feedLookup.findLiveIds(ContentType.FEED, firstPage)).thenReturn(Set.copyOf(firstPage));

        service.cleanup();

        verify(translationRepository)
                .findContentIdsAfter(ContentType.FEED, 500L, PageRequest.of(0, 500));
    }

    @Test
    @DisplayName("원문 확인이 실패한 종류는 지우지 않고 건너뛴다")
    void skipsTypeOnLookupFailure() {
        when(translationRepository.findContentIdsAfter(eq(ContentType.FEED), anyLong(), any()))
                .thenReturn(List.of(1L));
        when(feedLookup.findLiveIds(eq(ContentType.FEED), anyCollection()))
                .thenThrow(new RuntimeException("feed db down"));

        TranslationOrphanCleanupService.Result result = service.cleanup();

        assertThat(result.failedTypes()).containsExactly(ContentType.FEED);
        assertThat(result.deletedRows()).doesNotContainKey(ContentType.FEED);
        verify(translationService, never())
                .deleteTranslationCaches(eq(ContentType.FEED), anyCollection());
    }

    @Test
    @DisplayName("탑 채팅은 만든 지 7일 지난 번역문을 지운다")
    void deletesOldTowerChat() {
        when(translationRepository.findContentIdsAfter(eq(ContentType.FEED), anyLong(), any()))
                .thenReturn(List.of());
        LocalDateTime now = LocalDateTime.of(2026, 12, 9, 4, 30);
        when(translationService.deleteTranslationsCreatedBefore(
                        ContentType.TOWER_CHAT, now.minusDays(7)))
                .thenReturn(12);

        TranslationOrphanCleanupService.Result result = service.cleanup(now);

        assertThat(result.towerChatRows()).isEqualTo(12);
    }

    @Test
    @DisplayName("같은 종류에 원문 확인 구현이 둘이면 시작할 때 막는다")
    void rejectsDuplicateLookups() {
        TranslationOriginLookup another = mock(TranslationOriginLookup.class);
        when(another.contentTypes()).thenReturn(Set.of(ContentType.FEED));

        assertThatThrownBy(
                        () ->
                                new TranslationOrphanCleanupService(
                                        translationRepository,
                                        translationService,
                                        List.of(feedLookup, another)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("FEED");
    }
}
