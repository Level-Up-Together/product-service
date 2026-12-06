package io.pinkspider.leveluptogethermvp.gamificationservice.stats.scheduler;

import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.PracticeShieldBatchService;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * LUT-924: 연속 실천 방어권 배치 스케줄러 — 10분마다 놓친 날을 방어권으로 덮고, 때가 된 방어권 사용 알림을 낸다.
 *
 * <p>유저마다 시간대가 달라 "하루가 끝난 시각"·"아침"이 제각각이다. 그래서 정해진 시각에 한 번이 아니라 자주 돌고, 유저별 로컬 시각으로 판정한다. 여러 번 돌아도
 * 결과는 같다.
 */
@Component
@Slf4j
public class PracticeShieldScheduler {

    private final PracticeShieldBatchService batchService;
    private final boolean enabled;

    public PracticeShieldScheduler(
            PracticeShieldBatchService batchService,
            @Value("${app.practice-shield.batch.enabled:true}") boolean enabled) {
        this.batchService = batchService;
        this.enabled = enabled;
    }

    @Scheduled(cron = "0 5/10 * * * *")
    @SchedulerLock(
            name = "PracticeShieldScheduler_run",
            lockAtMostFor = "PT9M",
            lockAtLeastFor = "PT30S")
    public void run() {
        if (!enabled) {
            return;
        }
        try {
            PracticeShieldBatchService.Result result = batchService.run(Instant.now());
            if (result.shieldedDays() > 0 || result.notified() > 0) {
                log.info("방어권 배치: 방어 {}일, 알림 {}건", result.shieldedDays(), result.notified());
            }
        } catch (Exception e) {
            log.error("방어권 배치 오류", e);
        }
    }
}
