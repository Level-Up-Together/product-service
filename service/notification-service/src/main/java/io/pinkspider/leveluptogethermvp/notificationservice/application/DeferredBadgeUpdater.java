package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static io.pinkspider.global.config.AsyncConfig.EVENT_EXECUTOR;

import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

/**
 * LUT-891: 앱 아이콘 숫자를 맞추는 badge-only 푸시를 <b>응답 뒤 조금 늦게</b> 보낸다 — {@code POST
 * /api/v1/device-tokens/badge/reset} 전용.
 *
 * <p>구 앱(RN)은 콜드 스타트 때 이 API 를 부르고, 응답을 받은 <b>뒤</b> 아이콘을 0 으로 지운다. 서버가 실제 미읽음 수로 badge-only 푸시를 보내도
 * 그 푸시가 앱의 지우기보다 먼저 닿으면 다시 0 이 된다. 그래서 응답이 나간 뒤 {@code notification.badge.reset-push-delay-ms}(기본
 * 3초) 기다렸다 보낸다. 숫자는 보내는 순간 다시 센다 — 그사이 읽었으면 줄어든 값이 나간다.
 *
 * <p>서버가 그 사이 꺼지면 이 푸시는 사라진다(다음 푸시·읽음 동기화가 맞춘다). Android 는 런처 뱃지가 트레이 알림 수라 badge-only 푸시를 보내지
 * 않는다({@link FcmPushService#sendBadgeUpdate}).
 */
@Slf4j
@Component
public class DeferredBadgeUpdater {

    private final FcmPushService fcmPushService;
    private final NotificationRepository notificationRepository;
    private final Executor delayedExecutor;

    @Autowired
    public DeferredBadgeUpdater(
            FcmPushService fcmPushService,
            NotificationRepository notificationRepository,
            @Qualifier(EVENT_EXECUTOR) TaskExecutor eventExecutor,
            @Value("${notification.badge.reset-push-delay-ms:3000}") long delayMs) {
        this(
                fcmPushService,
                notificationRepository,
                CompletableFuture.delayedExecutor(delayMs, TimeUnit.MILLISECONDS, eventExecutor));
    }

    DeferredBadgeUpdater(
            FcmPushService fcmPushService,
            NotificationRepository notificationRepository,
            Executor delayedExecutor) {
        this.fcmPushService = fcmPushService;
        this.notificationRepository = notificationRepository;
        this.delayedExecutor = delayedExecutor;
    }

    /** 지연 뒤 그 순간의 미읽음 수로 badge-only 푸시. 예약 실패도 요청을 막지 않는다. */
    public void schedule(String userId) {
        try {
            delayedExecutor.execute(() -> sendNow(userId));
        } catch (Exception e) {
            log.warn("아이콘 숫자 푸시 예약 실패: userId={}, error={}", userId, e.getMessage());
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
