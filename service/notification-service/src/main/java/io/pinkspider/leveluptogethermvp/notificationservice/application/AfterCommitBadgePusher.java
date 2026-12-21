package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static io.pinkspider.global.config.AsyncConfig.EVENT_EXECUTOR;

import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.concurrent.Executor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * LUT-949: 앱 아이콘 숫자를 맞추는 badge-only 푸시를 <b>알림 트랜잭션이 커밋된 뒤 다른 스레드에서</b> 보낸다 — {@link
 * DeviceTokenService#syncBadgeCount} 전용.
 *
 * <p>예전엔 {@code syncBadgeCount} 가 트랜잭션 안에서 iOS 기기마다 FCM 을 동기로 불러, 알림을 지우거나 읽을 때마다 응답이 FCM 호출만큼 늦었다.
 * 알림 화면은 나갈 때까지 알림이 안 읽은 상태라 X 로 지울 때마다 이 길을 탔고, 응답을 기다리는 동안 X 를 다시 눌러 같은 알림 삭제 요청이 두 번 나갔다(둘째 요청은
 * "알림을 찾을 수 없습니다").
 *
 * <p>숫자는 보내는 순간 다시 센다 — 연달아 지워 푸시 순서가 바뀌어도 나중에 센 값이 나간다. 커밋 전에 세면 아직 안 지운 알림이 들어갈 수 있어서 커밋 뒤에 센다.
 * 트랜잭션이 롤백되면 보내지 않는다. 서버가 그 사이 꺼지면 이 푸시는 사라진다(다음 푸시·읽음 동기화가 맞춘다 — {@link DeferredBadgeUpdater} 와
 * 같다).
 */
@Slf4j
@Component
public class AfterCommitBadgePusher {

    private final FcmPushService fcmPushService;
    private final NotificationRepository notificationRepository;
    private final Executor executor;

    @Autowired
    public AfterCommitBadgePusher(
            FcmPushService fcmPushService,
            NotificationRepository notificationRepository,
            @Qualifier(EVENT_EXECUTOR) TaskExecutor eventExecutor) {
        this(fcmPushService, notificationRepository, (Executor) eventExecutor);
    }

    AfterCommitBadgePusher(
            FcmPushService fcmPushService,
            NotificationRepository notificationRepository,
            Executor executor) {
        this.fcmPushService = fcmPushService;
        this.notificationRepository = notificationRepository;
        this.executor = executor;
    }

    /** 진행 중인 트랜잭션이 있으면 커밋 뒤에, 없으면 바로 다른 스레드에 맡긴다. 요청을 막지 않는다. */
    public void push(String userId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            submit(userId);
                        }
                    });
            return;
        }
        submit(userId);
    }

    private void submit(String userId) {
        try {
            executor.execute(() -> sendNow(userId));
        } catch (Exception e) {
            log.warn("아이콘 숫자 푸시 맡기기 실패: userId={}, error={}", userId, e.getMessage());
        }
    }

    void sendNow(String userId) {
        try {
            int unread = notificationRepository.countUnreadByUserId(userId);
            fcmPushService.sendBadgeUpdate(userId, unread);
        } catch (Exception e) {
            log.warn("아이콘 숫자 푸시 실패: userId={}, error={}", userId, e.getMessage());
        }
    }
}
