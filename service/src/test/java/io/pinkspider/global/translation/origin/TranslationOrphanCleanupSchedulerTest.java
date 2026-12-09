package io.pinkspider.global.translation.origin;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** LUT-947: 원문 없는 번역문 정리 스케줄러 */
class TranslationOrphanCleanupSchedulerTest {

    private final TranslationOrphanCleanupService cleanupService =
            mock(TranslationOrphanCleanupService.class);

    @Test
    @DisplayName("켜져 있으면 정리를 부른다")
    void runsWhenEnabled() {
        new TranslationOrphanCleanupScheduler(cleanupService, true).cleanup();

        verify(cleanupService).cleanup();
    }

    @Test
    @DisplayName("꺼져 있으면 부르지 않는다")
    void skipsWhenDisabled() {
        new TranslationOrphanCleanupScheduler(cleanupService, false).cleanup();

        verifyNoInteractions(cleanupService);
    }

    @Test
    @DisplayName("정리 오류는 삼킨다")
    void swallowsFailure() {
        when(cleanupService.cleanup()).thenThrow(new RuntimeException("boom"));

        assertThatCode(() -> new TranslationOrphanCleanupScheduler(cleanupService, true).cleanup())
                .doesNotThrowAnyException();
    }
}
