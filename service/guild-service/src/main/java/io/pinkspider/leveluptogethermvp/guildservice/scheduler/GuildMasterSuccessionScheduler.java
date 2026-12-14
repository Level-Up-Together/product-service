package io.pinkspider.leveluptogethermvp.guildservice.scheduler;

import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessionBatchService;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessionProperties;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * LUT-969: 길드 마스터 자동 승계 스케줄러 — 하루 한 번(기본 10:00 KST) 예고해 둔 길드를 처리하고, 마스터가 오래 출석하지 않은 길드에 새로 예고한다.
 *
 * <p>예고·승계 알림이 이때 푸시로 나가므로 새벽을 피한 시각이다. 시각은 {@code guild.master-succession.cron} 으로 바꾼다.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class GuildMasterSuccessionScheduler {

    private final GuildMasterSuccessionBatchService batchService;
    private final GuildMasterSuccessionProperties properties;

    @Scheduled(cron = "${guild.master-succession.cron:0 0 10 * * *}", zone = "Asia/Seoul")
    @SchedulerLock(
            name = "GuildMasterSuccessionScheduler_run",
            lockAtMostFor = "PT30M",
            lockAtLeastFor = "PT1M")
    public void run() {
        if (!properties.isEnabled()) {
            return;
        }
        try {
            GuildMasterSuccessionBatchService.Result result = batchService.run(LocalDateTime.now());
            log.info(
                    "길드 마스터 승계 배치: 예고 {}곳, 승계 {}곳, 예고 거둠 {}곳, 대기 {}곳",
                    result.noticed(),
                    result.transferred(),
                    result.canceled(),
                    result.waiting());
        } catch (Exception e) {
            log.error("길드 마스터 승계 배치 오류", e);
        }
    }
}
