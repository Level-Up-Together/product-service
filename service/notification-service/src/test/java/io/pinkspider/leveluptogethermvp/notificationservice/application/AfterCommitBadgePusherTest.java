package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("AfterCommitBadgePusher 테스트 (LUT-949)")
class AfterCommitBadgePusherTest {

    private static final String USER_ID = "user-1";

    @Mock private FcmPushService fcmPushService;

    @Mock private NotificationRepository notificationRepository;

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private AfterCommitBadgePusher directPusher() {
        return new AfterCommitBadgePusher(fcmPushService, notificationRepository, Runnable::run);
    }

    @Test
    @DisplayName("트랜잭션 밖이면 바로 맡기고, 보내는 순간의 미읽음 수로 badge-only 푸시를 보낸다")
    void push_withoutTransaction_sendsUnreadCountAtSendTime() {
        when(notificationRepository.countUnreadByUserId(USER_ID)).thenReturn(3);

        directPusher().push(USER_ID);

        verify(fcmPushService).sendBadgeUpdate(USER_ID, 3);
    }

    @Test
    @DisplayName("트랜잭션 안이면 커밋 전에는 보내지 않고, 커밋 뒤에 보낸다")
    void push_insideTransaction_waitsForCommit() {
        TransactionSynchronizationManager.initSynchronization();
        when(notificationRepository.countUnreadByUserId(USER_ID)).thenReturn(1);

        directPusher().push(USER_ID);

        verify(notificationRepository, never()).countUnreadByUserId(anyString());
        verify(fcmPushService, never()).sendBadgeUpdate(anyString(), anyInt());

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);

        verify(fcmPushService).sendBadgeUpdate(USER_ID, 1);
    }

    @Test
    @DisplayName("트랜잭션이 롤백되면 보내지 않는다")
    void push_rolledBack_sendsNothing() {
        TransactionSynchronizationManager.initSynchronization();

        directPusher().push(USER_ID);
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verify(notificationRepository, never()).countUnreadByUserId(anyString());
        verify(fcmPushService, never()).sendBadgeUpdate(anyString(), anyInt());
    }

    @Test
    @DisplayName("스프링 생성자(실행기)를 거쳐 보낸다")
    void push_viaSpringConstructor() {
        AfterCommitBadgePusher pusher =
                new AfterCommitBadgePusher(
                        fcmPushService, notificationRepository, new SyncTaskExecutor());
        when(notificationRepository.countUnreadByUserId(USER_ID)).thenReturn(2);

        pusher.push(USER_ID);

        verify(fcmPushService).sendBadgeUpdate(USER_ID, 2);
    }

    @Test
    @DisplayName("실행기가 거절해도 요청을 막지 않는다")
    void push_rejected_swallowed() {
        AfterCommitBadgePusher pusher =
                new AfterCommitBadgePusher(
                        fcmPushService,
                        notificationRepository,
                        task -> {
                            throw new RejectedExecutionException("queue full");
                        });

        assertThatCode(() -> pusher.push(USER_ID)).doesNotThrowAnyException();

        verify(notificationRepository, never()).countUnreadByUserId(anyString());
    }

    @Test
    @DisplayName("미읽음 조회가 실패해도 예외를 밖으로 던지지 않고 푸시를 보내지 않는다")
    void sendNow_countFails_swallowed() {
        when(notificationRepository.countUnreadByUserId(USER_ID))
                .thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> directPusher().push(USER_ID)).doesNotThrowAnyException();

        verify(fcmPushService, never()).sendBadgeUpdate(anyString(), anyInt());
    }

    @Test
    @DisplayName("푸시 전송이 실패해도 예외를 밖으로 던지지 않는다")
    void sendNow_pushFails_swallowed() {
        when(notificationRepository.countUnreadByUserId(USER_ID)).thenReturn(1);
        doThrow(new IllegalStateException("fcm down"))
                .when(fcmPushService)
                .sendBadgeUpdate(USER_ID, 1);

        assertThatCode(() -> directPusher().push(USER_ID)).doesNotThrowAnyException();
    }
}
