package io.pinkspider.global.translation.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.TranslationService.BatchItem;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** LUT-938: 짧은 사용자 메시지 묶음 번역 */
class UserMessageTranslatorTest {

    private final TranslationService translationService = mock(TranslationService.class);

    @AfterEach
    void tearDown() {
        ContentLocaleContextHolder.reset();
    }

    @Test
    @DisplayName("메시지마다 원문 언어를 판정해 한 번에 번역하고, 빈 메시지는 빼고 보낸다")
    @SuppressWarnings("unchecked")
    void translatesNonBlankMessages() {
        TranslationInfo info = TranslationInfo.translated("Hello", "ko", "en");
        when(translationService.translateContents(
                        eq(ContentType.FRIEND_REQUEST), anyList(), eq("en")))
                .thenReturn(Map.of(1L, info));
        Map<Long, String> texts = new LinkedHashMap<>();
        texts.put(1L, "안녕하세요");
        texts.put(2L, "   ");
        texts.put(3L, null);
        texts.put(null, "id 없음");

        Map<Long, TranslationInfo> result =
                new UserMessageTranslator(translationService, true)
                        .translate(ContentType.FRIEND_REQUEST, texts, "en-US");

        assertThat(result).containsEntry(1L, info);
        ArgumentCaptor<List<BatchItem>> captor = ArgumentCaptor.forClass(List.class);
        verify(translationService)
                .translateContents(eq(ContentType.FRIEND_REQUEST), captor.capture(), eq("en"));
        assertThat(captor.getValue()).containsExactly(new BatchItem(1L, null, "안녕하세요", "ko"));
    }

    @Test
    @DisplayName("기기·브라우저 언어 헤더가 있으면 그 언어로 번역한다")
    void usesContentLanguageHeader() {
        ContentLocaleContextHolder.setFromHeader("es-MX");
        when(translationService.translateContents(any(), anyList(), eq("es"))).thenReturn(Map.of());

        new UserMessageTranslator(translationService, true)
                .translate(ContentType.FRIEND_REQUEST, Map.of(1L, "같이 해요"), "en");

        verify(translationService).translateContents(any(), anyList(), eq("es"));
    }

    @Test
    @DisplayName("운영 스위치가 꺼져 있으면 Google 을 부르지 않는다")
    void disabled() {
        assertThat(
                        new UserMessageTranslator(translationService, false)
                                .translate(ContentType.FRIEND_REQUEST, Map.of(1L, "안녕"), "en"))
                .isEmpty();

        verifyNoInteractions(translationService);
    }

    @Test
    @DisplayName("번역할 메시지가 없으면 부르지 않는다")
    void nothingToTranslate() {
        UserMessageTranslator translator = new UserMessageTranslator(translationService, true);
        Map<Long, String> blanks = new HashMap<>();
        blanks.put(1L, "");

        assertThat(translator.translate(ContentType.FRIEND_REQUEST, null, "en")).isEmpty();
        assertThat(translator.translate(ContentType.FRIEND_REQUEST, Map.of(), "en")).isEmpty();
        assertThat(translator.translate(ContentType.FRIEND_REQUEST, blanks, "en")).isEmpty();
        verifyNoInteractions(translationService);
    }

    @Test
    @DisplayName("번역이 실패하면 빈 결과 (목록은 원문으로)")
    void swallowsFailure() {
        when(translationService.translateContents(any(), anyList(), any()))
                .thenThrow(new RuntimeException("google down"));

        assertThat(
                        new UserMessageTranslator(translationService, true)
                                .translate(ContentType.FRIEND_REQUEST, Map.of(1L, "안녕"), "en"))
                .isEmpty();
    }
}
