package io.pinkspider.leveluptogethermvp.statsservice.activity.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import io.pinkspider.leveluptogethermvp.statsservice.activity.application.UserActivityFlushService;
import io.pinkspider.leveluptogethermvp.statsservice.language.application.UserLanguageFlushService;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserActivityFlushScheduler 테스트 (LUT-598)")
class UserActivityFlushSchedulerTest {

    @Mock private UserActivityFlushService flushService;
    @Mock private UserLanguageFlushService languageFlushService;

    @InjectMocks private UserActivityFlushScheduler scheduler;

    @Test
    @DisplayName("그제 → 어제 순서로 2일을 flush 한다 (전날 실행 누락 보정) — 날짜마다 활동 다음 언어(LUT-900)")
    void flushesTwoDaysOldestFirst() {
        LocalDate today = LocalDate.of(2026, 10, 23);

        scheduler.flushRecentDays(today);

        InOrder order = inOrder(flushService, languageFlushService);
        order.verify(flushService).flush(LocalDate.of(2026, 10, 21));
        order.verify(languageFlushService).flush(LocalDate.of(2026, 10, 21));
        order.verify(flushService).flush(LocalDate.of(2026, 10, 22));
        order.verify(languageFlushService).flush(LocalDate.of(2026, 10, 22));
        verify(flushService, times(2)).flush(any());
        verify(languageFlushService, times(2)).flush(any());
    }

    @Test
    @DisplayName("한 날짜가 실패해도 다음 날짜는 계속 flush 한다")
    void continuesAfterFailure() {
        LocalDate today = LocalDate.of(2026, 10, 23);
        doThrow(new IllegalStateException("redis down"))
                .when(flushService)
                .flush(LocalDate.of(2026, 10, 21));

        scheduler.flushRecentDays(today);

        verify(flushService).flush(LocalDate.of(2026, 10, 22));
    }

    @Test
    @DisplayName("LUT-900: 활동 적재가 실패해도 같은 날짜의 언어 적재는 돈다")
    void languageRunsWhenActivityFails() {
        LocalDate today = LocalDate.of(2026, 10, 23);
        doThrow(new IllegalStateException("db down"))
                .when(flushService)
                .flush(LocalDate.of(2026, 10, 21));

        scheduler.flushRecentDays(today);

        verify(languageFlushService).flush(LocalDate.of(2026, 10, 21));
        verify(languageFlushService).flush(LocalDate.of(2026, 10, 22));
    }

    @Test
    @DisplayName("LUT-900: 언어 적재가 실패해도 다음 날짜의 활동·언어 적재는 계속한다")
    void continuesAfterLanguageFailure() {
        LocalDate today = LocalDate.of(2026, 10, 23);
        doThrow(new IllegalStateException("redis down"))
                .when(languageFlushService)
                .flush(LocalDate.of(2026, 10, 21));

        scheduler.flushRecentDays(today);

        verify(flushService).flush(LocalDate.of(2026, 10, 22));
        verify(languageFlushService).flush(LocalDate.of(2026, 10, 22));
    }

    @Test
    @DisplayName("스케줄 진입점은 KST 오늘 기준으로 2일을 flush 한다")
    void entryPointUsesToday() {
        scheduler.flushRecentDays();

        verify(flushService, times(2)).flush(any());
        verify(languageFlushService, times(2)).flush(any());
    }
}
