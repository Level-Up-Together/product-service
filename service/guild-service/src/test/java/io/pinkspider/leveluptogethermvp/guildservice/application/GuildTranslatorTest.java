package io.pinkspider.leveluptogethermvp.guildservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.TranslationService.BatchItem;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("GuildTranslator — 길드 이름·소개 번역 (LUT-894)")
class GuildTranslatorTest {

    @Mock private TranslationService translationService;

    @InjectMocks private GuildTranslator guildTranslator;

    private static Guild guild(
            long id, String masterId, String name, String description, String sourceLocale) {
        Guild guild =
                Guild.builder()
                        .name(name)
                        .description(description)
                        .masterId(masterId)
                        .sourceLocale(sourceLocale)
                        .build();
        setId(guild, id);
        return guild;
    }

    private static GuildResponse response(long id) {
        return GuildResponse.builder().id(id).build();
    }

    @Test
    @DisplayName("남의 길드는 이름(제목)·소개(본문)·원문 언어로 묶어 번역하고, 내가 마스터인 길드는 원문으로 둔다")
    @SuppressWarnings("unchecked")
    void translatesOthersAndKeepsMine() {
        Guild others = guild(1L, "master-a", "새벽 러닝 크루", "매일 아침 같이 달려요", "ko");
        Guild mine = guild(2L, "me", "朝活クラブ", "毎朝一緒に運動しましょう", "ja");
        TranslationInfo translated =
                TranslationInfo.translated(
                        "Dawn Running Crew", "Let's run every morning", "ko", "en");
        when(translationService.translateContents(eq(ContentType.GUILD), anyList(), eq("en")))
                .thenReturn(Map.of(1L, translated));
        GuildResponse othersResponse = response(1L);
        GuildResponse mineResponse = response(2L);

        guildTranslator.apply(
                List.of(others, mine),
                List.of(othersResponse, mineResponse),
                "me",
                "en-US,en;q=0.9");

        ArgumentCaptor<List<BatchItem>> items = ArgumentCaptor.forClass(List.class);
        verify(translationService)
                .translateContents(eq(ContentType.GUILD), items.capture(), eq("en"));
        assertThat(items.getValue())
                .containsExactly(new BatchItem(1L, "새벽 러닝 크루", "매일 아침 같이 달려요", "ko"));
        assertThat(othersResponse.getTranslation()).isSameAs(translated);
        assertThat(mineResponse.getTranslation().isTranslated()).isFalse();
        assertThat(mineResponse.getTranslation().getSourceLocale()).isEqualTo("ja");
    }

    @Test
    @DisplayName("번역 서비스가 결과를 주지 않은 길드는 원문(원문 언어만), 비로그인은 모든 길드가 번역 대상이다")
    void missingResultFallsBackToNotTranslated() {
        Guild others = guild(1L, "master-a", "Morning Club", null, null);
        when(translationService.translateContents(eq(ContentType.GUILD), anyList(), anyString()))
                .thenReturn(Map.of());
        GuildResponse othersResponse = response(1L);

        guildTranslator.apply(List.of(others), List.of(othersResponse), null, null);

        assertThat(othersResponse.getTranslation().isTranslated()).isFalse();
        assertThat(othersResponse.getTranslation().getSourceLocale()).isNull();
        // Accept-Language 가 없으면 기본 언어(영어) — 피드와 같다
        verify(translationService).translateContents(eq(ContentType.GUILD), anyList(), eq("en"));
    }

    @Test
    @DisplayName("LUT-895: 기기·브라우저 언어(zh-Hant)가 있으면 화면 언어(ko) 대신 zh-TW 로 번역한다")
    void contentLanguageHeaderWins() {
        Guild others = guild(1L, "master-a", "Morning Club", "Run together", null);
        when(translationService.translateContents(eq(ContentType.GUILD), anyList(), eq("zh-TW")))
                .thenReturn(Map.of());

        ContentLocaleContextHolder.setFromHeader("zh-Hant");
        try {
            guildTranslator.apply(List.of(others), List.of(response(1L)), "me", "ko");
        } finally {
            ContentLocaleContextHolder.reset();
        }

        verify(translationService).translateContents(eq(ContentType.GUILD), anyList(), eq("zh-TW"));
    }

    @Test
    @DisplayName("응답에 없는 길드의 번역은 버리고, 짝이 없는 응답은 건드리지 않는다")
    void unmatchedResponseUntouched() {
        Guild others = guild(1L, "master-a", "새벽 러닝 크루", "매일 아침 같이 달려요", "ko");
        when(translationService.translateContents(any(), anyList(), anyString()))
                .thenReturn(Map.of());
        GuildResponse unrelated = response(99L);

        guildTranslator.apply(List.of(others), List.of(unrelated), "me", "ko");

        assertThat(unrelated.getTranslation()).isNull();
    }

    @Test
    @DisplayName("길드나 응답이 비어 있으면 번역 서비스를 부르지 않는다")
    void emptyInputs() {
        Guild others = guild(1L, "master-a", "새벽 러닝 크루", null, "ko");

        guildTranslator.apply(List.of(), List.of(response(1L)), "me", "ko");
        guildTranslator.apply(List.of(others), List.of(), "me", "ko");

        verify(translationService, never()).translateContents(any(), anyList(), anyString());
    }

    @Test
    @DisplayName("LUT-915: 이름만 번역 — 소개는 보내지 않고, 내가 마스터인 길드는 원문")
    @SuppressWarnings("unchecked")
    void translateNamesSendsNameOnly() {
        Guild others = guild(1L, "master-a", "새벽 러닝 크루", "매일 아침 같이 달려요", "ko");
        Guild mine = guild(2L, "me", "朝活クラブ", "毎朝一緒に運動しましょう", "ja");
        Guild noResult = guild(3L, "master-b", "독서 모임", null, "ko");
        TranslationInfo translated =
                TranslationInfo.translated("Dawn Running Crew", null, "ko", "en");
        when(translationService.translateContents(eq(ContentType.GUILD), anyList(), eq("en")))
                .thenReturn(Map.of(1L, translated));

        Map<Long, TranslationInfo> result =
                guildTranslator.translateNames(List.of(others, mine, noResult), "me", "en");

        ArgumentCaptor<List<BatchItem>> items = ArgumentCaptor.forClass(List.class);
        verify(translationService)
                .translateContents(eq(ContentType.GUILD), items.capture(), eq("en"));
        assertThat(items.getValue())
                .containsExactly(
                        new BatchItem(1L, "새벽 러닝 크루", null, "ko"),
                        new BatchItem(3L, "독서 모임", null, "ko"));
        assertThat(result.get(1L)).isSameAs(translated);
        assertThat(result.get(2L).isTranslated()).isFalse();
        assertThat(result.get(2L).getSourceLocale()).isEqualTo("ja");
        assertThat(result.get(3L).isTranslated()).isFalse();
    }
}
