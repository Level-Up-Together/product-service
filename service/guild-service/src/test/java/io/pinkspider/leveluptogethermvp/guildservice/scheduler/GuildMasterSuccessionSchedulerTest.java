package io.pinkspider.leveluptogethermvp.guildservice.scheduler;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessionBatchService;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessionBatchService.Result;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessionProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("길드 마스터 자동 승계 스케줄러 (LUT-969)")
class GuildMasterSuccessionSchedulerTest {

    @Mock private GuildMasterSuccessionBatchService batchService;

    private final GuildMasterSuccessionProperties properties =
            new GuildMasterSuccessionProperties();

    private GuildMasterSuccessionScheduler scheduler() {
        return new GuildMasterSuccessionScheduler(batchService, properties);
    }

    @Test
    @DisplayName("켜져 있으면 배치를 돌린다")
    void runsBatch() {
        when(batchService.run(any())).thenReturn(new Result(1, 2, 3, 4));

        scheduler().run();

        verify(batchService).run(any());
    }

    @Test
    @DisplayName("꺼져 있으면 아무것도 하지 않는다")
    void disabled() {
        properties.setEnabled(false);

        scheduler().run();

        verifyNoInteractions(batchService);
    }

    @Test
    @DisplayName("배치가 실패해도 스케줄러 스레드로 예외를 올리지 않는다")
    void swallowsFailure() {
        when(batchService.run(any())).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> scheduler().run()).doesNotThrowAnyException();
    }
}
