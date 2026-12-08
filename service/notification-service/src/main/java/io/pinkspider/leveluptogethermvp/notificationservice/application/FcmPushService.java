package io.pinkspider.leveluptogethermvp.notificationservice.application;

import com.google.firebase.messaging.*;
import io.pinkspider.global.messaging.PushMetrics;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.PushMessageRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.DeviceToken;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.DeviceTokenRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FCM 푸시 알림 서비스
 *
 * <p>LUT-891: iOS 푸시의 {@code aps.badge}(앱 아이콘 숫자)는 보내는 순간의 알림 미읽음 수({@link
 * NotificationRepository#countUnreadByUserId}) — 웹 헤더가 읽는 summary {@code unread_count} 와 같은 출처다.
 * 예전엔 디바이스 토큰 카운터를 푸시마다 +1 해서 실었는데, 읽음·삭제·인앱 알림 없는 푸시에서 카운터가 미읽음 수와 어긋나 "다 읽었는데 아이콘 1" 이 남았다. 이 푸시의
 * 알림 행은 {@code NotificationService} 가 커밋 뒤에 스트림에 적재하므로 이미 미읽음 수에 들어 있고, 알림 행 없이 나가는 푸시(테스트 푸시 등)는
 * 숫자를 올리지 않는다. {@code device_token.badge_count} 는 같은 값으로 맞춰 둔다(응답 호환용 기록).
 */
@Slf4j
@Service
public class FcmPushService {

    private final FirebaseMessaging firebaseMessaging;
    private final DeviceTokenRepository deviceTokenRepository;
    private final NotificationRepository notificationRepository;
    private final PushMetrics pushMetrics;

    @Autowired
    public FcmPushService(
            @Autowired(required = false) FirebaseMessaging firebaseMessaging,
            DeviceTokenRepository deviceTokenRepository,
            NotificationRepository notificationRepository,
            PushMetrics pushMetrics) {
        this.firebaseMessaging = firebaseMessaging;
        this.deviceTokenRepository = deviceTokenRepository;
        this.notificationRepository = notificationRepository;
        this.pushMetrics = pushMetrics;
    }

    /** 단일 사용자에게 푸시 알림 전송 */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void sendToUser(String userId, PushMessageRequest request) {
        if (firebaseMessaging == null) {
            log.warn("Firebase is not initialized. Skipping push notification.");
            return;
        }

        List<DeviceToken> tokens = deviceTokenRepository.findByUserIdAndIsActiveTrue(userId);
        if (tokens.isEmpty()) {
            log.debug("No active device tokens found for user: {}", userId);
            return;
        }

        // LUT-891: 아이콘 숫자 = 지금 미읽음 수 (카운터 +1 이 아니다)
        int badge = notificationRepository.countUnreadByUserId(userId);
        tokens.forEach(token -> token.syncBadgeCount(badge));

        for (DeviceToken token : tokens) {
            try {
                Message message = buildMessage(token, request, badge);
                String response = firebaseMessaging.send(message);
                pushMetrics.fcmSent(1);
                log.debug("Successfully sent message to user {}: {}", userId, response);
            } catch (FirebaseMessagingException e) {
                handleSendError(token, e);
            }
        }
    }

    /**
     * 여러 사용자에게 푸시 알림 전송
     *
     * <p>지금은 {@code user_ids} 로 발행하는 곳이 없다(어드민 캠페인도 유저마다 알림을 만들어 {@link #sendToUser} 로 간다).
     */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void sendToUsers(List<String> userIds, PushMessageRequest request) {
        if (firebaseMessaging == null) {
            log.warn("Firebase is not initialized. Skipping push notification.");
            return;
        }

        List<DeviceToken> tokens = deviceTokenRepository.findActiveTokensByUserIds(userIds);
        if (tokens.isEmpty()) {
            log.debug("No active device tokens found for users: {}", userIds);
            return;
        }

        // LUT-891: 유저마다 각자의 미읽음 수 — 유저 수만큼 세지 않고 한 번에 묶어 센다
        Map<String, Integer> unreadByUser = countUnreadByUser(tokens);
        List<Message> messages = new ArrayList<>(tokens.size());
        for (DeviceToken token : tokens) {
            int badge = unreadByUser.getOrDefault(token.getUserId(), 0);
            token.syncBadgeCount(badge);
            messages.add(buildMessage(token, request, badge));
        }

        try {
            BatchResponse batchResponse = firebaseMessaging.sendEach(messages);
            pushMetrics.fcmSent(batchResponse.getSuccessCount());
            log.info(
                    "Batch send completed. Success: {}, Failure: {}",
                    batchResponse.getSuccessCount(),
                    batchResponse.getFailureCount());

            // 실패한 토큰 처리
            handleBatchErrors(tokens, batchResponse);
        } catch (FirebaseMessagingException e) {
            log.error("Failed to send batch messages", e);
            messages.forEach(m -> pushMetrics.fcmFailed(errorCodeName(e)));
        }
    }

    /**
     * 토픽으로 푸시 알림 전송 (길드 채팅 등)
     *
     * <p>LUT-891: 인앱 알림 행이 없는 푸시라 {@code aps.badge} 를 싣지 않는다 — iOS 는 badge 가 없으면 아이콘 숫자를 그대로 둔다.
     * (지금은 토픽으로 발행하는 곳이 없다.)
     */
    public void sendToTopic(String topic, PushMessageRequest request) {
        if (firebaseMessaging == null) {
            log.warn("Firebase is not initialized. Skipping push notification.");
            return;
        }

        try {
            Message message =
                    Message.builder()
                            .setTopic(topic)
                            .setNotification(
                                    Notification.builder()
                                            .setTitle(request.title())
                                            .setBody(request.body())
                                            .setImage(request.imageUrl())
                                            .build())
                            .putAllData(request.data() != null ? request.data() : Map.of())
                            .build();

            String response = firebaseMessaging.send(message);
            pushMetrics.fcmSent(1);
            log.debug("Successfully sent message to topic {}: {}", topic, response);
        } catch (FirebaseMessagingException e) {
            log.error("Failed to send message to topic: {}", topic, e);
            pushMetrics.fcmFailed(errorCodeName(e));
        }
    }

    /** 사용자를 토픽에 구독 */
    public void subscribeToTopic(String userId, String topic) {
        if (firebaseMessaging == null) {
            return;
        }

        List<DeviceToken> tokens = deviceTokenRepository.findByUserIdAndIsActiveTrue(userId);
        List<String> fcmTokens =
                tokens.stream().map(DeviceToken::getFcmToken).collect(Collectors.toList());

        if (fcmTokens.isEmpty()) {
            return;
        }

        try {
            TopicManagementResponse response = firebaseMessaging.subscribeToTopic(fcmTokens, topic);
            log.debug(
                    "Subscribed {} tokens to topic {}. Success: {}, Failure: {}",
                    fcmTokens.size(),
                    topic,
                    response.getSuccessCount(),
                    response.getFailureCount());
        } catch (FirebaseMessagingException e) {
            log.error("Failed to subscribe to topic: {}", topic, e);
        }
    }

    /** 사용자를 토픽에서 구독 해제 */
    public void unsubscribeFromTopic(String userId, String topic) {
        if (firebaseMessaging == null) {
            return;
        }

        List<DeviceToken> tokens = deviceTokenRepository.findByUserIdAndIsActiveTrue(userId);
        List<String> fcmTokens =
                tokens.stream().map(DeviceToken::getFcmToken).collect(Collectors.toList());

        if (fcmTokens.isEmpty()) {
            return;
        }

        try {
            TopicManagementResponse response =
                    firebaseMessaging.unsubscribeFromTopic(fcmTokens, topic);
            log.debug(
                    "Unsubscribed {} tokens from topic {}. Success: {}, Failure: {}",
                    fcmTokens.size(),
                    topic,
                    response.getSuccessCount(),
                    response.getFailureCount());
        } catch (FirebaseMessagingException e) {
            log.error("Failed to unsubscribe from topic: {}", topic, e);
        }
    }

    /**
     * 배지 카운트 업데이트 push 전송 (iOS만 해당)
     *
     * <p>LUT-291: content-available 없이 aps.badge만 실어 보낸다. content-available 이 붙으면 background push 로
     * 분류되어 APNs 스로틀/드랍 대상이 되지만(저전력 모드·강제종료 시 미전달 가능), badge-only push 는 스로틀 없이 OS 가 뱃지를 즉시 반영한다.
     */
    public void sendBadgeUpdate(String userId, int badgeCount) {
        if (firebaseMessaging == null) {
            return;
        }

        List<DeviceToken> tokens = deviceTokenRepository.findByUserIdAndIsActiveTrue(userId);
        for (DeviceToken token : tokens) {
            if (token.getDeviceType() == DeviceToken.DeviceType.IOS) {
                try {
                    Message message =
                            Message.builder()
                                    .setToken(token.getFcmToken())
                                    .setApnsConfig(
                                            ApnsConfig.builder()
                                                    .setAps(
                                                            Aps.builder()
                                                                    .setBadge(badgeCount)
                                                                    .build())
                                                    .build())
                                    .build();
                    firebaseMessaging.send(message);
                    log.debug("Badge update sent to user {}: badge={}", userId, badgeCount);
                } catch (FirebaseMessagingException e) {
                    handleSendError(token, e);
                }
            }
        }
    }

    /** 토큰 주인들의 미읽음 수 (한 번의 쿼리). 미읽음이 없는 유저는 맵에 없다. */
    private Map<String, Integer> countUnreadByUser(List<DeviceToken> tokens) {
        Set<String> userIds =
                tokens.stream().map(DeviceToken::getUserId).collect(Collectors.toSet());
        Map<String, Integer> unreadByUser = new HashMap<>();
        for (NotificationRepository.UserUnreadCount row :
                notificationRepository.countUnreadByUserIds(userIds)) {
            unreadByUser.put(row.getUserId(), Math.toIntExact(row.getUnreadCount()));
        }
        return unreadByUser;
    }

    /**
     * FCM 메시지 빌드
     *
     * @param badge iOS 앱 아이콘 숫자 — 알림 미읽음 수 (LUT-891)
     */
    private Message buildMessage(DeviceToken token, PushMessageRequest request, int badge) {
        Message.Builder builder =
                Message.builder()
                        .setToken(token.getFcmToken())
                        .setNotification(
                                Notification.builder()
                                        .setTitle(request.title())
                                        .setBody(request.body())
                                        .setImage(request.imageUrl())
                                        .build());

        // 데이터 페이로드 추가
        if (request.data() != null && !request.data().isEmpty()) {
            builder.putAllData(request.data());
        }

        // 플랫폼별 설정
        if (token.getDeviceType() == DeviceToken.DeviceType.IOS) {
            builder.setApnsConfig(
                    ApnsConfig.builder()
                            .setAps(Aps.builder().setBadge(badge).setSound("default").build())
                            .build());
        } else {
            // LUT-329: click_action 은 Intent action 문자열이라 웹 경로를 넣으면 매칭되는
            // 액티비티가 없어 탭해도 앱이 열리지 않는다 (FCM SDK 는 런처 폴백 없음).
            // 미설정 시 런처 인텐트로 앱이 열리고, 앱은 data.action_url 로 네비게이션한다.
            builder.setAndroidConfig(
                    AndroidConfig.builder()
                            // QA-224: doze 모드에서 전달이 수 시간 지연되지 않도록 high priority 명시
                            .setPriority(AndroidConfig.Priority.HIGH)
                            .setNotification(
                                    AndroidNotification.builder().setSound("default").build())
                            .build());
        }

        return builder.build();
    }

    /** 단일 전송 에러 처리 */
    private void handleSendError(DeviceToken token, FirebaseMessagingException e) {
        MessagingErrorCode errorCode = e.getMessagingErrorCode();
        pushMetrics.fcmFailed(errorCodeName(e));

        if (errorCode == MessagingErrorCode.UNREGISTERED
                || errorCode == MessagingErrorCode.INVALID_ARGUMENT
                || errorCode == MessagingErrorCode.SENDER_ID_MISMATCH) {
            // 토큰이 더 이상 유효하지 않음 (등록 해제, 잘못된 토큰, 다른 Firebase 프로젝트에서 생성된 토큰)
            log.warn(
                    "Invalid token detected ({}), deactivating: {}",
                    errorCode,
                    token.getFcmToken());
            token.deactivate();
            deviceTokenRepository.save(token);
        } else {
            log.error("Failed to send message to token: {}", token.getFcmToken(), e);
        }
    }

    /** 배치 전송 에러 처리 */
    private void handleBatchErrors(List<DeviceToken> tokens, BatchResponse batchResponse) {
        List<SendResponse> responses = batchResponse.getResponses();
        List<DeviceToken> tokensToDeactivate = new ArrayList<>();

        for (int i = 0; i < responses.size(); i++) {
            SendResponse response = responses.get(i);
            if (!response.isSuccessful()) {
                FirebaseMessagingException exception = response.getException();
                pushMetrics.fcmFailed(exception != null ? errorCodeName(exception) : null);
                if (exception != null) {
                    MessagingErrorCode errorCode = exception.getMessagingErrorCode();
                    if (errorCode == MessagingErrorCode.UNREGISTERED
                            || errorCode == MessagingErrorCode.INVALID_ARGUMENT
                            || errorCode == MessagingErrorCode.SENDER_ID_MISMATCH) {
                        tokensToDeactivate.add(tokens.get(i));
                    }
                }
            }
        }

        // 유효하지 않은 토큰 비활성화
        if (!tokensToDeactivate.isEmpty()) {
            tokensToDeactivate.forEach(DeviceToken::deactivate);
            deviceTokenRepository.saveAll(tokensToDeactivate);
            log.info("Deactivated {} invalid tokens", tokensToDeactivate.size());
        }
    }

    /** LUT-931: 실패 지표 라벨 — FCM 오류 코드 이름(고정 집합), 없으면 {@link PushMetrics#UNKNOWN_CODE}. */
    private static String errorCodeName(FirebaseMessagingException e) {
        MessagingErrorCode code = e.getMessagingErrorCode();
        return code != null ? code.name() : PushMetrics.UNKNOWN_CODE;
    }
}
