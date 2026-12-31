package io.pinkspider.leveluptogethermvp.notificationservice.application;

import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.global.event.EquippedItemPushDueEvent;
import io.pinkspider.global.messaging.dto.AppPushMessageDto;
import io.pinkspider.global.messaging.producer.AppPushMessageProducer;
import io.pinkspider.global.translation.LocaleUtils;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationPreferenceRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationPreferenceResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationSummaryResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.Notification;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.NotificationPreference;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationPreferenceRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.realtime.NotificationRealtimePublisher;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.text.MessageFormat;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "notificationTransactionManager", readOnly = true)
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final AppPushMessageProducer appPushMessageProducer;
    private final DeviceTokenService deviceTokenService;
    private final MessageSource messageSource;
    private final UserRepository userRepository;
    private final NotificationRealtimePublisher realtimePublisher;
    private final NotificationCreator notificationCreator;
    private final NotificationPreferenceCreator preferenceCreator;
    private final NotificationPushMarkReverter pushMarkReverter;

    // 알림 생성
    @Transactional(transactionManager = "notificationTransactionManager")
    public NotificationResponse createNotification(
            String userId, NotificationType type, String title, String message) {
        return createNotificationInternal(
                userId, type, title, message, null, null, null, null, false);
    }

    @Transactional(transactionManager = "notificationTransactionManager")
    public NotificationResponse createNotification(
            String userId,
            NotificationType type,
            String title,
            String message,
            String referenceType,
            Long referenceId,
            String actionUrl) {
        return createNotificationInternal(
                userId, type, title, message, referenceType, referenceId, actionUrl, null, false);
    }

    @Transactional(transactionManager = "notificationTransactionManager")
    public NotificationResponse createNotification(
            String userId,
            NotificationType type,
            String title,
            String message,
            String referenceType,
            Long referenceId,
            String actionUrl,
            String iconUrl) {
        return createNotificationInternal(
                userId,
                type,
                title,
                message,
                referenceType,
                referenceId,
                actionUrl,
                iconUrl,
                false);
    }

    /**
     * LUT-580: kernel {@code NotificationType.actionUrlPattern} 이 웹에 없는 경로로 정의된 타입을 서비스에서 교정한다.
     *
     * <p>GUILD_INVITE 는 "/guild-invitations/{id}" 로 정의돼 있어 푸시 탭(앱은 action_url 원본으로 이동)이 404 였다. 받은
     * 초대 섹션이 있는 /guild 로 보낸다(웹 알림 목록의 LUT-519 보정과 동일). kernel 패턴 자체는 platform 1.1.1 을 유지하기로 해 다음
     * platform 릴리스에서 정정한다 — 그때 이 오버라이드를 제거할 것.
     */
    static final Map<NotificationType, String> ACTION_URL_OVERRIDES =
            Map.of(NotificationType.GUILD_INVITE, "/guild");

    static String resolveActionUrlOverride(NotificationType type, String resolvedActionUrl) {
        return ACTION_URL_OVERRIDES.getOrDefault(type, resolvedActionUrl);
    }

    /**
     * NotificationType 메타데이터 기반 알림 생성. 중복 방지 타입(requiresDeduplication=true)은 자동으로 pre-check +
     * saveAndFlush 처리.
     *
     * @param iconUrl 아이콘 URL (칭호의 경우 "rarity:LEGENDARY" 형태), null 가능
     * @param messageArgs 메시지/제목 템플릿의 {0}, {1}, ... 인자 + actionUrl의 {0}, {1}, ... 치환용
     */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void sendNotification(
            String userId,
            NotificationType type,
            Long referenceId,
            String iconUrl,
            Object... messageArgs) {
        sendLocalizedNotification(userId, type, referenceId, iconUrl, locale -> messageArgs);
    }

    /**
     * 수신자 locale 의존 인자를 지원하는 변형 (LUT-410).
     *
     * <p>DB 다국어 컬럼(예: ShopItem 의 name/nameEn/nameAr/nameJa)에서 온 값은 메시지 키가 아니라 MessageSource 로 현지화할
     * 수 없다 — 수신자 locale 을 먼저 결정한 뒤 인자를 만들도록 콜백을 받는다. (sendNotification 오버로드로 두면 Object... 와의 모호성으로
     * 테스트 matcher 가 깨져 별도 이름 사용)
     */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void sendLocalizedNotification(
            String userId,
            NotificationType type,
            Long referenceId,
            String iconUrl,
            Function<Locale, Object[]> localizedArgs) {
        Locale userLocale = resolveUserLocale(userId);
        Object[] messageArgs = localizedArgs.apply(userLocale);
        String title = resolveNotificationMessage(type.getDefaultTitle(), userLocale, messageArgs);
        String message =
                resolveNotificationMessage(type.getMessageTemplate(), userLocale, messageArgs);
        String referenceType = type.getReferenceType();
        String actionUrl =
                resolveActionUrlOverride(type, type.resolveActionUrl(referenceId, messageArgs));

        if (type.isRequiresDeduplication()) {
            if (notificationRepository.existsByUserIdAndNotificationTypeAndReferenceId(
                    userId, type, referenceId)) {
                log.debug(
                        "알림 중복 방지: userId={}, type={}, referenceId={}", userId, type, referenceId);
                return;
            }
            try {
                createNotificationInternal(
                        userId,
                        type,
                        title,
                        message,
                        referenceType,
                        referenceId,
                        actionUrl,
                        iconUrl,
                        true);
            } catch (DataIntegrityViolationException e) {
                // LUT-539: 예외는 NotificationCreator 의 내부 트랜잭션에서 올라온 것 — 이 트랜잭션은 오염되지 않았다
                log.debug("알림 중복 감지 (DB 제약조건): userId={}, type={}", userId, type);
            }
        } else {
            createNotificationInternal(
                    userId,
                    type,
                    title,
                    message,
                    referenceType,
                    referenceId,
                    actionUrl,
                    iconUrl,
                    false);
        }
    }

    private static AppPushMessageDto buildPushMessage(
            String userId,
            String title,
            String body,
            String notificationType,
            String referenceType,
            Long referenceId,
            String actionUrl) {
        return AppPushMessageDto.builder()
                .userId(userId)
                .title(title)
                .body(body)
                .notificationType(notificationType)
                .clickAction(actionUrl)
                .data(
                        Map.of(
                                "notification_type", notificationType,
                                "reference_type", referenceType != null ? referenceType : "",
                                "reference_id", referenceId != null ? referenceId.toString() : "",
                                "action_url", actionUrl != null ? actionUrl : ""))
                .build();
    }

    /**
     * 푸시를 Redis Stream 에 적재한다 — 알림 행이 <b>커밋된 뒤</b>에 (LUT-891).
     *
     * <p>컨슈머({@code AppPushMessageConsumer} → {@code FcmPushService})는 보내는 순간의 미읽음 수를 iOS 아이콘 숫자로
     * 싣는다. 예전엔 트랜잭션 안에서 바로 적재해, 컨슈머가 커밋 전에 세면 방금 만든 알림이 숫자에서 빠졌다(롤백된 알림의 푸시도 나갔다). 그래서 활성 트랜잭션이 있으면
     * afterCommit 에 적재한다.
     *
     * <p>is_pushed/pushed_at(LUT-301 — "스트림 적재 성공")은 커밋에 함께 실리도록 미리 마킹하고, 커밋 뒤 적재가 실패하면 새 트랜잭션에서
     * 되돌린다. 활성 트랜잭션이 없으면(단위 테스트 등) 예전처럼 바로 적재하고 성공했을 때만 마킹한다.
     */
    private void enqueuePush(Notification saved, AppPushMessageDto pushMessage) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            if (sendPushNotification(pushMessage)) {
                saved.markAsPushed();
            }
            return;
        }
        saved.markAsPushed();
        Long notificationId = saved.getId();
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        if (!sendPushNotification(pushMessage)) {
                            revertPushMark(notificationId);
                        }
                    }
                });
    }

    /** afterCommit 안이라 예외를 밖으로 던지지 않는다 — 던지면 이미 커밋된 알림 생성이 호출자에게 실패로 보인다. */
    private void revertPushMark(Long notificationId) {
        try {
            pushMarkReverter.revert(notificationId);
        } catch (Exception e) {
            log.error(
                    "푸시 적재 실패 후 is_pushed 되돌리기 실패: notificationId={}, error={}",
                    notificationId,
                    e.getMessage());
        }
    }

    /**
     * 푸시 알림 전송 (Redis Stream 통해 비동기 처리)
     *
     * @return 스트림 적재 성공 여부 — is_pushed/pushed_at 마킹 기준 (LUT-301)
     */
    private boolean sendPushNotification(AppPushMessageDto pushMessage) {
        try {
            appPushMessageProducer.sendMessage(pushMessage);
            log.debug(
                    "푸시 알림 전송: userId={}, title={}",
                    pushMessage.getUserId(),
                    pushMessage.getTitle());
            return true;
        } catch (Exception e) {
            log.warn("푸시 알림 전송 실패: userId={}, error={}", pushMessage.getUserId(), e.getMessage());
            return false;
        }
    }

    // 알림 목록 조회
    public Page<NotificationResponse> getNotifications(String userId, Pageable pageable) {
        return notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(NotificationResponse::from);
    }

    // 읽지 않은 알림 조회
    public List<NotificationResponse> getUnreadNotifications(String userId) {
        return notificationRepository.findUnreadByUserId(userId).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    // 알림 요약 조회
    public NotificationSummaryResponse getNotificationSummary(String userId) {
        int unreadCount = notificationRepository.countUnreadByUserId(userId);
        return NotificationSummaryResponse.builder().unreadCount(unreadCount).build();
    }

    // 알림 읽음 처리
    @Transactional(transactionManager = "notificationTransactionManager")
    public NotificationResponse markAsRead(String userId, Long notificationId) {
        Notification notification =
                notificationRepository
                        .findById(notificationId)
                        .orElseThrow(() -> new IllegalArgumentException("알림을 찾을 수 없습니다."));

        if (!notification.getUserId().equals(userId)) {
            throw new IllegalStateException("본인의 알림만 읽음 처리할 수 있습니다.");
        }

        notification.markAsRead();

        // 배지 카운트를 실제 읽지 않은 알림 수에 동기화
        int unreadCount = notificationRepository.countUnreadByUserId(userId);
        deviceTokenService.syncBadgeCount(userId, unreadCount);

        return NotificationResponse.from(notification);
    }

    // 모든 알림 읽음 처리
    @Transactional(transactionManager = "notificationTransactionManager")
    public int markAllAsRead(String userId) {
        int count = notificationRepository.markAllAsRead(userId);
        log.info("모든 알림 읽음 처리: userId={}, count={}", userId, count);

        // 배지 카운트 초기화 + silent push로 앱 아이콘 배지 제거
        deviceTokenService.syncBadgeCount(userId, 0);

        return count;
    }

    /**
     * 알림 한 개 삭제 (알림 페이지 X).
     *
     * <p>LUT-949: <b>이미 없는 알림이면 성공으로 끝낸다</b>(멱등) — 지우려던 상태가 이미 이뤄졌다. 예전엔 "알림을 찾을 수 없습니다" 로 실패해, X 를
     * 다시 누르거나 길드 채팅 묶음 삭제가 두 번 돌면 이미 지운 알림마다 오류 안내가 떴다(운영 2026-12-10). 삭제는 지운 행 수를 돌려주는 쿼리라, 같은 알림
     * 삭제가 동시에 와도 늦은 쪽은 0 행을 지우고 성공한다.
     */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void deleteNotification(String userId, Long notificationId) {
        Optional<Notification> found = notificationRepository.findById(notificationId);
        if (found.isEmpty()) {
            log.info("알림 삭제: 이미 없음 userId={}, notificationId={}", userId, notificationId);
            return;
        }
        Notification notification = found.get();

        if (!notification.getUserId().equals(userId)) {
            throw new IllegalStateException("본인의 알림만 삭제할 수 있습니다.");
        }

        // LUT-891: summary 미읽음 수에 잡히던 알림이면 지운 뒤 아이콘 숫자를 다시 맞춘다 (읽은·만료 알림은 수가 그대로라 생략)
        boolean countedAsUnread =
                !Boolean.TRUE.equals(notification.getIsRead()) && !notification.isExpired();
        int deleted = notificationRepository.deleteByIdAndUserId(notificationId, userId);
        if (deleted == 0) {
            // 찾은 뒤 다른 요청이 먼저 지웠다 — 그 요청이 아이콘 숫자도 맞춘다
            log.info("알림 삭제: 이미 없음 userId={}, notificationId={}", userId, notificationId);
            return;
        }
        log.info("알림 삭제: userId={}, notificationId={}", userId, notificationId);

        if (countedAsUnread) {
            // 위 삭제는 바로 실행되는 JPQL 이라 아래 카운트가 지운 뒤의 수를 센다
            deviceTokenService.syncBadgeCount(
                    userId, notificationRepository.countUnreadByUserId(userId));
        }
    }

    /**
     * 알림 전체 삭제 (LUT-929, 알림 페이지 '전체 삭제'). 그 유저의 알림을 읽음·만료 여부와 상관없이 모두 지우고 지운 개수를 돌려준다.
     *
     * <p>summary 미읽음 수에 잡히던 알림이 있었을 때만 아이콘 숫자를 다시 맞춘다 — 읽은·만료 알림만 지웠으면 수가 그대로다 (LUT-891, 한 개 삭제와 같은
     * 규칙). 맞출 값은 0 으로 단정하지 않고 지운 뒤 다시 센다(지우는 사이 새 알림이 커밋됐을 수 있다).
     */
    @Transactional(transactionManager = "notificationTransactionManager")
    public int deleteAllNotifications(String userId) {
        boolean hadUnread = notificationRepository.countUnreadByUserId(userId) > 0;
        int count = notificationRepository.deleteAllByUserId(userId);
        log.info("알림 전체 삭제: userId={}, count={}", userId, count);

        if (hadUnread) {
            deviceTokenService.syncBadgeCount(
                    userId, notificationRepository.countUnreadByUserId(userId));
        }
        return count;
    }

    // 참조 정보로 알림 삭제 (친구 요청 등 처리 후 알림 제거용)
    @Transactional(transactionManager = "notificationTransactionManager")
    public int deleteByReference(String referenceType, Long referenceId) {
        // LUT-891: 지울 알림 중 미읽음을 가진 유저 — 지운 뒤 그 유저마다 아이콘 숫자를 다시 맞춘다
        List<String> unreadOwners =
                notificationRepository.findUnreadUserIdsByReference(referenceType, referenceId);
        int count = notificationRepository.deleteByReference(referenceType, referenceId);
        if (count > 0) {
            log.info(
                    "참조 정보로 알림 삭제: referenceType={}, referenceId={}, count={}",
                    referenceType,
                    referenceId,
                    count);
        }
        for (String ownerId : unreadOwners) {
            deviceTokenService.syncBadgeCount(
                    ownerId, notificationRepository.countUnreadByUserId(ownerId));
        }
        return count;
    }

    // 알림 설정 조회
    public NotificationPreferenceResponse getPreferences(String userId) {
        NotificationPreference pref = getOrCreatePreference(userId);
        return NotificationPreferenceResponse.from(pref);
    }

    // 알림 설정 수정
    @Transactional(transactionManager = "notificationTransactionManager")
    public NotificationPreferenceResponse updatePreferences(
            String userId, NotificationPreferenceRequest request) {
        NotificationPreference pref = getOrCreatePreference(userId);

        if (request.getPushEnabled() != null) pref.setPushEnabled(request.getPushEnabled());
        if (request.getFriendNotifications() != null)
            pref.setFriendNotifications(request.getFriendNotifications());
        if (request.getGuildNotifications() != null)
            pref.setGuildNotifications(request.getGuildNotifications());
        if (request.getSocialNotifications() != null)
            pref.setSocialNotifications(request.getSocialNotifications());
        if (request.getSystemNotifications() != null)
            pref.setSystemNotifications(request.getSystemNotifications());
        if (request.getItemPushNotifications() != null)
            pref.setItemPushNotifications(request.getItemPushNotifications());
        if (request.getQuietHoursEnabled() != null)
            pref.setQuietHoursEnabled(request.getQuietHoursEnabled());
        if (request.getQuietHoursStart() != null)
            pref.setQuietHoursStart(request.getQuietHoursStart());
        if (request.getQuietHoursEnd() != null) pref.setQuietHoursEnd(request.getQuietHoursEnd());

        log.info("알림 설정 수정: userId={}", userId);
        return NotificationPreferenceResponse.from(pref);
    }

    // 만료된 알림 정리
    @Transactional(transactionManager = "notificationTransactionManager")
    public int cleanupExpiredNotifications() {
        int count = notificationRepository.deleteExpiredNotifications(LocalDateTime.now());
        if (count > 0) {
            log.info("만료된 알림 삭제: count={}", count);
        }
        return count;
    }

    private NotificationPreference getOrCreatePreference(String userId) {
        return preferenceRepository.findByUserId(userId).orElseGet(() -> createPreference(userId));
    }

    /**
     * 알림 설정 행이 없는 유저의 첫 알림 — 기본 설정 행을 별도 트랜잭션에서 만들고 다시 읽는다. 같은 유저의 알림 두 건이 동시에 여기에 오면 늦은 쪽은 유니크 제약에
     * 걸리는데, 그 예외는 만든 쪽 트랜잭션에서 난 것이라 이 트랜잭션은 그대로다 — 먼저 만든 행을 읽어 이어 간다.
     */
    private NotificationPreference createPreference(String userId) {
        try {
            preferenceCreator.create(userId);
        } catch (DataIntegrityViolationException e) {
            log.debug("알림 설정 행 — 다른 요청이 먼저 만들었다: userId={}", userId);
        }
        return preferenceRepository
                .findByUserId(userId)
                .orElseThrow(
                        () ->
                                new IllegalStateException(
                                        "NotificationPreference not found after creation: userId="
                                                + userId));
    }

    private NotificationResponse createNotificationInternal(
            String userId,
            NotificationType type,
            String title,
            String message,
            String referenceType,
            Long referenceId,
            String actionUrl,
            String iconUrl,
            boolean flush) {
        NotificationPreference pref = getOrCreatePreference(userId);
        if (!pref.isCategoryEnabled(type.getCategory())) {
            log.debug("알림 비활성화됨: userId={}, type={}", userId, type);
            return null;
        }

        Notification saved;
        if (flush) {
            // LUT-539: 중복 방지 타입은 insert 를 REQUIRES_NEW 전용 빈에서 — 제약 위반이 이 트랜잭션의 영속성 컨텍스트를
            // 오염시키지 않는다. 중복 예외는 호출자(sendLocalizedNotification)가 받아 스킵하고, 성공 시 id 로 재조회해
            // managed 엔티티를 얻는다 (내부 트랜잭션 반환 엔티티는 detached 라 markAsPushed 가 flush 되지 않는다).
            Long id =
                    notificationCreator.create(
                            userId,
                            type,
                            title,
                            message,
                            referenceType,
                            referenceId,
                            actionUrl,
                            iconUrl);
            saved =
                    notificationRepository
                            .findById(id)
                            .orElseThrow(
                                    () ->
                                            new IllegalStateException(
                                                    "Notification not found after creation: id="
                                                            + id));
        } else {
            saved =
                    notificationRepository.save(
                            Notification.builder()
                                    .userId(userId)
                                    .notificationType(type)
                                    .title(title)
                                    .message(message)
                                    .referenceType(referenceType)
                                    .referenceId(referenceId)
                                    .actionUrl(actionUrl)
                                    .iconUrl(iconUrl)
                                    .build());
        }
        log.info("알림 생성: userId={}, type={}, title={}", userId, type, title);

        NotificationResponse response = NotificationResponse.from(saved);

        // QA-224: 실시간 채널로 즉시 전달 (커밋 후 발행, 웹 레드닷 즉각 갱신용)
        realtimePublisher.publish(userId, response);

        if (pref.getPushEnabled() && !isInQuietHours(userId, pref)) {
            // LUT-301: 스트림 적재 성공을 푸시 발송으로 마킹 — 저장만 되고 푸시가 안 나간
            // 알림(카테고리 off/방해금지/적재 실패)과의 구분용. FCM 실제 전달 여부는 다루지 않는다.
            // LUT-891: 적재는 커밋 뒤 — 컨슈머가 세는 아이콘 숫자(미읽음 수)에 이 알림이 들어가게
            enqueuePush(
                    saved,
                    buildPushMessage(
                            userId,
                            title,
                            message,
                            type.name(),
                            referenceType,
                            referenceId,
                            actionUrl));
        } else if (pref.getPushEnabled()) {
            log.debug("Quiet Hours 활성화 - 푸시 알림 스킵: userId={}, type={}", userId, type);
        }

        return response;
    }

    // ==================== 편의 메서드 (특수 케이스) ====================

    /**
     * 외부에서 들어온 push 메시지를 사용자 locale로 i18n 재구성 (QA-94). 결과 [title, message] 반환. 사용자 locale 조회 실패 시
     * default locale 사용.
     */
    @Transactional(readOnly = true, transactionManager = "notificationTransactionManager")
    public String[] localizePushText(String userId, NotificationType type, Object... args) {
        Locale userLocale = resolveUserLocale(userId);
        String title = resolveNotificationMessage(type.getDefaultTitle(), userLocale, args);
        String message = resolveNotificationMessage(type.getMessageTemplate(), userLocale, args);
        return new String[] {title, message};
    }

    /**
     * 외부(예: admin-service)에서 Redis Stream으로 들어온 INQUIRY_REPLIED 알림을 in-app DB에 저장한다. 푸시 알림은 이미
     * stream으로 발행되어 별도 Consumer가 FCM 처리하므로 여기서는 push 재발행하지 않는다. 사용자 locale로 i18n 메시지 lookup.
     * (QA-94)
     */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void saveInquiryRepliedInApp(String userId, Long inquiryId, String inquiryTitle) {
        if (userId == null || userId.isBlank()) return;
        NotificationType type = NotificationType.INQUIRY_REPLIED;
        Locale userLocale = resolveUserLocale(userId);
        String title = resolveNotificationMessage(type.getDefaultTitle(), userLocale);
        String message =
                resolveNotificationMessage(
                        type.getMessageTemplate(),
                        userLocale,
                        inquiryTitle != null ? inquiryTitle : "");

        NotificationPreference pref = getOrCreatePreference(userId);
        if (!pref.isCategoryEnabled(type.getCategory())) {
            log.debug("INQUIRY_REPLIED 알림 비활성화: userId={}", userId);
            return;
        }

        Notification notification =
                Notification.builder()
                        .userId(userId)
                        .notificationType(type)
                        .title(title)
                        .message(message)
                        .referenceType(type.getReferenceType())
                        .referenceId(inquiryId)
                        .actionUrl(type.resolveActionUrl(inquiryId))
                        .build();
        Notification saved = notificationRepository.save(notification);
        log.info("INQUIRY_REPLIED in-app 알림 저장: userId={}, inquiryId={}", userId, inquiryId);
        // QA-224: 실시간 채널로 즉시 전달
        realtimePublisher.publish(userId, NotificationResponse.from(saved));
        // push는 stream:app-push로 별도 발행되므로 여기서 재발행 X
    }

    // 콘텐츠 신고 알림 (신고 당한 유저에게)
    @Transactional(transactionManager = "notificationTransactionManager")
    public void notifyContentReported(String userId, String targetTypeDescription) {
        Locale userLocale = resolveUserLocale(userId);
        String title =
                resolveNotificationMessage("notification.content_reported.title", userLocale);
        String message =
                resolveNotificationMessage(
                        "notification.content_reported.message", userLocale, targetTypeDescription);
        createNotification(
                userId, NotificationType.CONTENT_REPORTED, title, message, null, null, "/mypage");
    }

    // 길드 콘텐츠 신고 알림 (길드 마스터에게)
    @Transactional(transactionManager = "notificationTransactionManager")
    public void notifyGuildContentReported(
            String guildMasterId, String targetTypeDescription, Long guildId) {
        Locale userLocale = resolveUserLocale(guildMasterId);
        String title =
                resolveNotificationMessage("notification.content_reported.guild_title", userLocale);
        String message =
                resolveNotificationMessage(
                        "notification.content_reported.guild_message",
                        userLocale,
                        targetTypeDescription);
        createNotification(
                guildMasterId,
                NotificationType.CONTENT_REPORTED,
                title,
                message,
                "GUILD",
                guildId,
                "/guild/" + guildId);
    }

    // ==================== Quiet Hours ====================

    /** 사용자의 현재 시간이 Quiet Hours 범위 내인지 확인. 사용자 타임존 기반으로 판단한다. */
    private boolean isInQuietHours(String userId, NotificationPreference pref) {
        if (!Boolean.TRUE.equals(pref.getQuietHoursEnabled())
                || pref.getQuietHoursStart() == null
                || pref.getQuietHoursEnd() == null) {
            return false;
        }

        try {
            ZoneId userZone = resolveUserZone(userId);
            LocalTime now = LocalTime.now(userZone);
            LocalTime start = LocalTime.parse(pref.getQuietHoursStart());
            LocalTime end = LocalTime.parse(pref.getQuietHoursEnd());

            // 야간 범위 (예: 22:00 ~ 08:00)
            if (start.isAfter(end)) {
                return now.isAfter(start) || now.isBefore(end);
            }
            // 주간 범위 (예: 13:00 ~ 15:00)
            return now.isAfter(start) && now.isBefore(end);
        } catch (Exception e) {
            log.warn("Quiet Hours 확인 실패: userId={}, error={}", userId, e.getMessage());
            return false;
        }
    }

    private ZoneId resolveUserZone(String userId) {
        try {
            String timezone =
                    userRepository
                            .findById(userId)
                            .map(Users::getPreferredTimezone)
                            .orElse("Asia/Seoul");
            return ZoneId.of(timezone);
        } catch (Exception e) {
            return ZoneId.of("Asia/Seoul");
        }
    }

    // ==================== i18n 헬퍼 ====================

    /**
     * LUT-941: 받는 사람의 알림 언어({@code preferred_locale}, 없거나 실패하면 영어) — 리스너가 끼워 넣을 글을 알림 트랜잭션 밖에서 미리
     * 번역할 때 쓴다(문장 현지화와 같은 값).
     */
    public Locale recipientLocale(String userId) {
        return resolveUserLocale(userId);
    }

    private Locale resolveUserLocale(String userId) {
        try {
            String locale =
                    userRepository.findById(userId).map(Users::getPreferredLocale).orElse("en");
            return Locale.forLanguageTag(locale);
        } catch (Exception e) {
            return Locale.ENGLISH;
        }
    }

    private String resolveUserNickname(String userId) {
        try {
            return userRepository.findById(userId).map(Users::getNickname).orElse("");
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * LUT-516: 장착 아이템 개별 푸시 발송. 제목=아이템명, 본문=어드민 메시지(수신자 locale 선택, {nickname} 치환). 본문은 메시지 키가 아닌 DB
     * 원문이라 createNotification 에 명시 전달한다 — 기존 파이프라인(ITEM_PUSH 카테고리 토글·방해금지·현지화 저장·FCM)을 그대로 탄다. 카테고리
     * off 면 createNotification 이 null 을 반환한다.
     */
    @Transactional(transactionManager = "notificationTransactionManager")
    public void sendEquippedItemPush(EquippedItemPushDueEvent event) {
        String tag = resolveUserLocale(event.userId()).toLanguageTag();
        String title =
                LocaleUtils.getLocalizedText(
                        event.itemName(),
                        event.itemNameEn(),
                        event.itemNameAr(),
                        event.itemNameJa(),
                        event.itemNameZh(),
                        tag);
        String body =
                LocaleUtils.getLocalizedText(
                        event.message(),
                        event.messageEn(),
                        event.messageAr(),
                        event.messageJa(),
                        event.messageZh(),
                        tag);
        if (body != null && body.contains("{nickname}")) {
            body = body.replace("{nickname}", resolveUserNickname(event.userId()));
        }
        if (body != null && body.length() > 500) {
            body = body.substring(0, 500);
        }
        createNotification(
                event.userId(),
                NotificationType.EQUIPPED_ITEM_PUSH,
                title,
                body,
                "ITEM",
                event.shopItemId(),
                event.actionUrl());
    }

    private String resolveNotificationMessage(String key, Locale locale, Object... args) {
        if (key == null) return null;
        // 메시지 키가 아닌 경우 (GUILD_CHAT의 "{0}", "{1}: {2}" 등) 그대로 포맷
        if (!key.startsWith("notification.")) {
            if (key.contains("{")) {
                return MessageFormat.format(key, args);
            }
            return key;
        }
        String template = messageSource.getMessage(key, null, key, locale);
        if (template != null && template.contains("{") && args.length > 0) {
            return MessageFormat.format(template, args);
        }
        return template != null ? template : key;
    }
}
