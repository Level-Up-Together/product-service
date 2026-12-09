package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.DeviceTokenRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.DeviceTokenResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.DeviceToken;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.DeviceToken.DeviceType;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.DeviceTokenRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DeviceTokenServiceTest {

    @Mock private DeviceTokenRepository deviceTokenRepository;

    @Mock private FcmPushService fcmPushService;

    @Mock private NotificationRepository notificationRepository;

    @Mock private DeferredBadgeUpdater deferredBadgeUpdater;

    @Mock private AfterCommitBadgePusher afterCommitBadgePusher;

    @InjectMocks private DeviceTokenService deviceTokenService;

    private static final String TEST_USER_ID = "test-user-123";
    private static final String TEST_FCM_TOKEN = "fcm-token-abc123";
    private static final String TEST_DEVICE_ID = "device-id-xyz";

    private DeviceToken createTestDeviceToken(
            Long id, String userId, String fcmToken, String deviceId) {
        DeviceToken token =
                DeviceToken.builder()
                        .userId(userId)
                        .fcmToken(fcmToken)
                        .deviceType(DeviceType.IOS)
                        .deviceId(deviceId)
                        .deviceName("iPhone 15")
                        .appVersion("1.0.0")
                        .isActive(true)
                        .badgeCount(0)
                        .build();
        setId(token, id);
        return token;
    }

    @Nested
    @DisplayName("registerToken 테스트")
    class RegisterTokenTest {

        @Test
        @DisplayName("새 토큰을 등록한다")
        void registerToken_newToken_success() {
            // given
            DeviceTokenRequest request =
                    new DeviceTokenRequest(
                            TEST_FCM_TOKEN, DeviceType.IOS, TEST_DEVICE_ID, "iPhone 15", "1.0.0");
            DeviceToken savedToken =
                    createTestDeviceToken(1L, TEST_USER_ID, TEST_FCM_TOKEN, TEST_DEVICE_ID);

            when(deviceTokenRepository.findByFcmToken(TEST_FCM_TOKEN)).thenReturn(Optional.empty());
            when(deviceTokenRepository.findByUserIdAndDeviceId(TEST_USER_ID, TEST_DEVICE_ID))
                    .thenReturn(Optional.empty());
            when(deviceTokenRepository.save(any(DeviceToken.class))).thenReturn(savedToken);

            // when
            DeviceTokenResponse result = deviceTokenService.registerToken(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            verify(deviceTokenRepository).save(any(DeviceToken.class));
        }

        @Test
        @DisplayName("동일한 FCM 토큰이 같은 사용자에게 있으면 업데이트한다")
        void registerToken_existingTokenSameUser_updates() {
            // given
            DeviceTokenRequest request =
                    new DeviceTokenRequest(
                            TEST_FCM_TOKEN, DeviceType.IOS, TEST_DEVICE_ID, "iPhone 16", "1.1.0");
            DeviceToken existingToken =
                    createTestDeviceToken(1L, TEST_USER_ID, TEST_FCM_TOKEN, TEST_DEVICE_ID);

            when(deviceTokenRepository.findByFcmToken(TEST_FCM_TOKEN))
                    .thenReturn(Optional.of(existingToken));
            when(deviceTokenRepository.save(any(DeviceToken.class))).thenReturn(existingToken);

            // when
            DeviceTokenResponse result = deviceTokenService.registerToken(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            verify(deviceTokenRepository).save(existingToken);
        }

        @Test
        @DisplayName("같은 토큰 재등록 시 현재 토큰은 벌크 비활성화에서 제외된다 (LUT-261)")
        void registerToken_existingTokenSameUser_excludesSelfFromBulkDeactivation() {
            // given: 앱을 열 때마다 같은 토큰으로 재등록되는 상황.
            // 벌크 UPDATE가 영속성 컨텍스트를 우회하므로, 현재 토큰이 벌크 대상에 포함되면
            // 스테일 스냅샷 때문에 activate()가 dirty로 감지되지 않아 DB에 비활성으로 남는다.
            DeviceTokenRequest request =
                    new DeviceTokenRequest(
                            TEST_FCM_TOKEN, DeviceType.IOS, TEST_DEVICE_ID, "iPhone 16", "1.1.0");
            DeviceToken existingToken =
                    createTestDeviceToken(1L, TEST_USER_ID, TEST_FCM_TOKEN, TEST_DEVICE_ID);

            when(deviceTokenRepository.findByFcmToken(TEST_FCM_TOKEN))
                    .thenReturn(Optional.of(existingToken));
            when(deviceTokenRepository.save(any(DeviceToken.class))).thenReturn(existingToken);

            // when
            deviceTokenService.registerToken(TEST_USER_ID, request);

            // then: 현재 토큰을 제외한 벌크 비활성화만 호출되어야 한다
            verify(deviceTokenRepository)
                    .deactivateAllByUserIdExceptToken(TEST_USER_ID, TEST_FCM_TOKEN);
            verify(deviceTokenRepository, never()).deactivateAllByUserId(anyString());
            assertThat(existingToken.getIsActive()).isTrue();
        }

        @Test
        @DisplayName("동일한 FCM 토큰이 다른 사용자에게 있으면 현재 사용자로 이전한다")
        void registerToken_existingTokenDifferentUser_transfers() {
            // given
            DeviceTokenRequest request =
                    new DeviceTokenRequest(
                            TEST_FCM_TOKEN, DeviceType.IOS, TEST_DEVICE_ID, "iPhone 15", "1.0.0");
            DeviceToken existingToken =
                    createTestDeviceToken(1L, "other-user", TEST_FCM_TOKEN, "other-device");

            when(deviceTokenRepository.findByFcmToken(TEST_FCM_TOKEN))
                    .thenReturn(Optional.of(existingToken));
            when(deviceTokenRepository.save(any(DeviceToken.class))).thenReturn(existingToken);

            // when
            DeviceTokenResponse result = deviceTokenService.registerToken(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            assertThat(existingToken.getUserId()).isEqualTo(TEST_USER_ID);
            assertThat(existingToken.getDeviceId()).isEqualTo(TEST_DEVICE_ID);
            assertThat(existingToken.getIsActive()).isTrue();
            verify(deviceTokenRepository)
                    .deactivateAllByUserIdExceptToken(TEST_USER_ID, TEST_FCM_TOKEN);
            verify(deviceTokenRepository).save(existingToken);
        }

        @Test
        @DisplayName("동일한 디바이스에 기존 토큰이 있으면 토큰을 업데이트한다")
        void registerToken_existingDevice_updatesToken() {
            // given
            DeviceTokenRequest request =
                    new DeviceTokenRequest(
                            "new-fcm-token", DeviceType.IOS, TEST_DEVICE_ID, "iPhone 15", "1.0.0");
            DeviceToken existingByDevice =
                    createTestDeviceToken(1L, TEST_USER_ID, TEST_FCM_TOKEN, TEST_DEVICE_ID);

            when(deviceTokenRepository.findByFcmToken("new-fcm-token"))
                    .thenReturn(Optional.empty());
            when(deviceTokenRepository.findByUserIdAndDeviceId(TEST_USER_ID, TEST_DEVICE_ID))
                    .thenReturn(Optional.of(existingByDevice));
            when(deviceTokenRepository.save(any(DeviceToken.class))).thenReturn(existingByDevice);

            // when
            DeviceTokenResponse result = deviceTokenService.registerToken(TEST_USER_ID, request);

            // then: 벌크 비활성화는 기존 토큰(구 토큰) 기준으로 제외되어야 한다
            assertThat(result).isNotNull();
            assertThat(existingByDevice.getIsActive()).isTrue();
            verify(deviceTokenRepository)
                    .deactivateAllByUserIdExceptToken(TEST_USER_ID, TEST_FCM_TOKEN);
            verify(deviceTokenRepository).save(existingByDevice);
        }
    }

    @Nested
    @DisplayName("unregisterToken 테스트")
    class UnregisterTokenTest {

        @Test
        @DisplayName("토큰을 해제한다")
        void unregisterToken_success() {
            // given
            DeviceToken existingToken =
                    createTestDeviceToken(1L, TEST_USER_ID, TEST_FCM_TOKEN, TEST_DEVICE_ID);

            when(deviceTokenRepository.findByFcmToken(TEST_FCM_TOKEN))
                    .thenReturn(Optional.of(existingToken));

            // when
            deviceTokenService.unregisterToken(TEST_USER_ID, TEST_FCM_TOKEN);

            // then
            verify(deviceTokenRepository).save(existingToken);
        }

        @Test
        @DisplayName("다른 사용자의 토큰은 해제하지 않는다")
        void unregisterToken_differentUser_doesNotDeactivate() {
            // given
            DeviceToken existingToken =
                    createTestDeviceToken(1L, "other-user", TEST_FCM_TOKEN, TEST_DEVICE_ID);

            when(deviceTokenRepository.findByFcmToken(TEST_FCM_TOKEN))
                    .thenReturn(Optional.of(existingToken));

            // when
            deviceTokenService.unregisterToken(TEST_USER_ID, TEST_FCM_TOKEN);

            // then
            verify(deviceTokenRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("unregisterAllTokens 테스트")
    class UnregisterAllTokensTest {

        @Test
        @DisplayName("사용자의 모든 토큰을 해제한다")
        void unregisterAllTokens_success() {
            // when
            deviceTokenService.unregisterAllTokens(TEST_USER_ID);

            // then
            verify(deviceTokenRepository).deactivateAllByUserId(TEST_USER_ID);
        }
    }

    @Nested
    @DisplayName("getTokensByUserId 테스트")
    class GetTokensByUserIdTest {

        @Test
        @DisplayName("사용자의 활성 토큰 목록을 조회한다")
        void getTokensByUserId_success() {
            // given
            DeviceToken token1 =
                    createTestDeviceToken(1L, TEST_USER_ID, TEST_FCM_TOKEN, TEST_DEVICE_ID);
            DeviceToken token2 = createTestDeviceToken(2L, TEST_USER_ID, "fcm-token-2", "device-2");

            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(TEST_USER_ID))
                    .thenReturn(List.of(token1, token2));

            // when
            List<DeviceTokenResponse> result = deviceTokenService.getTokensByUserId(TEST_USER_ID);

            // then
            assertThat(result).hasSize(2);
        }

        @Test
        @DisplayName("활성 토큰이 없으면 빈 목록을 반환한다")
        void getTokensByUserId_empty() {
            // given
            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            List<DeviceTokenResponse> result = deviceTokenService.getTokensByUserId(TEST_USER_ID);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("resetBadgeCount 테스트 — 실제 미읽음 수로 맞추기 (LUT-891)")
    class ResetBadgeCountTest {

        @Test
        @DisplayName("미읽음이 남아 있으면 0 이 아니라 미읽음 수로 맞추고, badge-only 푸시는 응답 뒤로 미룬다")
        void resetBadgeCount_unreadRemains_alignsToUnread() {
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(3);

            deviceTokenService.resetBadgeCount(TEST_USER_ID);

            verify(deviceTokenRepository).setBadgeCountByUserId(TEST_USER_ID, 3);
            verify(deviceTokenRepository, never()).resetBadgeCountByUserId(anyString());
            verify(deferredBadgeUpdater).schedule(TEST_USER_ID);
            // 구 앱은 응답을 받은 뒤 아이콘을 0 으로 지운다 — 그보다 먼저 닿지 않게 바로 보내지 않는다
            verify(fcmPushService, never()).sendBadgeUpdate(anyString(), anyInt());
        }

        @Test
        @DisplayName("미읽음이 없으면 카운터를 0 으로 둔다")
        void resetBadgeCount_noUnread_resetsToZero() {
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(0);

            deviceTokenService.resetBadgeCount(TEST_USER_ID);

            verify(deviceTokenRepository).resetBadgeCountByUserId(TEST_USER_ID);
            verify(deferredBadgeUpdater).schedule(TEST_USER_ID);
        }
    }

    @Nested
    @DisplayName("syncBadgeCount 테스트")
    class SyncBadgeCountTest {

        @Test
        @DisplayName("LUT-949: 미읽음 수로 카운터를 맞추고, badge-only 푸시는 직접 보내지 않고 커밋 뒤 푸시에 맡긴다")
        void syncBadgeCount_positive() {
            deviceTokenService.syncBadgeCount(TEST_USER_ID, 4);

            verify(deviceTokenRepository).setBadgeCountByUserId(TEST_USER_ID, 4);
            verify(afterCommitBadgePusher).push(TEST_USER_ID);
            verify(fcmPushService, never()).sendBadgeUpdate(anyString(), anyInt());
        }

        @Test
        @DisplayName("0 이면 카운터를 초기화하고 커밋 뒤 푸시에 맡긴다")
        void syncBadgeCount_zero() {
            deviceTokenService.syncBadgeCount(TEST_USER_ID, 0);

            verify(deviceTokenRepository).resetBadgeCountByUserId(TEST_USER_ID);
            verify(afterCommitBadgePusher).push(TEST_USER_ID);
            verify(fcmPushService, never()).sendBadgeUpdate(anyString(), anyInt());
        }
    }

    @Nested
    @DisplayName("subscribeToGuildTopic 테스트")
    class SubscribeToGuildTopicTest {

        @Test
        @DisplayName("길드 토픽에 구독한다")
        void subscribeToGuildTopic_success() {
            // given
            Long guildId = 100L;

            // when
            deviceTokenService.subscribeToGuildTopic(TEST_USER_ID, guildId);

            // then
            verify(fcmPushService).subscribeToTopic(TEST_USER_ID, "guild-100");
        }
    }

    @Nested
    @DisplayName("unsubscribeFromGuildTopic 테스트")
    class UnsubscribeFromGuildTopicTest {

        @Test
        @DisplayName("길드 토픽에서 구독 해제한다")
        void unsubscribeFromGuildTopic_success() {
            // given
            Long guildId = 100L;

            // when
            deviceTokenService.unsubscribeFromGuildTopic(TEST_USER_ID, guildId);

            // then
            verify(fcmPushService).unsubscribeFromTopic(TEST_USER_ID, "guild-100");
        }
    }
}
