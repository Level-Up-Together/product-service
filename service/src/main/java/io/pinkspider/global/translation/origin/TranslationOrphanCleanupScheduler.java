package io.pinkspider.global.translation.origin;

import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * LUT-947: 원문 없는 번역문 정리 스케줄러 — 매일 04:30 KST. 원문을 지운 뒤 바로 지우지 못한 번역문(일괄 삭제·DB 연쇄 삭제·이벤트 실패)과 보관 기간이
 * 지난 탑 채팅 번역문을 지운다. 배포 뒤 첫 실행이 이미 쌓인 번역문도 정리한다.
 */
@Slf4j
@Component
public class TranslationOrphanCleanupScheduler {

    private final TranslationOrphanCleanupService cleanupService;
    private final boolean enabled;

    public TranslationOrphanCleanupScheduler(
            TranslationOrphanCleanupService cleanupService,
            @Value("${app.translation.orphan-cleanup.enabled:true}") boolean enabled) {
        this.cleanupService = cleanupService;
        this.enabled = enabled;
    }

    @Scheduled(cron = "0 30 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(
            name = "TranslationOrphanCleanupScheduler_cleanup",
            lockAtMostFor = "PT30M",
            lockAtLeastFor = "PT1M")
    public void cleanup() {
        if (!enabled) {
            return;
        }
        try {
            cleanupService.cleanup();
        } catch (Exception e) {
            log.error("원문 없는 번역문 정리 오류", e);
        }
    }
}
