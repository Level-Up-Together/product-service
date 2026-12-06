package io.pinkspider.leveluptogethermvp.gamificationservice.stats.scheduler;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.PracticeShieldBatchService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("연속 실천 방어권 배치 스케줄러 (LUT-924)")
class PracticeShieldSchedulerTest {

    @Mock private PracticeShieldBatchService batchService;

    @Test
    @DisplayName("켜져 있으면 배치를 한 번 돌린다")
    void runsBatchWhenEnabled() {
        when(batchService.run(any())).thenReturn(new PracticeShieldBatchService.Result(1, 1));

        new PracticeShieldScheduler(batchService, true).run();

        verify(batchService).run(any());
    }

    @Test
    @DisplayName("아무 일도 없었던 실행도 정상이다")
    void nothingToDo() {
        when(batchService.run(any())).thenReturn(new PracticeShieldBatchService.Result(0, 0));

        assertThatCode(() -> new PracticeShieldScheduler(batchService, true).run())
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("꺼져 있으면 배치를 부르지 않는다")
    void skipsWhenDisabled() {
        new PracticeShieldScheduler(batchService, false).run();

        verify(batchService, never()).run(any());
    }

    @Test
    @DisplayName("배치가 실패해도 예외를 밖으로 던지지 않는다(다음 실행 때 다시 한다)")
    void swallowsFailure() {
        when(batchService.run(any())).thenThrow(new IllegalStateException("db"));

        assertThatCode(() -> new PracticeShieldScheduler(batchService, true).run())
                .doesNotThrowAnyException();
    }
}
