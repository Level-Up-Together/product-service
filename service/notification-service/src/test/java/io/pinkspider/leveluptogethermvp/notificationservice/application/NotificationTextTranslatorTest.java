package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.TranslationService.BatchItem;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** LUT-941: 알림 문장에 끼워 넣는 사용자 글 번역 */
class NotificationTextTranslatorTest {

    private final TranslationService translationService = mock(TranslationService.class);
    private NotificationTextTranslator translator =
            new NotificationTextTranslator(translationService, true, 2000);

    @AfterEach
    void tearDown() {
        translator.shutdown();
    }

    @Test
    @DisplayName("제목처럼 쓰는 글은 title 행으로 번역해 번역된 제목을 돌려준다")
    void titleUsesTitleField() {
        when(translationService.translateContents(
                        ContentType.GUILD, List.of(new BatchItem(3L, "새벽 러닝 크루", "", "ko")), "en"))
                .thenReturn(
                        Map.of(
                                3L,
                                TranslationInfo.translated("Dawn Running Crew", null, "ko", "en")));

        assertThat(translator.translateTitle(ContentType.GUILD, 3L, "새벽 러닝 크루", Locale.ENGLISH))
                .isEqualTo("Dawn Running Crew");
    }

    @Test
    @DisplayName("메시지는 content 행으로 번역하고, 중국어 독자는 zh-CN 으로 번역한다")
    void messageUsesContentFieldAndChineseTarget() {
        when(translationService.translateContents(
                        ContentType.DM, List.of(new BatchItem(77L, null, "안녕하세요", "ko")), "zh-CN"))
                .thenReturn(Map.of(77L, TranslationInfo.translated("你好", "ko", "zh-CN")));

        assertThat(translator.translateMessage(ContentType.DM, 77L, "안녕하세요", Locale.CHINESE))
                .isEqualTo("你好");
    }

    @Test
    @DisplayName("채팅 번역 스위치가 꺼져 있으면 메시지는 원문 — Google 을 부르지 않는다")
    void messageSwitchOff() {
        translator.shutdown();
        translator = new NotificationTextTranslator(translationService, false, 2000);

        assertThat(translator.translateMessage(ContentType.DM, 77L, "안녕하세요", Locale.ENGLISH))
                .isEqualTo("안녕하세요");
        verifyNoInteractions(translationService);
    }

    @Test
    @DisplayName("스위치가 꺼져 있어도 제목처럼 쓰는 글은 번역한다 (화면에서도 번역하는 글)")
    void titleIgnoresSwitch() {
        translator.shutdown();
        translator = new NotificationTextTranslator(translationService, false, 2000);
        when(translationService.translateContents(eq(ContentType.MISSION), anyList(), eq("en")))
                .thenReturn(Map.of(8L, TranslationInfo.translated("Workout", null, "ko", "en")));

        assertThat(translator.translateTitle(ContentType.MISSION, 8L, "운동", Locale.ENGLISH))
                .isEqualTo("Workout");
    }

    @Test
    @DisplayName("번역하지 않았거나 번역문이 비면 원문")
    void notTranslatedKeepsOriginal() {
        when(translationService.translateContents(any(), anyList(), any()))
                .thenReturn(Map.of(1L, TranslationInfo.notTranslated("en")))
                .thenReturn(Map.of(2L, TranslationInfo.translated("", "ko", "en")))
                .thenReturn(Map.of());

        assertThat(translator.translateTitle(ContentType.GUILD_POST, 1L, "Notice", Locale.ENGLISH))
                .isEqualTo("Notice");
        assertThat(translator.translateMessage(ContentType.DM, 2L, "안녕", Locale.ENGLISH))
                .isEqualTo("안녕");
        assertThat(translator.translateMessage(ContentType.DM, 3L, "안녕", Locale.ENGLISH))
                .isEqualTo("안녕");
    }

    @Test
    @DisplayName("빈 글·ID 없음·언어 없음은 번역하지 않는다")
    void skipsMissingInput() {
        assertThat(translator.translateTitle(ContentType.GUILD, 1L, null, Locale.ENGLISH)).isNull();
        assertThat(translator.translateTitle(ContentType.GUILD, 1L, " ", Locale.ENGLISH))
                .isEqualTo(" ");
        assertThat(translator.translateTitle(ContentType.GUILD, null, "길드", Locale.ENGLISH))
                .isEqualTo("길드");
        assertThat(translator.translateTitle(ContentType.GUILD, 1L, "길드", null)).isEqualTo("길드");
        verifyNoInteractions(translationService);
    }

    @Test
    @DisplayName("번역이 실패하면 원문")
    void failureKeepsOriginal() {
        when(translationService.translateContents(any(), anyList(), any()))
                .thenThrow(new RuntimeException("google down"));

        assertThat(translator.translateTitle(ContentType.GUILD, 1L, "길드", Locale.ENGLISH))
                .isEqualTo("길드");
    }

    @Test
    @DisplayName("시간 제한을 넘기면 기다리지 않고 원문")
    void timeoutKeepsOriginal() {
        translator.shutdown();
        translator = new NotificationTextTranslator(translationService, true, 50);
        when(translationService.translateContents(any(), anyList(), any()))
                .thenAnswer(
                        inv -> {
                            Thread.sleep(2000);
                            return Map.of();
                        });

        long started = System.nanoTime();
        assertThat(translator.translateTitle(ContentType.GUILD, 1L, "길드", Locale.ENGLISH))
                .isEqualTo("길드");
        assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(1500);
        verify(translationService).translateContents(any(), anyList(), any());
    }
}
