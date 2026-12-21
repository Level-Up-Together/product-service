package io.pinkspider.leveluptogethermvp.global.translation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.TranslationInvalidationListener;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-947: 원문을 지우거나 고친 뒤 번역문을 지우는 이벤트·리스너 */
@ExtendWith(MockitoExtension.class)
class TranslationInvalidationListenerTest {

    @Mock private TranslationService translationService;

    @InjectMocks private TranslationInvalidationListener listener;

    @Test
    @DisplayName("이벤트의 글들의 번역문을 지운다")
    void deletesTranslations() {
        listener.onInvalidated(TranslationInvalidatedEvent.of(ContentType.FEED, 1L, 2L));

        verify(translationService).deleteTranslationCaches(ContentType.FEED, List.of(1L, 2L));
    }

    @Test
    @DisplayName("글이 없으면 아무것도 하지 않는다")
    void ignoresEmpty() {
        listener.onInvalidated(TranslationInvalidatedEvent.of(ContentType.FEED, List.of()));

        verifyNoInteractions(translationService);
    }

    @Test
    @DisplayName("번역문 삭제가 실패해도 예외를 밖으로 내지 않는다 (원문 쪽은 이미 커밋됨)")
    void swallowsFailure() {
        when(translationService.deleteTranslationCaches(any(), anyCollection()))
                .thenThrow(new RuntimeException("db down"));

        assertThatCode(
                        () ->
                                listener.onInvalidated(
                                        TranslationInvalidatedEvent.of(ContentType.DM, 9L)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("이벤트는 null 을 빼고 중복을 지운다")
    void eventNormalizesIds() {
        TranslationInvalidatedEvent event =
                new TranslationInvalidatedEvent(
                        ContentType.GUILD_POST, Arrays.asList(3L, null, 3L, 4L));

        assertThat(event.contentIds()).containsExactly(3L, 4L);
        assertThat(new TranslationInvalidatedEvent(ContentType.GUILD, null).contentIds()).isEmpty();
        assertThat(TranslationInvalidatedEvent.of(ContentType.GUILD, (Long[]) null).contentIds())
                .isEmpty();
        assertThat(
                        TranslationInvalidatedEvent.of(ContentType.GUILD, (List<Long>) null)
                                .contentIds())
                .isEmpty();
        assertThatThrownBy(() -> TranslationInvalidatedEvent.of(null, 1L))
                .isInstanceOf(NullPointerException.class);
    }
}
