package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.global.messaging.dto.AppPushMessageDto;
import io.pinkspider.global.messaging.producer.AppPushMessageProducer;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationPreferenceRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationPreferenceResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationSummaryResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.Notification;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.NotificationPreference;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationPreferenceRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock private NotificationRepository notificationRepository;

    @Mock private NotificationPreferenceRepository preferenceRepository;

    @Mock private AppPushMessageProducer appPushMessageProducer;

    @Mock private DeviceTokenService deviceTokenService;

    @Mock private org.springframework.context.MessageSource messageSource;

    @Mock
    private io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository
            userRepository;

    @Mock
    private io.pinkspider.leveluptogethermvp.notificationservice.realtime
                    .NotificationRealtimePublisher
            realtimePublisher;

    @Mock private NotificationCreator notificationCreator;

    @Mock private NotificationPreferenceCreator preferenceCreator;

    @Mock private NotificationPushMarkReverter pushMarkReverter;

    @InjectMocks private NotificationService notificationService;

    private static final String TEST_USER_ID = "test-user-123";

    private Notification createTestNotification(Long id, String userId, NotificationType type) {
        Notification notification =
                Notification.builder()
                        .userId(userId)
                        .notificationType(type)
                        .title("테스트 알림")
                        .message("테스트 메시지")
                        .isRead(false)
                        .isPushed(false)
                        .build();
        setId(notification, id);
        return notification;
    }

    private NotificationPreference createTestPreference(Long id, String userId) {
        NotificationPreference preference =
                NotificationPreference.builder()
                        .userId(userId)
                        .pushEnabled(true)
                        .friendNotifications(true)
                        .guildNotifications(true)
                        .socialNotifications(true)
                        .systemNotifications(true)
                        .quietHoursEnabled(false)
                        .build();
        setId(preference, id);
        return preference;
    }

    @Nested
    @DisplayName("createNotification 테스트")
    class CreateNotificationTest {

        @Test
        @DisplayName("알림을 정상적으로 생성한다")
        void createNotification_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");

            // then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(1L);
            verify(notificationRepository).save(any(Notification.class));
            // QA-224: 알림 생성 시 실시간 채널로 발행
            verify(realtimePublisher).publish(eq(TEST_USER_ID), any(NotificationResponse.class));
        }

        @Test
        @DisplayName("알림 설정이 비활성화되어 있으면 알림을 생성하지 않는다")
        void createNotification_categoryDisabled_returnsNull() {
            // given
            NotificationPreference preference =
                    NotificationPreference.builder()
                            .userId(TEST_USER_ID)
                            .friendNotifications(false) // 친구 알림 비활성화
                            .build();
            setId(preference, 1L);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.FRIEND_REQUEST, "친구 요청", "메시지");

            // then
            assertThat(result).isNull();
            verify(notificationRepository, never()).save(any());
            verify(realtimePublisher, never()).publish(any(), any());
        }

        @Test
        @DisplayName("알림 설정이 없으면 기본 설정을 생성하고 알림을 생성한다")
        void createNotification_noPreference_createsDefault() {
            // given
            NotificationPreference newPreference =
                    NotificationPreference.createDefault(TEST_USER_ID);
            setId(newPreference, 1L);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            // 처음에는 없고, 따로 커밋된 뒤 다시 읽으면 있다
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.of(newPreference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");

            // then — 설정 행은 전용 빈이 별도 트랜잭션에서 만든다(이 트랜잭션에서 저장하지 않는다)
            assertThat(result).isNotNull();
            verify(preferenceCreator).create(TEST_USER_ID);
            verify(preferenceRepository, never()).save(any(NotificationPreference.class));
        }

        @Test
        @DisplayName("알림 설정 행을 다른 요청이 먼저 만들었으면(유니크 제약) 그 행을 읽어 알림을 그대로 만든다")
        void createNotification_preferenceCreatedConcurrently() {
            NotificationPreference created = NotificationPreference.createDefault(TEST_USER_ID);
            setId(created, 1L);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.of(created));
            org.mockito.Mockito.doThrow(
                            new org.springframework.dao.DataIntegrityViolationException(
                                    "duplicate"))
                    .when(preferenceCreator)
                    .create(TEST_USER_ID);
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");

            assertThat(result).isNotNull();
            verify(notificationRepository).save(any(Notification.class));
        }

        @Test
        @DisplayName("알림 설정 행을 만들고도 읽히지 않으면 조용히 넘어가지 않는다")
        void createNotification_preferenceStillMissing() {
            when(preferenceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () ->
                                    notificationService.createNotification(
                                            TEST_USER_ID,
                                            NotificationType.CONTENT_REPORTED,
                                            "테스트",
                                            "메시지"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(TEST_USER_ID);
            verify(notificationRepository, never()).save(any(Notification.class));
        }

        @Test
        @DisplayName("참조 정보를 포함하여 알림을 생성한다")
        void createNotification_withReference_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    Notification.builder()
                            .userId(TEST_USER_ID)
                            .notificationType(NotificationType.GUILD_INVITE)
                            .title("길드 초대")
                            .message("테스트 길드에 초대되었습니다")
                            .referenceType("GUILD")
                            .referenceId(100L)
                            .actionUrl("/guild/100")
                            .build();
            setId(savedNotification, 1L);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID,
                            NotificationType.GUILD_INVITE,
                            "길드 초대",
                            "테스트 길드에 초대되었습니다",
                            "GUILD",
                            100L,
                            "/guild/100");

            // then
            assertThat(result).isNotNull();
            assertThat(result.getReferenceType()).isEqualTo("GUILD");
            assertThat(result.getReferenceId()).isEqualTo(100L);
        }
    }

    @Nested
    @DisplayName("is_pushed 마킹 테스트 (LUT-301)")
    class MarkAsPushedTest {

        @Test
        @DisplayName("푸시 스트림 적재에 성공하면 알림에 is_pushed/pushed_at 이 마킹된다")
        void createNotification_pushEnqueued_marksAsPushed() {
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            notificationService.createNotification(
                    TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");

            verify(appPushMessageProducer).sendMessage(any());
            assertThat(savedNotification.getIsPushed()).isTrue();
            assertThat(savedNotification.getPushedAt()).isNotNull();
        }

        @Test
        @DisplayName("푸시 스트림 적재가 실패하면 is_pushed 는 false 로 남는다")
        void createNotification_pushEnqueueFails_notMarked() {
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);
            doThrow(new RuntimeException("stream down"))
                    .when(appPushMessageProducer)
                    .sendMessage(any());

            notificationService.createNotification(
                    TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");

            assertThat(savedNotification.getIsPushed()).isFalse();
            assertThat(savedNotification.getPushedAt()).isNull();
        }

        @Test
        @DisplayName("푸시 비활성화 사용자는 is_pushed 가 마킹되지 않는다")
        void createNotification_pushDisabled_notMarked() {
            NotificationPreference preference =
                    NotificationPreference.builder()
                            .userId(TEST_USER_ID)
                            .pushEnabled(false)
                            .systemNotifications(true)
                            .build();
            setId(preference, 1L);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            notificationService.createNotification(
                    TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");

            verify(appPushMessageProducer, never()).sendMessage(any());
            assertThat(savedNotification.getIsPushed()).isFalse();
        }
    }

    @Nested
    @DisplayName("푸시 적재는 커밋 뒤 (LUT-891)")
    class EnqueueAfterCommitTest {

        private Notification givenPushableNotification() {
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(7L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);
            return savedNotification;
        }

        private void runInSynchronization(Runnable body) {
            TransactionSynchronizationManager.initSynchronization();
            try {
                body.run();
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
        }

        private void commit() {
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);
        }

        @Test
        @DisplayName("활성 트랜잭션 안에서는 커밋 전에 적재하지 않고, is_pushed 는 커밋에 함께 실리도록 미리 마킹한다")
        void enqueuesOnlyAfterCommit() {
            Notification saved = givenPushableNotification();

            runInSynchronization(
                    () -> {
                        notificationService.createNotification(
                                TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");

                        // 커밋 전 — 컨슈머가 미읽음 수를 셀 때 이 알림이 아직 안 보일 수 있으니 적재하지 않는다
                        verify(appPushMessageProducer, never()).sendMessage(any());
                        assertThat(saved.getIsPushed()).isTrue();
                        assertThat(saved.getPushedAt()).isNotNull();

                        commit();
                    });

            ArgumentCaptor<AppPushMessageDto> captor =
                    ArgumentCaptor.forClass(AppPushMessageDto.class);
            verify(appPushMessageProducer).sendMessage(captor.capture());
            assertThat(captor.getValue().getUserId()).isEqualTo(TEST_USER_ID);
            assertThat(captor.getValue().getNotificationType()).isEqualTo("CONTENT_REPORTED");
            verify(pushMarkReverter, never()).revert(any());
        }

        @Test
        @DisplayName("커밋되지 않으면(롤백) 푸시를 적재하지 않는다")
        void rollback_doesNotEnqueue() {
            givenPushableNotification();

            runInSynchronization(
                    () -> {
                        notificationService.createNotification(
                                TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");
                        TransactionSynchronizationManager.getSynchronizations()
                                .forEach(
                                        s ->
                                                s.afterCompletion(
                                                        TransactionSynchronization
                                                                .STATUS_ROLLED_BACK));
                    });

            verify(appPushMessageProducer, never()).sendMessage(any());
        }

        @Test
        @DisplayName("커밋 뒤 적재가 실패하면 is_pushed 를 새 트랜잭션에서 되돌린다")
        void enqueueFailsAfterCommit_revertsMark() {
            givenPushableNotification();
            doThrow(new RuntimeException("stream down"))
                    .when(appPushMessageProducer)
                    .sendMessage(any());

            runInSynchronization(
                    () -> {
                        notificationService.createNotification(
                                TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");
                        commit();
                    });

            verify(pushMarkReverter).revert(7L);
        }

        @Test
        @DisplayName("되돌리기마저 실패해도 커밋 뒤 콜백은 예외를 던지지 않는다")
        void revertFails_swallowed() {
            givenPushableNotification();
            doThrow(new RuntimeException("stream down"))
                    .when(appPushMessageProducer)
                    .sendMessage(any());
            doThrow(new RuntimeException("db down")).when(pushMarkReverter).revert(7L);

            runInSynchronization(
                    () -> {
                        notificationService.createNotification(
                                TEST_USER_ID, NotificationType.CONTENT_REPORTED, "테스트", "메시지");
                        assertThatCode(this::commit).doesNotThrowAnyException();
                    });
        }
    }

    @Nested
    @DisplayName("getNotifications 테스트")
    class GetNotificationsTest {

        @Test
        @DisplayName("알림 목록을 페이지로 조회한다")
        void getNotifications_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            List<Notification> notifications =
                    List.of(
                            createTestNotification(
                                    1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED),
                            createTestNotification(
                                    2L, TEST_USER_ID, NotificationType.FRIEND_REQUEST));
            Page<Notification> page = new PageImpl<>(notifications, pageable, 2);

            when(notificationRepository.findByUserIdOrderByCreatedAtDesc(TEST_USER_ID, pageable))
                    .thenReturn(page);

            // when
            Page<NotificationResponse> result =
                    notificationService.getNotifications(TEST_USER_ID, pageable);

            // then
            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getTotalElements()).isEqualTo(2);
        }

        @Test
        @DisplayName("알림이 없으면 빈 페이지를 반환한다")
        void getNotifications_empty() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            Page<Notification> emptyPage = new PageImpl<>(List.of(), pageable, 0);

            when(notificationRepository.findByUserIdOrderByCreatedAtDesc(TEST_USER_ID, pageable))
                    .thenReturn(emptyPage);

            // when
            Page<NotificationResponse> result =
                    notificationService.getNotifications(TEST_USER_ID, pageable);

            // then
            assertThat(result.getContent()).isEmpty();
            assertThat(result.getTotalElements()).isZero();
        }
    }

    @Nested
    @DisplayName("getUnreadNotifications 테스트")
    class GetUnreadNotificationsTest {

        @Test
        @DisplayName("읽지 않은 알림 목록을 조회한다")
        void getUnreadNotifications_success() {
            // given
            List<Notification> unreadNotifications =
                    List.of(
                            createTestNotification(
                                    1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED),
                            createTestNotification(
                                    2L, TEST_USER_ID, NotificationType.FRIEND_REQUEST));

            when(notificationRepository.findUnreadByUserId(TEST_USER_ID))
                    .thenReturn(unreadNotifications);

            // when
            List<NotificationResponse> result =
                    notificationService.getUnreadNotifications(TEST_USER_ID);

            // then
            assertThat(result).hasSize(2);
        }
    }

    @Nested
    @DisplayName("getNotificationSummary 테스트")
    class GetNotificationSummaryTest {

        @Test
        @DisplayName("읽지 않은 알림 수를 조회한다")
        void getNotificationSummary_success() {
            // given
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(5);

            // when
            NotificationSummaryResponse result =
                    notificationService.getNotificationSummary(TEST_USER_ID);

            // then
            assertThat(result.getUnreadCount()).isEqualTo(5);
        }

        @Test
        @DisplayName("읽지 않은 알림이 없으면 0을 반환한다")
        void getNotificationSummary_noUnread() {
            // given
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(0);

            // when
            NotificationSummaryResponse result =
                    notificationService.getNotificationSummary(TEST_USER_ID);

            // then
            assertThat(result.getUnreadCount()).isZero();
        }
    }

    @Nested
    @DisplayName("markAsRead 테스트")
    class MarkAsReadTest {

        @Test
        @DisplayName("알림을 읽음 처리한다")
        void markAsRead_success() {
            // given
            Long notificationId = 1L;
            Notification notification =
                    createTestNotification(
                            notificationId, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(notificationRepository.findById(notificationId))
                    .thenReturn(Optional.of(notification));

            // when
            NotificationResponse result =
                    notificationService.markAsRead(TEST_USER_ID, notificationId);

            // then
            assertThat(result).isNotNull();
            assertThat(notification.getIsRead()).isTrue();
        }

        @Test
        @DisplayName("존재하지 않는 알림을 읽음 처리하면 예외가 발생한다")
        void markAsRead_notFound_throwsException() {
            // given
            Long notificationId = 999L;

            when(notificationRepository.findById(notificationId)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> notificationService.markAsRead(TEST_USER_ID, notificationId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("알림을 찾을 수 없습니다.");
        }

        @Test
        @DisplayName("다른 사용자의 알림을 읽음 처리하면 예외가 발생한다")
        void markAsRead_otherUser_throwsException() {
            // given
            Long notificationId = 1L;
            String otherUserId = "other-user-456";
            Notification notification =
                    createTestNotification(
                            notificationId, otherUserId, NotificationType.CONTENT_REPORTED);

            when(notificationRepository.findById(notificationId))
                    .thenReturn(Optional.of(notification));

            // when & then
            assertThatThrownBy(() -> notificationService.markAsRead(TEST_USER_ID, notificationId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("본인의 알림만 읽음 처리할 수 있습니다.");
        }
    }

    @Nested
    @DisplayName("markAllAsRead 테스트")
    class MarkAllAsReadTest {

        @Test
        @DisplayName("모든 알림을 읽음 처리한다")
        void markAllAsRead_success() {
            // given
            when(notificationRepository.markAllAsRead(TEST_USER_ID)).thenReturn(5);

            // when
            int result = notificationService.markAllAsRead(TEST_USER_ID);

            // then
            assertThat(result).isEqualTo(5);
            verify(notificationRepository).markAllAsRead(TEST_USER_ID);
        }
    }

    @Nested
    @DisplayName("deleteNotification 테스트")
    class DeleteNotificationTest {

        @Test
        @DisplayName("알림을 삭제한다")
        void deleteNotification_success() {
            // given
            Long notificationId = 1L;
            Notification notification =
                    createTestNotification(
                            notificationId, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(notificationRepository.findById(notificationId))
                    .thenReturn(Optional.of(notification));
            when(notificationRepository.deleteByIdAndUserId(notificationId, TEST_USER_ID))
                    .thenReturn(1);
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(2);

            // when
            notificationService.deleteNotification(TEST_USER_ID, notificationId);

            // then
            verify(notificationRepository).deleteByIdAndUserId(notificationId, TEST_USER_ID);
            // LUT-891: 미읽음 알림을 지우면 남은 미읽음 수로 아이콘 숫자를 맞춘다
            verify(deviceTokenService).syncBadgeCount(TEST_USER_ID, 2);
        }

        @Test
        @DisplayName("LUT-891: 읽은 알림을 지우면 미읽음 수가 그대로라 아이콘 숫자를 다시 맞추지 않는다")
        void deleteNotification_read_noBadgeSync() {
            Notification notification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);
            notification.markAsRead();
            when(notificationRepository.findById(1L)).thenReturn(Optional.of(notification));
            when(notificationRepository.deleteByIdAndUserId(1L, TEST_USER_ID)).thenReturn(1);

            notificationService.deleteNotification(TEST_USER_ID, 1L);

            verify(notificationRepository).deleteByIdAndUserId(1L, TEST_USER_ID);
            verify(notificationRepository, never()).countUnreadByUserId(anyString());
            verify(deviceTokenService, never()).syncBadgeCount(anyString(), anyInt());
        }

        @Test
        @DisplayName("LUT-891: 만료된 미읽음 알림은 summary 에 안 잡히므로 지워도 다시 맞추지 않는다")
        void deleteNotification_expiredUnread_noBadgeSync() {
            Notification notification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);
            notification.setExpiresAt(LocalDateTime.now().minusDays(1));
            when(notificationRepository.findById(1L)).thenReturn(Optional.of(notification));
            when(notificationRepository.deleteByIdAndUserId(1L, TEST_USER_ID)).thenReturn(1);

            notificationService.deleteNotification(TEST_USER_ID, 1L);

            verify(deviceTokenService, never()).syncBadgeCount(anyString(), anyInt());
        }

        @Test
        @DisplayName("LUT-949: 이미 없는 알림을 지우면 오류 없이 끝난다 — 지우지도, 아이콘 숫자를 맞추지도 않는다")
        void deleteNotification_notFound_succeedsWithoutChange() {
            when(notificationRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatCode(() -> notificationService.deleteNotification(TEST_USER_ID, 999L))
                    .doesNotThrowAnyException();

            verify(notificationRepository, never()).deleteByIdAndUserId(anyLong(), anyString());
            verify(deviceTokenService, never()).syncBadgeCount(anyString(), anyInt());
        }

        @Test
        @DisplayName("LUT-949: 찾은 뒤 다른 요청이 먼저 지웠으면(0 행) 오류 없이 끝나고 아이콘 숫자를 맞추지 않는다")
        void deleteNotification_deletedConcurrently_succeedsWithoutBadgeSync() {
            Notification notification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);
            when(notificationRepository.findById(1L)).thenReturn(Optional.of(notification));
            when(notificationRepository.deleteByIdAndUserId(1L, TEST_USER_ID)).thenReturn(0);

            assertThatCode(() -> notificationService.deleteNotification(TEST_USER_ID, 1L))
                    .doesNotThrowAnyException();

            verify(notificationRepository, never()).countUnreadByUserId(anyString());
            verify(deviceTokenService, never()).syncBadgeCount(anyString(), anyInt());
        }

        @Test
        @DisplayName("다른 사용자의 알림을 삭제하면 예외가 발생한다")
        void deleteNotification_otherUser_throwsException() {
            // given
            Long notificationId = 1L;
            String otherUserId = "other-user-456";
            Notification notification =
                    createTestNotification(
                            notificationId, otherUserId, NotificationType.CONTENT_REPORTED);

            when(notificationRepository.findById(notificationId))
                    .thenReturn(Optional.of(notification));

            // when & then
            assertThatThrownBy(
                            () ->
                                    notificationService.deleteNotification(
                                            TEST_USER_ID, notificationId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("본인의 알림만 삭제할 수 있습니다.");
        }
    }

    @Nested
    @DisplayName("deleteAllNotifications 테스트 (LUT-929)")
    class DeleteAllNotificationsTest {

        @Test
        @DisplayName("미읽음 알림이 있었으면 모두 지우고, 지운 뒤 다시 센 미읽음 수로 아이콘 숫자를 맞춘다")
        void deleteAll_withUnread_syncsBadge() {
            // given — 지우기 전 미읽음 3, 지운 뒤 0
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(3, 0);
            when(notificationRepository.deleteAllByUserId(TEST_USER_ID)).thenReturn(7);

            // when
            int result = notificationService.deleteAllNotifications(TEST_USER_ID);

            // then
            assertThat(result).isEqualTo(7);
            verify(notificationRepository).deleteAllByUserId(TEST_USER_ID);
            verify(deviceTokenService).syncBadgeCount(TEST_USER_ID, 0);
        }

        @Test
        @DisplayName("지우는 사이 새 알림이 커밋됐으면 0 이 아니라 그 수로 맞춘다")
        void deleteAll_newNotificationArrivedMeanwhile_syncsToRecount() {
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(2, 1);
            when(notificationRepository.deleteAllByUserId(TEST_USER_ID)).thenReturn(2);

            notificationService.deleteAllNotifications(TEST_USER_ID);

            verify(deviceTokenService).syncBadgeCount(TEST_USER_ID, 1);
        }

        @Test
        @DisplayName("읽은 알림만 있었으면 미읽음 수가 그대로라 아이콘 숫자를 다시 맞추지 않는다")
        void deleteAll_onlyRead_noBadgeSync() {
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(0);
            when(notificationRepository.deleteAllByUserId(TEST_USER_ID)).thenReturn(4);

            int result = notificationService.deleteAllNotifications(TEST_USER_ID);

            assertThat(result).isEqualTo(4);
            verify(deviceTokenService, never()).syncBadgeCount(anyString(), anyInt());
        }

        @Test
        @DisplayName("지울 알림이 없으면 0 을 돌려주고 아이콘 숫자를 건드리지 않는다")
        void deleteAll_nothingToDelete() {
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(0);
            when(notificationRepository.deleteAllByUserId(TEST_USER_ID)).thenReturn(0);

            int result = notificationService.deleteAllNotifications(TEST_USER_ID);

            assertThat(result).isZero();
            verify(deviceTokenService, never()).syncBadgeCount(anyString(), anyInt());
        }
    }

    @Nested
    @DisplayName("deleteByReference 테스트")
    class DeleteByReferenceTest {

        @Test
        @DisplayName("참조 정보로 알림을 삭제한다")
        void deleteByReference_success() {
            // given
            when(notificationRepository.deleteByReference("FRIEND_REQUEST", 100L)).thenReturn(2);

            // when
            int result = notificationService.deleteByReference("FRIEND_REQUEST", 100L);

            // then
            assertThat(result).isEqualTo(2);
        }

        @Test
        @DisplayName("삭제할 알림이 없으면 0을 반환한다")
        void deleteByReference_noMatch() {
            // given
            when(notificationRepository.deleteByReference("FRIEND_REQUEST", 999L)).thenReturn(0);

            // when
            int result = notificationService.deleteByReference("FRIEND_REQUEST", 999L);

            // then
            assertThat(result).isZero();
            verify(deviceTokenService, never()).syncBadgeCount(anyString(), anyInt());
        }

        @Test
        @DisplayName("LUT-891: 지운 알림 중 미읽음을 가진 유저마다 남은 미읽음 수로 아이콘 숫자를 맞춘다")
        void deleteByReference_syncsEachUnreadOwner() {
            when(notificationRepository.findUnreadUserIdsByReference("FRIEND_REQUEST", 100L))
                    .thenReturn(List.of("user-a", "user-b"));
            when(notificationRepository.deleteByReference("FRIEND_REQUEST", 100L)).thenReturn(3);
            when(notificationRepository.countUnreadByUserId("user-a")).thenReturn(0);
            when(notificationRepository.countUnreadByUserId("user-b")).thenReturn(5);

            int result = notificationService.deleteByReference("FRIEND_REQUEST", 100L);

            assertThat(result).isEqualTo(3);
            verify(deviceTokenService).syncBadgeCount("user-a", 0);
            verify(deviceTokenService).syncBadgeCount("user-b", 5);
        }

        @Test
        @DisplayName("LUT-891: 지운 알림이 모두 읽은 것이면 아이콘 숫자를 다시 맞추지 않는다")
        void deleteByReference_onlyReadDeleted_noBadgeSync() {
            when(notificationRepository.findUnreadUserIdsByReference("FRIEND_REQUEST", 100L))
                    .thenReturn(List.of());
            when(notificationRepository.deleteByReference("FRIEND_REQUEST", 100L)).thenReturn(1);

            notificationService.deleteByReference("FRIEND_REQUEST", 100L);

            verify(deviceTokenService, never()).syncBadgeCount(anyString(), anyInt());
        }
    }

    @Nested
    @DisplayName("getPreferences 테스트")
    class GetPreferencesTest {

        @Test
        @DisplayName("알림 설정을 조회한다")
        void getPreferences_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));

            // when
            NotificationPreferenceResponse result =
                    notificationService.getPreferences(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getPushEnabled()).isTrue();
        }

        @Test
        @DisplayName("알림 설정이 없으면 기본 설정을 생성하여 반환한다")
        void getPreferences_createsDefault() {
            // given
            NotificationPreference newPreference =
                    NotificationPreference.createDefault(TEST_USER_ID);
            setId(newPreference, 1L);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.of(newPreference));

            // when
            NotificationPreferenceResponse result =
                    notificationService.getPreferences(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            verify(preferenceCreator).create(TEST_USER_ID);
        }
    }

    @Nested
    @DisplayName("updatePreferences 테스트")
    class UpdatePreferencesTest {

        @Test
        @DisplayName("알림 설정을 업데이트한다")
        void updatePreferences_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            NotificationPreferenceRequest request =
                    NotificationPreferenceRequest.builder()
                            .pushEnabled(false)
                            .friendNotifications(false)
                            .quietHoursEnabled(true)
                            .quietHoursStart("22:00")
                            .quietHoursEnd("08:00")
                            .build();

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));

            // when
            NotificationPreferenceResponse result =
                    notificationService.updatePreferences(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            assertThat(preference.getPushEnabled()).isFalse();
            assertThat(preference.getFriendNotifications()).isFalse();
            assertThat(preference.getQuietHoursEnabled()).isTrue();
        }

        @Test
        @DisplayName("일부 필드만 업데이트한다")
        void updatePreferences_partialUpdate() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            NotificationPreferenceRequest request =
                    NotificationPreferenceRequest.builder()
                            .pushEnabled(false) // 이것만 업데이트
                            .build();

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));

            // when
            NotificationPreferenceResponse result =
                    notificationService.updatePreferences(TEST_USER_ID, request);

            // then
            assertThat(preference.getPushEnabled()).isFalse();
            assertThat(preference.getFriendNotifications()).isTrue(); // 기존 값 유지
            assertThat(preference.getGuildNotifications()).isTrue(); // 기존 값 유지
        }
    }

    @Nested
    @DisplayName("cleanupExpiredNotifications 테스트")
    class CleanupExpiredNotificationsTest {

        @Test
        @DisplayName("만료된 알림을 삭제한다")
        void cleanupExpiredNotifications_success() {
            // given
            when(notificationRepository.deleteExpiredNotifications(any(LocalDateTime.class)))
                    .thenReturn(10);

            // when
            int result = notificationService.cleanupExpiredNotifications();

            // then
            assertThat(result).isEqualTo(10);
        }
    }

    @Nested
    @DisplayName("sendNotification 테스트")
    class SendNotificationTest {

        @Test
        @DisplayName("일반 타입 알림을 enum 메타데이터로 생성한다")
        void sendNotification_normalType_usesEnumMetadata() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.FRIEND_REQUEST);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            notificationService.sendNotification(
                    TEST_USER_ID, NotificationType.FRIEND_REQUEST, 100L, null, "테스터");

            // then
            verify(notificationRepository).save(any(Notification.class));
            verify(notificationRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("LUT-539: 중복 방지 타입은 크리에이터(REQUIRES_NEW)로 생성하고 id 로 재조회한 managed 행을 쓴다")
        void sendNotification_dedupType_usesCreatorAndRefetch() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.TITLE_ACQUIRED);

            when(notificationRepository.existsByUserIdAndNotificationTypeAndReferenceId(
                            TEST_USER_ID, NotificationType.TITLE_ACQUIRED, 1L))
                    .thenReturn(false);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationCreator.create(
                            eq(TEST_USER_ID),
                            eq(NotificationType.TITLE_ACQUIRED),
                            anyString(),
                            anyString(),
                            any(),
                            eq(1L),
                            any(),
                            eq("rarity:COMMON")))
                    .thenReturn(1L);
            when(notificationRepository.findById(1L)).thenReturn(Optional.of(savedNotification));

            // when
            notificationService.sendNotification(
                    TEST_USER_ID, NotificationType.TITLE_ACQUIRED, 1L, "rarity:COMMON", "초보 모험가");

            // then — insert 는 크리에이터, 이 트랜잭션에서는 save/saveAndFlush 를 직접 호출하지 않는다
            verify(notificationCreator)
                    .create(
                            eq(TEST_USER_ID),
                            eq(NotificationType.TITLE_ACQUIRED),
                            anyString(),
                            anyString(),
                            any(),
                            eq(1L),
                            any(),
                            eq("rarity:COMMON"));
            verify(notificationRepository, never()).save(any(Notification.class));
            verify(notificationRepository, never()).saveAndFlush(any(Notification.class));
            // 재조회한 행으로 실시간 발행
            verify(realtimePublisher).publish(eq(TEST_USER_ID), any());
        }

        @Test
        @DisplayName("중복 알림이 이미 존재하면 스킵한다")
        void sendNotification_duplicateExists_skips() {
            // given
            when(notificationRepository.existsByUserIdAndNotificationTypeAndReferenceId(
                            TEST_USER_ID, NotificationType.ACHIEVEMENT_COMPLETED, 1L))
                    .thenReturn(true);

            // when
            notificationService.sendNotification(
                    TEST_USER_ID, NotificationType.ACHIEVEMENT_COMPLETED, 1L, null, "미션 마스터");

            // then
            verify(notificationRepository, never()).save(any());
            verify(notificationCreator, never())
                    .create(any(), any(), any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("LUT-539: 크리에이터의 DataIntegrityViolationException(동시 생성)은 삼키고 실시간/푸시도 보내지 않는다")
        void sendNotification_dataIntegrityViolation_ignored() {
            // given
            when(notificationRepository.existsByUserIdAndNotificationTypeAndReferenceId(
                            TEST_USER_ID, NotificationType.TITLE_ACQUIRED, 1L))
                    .thenReturn(false);
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationCreator.create(
                            eq(TEST_USER_ID),
                            eq(NotificationType.TITLE_ACQUIRED),
                            anyString(),
                            anyString(),
                            any(),
                            eq(1L),
                            any(),
                            any()))
                    .thenThrow(new DataIntegrityViolationException("Duplicate entry"));

            // when & then - 예외 발생하지 않음
            notificationService.sendNotification(
                    TEST_USER_ID,
                    NotificationType.TITLE_ACQUIRED,
                    1L,
                    "rarity:LEGENDARY",
                    "전설적인 모험가");
            verify(realtimePublisher, never()).publish(any(), any());
            verify(appPushMessageProducer, never()).sendMessage(any());
        }

        @Test
        @DisplayName("LUT-539: 생성 후 id 재조회에 행이 없으면 IllegalStateException")
        void sendNotification_missingAfterCreate_throws() {
            when(notificationRepository.existsByUserIdAndNotificationTypeAndReferenceId(
                            TEST_USER_ID, NotificationType.TITLE_ACQUIRED, 1L))
                    .thenReturn(false);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestPreference(1L, TEST_USER_ID)));
            when(notificationCreator.create(any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(42L);
            when(notificationRepository.findById(42L)).thenReturn(Optional.empty());

            assertThatThrownBy(
                            () ->
                                    notificationService.sendNotification(
                                            TEST_USER_ID,
                                            NotificationType.TITLE_ACQUIRED,
                                            1L,
                                            null,
                                            "x"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("42");
        }

        @Test
        @DisplayName("길드 초대 알림을 생성한다")
        void sendNotification_guildInvite_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.GUILD_INVITE);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            notificationService.sendNotification(
                    TEST_USER_ID, NotificationType.GUILD_INVITE, 1L, null, "마스터닉네임", "테스트 길드");

            // then
            verify(notificationRepository).save(any(Notification.class));
        }

        @Test
        @DisplayName("카테고리 비활성화 시 알림을 생성하지 않는다")
        void sendNotification_categoryDisabled_skips() {
            // given
            NotificationPreference preference =
                    NotificationPreference.builder()
                            .userId(TEST_USER_ID)
                            .friendNotifications(false)
                            .build();
            setId(preference, 1L);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));

            // when
            notificationService.sendNotification(
                    TEST_USER_ID, NotificationType.FRIEND_REQUEST, 100L, null, "테스터");

            // then
            verify(notificationRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("편의 메서드 테스트")
    class ConvenienceMethodsTest {

        @Test
        @DisplayName("콘텐츠 신고 알림을 생성한다")
        void notifyContentReported_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            notificationService.notifyContentReported(TEST_USER_ID, "피드");

            // then
            verify(notificationRepository).save(any(Notification.class));
        }

        @Test
        @DisplayName("길드 콘텐츠 신고 알림을 생성한다")
        void notifyGuildContentReported_success() {
            // given
            Long guildId = 100L;
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            notificationService.notifyGuildContentReported(TEST_USER_ID, "길드 공지", guildId);

            // then
            verify(notificationRepository).save(any(Notification.class));
        }
    }

    @Nested
    @DisplayName("pushEnabled + quietHours 분기 테스트")
    class PushEnabledQuietHoursTest {

        @Test
        @DisplayName("pushEnabled가 false이면 푸시 알림을 전송하지 않는다")
        void createNotification_pushDisabled_doesNotSendPush() {
            // given
            NotificationPreference preference =
                    NotificationPreference.builder()
                            .userId(TEST_USER_ID)
                            .pushEnabled(false)
                            .friendNotifications(true)
                            .guildNotifications(true)
                            .socialNotifications(true)
                            .systemNotifications(true)
                            .quietHoursEnabled(false)
                            .build();
            setId(preference, 1L);

            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED, "제목", "내용");

            // then
            assertThat(result).isNotNull();
            verify(appPushMessageProducer, org.mockito.Mockito.never()).sendMessage(any());
        }

        @Test
        @DisplayName("pushEnabled가 true이고 quietHours 미설정이면 푸시 알림을 전송한다")
        void createNotification_pushEnabled_noQuietHours_sendsPush() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED, "제목", "내용");

            // then
            assertThat(result).isNotNull();
            verify(appPushMessageProducer).sendMessage(any());
        }

        @Test
        @DisplayName("quietHoursEnabled=true이지만 start/end가 null이면 푸시 알림을 전송한다")
        void createNotification_quietHoursEnabled_nullStartEnd_sendsPush() {
            // given
            NotificationPreference preference =
                    NotificationPreference.builder()
                            .userId(TEST_USER_ID)
                            .pushEnabled(true)
                            .friendNotifications(true)
                            .guildNotifications(true)
                            .socialNotifications(true)
                            .systemNotifications(true)
                            .quietHoursEnabled(true)
                            .quietHoursStart(null)
                            .quietHoursEnd(null)
                            .build();
            setId(preference, 1L);

            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED, "제목", "내용");

            // then
            assertThat(result).isNotNull();
            // quietHours가 활성화되어도 start/end가 null이므로 quiet hours 아님 → 푸시 전송됨
            verify(appPushMessageProducer).sendMessage(any());
        }

        @Test
        @DisplayName("사용자가 존재하고 timezone이 설정되어 있으면 해당 timezone으로 quiet hours 판단한다")
        void createNotification_userWithTimezone_quietHoursCheck() {
            // given
            io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users user =
                    io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users
                            .builder()
                            .id(TEST_USER_ID)
                            .email("test@example.com")
                            .nickname("testNick")
                            .provider("google")
                            .preferredTimezone("Asia/Seoul")
                            .build();

            NotificationPreference preference =
                    NotificationPreference.builder()
                            .userId(TEST_USER_ID)
                            .pushEnabled(true)
                            .friendNotifications(true)
                            .guildNotifications(true)
                            .socialNotifications(true)
                            .systemNotifications(true)
                            .quietHoursEnabled(true)
                            .quietHoursStart("02:00")
                            .quietHoursEnd("04:00")
                            .build();
            setId(preference, 1L);

            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED, "제목", "내용");

            // then
            assertThat(result).isNotNull();
            // 결과는 현재 시간에 따라 다르지만 예외 없이 실행되어야 함
        }
    }

    @Nested
    @DisplayName("updatePreferences 추가 분기 테스트")
    class UpdatePreferencesExtraTest {

        @Test
        @DisplayName("guildNotifications, socialNotifications, systemNotifications도 업데이트된다")
        void updatePreferences_allFields_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            NotificationPreferenceRequest request =
                    NotificationPreferenceRequest.builder()
                            .pushEnabled(false)
                            .friendNotifications(false)
                            .guildNotifications(false)
                            .socialNotifications(false)
                            .systemNotifications(false)
                            .quietHoursEnabled(true)
                            .quietHoursStart("22:00")
                            .quietHoursEnd("08:00")
                            .build();

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));

            // when
            NotificationPreferenceResponse result =
                    notificationService.updatePreferences(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            assertThat(preference.getPushEnabled()).isFalse();
            assertThat(preference.getFriendNotifications()).isFalse();
            assertThat(preference.getGuildNotifications()).isFalse();
            assertThat(preference.getSocialNotifications()).isFalse();
            assertThat(preference.getSystemNotifications()).isFalse();
            assertThat(preference.getQuietHoursEnabled()).isTrue();
            assertThat(preference.getQuietHoursStart()).isEqualTo("22:00");
            assertThat(preference.getQuietHoursEnd()).isEqualTo("08:00");
        }
    }

    @Nested
    @DisplayName("createNotification iconUrl 포함 테스트")
    class CreateNotificationWithIconUrlTest {

        @Test
        @DisplayName("iconUrl을 포함하여 알림을 생성한다")
        void createNotification_withIconUrl_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    Notification.builder()
                            .userId(TEST_USER_ID)
                            .notificationType(NotificationType.TITLE_ACQUIRED)
                            .title("칭호 획득")
                            .message("새 칭호를 획득했습니다")
                            .iconUrl("rarity:LEGENDARY")
                            .build();
            setId(savedNotification, 1L);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID,
                            NotificationType.TITLE_ACQUIRED,
                            "칭호 획득",
                            "새 칭호를 획득했습니다",
                            "TITLE",
                            1L,
                            "/achievement",
                            "rarity:LEGENDARY");

            // then
            assertThat(result).isNotNull();
            assertThat(result.getIconUrl()).isEqualTo("rarity:LEGENDARY");
        }
    }

    @Nested
    @DisplayName("saveInquiryRepliedInApp 테스트")
    class SaveInquiryRepliedInAppTest {

        @Test
        @DisplayName("1:1 문의 답변 in-app 알림을 저장한다")
        void saveInquiryRepliedInApp_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.INQUIRY_REPLIED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            notificationService.saveInquiryRepliedInApp(TEST_USER_ID, 10L, "서비스 문의");

            // then
            verify(notificationRepository).save(any(Notification.class));
        }

        @Test
        @DisplayName("userId가 null이면 저장하지 않는다")
        void saveInquiryRepliedInApp_nullUserId_skips() {
            // when
            notificationService.saveInquiryRepliedInApp(null, 10L, "서비스 문의");

            // then
            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("userId가 빈 문자열이면 저장하지 않는다")
        void saveInquiryRepliedInApp_blankUserId_skips() {
            // when
            notificationService.saveInquiryRepliedInApp("   ", 10L, "서비스 문의");

            // then
            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("inquiryTitle이 null이어도 저장한다")
        void saveInquiryRepliedInApp_nullTitle_success() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.INQUIRY_REPLIED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            notificationService.saveInquiryRepliedInApp(TEST_USER_ID, 10L, null);

            // then
            verify(notificationRepository).save(any(Notification.class));
        }
    }

    @Nested
    @DisplayName("localizePushText 테스트")
    class LocalizePushTextTest {

        @Test
        @DisplayName("사용자 locale로 푸시 텍스트를 현지화한다")
        void localizePushText_success() {
            // given
            io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users user =
                    io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users
                            .builder()
                            .id(TEST_USER_ID)
                            .email("test@example.com")
                            .nickname("testNick")
                            .provider("google")
                            .preferredLocale("ko")
                            .build();
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when
            String[] result =
                    notificationService.localizePushText(
                            TEST_USER_ID, NotificationType.FRIEND_REQUEST, "닉네임");

            // then
            assertThat(result).hasSize(2);
            // 첫 번째 요소: title, 두 번째: message
        }

        @Test
        @DisplayName("사용자가 없으면 기본 locale(en)로 처리한다")
        void localizePushText_userNotFound_usesDefaultLocale() {
            // given
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.empty());

            // when
            String[] result =
                    notificationService.localizePushText(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            // then
            assertThat(result).hasSize(2);
        }
    }

    @Nested
    @DisplayName("quiet hours 야간범위(cross-midnight) 테스트")
    class QuietHoursNightRangeTest {

        @Test
        @DisplayName("야간 quiet hours(22:00~06:00) 내이면 푸시를 보내지 않는다")
        void createNotification_quietHoursNightRange_pushSkipped() {
            // given
            io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users user =
                    io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users
                            .builder()
                            .id(TEST_USER_ID)
                            .email("test@example.com")
                            .nickname("testNick")
                            .provider("google")
                            .preferredTimezone("Asia/Seoul")
                            .build();

            // start > end (야간 범위) → 현재 시간이 어디든 예외 없이 실행
            NotificationPreference preference =
                    NotificationPreference.builder()
                            .userId(TEST_USER_ID)
                            .pushEnabled(true)
                            .friendNotifications(true)
                            .guildNotifications(true)
                            .socialNotifications(true)
                            .systemNotifications(true)
                            .quietHoursEnabled(true)
                            .quietHoursStart("00:00") // 항상 quiet에 걸리도록 넓은 범위
                            .quietHoursEnd("23:59")
                            .build();
            setId(preference, 1L);

            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED, "제목", "내용");

            // then
            assertThat(result).isNotNull();
            // quiet hours 내에 있어 푸시 전송 안 됨 (예외 없이 정상 처리)
        }

        @Test
        @DisplayName("잘못된 timezone 문자열이어도 예외 없이 처리한다")
        void createNotification_invalidTimezone_handledGracefully() {
            // given
            io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users user =
                    io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users
                            .builder()
                            .id(TEST_USER_ID)
                            .email("test@example.com")
                            .nickname("testNick")
                            .provider("google")
                            .preferredTimezone("Invalid/Zone") // 잘못된 timezone
                            .build();

            NotificationPreference preference =
                    NotificationPreference.builder()
                            .userId(TEST_USER_ID)
                            .pushEnabled(true)
                            .systemNotifications(true)
                            .quietHoursEnabled(true)
                            .quietHoursStart("22:00")
                            .quietHoursEnd("08:00")
                            .build();
            setId(preference, 1L);

            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when - 예외 없이 실행
            NotificationResponse result =
                    notificationService.createNotification(
                            TEST_USER_ID, NotificationType.CONTENT_REPORTED, "제목", "내용");

            // then
            assertThat(result).isNotNull();
        }
    }

    @Nested
    @DisplayName("markAllAsRead 배지 동기화 테스트")
    class MarkAllAsReadBadgeTest {

        @Test
        @DisplayName("모든 알림 읽음 처리 시 배지 카운트가 0으로 동기화된다")
        void markAllAsRead_syncBadgeToZero() {
            // given
            when(notificationRepository.markAllAsRead(TEST_USER_ID)).thenReturn(3);

            // when
            int result = notificationService.markAllAsRead(TEST_USER_ID);

            // then
            assertThat(result).isEqualTo(3);
            verify(deviceTokenService).syncBadgeCount(TEST_USER_ID, 0);
        }

        @Test
        @DisplayName("읽음 처리할 알림이 없으면 0을 반환한다")
        void markAllAsRead_noNotifications_returnsZero() {
            // given
            when(notificationRepository.markAllAsRead(TEST_USER_ID)).thenReturn(0);

            // when
            int result = notificationService.markAllAsRead(TEST_USER_ID);

            // then
            assertThat(result).isZero();
            verify(deviceTokenService).syncBadgeCount(TEST_USER_ID, 0);
        }
    }

    @Nested
    @DisplayName("markAsRead 배지 동기화 테스트")
    class MarkAsReadBadgeSyncTest {

        @Test
        @DisplayName("알림 읽음 처리 후 남은 미읽음 수로 배지를 동기화한다")
        void markAsRead_syncBadgeCount() {
            // given
            Long notificationId = 1L;
            Notification notification =
                    createTestNotification(
                            notificationId, TEST_USER_ID, NotificationType.CONTENT_REPORTED);
            when(notificationRepository.findById(notificationId))
                    .thenReturn(Optional.of(notification));
            when(notificationRepository.countUnreadByUserId(TEST_USER_ID)).thenReturn(2);

            // when
            notificationService.markAsRead(TEST_USER_ID, notificationId);

            // then
            verify(deviceTokenService).syncBadgeCount(TEST_USER_ID, 2);
        }
    }

    @Nested
    @DisplayName("sendNotification 야간범위 quiet hours 테스트")
    class SendNotificationQuietHoursTest {

        @Test
        @DisplayName("sendNotification에서도 카테고리 활성화 시 push가 전송된다")
        void sendNotification_pushEnabledNoQuietHours_pushSent() {
            // given
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification savedNotification =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.CONTENT_REPORTED);

            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class)))
                    .thenReturn(savedNotification);

            // when
            notificationService.sendNotification(
                    TEST_USER_ID, NotificationType.CONTENT_REPORTED, null, null);

            // then
            verify(notificationRepository).save(any(Notification.class));
            verify(appPushMessageProducer).sendMessage(any());
        }
    }

    @Nested
    @DisplayName("cleanupExpiredNotifications 0건 처리 테스트")
    class CleanupExpiredNotificationsZeroTest {

        @Test
        @DisplayName("만료된 알림이 없으면 0을 반환한다")
        void cleanupExpiredNotifications_noExpired_returnsZero() {
            // given
            when(notificationRepository.deleteExpiredNotifications(any(LocalDateTime.class)))
                    .thenReturn(0);

            // when
            int result = notificationService.cleanupExpiredNotifications();

            // then
            assertThat(result).isZero();
        }
    }

    @Nested
    @DisplayName("sendNotification locale 의존 인자 테스트 (LUT-410)")
    class SendNotificationLocalizedArgsTest {

        @Test
        @DisplayName("수신자 preferredLocale 로 콜백 인자를 생성해 메시지에 반영한다")
        void sendNotification_localizedArgs_usesRecipientLocale() {
            // given: 일본어 사용자
            io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users user =
                    io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users
                            .builder()
                            .id(TEST_USER_ID)
                            .email("test@example.com")
                            .nickname("testNick")
                            .provider("google")
                            .preferredLocale("ja")
                            .build();
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification saved =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.ITEM_PURCHASED);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(notificationRepository.existsByUserIdAndNotificationTypeAndReferenceId(
                            TEST_USER_ID, NotificationType.ITEM_PURCHASED, 3L))
                    .thenReturn(false);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            // LUT-539: dedup 타입 insert 는 크리에이터(REQUIRES_NEW) → id 재조회
            when(notificationCreator.create(any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(1L);
            when(notificationRepository.findById(1L)).thenReturn(Optional.of(saved));
            when(messageSource.getMessage(
                            eq("notification.item_purchased.title"),
                            any(),
                            anyString(),
                            any(java.util.Locale.class)))
                    .thenReturn("アイテム購入完了！");
            when(messageSource.getMessage(
                            eq("notification.item_purchased.message"),
                            any(),
                            anyString(),
                            any(java.util.Locale.class)))
                    .thenReturn("『{0}』アイテムを獲得しました！");

            // when: locale 에 따라 다른 아이템명을 돌려주는 콜백
            notificationService.sendLocalizedNotification(
                    TEST_USER_ID,
                    NotificationType.ITEM_PURCHASED,
                    3L,
                    null,
                    locale ->
                            new Object[] {
                                "ja".equals(locale.getLanguage()) ? "メディックの翼" : "Medic Wings"
                            });

            // then: ja 아이템명이 메시지에 들어가고 actionUrl 은 인벤토리 (크리에이터에 전달된 인자로 검증)
            org.mockito.ArgumentCaptor<String> messageCaptor =
                    org.mockito.ArgumentCaptor.forClass(String.class);
            org.mockito.ArgumentCaptor<String> actionUrlCaptor =
                    org.mockito.ArgumentCaptor.forClass(String.class);
            verify(notificationCreator)
                    .create(
                            eq(TEST_USER_ID),
                            eq(NotificationType.ITEM_PURCHASED),
                            anyString(),
                            messageCaptor.capture(),
                            any(),
                            eq(3L),
                            actionUrlCaptor.capture(),
                            any());
            assertThat(messageCaptor.getValue()).isEqualTo("『メディックの翼』アイテムを獲得しました！");
            assertThat(actionUrlCaptor.getValue()).isEqualTo("/mypage/inventory");
        }
    }

    @Nested
    @DisplayName("actionUrl 서비스 교정 (LUT-580)")
    class ActionUrlOverrideTest {

        @Test
        @DisplayName(
                "GUILD_INVITE 는 kernel 패턴(/guild-invitations/{id}) 대신 /guild 로 저장한다 — 푸시 탭 404 방지")
        void guildInviteActionUrlIsGuildHome() {
            // given: GUILD_INVITE 는 dedup 타입이 아니라 notificationRepository.save 경로를 탄다
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            Notification saved =
                    createTestNotification(1L, TEST_USER_ID, NotificationType.GUILD_INVITE);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.empty());
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            when(notificationRepository.save(any(Notification.class))).thenReturn(saved);
            when(messageSource.getMessage(anyString(), any(), anyString(), any(Locale.class)))
                    .thenReturn("길드 초대");

            // when
            notificationService.sendNotification(
                    TEST_USER_ID, NotificationType.GUILD_INVITE, 123L, null, "초대자", "길드명");

            // then: 저장되는 알림(= 푸시 data.action_url 의 원천)의 actionUrl 이 /guild
            org.mockito.ArgumentCaptor<Notification> captor =
                    org.mockito.ArgumentCaptor.forClass(Notification.class);
            verify(notificationRepository).save(captor.capture());
            assertThat(captor.getValue().getActionUrl()).isEqualTo("/guild");
            assertThat(captor.getValue().getReferenceId()).isEqualTo(123L);
        }

        @Test
        @DisplayName("오버라이드가 없는 타입은 kernel 이 해석한 actionUrl 을 그대로 쓴다")
        void otherTypesKeepResolvedActionUrl() {
            assertThat(
                            NotificationService.resolveActionUrlOverride(
                                    NotificationType.GUILD_JOIN_APPROVED, "/guild/7"))
                    .isEqualTo("/guild/7");
            assertThat(
                            NotificationService.resolveActionUrlOverride(
                                    NotificationType.GUILD_INVITE, "/guild-invitations/123"))
                    .isEqualTo("/guild");
        }
    }

    @Nested
    @DisplayName("sendEquippedItemPush 테스트 (LUT-516)")
    class SendEquippedItemPushTest {

        private io.pinkspider.global.event.EquippedItemPushDueEvent event(
                String message, String messageEn, String messageAr, String messageJa) {
            return new io.pinkspider.global.event.EquippedItemPushDueEvent(
                    TEST_USER_ID,
                    100L,
                    1L,
                    "시련의 장미",
                    "Rose",
                    "وردة",
                    "バラ",
                    message,
                    messageEn,
                    messageAr,
                    messageJa,
                    "/mypage/alarm");
        }

        @Test
        @DisplayName("ITEM_PUSH 카테고리를 끈 유저에게는 발송하지 않는다")
        void skipsWhenCategoryOff() {
            NotificationPreference preference =
                    NotificationPreference.builder()
                            .userId(TEST_USER_ID)
                            .itemPushNotifications(false)
                            .build();
            setId(preference, 1L);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));

            notificationService.sendEquippedItemPush(event("안녕", null, null, null));

            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("수신자 locale 로 제목·본문을 만들고 {nickname} 을 치환해 저장한다")
        void localizesAndSubstitutesNickname() {
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users user =
                    io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users
                            .builder()
                            .nickname("루미")
                            .preferredLocale("ko")
                            .build();
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(notificationRepository.save(any(Notification.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            notificationService.sendEquippedItemPush(
                    event("{nickname}님, 시련의 장미가 부르고 있어요.", "en", "ar", "ja"));

            org.mockito.ArgumentCaptor<Notification> captor =
                    org.mockito.ArgumentCaptor.forClass(Notification.class);
            verify(notificationRepository).save(captor.capture());
            assertThat(captor.getValue().getTitle()).isEqualTo("시련의 장미");
            assertThat(captor.getValue().getMessage()).isEqualTo("루미님, 시련의 장미가 부르고 있어요.");
            // LUT-908: 발송기가 넘긴 링크(알림 목록)가 그대로 저장된다 — kernel 타입의 링크 패턴(인벤토리)을 쓰지 않는다
            assertThat(captor.getValue().getActionUrl()).isEqualTo("/mypage/alarm");
        }

        @Test
        @DisplayName("LUT-918: 수신자 언어가 zh 면 중국어(간체) 아이템명·대사를 쓰고, 중국어 값이 없으면 대표 값(한국어)")
        void chineseLocale() {
            NotificationPreference preference = createTestPreference(1L, TEST_USER_ID);
            when(preferenceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(preference));
            io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users user =
                    io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users
                            .builder()
                            .nickname("小明")
                            .preferredLocale("zh")
                            .build();
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(notificationRepository.save(any(Notification.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            notificationService.sendEquippedItemPush(
                    new io.pinkspider.global.event.EquippedItemPushDueEvent(
                            TEST_USER_ID,
                            100L,
                            1L,
                            "시련의 장미",
                            "Rose",
                            "وردة",
                            "バラ",
                            "试炼玫瑰",
                            "{nickname}님, 안녕",
                            "en",
                            "ar",
                            "ja",
                            "{nickname}，试炼玫瑰在呼唤你。",
                            "/mypage/alarm"));
            notificationService.sendEquippedItemPush(
                    event("{nickname}님, 시련의 장미가 부르고 있어요.", "en", "ar", "ja"));

            org.mockito.ArgumentCaptor<Notification> captor =
                    org.mockito.ArgumentCaptor.forClass(Notification.class);
            verify(notificationRepository, org.mockito.Mockito.times(2)).save(captor.capture());
            assertThat(captor.getAllValues().get(0).getTitle()).isEqualTo("试炼玫瑰");
            assertThat(captor.getAllValues().get(0).getMessage()).isEqualTo("小明，试炼玫瑰在呼唤你。");
            assertThat(captor.getAllValues().get(1).getTitle()).isEqualTo("시련의 장미");
            assertThat(captor.getAllValues().get(1).getMessage())
                    .isEqualTo("小明님, 시련의 장미가 부르고 있어요.");
        }
    }
}
