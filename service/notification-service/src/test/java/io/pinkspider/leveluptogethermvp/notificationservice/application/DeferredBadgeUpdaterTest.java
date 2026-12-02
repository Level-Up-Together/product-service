package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.SyncTaskExecutor;

@ExtendWith(MockitoExtension.class)
@DisplayName("DeferredBadgeUpdater 테스트 (LUT-891)")
class DeferredBadgeUpdaterTest {

    private static final String USER_ID = "user-1";

    @Mock private FcmPushService fcmPushService;

    @Mock private NotificationRepository notificationRepository;

    @Test
    @DisplayName("보내는 순간의 미읽음 수로 badge-only 푸시를 보낸다")
    void schedule_sendsUnreadCountAtSendTime() {
        DeferredBadgeUpdater updater =
                new DeferredBadgeUpdater(fcmPushService, notificationRepository, Runnable::run);
        when(notificationRepository.countUnreadByUserId(USER_ID)).thenReturn(3);

        updater.schedule(USER_ID);

        verify(fcmPushService).sendBadgeUpdate(USER_ID, 3);
    }

    @Test
    @DisplayName("지연 실행기(스프링 생성자)를 거쳐 응답 뒤에 보낸다")
    void schedule_viaDelayedExecutor() {
        DeferredBadgeUpdater updater =
                new DeferredBadgeUpdater(
                        fcmPushService, notificationRepository, new SyncTaskExecutor(), 0L);
        when(notificationRepository.countUnreadByUserId(USER_ID)).thenReturn(2);

        updater.schedule(USER_ID);

        verify(fcmPushService, timeout(5_000)).sendBadgeUpdate(USER_ID, 2);
    }

    @Test
    @DisplayName("미읽음 조회가 실패해도 예외를 밖으로 던지지 않고 푸시를 보내지 않는다")
    void sendNow_countFails_swallowed() {
        DeferredBadgeUpdater updater =
                new DeferredBadgeUpdater(fcmPushService, notificationRepository, Runnable::run);
        when(notificationRepository.countUnreadByUserId(USER_ID))
                .thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> updater.schedule(USER_ID)).doesNotThrowAnyException();

        verify(fcmPushService, never()).sendBadgeUpdate(anyString(), anyInt());
    }

    @Test
    @DisplayName("예약이 거절돼도 요청을 막지 않는다")
    void schedule_rejected_swallowed() {
        DeferredBadgeUpdater updater =
                new DeferredBadgeUpdater(
                        fcmPushService,
                        notificationRepository,
                        task -> {
                            throw new RejectedExecutionException("queue full");
                        });

        assertThatCode(() -> updater.schedule(USER_ID)).doesNotThrowAnyException();

        verify(notificationRepository, never()).countUnreadByUserId(anyString());
    }

    @Test
    @DisplayName("푸시 전송이 실패해도 예외를 밖으로 던지지 않는다")
    void sendNow_pushFails_swallowed() {
        DeferredBadgeUpdater updater =
                new DeferredBadgeUpdater(fcmPushService, notificationRepository, Runnable::run);
        when(notificationRepository.countUnreadByUserId(USER_ID)).thenReturn(1);
        doThrow(new IllegalStateException("fcm down"))
                .when(fcmPushService)
                .sendBadgeUpdate(USER_ID, 1);

        assertThatCode(() -> updater.schedule(USER_ID)).doesNotThrowAnyException();
    }
}
