package io.pinkspider.leveluptogethermvp.notificationservice.application;

import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.DeviceTokenRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.DeviceTokenResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.DeviceToken;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.DeviceTokenRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 디바이스 토큰 관리 서비스 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceTokenService {

    private final DeviceTokenRepository deviceTokenRepository;
    private final FcmPushService fcmPushService;
    private final NotificationRepository notificationRepository;
    private final DeferredBadgeUpdater deferredBadgeUpdater;
    private final AfterCommitBadgePusher afterCommitBadgePusher;

    /** 디바이스 토큰 등록/업데이트 - 한 유저당 하나의 활성 디바이스만 유지 - 새 디바이스 등록 시 기존 디바이스 비활성화 */
    @Transactional(transactionManager = "notificationTransactionManager")
    public DeviceTokenResponse registerToken(String userId, DeviceTokenRequest request) {
        log.info(
                "Registering device token for user: {}, deviceType: {}",
                userId,
                request.deviceType());

        // 기존 토큰 확인 (동일 FCM 토큰이 있는 경우)
        Optional<DeviceToken> existingByToken =
                deviceTokenRepository.findByFcmToken(request.fcmToken());

        if (existingByToken.isPresent()) {
            DeviceToken existing = existingByToken.get();

            // 다른 사용자의 토큰이면 기존 것을 현재 사용자로 이전
            if (!existing.getUserId().equals(userId)) {
                // 현재 사용자의 다른 디바이스 비활성화 (LUT-261: 로드된 엔티티는 벌크에서 제외)
                deviceTokenRepository.deactivateAllByUserIdExceptToken(
                        userId, existing.getFcmToken());

                // 토큰을 현재 사용자로 이전
                existing.setUserId(userId);
                existing.setDeviceId(request.deviceId());
                existing.setDeviceName(request.deviceName());
                existing.setAppVersion(request.appVersion());
                existing.setDeviceType(request.deviceType());
                existing.activate();
                existing.resetBadgeCount();
                DeviceToken saved = deviceTokenRepository.save(existing);
                log.info("Device token transferred from another user to user: {}", userId);
                return DeviceTokenResponse.from(saved);
            } else {
                // 같은 사용자의 토큰이면 다른 디바이스 비활성화 후 현재 토큰 활성화.
                // deactivateAllByUserId(벌크)를 쓰면 영속성 컨텍스트의 existing이 스테일 상태(active=true)라
                // activate()가 변경으로 감지되지 않아 DB에 비활성 상태로 남는다 — 앱을 열 때마다
                // 활성/비활성이 토글되어 푸시가 간헐 수신되는 원인이었다 (LUT-261).
                deviceTokenRepository.deactivateAllByUserIdExceptToken(
                        userId, existing.getFcmToken());
                existing.activate();
                existing.setDeviceId(request.deviceId());
                existing.setDeviceName(request.deviceName());
                existing.setAppVersion(request.appVersion());
                DeviceToken saved = deviceTokenRepository.save(existing);
                log.info(
                        "Device token reactivated, other devices deactivated for user: {}", userId);
                return DeviceTokenResponse.from(saved);
            }
        }

        // 동일 디바이스의 기존 토큰이 있으면 업데이트
        if (request.deviceId() != null && !request.deviceId().isEmpty()) {
            Optional<DeviceToken> existingByDevice =
                    deviceTokenRepository.findByUserIdAndDeviceId(userId, request.deviceId());

            if (existingByDevice.isPresent()) {
                DeviceToken existing = existingByDevice.get();

                // 다른 디바이스 비활성화 (LUT-261: 로드된 엔티티는 벌크에서 제외)
                deviceTokenRepository.deactivateAllByUserIdExceptToken(
                        userId, existing.getFcmToken());

                existing.updateToken(request.fcmToken());
                existing.setDeviceName(request.deviceName());
                existing.setAppVersion(request.appVersion());
                DeviceToken saved = deviceTokenRepository.save(existing);
                log.info("Device token updated, other devices deactivated for user: {}", userId);
                return DeviceTokenResponse.from(saved);
            }
        }

        // 새 토큰 생성 전 기존 모든 토큰 비활성화
        deviceTokenRepository.deactivateAllByUserId(userId);

        // 새 토큰 생성
        DeviceToken newToken =
                DeviceToken.builder()
                        .userId(userId)
                        .fcmToken(request.fcmToken())
                        .deviceType(request.deviceType())
                        .deviceId(request.deviceId())
                        .deviceName(request.deviceName())
                        .appVersion(request.appVersion())
                        .isActive(true)
                        .badgeCount(0)
                        .build();

        DeviceToken saved = deviceTokenRepository.save(newToken);
        log.info(
                "New device token registered, other devices deactivated for user: {}",
                saved.getId());

        return DeviceTokenResponse.from(saved);
    }

    /** 디바이스 토큰 해제 */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void unregisterToken(String userId, String fcmToken) {
        log.info("Unregistering device token for user: {}", userId);

        deviceTokenRepository
                .findByFcmToken(fcmToken)
                .ifPresent(
                        token -> {
                            if (token.getUserId().equals(userId)) {
                                token.deactivate();
                                deviceTokenRepository.save(token);
                            }
                        });
    }

    /** 사용자의 모든 토큰 해제 (로그아웃 시) */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void unregisterAllTokens(String userId) {
        log.info("Unregistering all device tokens for user: {}", userId);
        deviceTokenRepository.deactivateAllByUserId(userId);
    }

    /** 사용자의 디바이스 토큰 목록 조회 */
    @Transactional(readOnly = true, transactionManager = "notificationTransactionManager")
    public List<DeviceTokenResponse> getTokensByUserId(String userId) {
        return deviceTokenRepository.findByUserIdAndIsActiveTrue(userId).stream()
                .map(DeviceTokenResponse::from)
                .toList();
    }

    /**
     * {@code POST /device-tokens/badge/reset} — 이름은 reset 이지만 뜻은 "앱 아이콘 숫자를 실제 미읽음 수로 맞추기"
     * (LUT-891).
     *
     * <p>예전엔 카운터를 무조건 0 으로 만들어, 미읽음이 남아 있어도 앱을 새로 켜면 아이콘이 지워졌다(헤더 3, 아이콘 0). 이제 카운터 = 알림 summary 의
     * {@code unread_count} 이고, 같은 수의 badge-only 푸시를 응답 뒤 조금 늦게 보낸다 — 구 앱은 이 응답을 받은 뒤 아이콘을 0 으로 지우므로
     * 푸시가 그보다 늦게 닿아야 숫자가 되살아난다({@link DeferredBadgeUpdater}). 엔드포인트·응답 모양은 그대로(하위호환).
     */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void resetBadgeCount(String userId) {
        int unreadCount = notificationRepository.countUnreadByUserId(userId);
        log.debug(
                "Aligning badge count to unread for user: {}, unreadCount={}", userId, unreadCount);
        saveBadgeCount(userId, unreadCount);
        deferredBadgeUpdater.schedule(userId);
    }

    /**
     * 배지 카운트를 실제 읽지 않은 알림 수에 맞춰 기록하고 badge-only 푸시를 보낸다.
     *
     * <p>LUT-949: 푸시는 트랜잭션 커밋 뒤 다른 스레드에서 나간다({@link AfterCommitBadgePusher} — 숫자는 보내는 순간 다시 센다).
     * 예전엔 여기서 FCM 을 동기로 불러 알림 삭제·읽음 응답이 그만큼 늦었다.
     */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void syncBadgeCount(String userId, int unreadCount) {
        log.debug("Syncing badge count for user: {}, unreadCount={}", userId, unreadCount);
        saveBadgeCount(userId, unreadCount);
        afterCommitBadgePusher.push(userId);
    }

    private void saveBadgeCount(String userId, int unreadCount) {
        if (unreadCount == 0) {
            deviceTokenRepository.resetBadgeCountByUserId(userId);
        } else {
            deviceTokenRepository.setBadgeCountByUserId(userId, unreadCount);
        }
    }

    /** 사용자를 길드 토픽에 구독 */
    public void subscribeToGuildTopic(String userId, Long guildId) {
        String topic = "guild-" + guildId;
        fcmPushService.subscribeToTopic(userId, topic);
    }

    /** 사용자를 길드 토픽에서 구독 해제 */
    public void unsubscribeFromGuildTopic(String userId, Long guildId) {
        String topic = "guild-" + guildId;
        fcmPushService.unsubscribeFromTopic(userId, topic);
    }
}
