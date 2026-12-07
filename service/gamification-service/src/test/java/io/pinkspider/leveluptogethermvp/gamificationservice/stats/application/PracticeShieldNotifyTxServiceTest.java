package io.pinkspider.leveluptogethermvp.gamificationservice.stats.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.event.PracticeShieldUsedEvent;
import io.pinkspider.global.facade.dto.PracticeStreakDto;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.PracticeShieldLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.PracticeShieldLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.PracticeShieldNotifyTxService.Outcome;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
@DisplayName("방어권 사용 알림 한 건 (LUT-924)")
class PracticeShieldNotifyTxServiceTest {

    private static final String USER_ID = "user-924";
    private static final long LOG_ID = 7L;
    private static final int NOTIFY_HOUR = 9;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /** 방어된 날 */
    private static final LocalDate SHIELD_DATE = LocalDate.of(2026, 11, 4);

    @Mock private PracticeShieldLogRepository practiceShieldLogRepository;
    @Mock private UserStatsService userStatsService;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private PracticeShieldNotifyTxService notifyTxService;

    private PracticeShieldLog pendingLog() {
        return PracticeShieldLog.builder()
                .id(LOG_ID)
                .userId(USER_ID)
                .shieldDate(SHIELD_DATE)
                .build();
    }

    private void givenLog(PracticeShieldLog log) {
        when(practiceShieldLogRepository.findById(LOG_ID)).thenReturn(Optional.of(log));
        when(userStatsService.resolveUserZone(USER_ID)).thenReturn(SEOUL);
    }

    /** 한국 시간 그 날짜·시각의 순간 */
    private static Instant seoul(LocalDate date, int hour, int minute) {
        return date.atTime(hour, minute).atZone(SEOUL).toInstant();
    }

    @Test
    @DisplayName("방어된 다음 날 아침 9시가 지나면 알린다 — 참조 값은 방어된 날, 인자는 남은 방어권 수")
    void notifiesNextMorning() {
        PracticeShieldLog log = pendingLog();
        givenLog(log);
        when(userStatsService.getPracticeStreak(USER_ID))
                .thenReturn(new PracticeStreakDto(3, 3, SHIELD_DATE.minusDays(1), 1, SHIELD_DATE));
        Instant now = seoul(SHIELD_DATE.plusDays(1), 9, 5);

        assertThat(notifyTxService.notifyIfDue(LOG_ID, now, NOTIFY_HOUR))
                .isEqualTo(Outcome.NOTIFIED);

        ArgumentCaptor<PracticeShieldUsedEvent> event =
                ArgumentCaptor.forClass(PracticeShieldUsedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().userId()).isEqualTo(USER_ID);
        assertThat(event.getValue().shieldEpochDay()).isEqualTo(SHIELD_DATE.toEpochDay());
        assertThat(event.getValue().shieldsRemaining()).isEqualTo(1);
        assertThat(log.getNotifiedAt())
                .isEqualTo(LocalDateTime.ofInstant(now, java.time.ZoneOffset.UTC));
    }

    @Test
    @DisplayName("아침 9시 전에는 기다린다 — 자정 직후에 푸시를 보내지 않는다")
    void waitsUntilMorning() {
        PracticeShieldLog log = pendingLog();
        givenLog(log);

        assertThat(
                        notifyTxService.notifyIfDue(
                                LOG_ID, seoul(SHIELD_DATE.plusDays(1), 0, 40), NOTIFY_HOUR))
                .isEqualTo(Outcome.WAITING);
        assertThat(
                        notifyTxService.notifyIfDue(
                                LOG_ID, seoul(SHIELD_DATE.plusDays(1), 8, 59), NOTIFY_HOUR))
                .isEqualTo(Outcome.WAITING);

        assertThat(log.getNotifiedAt()).isNull();
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("그날을 넘긴 기록은 알리지 않고 닫는다 — \"어제\"라는 문구가 맞지 않는다")
    void closesStaleLogWithoutNotifying() {
        PracticeShieldLog log = pendingLog();
        givenLog(log);
        Instant now = seoul(SHIELD_DATE.plusDays(2), 10, 0);

        assertThat(notifyTxService.notifyIfDue(LOG_ID, now, NOTIFY_HOUR))
                .isEqualTo(Outcome.CLOSED_STALE);

        assertThat(log.getNotifiedAt()).isNotNull();
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("시각은 유저 시간대로 본다 — 한국은 아침이어도 뉴욕 유저는 아직 전날 저녁이라 기다린다")
    void usesUserTimezone() {
        PracticeShieldLog log = pendingLog();
        when(practiceShieldLogRepository.findById(LOG_ID)).thenReturn(Optional.of(log));
        when(userStatsService.resolveUserZone(USER_ID)).thenReturn(ZoneId.of("America/New_York"));

        // 한국 11/5 10:00 = 뉴욕 11/4 20:00 — 방어된 날(11/4)이 아직 "오늘"이다
        assertThat(
                        notifyTxService.notifyIfDue(
                                LOG_ID, seoul(SHIELD_DATE.plusDays(1), 10, 0), NOTIFY_HOUR))
                .isEqualTo(Outcome.WAITING);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("이미 닫힌 기록·없는 기록은 건너뛴다")
    void skipsHandledOrMissing() {
        PracticeShieldLog done =
                PracticeShieldLog.builder()
                        .id(LOG_ID)
                        .userId(USER_ID)
                        .shieldDate(SHIELD_DATE)
                        .notifiedAt(LocalDateTime.of(2026, 11, 5, 0, 5))
                        .build();
        when(practiceShieldLogRepository.findById(LOG_ID)).thenReturn(Optional.of(done));
        when(practiceShieldLogRepository.findById(99L)).thenReturn(Optional.empty());
        Instant now = seoul(SHIELD_DATE.plusDays(1), 10, 0);

        assertThat(notifyTxService.notifyIfDue(LOG_ID, now, NOTIFY_HOUR))
                .isEqualTo(Outcome.SKIPPED);
        assertThat(notifyTxService.notifyIfDue(99L, now, NOTIFY_HOUR)).isEqualTo(Outcome.SKIPPED);
        verify(eventPublisher, never()).publishEvent(any());
    }
}
