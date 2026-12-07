package io.pinkspider.leveluptogethermvp.guildservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.backfill.SourceLocaleBackfill;
import io.pinkspider.global.translation.dto.SourceTextRow;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostCommentRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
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
@DisplayName("GuildSourceLocaleBackfillService — 길드 게시판 원문 언어 백필 (LUT-892)")
class GuildSourceLocaleBackfillServiceTest {

    private static final Pageable PAGE = PageRequest.of(0, SourceLocaleBackfill.PAGE_SIZE);

    @Mock private GuildRepository guildRepository;
    @Mock private GuildPostRepository guildPostRepository;
    @Mock private GuildPostCommentRepository guildPostCommentRepository;

    @InjectMocks private GuildSourceLocaleBackfillService service;

    @Test
    @DisplayName("길드는 이름+소개, 길드 글은 제목+본문, 댓글은 내용으로 판정해 언어별로 채운다")
    void fillsPostsAndComments() {
        when(guildRepository.findSourceLocaleBackfillRows(0L, PAGE))
                .thenReturn(
                        List.of(
                                new SourceTextRow(1L, "朝活クラブ", "毎朝一緒に運動しましょう"),
                                new SourceTextRow(2L, "Morning Club", "Let's run")));
        when(guildRepository.findSourceLocaleBackfillRows(2L, PAGE)).thenReturn(List.of());
        when(guildRepository.fillSourceLocale("ja", List.of(1L))).thenReturn(1);
        when(guildPostRepository.findSourceLocaleBackfillRows(0L, PAGE))
                .thenReturn(List.of(new SourceTextRow(3L, "공지", "이번 주 모임 안내")));
        when(guildPostRepository.findSourceLocaleBackfillRows(3L, PAGE)).thenReturn(List.of());
        when(guildPostRepository.fillSourceLocale("ko", List.of(3L))).thenReturn(1);
        when(guildPostCommentRepository.findSourceLocaleBackfillRows(0L, PAGE))
                .thenReturn(List.of(new SourceTextRow(9L, "أكملت مهمتي اليوم بنجاح")));
        when(guildPostCommentRepository.findSourceLocaleBackfillRows(9L, PAGE))
                .thenReturn(List.of());
        when(guildPostCommentRepository.fillSourceLocale("ar", List.of(9L))).thenReturn(1);

        GuildSourceLocaleBackfillResponse result = service.backfill();

        assertThat(result.guilds().read()).isEqualTo(2);
        assertThat(result.guilds().filled()).isEqualTo(1);
        assertThat(result.guilds().byLocale()).containsExactly(Map.entry("ja", 1L));
        assertThat(result.posts().filled()).isEqualTo(1);
        assertThat(result.posts().byLocale()).containsExactly(Map.entry("ko", 1L));
        assertThat(result.comments().filled()).isEqualTo(1);
        assertThat(result.comments().byLocale()).containsExactly(Map.entry("ar", 1L));
    }

    @Test
    @DisplayName("비어 있는 행이 없으면 쓰지 않는다")
    void nothingToFill() {
        when(guildRepository.findSourceLocaleBackfillRows(0L, PAGE)).thenReturn(List.of());
        when(guildPostRepository.findSourceLocaleBackfillRows(0L, PAGE)).thenReturn(List.of());
        when(guildPostCommentRepository.findSourceLocaleBackfillRows(0L, PAGE))
                .thenReturn(List.of());

        GuildSourceLocaleBackfillResponse result = service.backfill();

        assertThat(result.guilds().read()).isZero();
        assertThat(result.posts().read()).isZero();
        assertThat(result.comments().read()).isZero();
        verify(guildRepository, never()).fillSourceLocale(anyString(), anyList());
        verify(guildPostRepository, never()).fillSourceLocale(anyString(), anyList());
        verify(guildPostCommentRepository, never()).fillSourceLocale(anyString(), anyList());
    }
}
