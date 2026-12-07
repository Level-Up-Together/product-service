package io.pinkspider.leveluptogethermvp.gamificationservice.stats.application;

import io.pinkspider.global.event.PracticeShieldUsedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.PracticeShieldLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.PracticeShieldLogRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-924: 방어권 사용 알림 한 건 — 기록 한 행을 한 트랜잭션에서 처리한다.
 *
 * <p>알림은 방어된 <b>다음 날 아침</b>(유저 로컬 {@code notifyHour} 시 이후)에 낸다. 문구가 "어제 미션을 놓쳤지만…" 이고, 자정 직후에 푸시를
 * 보내지 않으려는 것이다. 그날을 넘긴 기록(배치가 멈췄던 날·이력 재계산으로 생긴 옛 기록)은 알리지 않고 닫는다.
 *
 * <p>이벤트는 이 트랜잭션 안에서 발행한다 — 알림 리스너가 커밋 뒤({@code AFTER_COMMIT})에 받는다. 같은 날의 알림은 알림 쪽 중복 방지(참조 ID =
 * 방어된 날)가 한 번 더 막는다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PracticeShieldNotifyTxService {

    /** 처리 결과 */
    public enum Outcome {
        /** 알림을 냈다 */
        NOTIFIED,
        /** 때를 놓쳐 알리지 않고 닫았다 */
        CLOSED_STALE,
        /** 아직 때가 아니다(다음 실행 때 다시 본다) */
        WAITING,
        /** 이미 처리됐거나 없는 기록 */
        SKIPPED
    }

    private final PracticeShieldLogRepository practiceShieldLogRepository;
    private final UserStatsService userStatsService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(transactionManager = "gamificationTransactionManager")
    public Outcome notifyIfDue(Long logId, Instant now, int notifyHour) {
        PracticeShieldLog shieldLog = practiceShieldLogRepository.findById(logId).orElse(null);
        if (shieldLog == null || shieldLog.getNotifiedAt() != null) {
            return Outcome.SKIPPED;
        }
        String userId = shieldLog.getUserId();
        ZonedDateTime localNow = now.atZone(userStatsService.resolveUserZone(userId));
        LocalDate yesterday = localNow.toLocalDate().minusDays(1);
        LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);

        if (shieldLog.getShieldDate().isBefore(yesterday)) {
            shieldLog.closeNotification(nowUtc);
            log.info(
                    "방어권 사용 알림 생략(지난 날짜): userId={}, shieldDate={}",
                    userId,
                    shieldLog.getShieldDate());
            return Outcome.CLOSED_STALE;
        }
        if (!shieldLog.getShieldDate().equals(yesterday) || localNow.getHour() < notifyHour) {
            return Outcome.WAITING;
        }

        int remaining = userStatsService.getPracticeStreak(userId).shieldsRemaining();
        shieldLog.closeNotification(nowUtc);
        eventPublisher.publishEvent(
                new PracticeShieldUsedEvent(
                        userId, shieldLog.getShieldDate().toEpochDay(), remaining));
        log.info(
                "방어권 사용 알림: userId={}, shieldDate={}, remaining={}",
                userId,
                shieldLog.getShieldDate(),
                remaining);
        return Outcome.NOTIFIED;
    }
}
