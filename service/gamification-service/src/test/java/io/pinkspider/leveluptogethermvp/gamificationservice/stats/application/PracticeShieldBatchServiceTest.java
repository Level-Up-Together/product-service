package io.pinkspider.leveluptogethermvp.gamificationservice.stats.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.PracticeShieldLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.PracticeShieldLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.PracticeShieldNotifyTxService.Outcome;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.UserSubscriptionRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("연속 실천 방어권 배치 (LUT-924)")
class PracticeShieldBatchServiceTest {

    private static final int GRACE = 30;
    private static final int NOTIFY_HOUR = 9;

    /** UTC 2026-11-05 01:00 */
    private static final Instant NOW = Instant.parse("2026-11-05T01:00:00Z");

    @Mock private UserSubscriptionRepository userSubscriptionRepository;
    @Mock private UserStatsRepository userStatsRepository;
    @Mock private PracticeShieldLogRepository practiceShieldLogRepository;
    @Mock private UserStatsService userStatsService;
    @Mock private PracticeShieldNotifyTxService notifyTxService;

    private PracticeShieldBatchService batchService;

    @BeforeEach
    void setUp() {
        batchService =
                new PracticeShieldBatchService(
                        userSubscriptionRepository,
                        userStatsRepository,
                        practiceShieldLogRepository,
                        userStatsService,
                        notifyTxService,
                        GRACE,
                        NOTIFY_HOUR);
    }

    private static UserSubscription subscriptionOf(String userId) {
        return UserSubscription.builder().userId(userId).build();
    }

    private static PracticeShieldLog pendingLog(long id, String userId) {
        return PracticeShieldLog.builder()
                .id(id)
                .userId(userId)
                .shieldDate(LocalDate.of(2026, 11, 4))
                .build();
    }

    @Test
    @DisplayName("최근 3일 안에 권한이 있던 구독자 중, 놓친 날이 있는 유저만 골라 방어한다")
    void shieldsCandidatesAmongRecentSubscribers() {
        when(userSubscriptionRepository.findAllEntitled(LocalDateTime.of(2026, 11, 2, 1, 0)))
                .thenReturn(List.of(subscriptionOf("a"), subscriptionOf("b"), subscriptionOf("c")));
        // 연속이 이어진 마지막 날이 UTC 오늘-4 ~ 오늘-1 인 유저만 후보다
        when(userStatsRepository.findPracticeShieldCandidateUserIds(
                        List.of("a", "b", "c"),
                        LocalDate.of(2026, 11, 1),
                        LocalDate.of(2026, 11, 4)))
                .thenReturn(List.of("a", "c"));
        when(userStatsService.shieldMissedPracticeDays("a", NOW, GRACE))
                .thenReturn(List.of(LocalDate.of(2026, 11, 4)));
        when(userStatsService.shieldMissedPracticeDays("c", NOW, GRACE)).thenReturn(List.of());
        when(practiceShieldLogRepository.findByNotifiedAtIsNullOrderByIdAsc())
                .thenReturn(List.of());

        PracticeShieldBatchService.Result result = batchService.run(NOW);

        assertThat(result).isEqualTo(new PracticeShieldBatchService.Result(1, 0));
        verify(userStatsService, never()).shieldMissedPracticeDays(eq("b"), any(), anyInt());
    }

    @Test
    @DisplayName("구독자가 없으면 통계를 읽지 않는다")
    void noSubscribers_noStatsQuery() {
        when(userSubscriptionRepository.findAllEntitled(any())).thenReturn(List.of());

        assertThat(batchService.shieldMissedDays(NOW)).isZero();

        verify(userStatsRepository, never())
                .findPracticeShieldCandidateUserIds(any(), any(), any());
    }

    @Test
    @DisplayName("한 유저의 방어 처리가 실패해도 다음 유저는 처리한다")
    void shieldFailureDoesNotStopOthers() {
        when(userSubscriptionRepository.findAllEntitled(any()))
                .thenReturn(List.of(subscriptionOf("a"), subscriptionOf("b")));
        when(userStatsRepository.findPracticeShieldCandidateUserIds(any(), any(), any()))
                .thenReturn(List.of("a", "b"));
        when(userStatsService.shieldMissedPracticeDays("a", NOW, GRACE))
                .thenThrow(new IllegalStateException("db"));
        when(userStatsService.shieldMissedPracticeDays("b", NOW, GRACE))
                .thenReturn(List.of(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 4)));

        assertThat(batchService.shieldMissedDays(NOW)).isEqualTo(2);
    }

    @Test
    @DisplayName("알림 대기 기록을 하나씩 처리하고, 실제로 알린 것만 센다 — 한 건이 실패해도 계속한다")
    void notifiesPendingLogs() {
        when(practiceShieldLogRepository.findByNotifiedAtIsNullOrderByIdAsc())
                .thenReturn(
                        List.of(
                                pendingLog(1L, "a"),
                                pendingLog(2L, "b"),
                                pendingLog(3L, "c"),
                                pendingLog(4L, "d")));
        when(notifyTxService.notifyIfDue(1L, NOW, NOTIFY_HOUR)).thenReturn(Outcome.NOTIFIED);
        when(notifyTxService.notifyIfDue(2L, NOW, NOTIFY_HOUR)).thenReturn(Outcome.WAITING);
        when(notifyTxService.notifyIfDue(3L, NOW, NOTIFY_HOUR))
                .thenThrow(new IllegalStateException("db"));
        when(notifyTxService.notifyIfDue(4L, NOW, NOTIFY_HOUR)).thenReturn(Outcome.NOTIFIED);

        assertThat(batchService.notifyPending(NOW)).isEqualTo(2);
    }
}
