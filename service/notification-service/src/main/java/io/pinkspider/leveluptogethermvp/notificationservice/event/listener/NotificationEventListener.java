package io.pinkspider.leveluptogethermvp.notificationservice.event.listener;

import static io.pinkspider.global.config.AsyncConfig.EVENT_EXECUTOR;

import io.pinkspider.global.avatar.event.AvatarLevelRewardGrantedEvent;
import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.global.event.AchievementCompletedEvent;
import io.pinkspider.global.event.AvatarPartGrantedEvent;
import io.pinkspider.global.event.AvatarPartPurchasedEvent;
import io.pinkspider.global.event.ContentReportedEvent;
import io.pinkspider.global.event.EquippedItemPushDueEvent;
import io.pinkspider.global.event.FeedCommentEvent;
import io.pinkspider.global.event.FeedCommentLikedEvent;
import io.pinkspider.global.event.FeedCommentReplyEvent;
import io.pinkspider.global.event.FriendRequestAcceptedEvent;
import io.pinkspider.global.event.FriendRequestEvent;
import io.pinkspider.global.event.FriendRequestProcessedEvent;
import io.pinkspider.global.event.FriendRequestRejectedEvent;
import io.pinkspider.global.event.GuildBulletinCreatedEvent;
import io.pinkspider.global.event.GuildChatMessageEvent;
import io.pinkspider.global.event.GuildCreationEligibleEvent;
import io.pinkspider.global.event.GuildDirectMessageEvent;
import io.pinkspider.global.event.GuildInvitationEvent;
import io.pinkspider.global.event.GuildJoinApprovedEvent;
import io.pinkspider.global.event.GuildJoinRejectedEvent;
import io.pinkspider.global.event.GuildJoinRequestedEvent;
import io.pinkspider.global.event.GuildMasterChangeNoticeEvent;
import io.pinkspider.global.event.GuildMasterSucceededEvent;
import io.pinkspider.global.event.GuildMissionArrivedEvent;
import io.pinkspider.global.event.ItemGrantedByAdminEvent;
import io.pinkspider.global.event.LevelRewardItemGrantedEvent;
import io.pinkspider.global.event.MissionAutoEndMilestone;
import io.pinkspider.global.event.MissionAutoEndWarningEvent;
import io.pinkspider.global.event.MissionAutoEndedEvent;
import io.pinkspider.global.event.MissionCommentEvent;
import io.pinkspider.global.event.MissionReminderEvent;
import io.pinkspider.global.event.PracticeShieldUsedEvent;
import io.pinkspider.global.event.SeasonRewardItemGrantedEvent;
import io.pinkspider.global.event.ShopGiftReceivedEvent;
import io.pinkspider.global.event.ShopGiftRevokedEvent;
import io.pinkspider.global.event.ShopItemPurchasedEvent;
import io.pinkspider.global.event.SubscriptionStipendGrantedEvent;
import io.pinkspider.global.event.TitleAcquiredEvent;
import io.pinkspider.global.event.TowerFloorUnlockedEvent;
import io.pinkspider.global.event.UserLevelUpEvent;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.translation.LocaleUtils;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationTextTranslator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 알림 관련 이벤트 리스너 트랜잭션 커밋 후 비동기로 알림을 생성합니다. */
@Component
@Slf4j
@RequiredArgsConstructor
public class NotificationEventListener {

    /** LUT-590: 본문 없이 사진만 보낸 채팅·DM 의 푸시 미리보기 문구 키 */
    static final String PHOTO_PREVIEW_KEY = "notification.preview.photo";

    private final NotificationService notificationService;
    private final MessageSource messageSource;
    private final GuildQueryFacade guildQueryFacadeService;
    private final io.pinkspider.global.facade.UserQueryFacade userQueryFacadeService;
    private final NotificationTextTranslator textTranslator;

    // ==================== 헬퍼 메서드 ====================

    /**
     * LUT-367: 차단 관계 상호작용 알림 스킵 — 어느 한쪽이라도 상대를 차단했으면 보내지 않는다. 차단 조회 실패가 알림 전체를 막지 않도록 예외는 미차단으로
     * 처리한다.
     */
    private boolean isBlockedInteraction(String recipientId, String actorId) {
        if (recipientId == null || actorId == null) {
            return false;
        }
        try {
            return userQueryFacadeService.isBlockedBetween(recipientId, actorId);
        } catch (Exception e) {
            return false;
        }
    }

    private void safeHandle(String eventName, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            log.error("{} 알림 생성 실패: error={}", eventName, e.getMessage(), e);
        }
    }

    private void safeHandleMultiple(
            String eventName, List<String> memberIds, String excludeId, Consumer<String> action) {
        try {
            for (String memberId : memberIds) {
                if (excludeId != null && memberId.equals(excludeId)) continue;
                try {
                    action.accept(memberId);
                } catch (Exception e) {
                    log.warn("{} 알림 실패: memberId={}", eventName, memberId);
                }
            }
        } catch (Exception e) {
            log.error("{} 알림 처리 실패: error={}", eventName, e.getMessage(), e);
        }
    }

    // ==================== 칭호/업적 ====================

    /**
     * 칭호 이름은 어드민에 등록된 언어별 이름 중 받는 사람 언어의 것을 넣는다(새로 번역하지 않는다). 그 언어 이름이 비어 있으면 대표 이름(한국어). 알림 목록에
     * 저장되는 문장과 푸시가 같은 값을 쓴다.
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleTitleAcquired(TitleAcquiredEvent event) {
        safeHandle(
                "칭호 획득",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.TITLE_ACQUIRED,
                                event.titleId(),
                                "rarity:" + event.rarity(),
                                locale ->
                                        new Object[] {
                                            localizedItemName(
                                                    event.titleName(),
                                                    event.titleNameEn(),
                                                    event.titleNameAr(),
                                                    event.titleNameJa(),
                                                    event.titleNameZh(),
                                                    locale)
                                        }));
    }

    /** 업적 이름도 칭호와 같은 규칙 — 어드민에 등록된 받는 사람 언어의 이름, 비어 있으면 대표 이름(한국어). */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleAchievementCompleted(AchievementCompletedEvent event) {
        safeHandle(
                "업적 달성",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.ACHIEVEMENT_COMPLETED,
                                event.achievementId(),
                                null,
                                locale ->
                                        new Object[] {
                                            localizedItemName(
                                                    event.achievementName(),
                                                    event.achievementNameEn(),
                                                    event.achievementNameAr(),
                                                    event.achievementNameJa(),
                                                    event.achievementNameZh(),
                                                    locale)
                                        }));
    }

    // ==================== 아이템 획득 (LUT-410) ====================

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleShopItemPurchased(ShopItemPurchasedEvent event) {
        safeHandle(
                "아이템 구매",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.ITEM_PURCHASED,
                                event.shopItemId(),
                                null,
                                locale ->
                                        new Object[] {
                                            localizedItemName(
                                                    event.itemName(),
                                                    event.itemNameEn(),
                                                    event.itemNameAr(),
                                                    event.itemNameJa(),
                                                    event.itemNameZh(),
                                                    locale)
                                        }));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleSeasonRewardItemGranted(SeasonRewardItemGrantedEvent event) {
        safeHandle(
                "시즌 보상 아이템",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.SEASON_REWARD_ITEM,
                                event.shopItemId(),
                                null,
                                locale ->
                                        new Object[] {
                                            localizedItemName(
                                                    event.itemName(),
                                                    event.itemNameEn(),
                                                    event.itemNameAr(),
                                                    event.itemNameJa(),
                                                    event.itemNameZh(),
                                                    locale)
                                        }));
    }

    /** LUT-472: 관리자 수동 지급 — 구매/시즌 보상과 동일한 현지화 아이템명 알림 */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleItemGrantedByAdmin(ItemGrantedByAdminEvent event) {
        safeHandle(
                "관리자 아이템 지급",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.ITEM_GRANTED,
                                event.shopItemId(),
                                null,
                                locale ->
                                        new Object[] {
                                            localizedItemName(
                                                    event.itemName(),
                                                    event.itemNameEn(),
                                                    event.itemNameAr(),
                                                    event.itemNameJa(),
                                                    event.itemNameZh(),
                                                    locale)
                                        }));
    }

    /** LUT-593: 레벨 5 도달 보상(성장의 새싹) — 관리자 지급과 같은 ITEM_GRANTED 알림(딥링크 인벤토리) */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleLevelRewardItemGranted(LevelRewardItemGrantedEvent event) {
        safeHandle(
                "레벨 보상 아이템",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.ITEM_GRANTED,
                                event.shopItemId(),
                                null,
                                locale ->
                                        new Object[] {
                                            localizedItemName(
                                                    event.itemName(),
                                                    event.itemNameEn(),
                                                    event.itemNameAr(),
                                                    event.itemNameJa(),
                                                    event.itemNameZh(),
                                                    locale)
                                        }));
    }

    /**
     * LUT-887: 선물 도착 — 받는 사람에게. referenceId = 선물 ID(선물 한 건에 알림 한 건). 문구 인자 {0} 보낸 사람 닉네임 · {1}
     * 아이템명(수신자 locale) · {2} 한 줄 메시지 꼬리(없으면 빈 문자열).
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleShopGiftReceived(ShopGiftReceivedEvent event) {
        safeHandle(
                "선물 도착",
                () -> {
                    // LUT-941: 선물 메시지를 받는 사람 언어로 (알림 트랜잭션 밖에서 미리, 채팅 번역 스위치를 따른다)
                    String message =
                            textTranslator.translateMessage(
                                    ContentType.GIFT_MESSAGE,
                                    event.giftId(),
                                    event.message(),
                                    notificationService.recipientLocale(event.userId()));
                    notificationService.sendLocalizedNotification(
                            event.userId(),
                            NotificationType.GIFT_RECEIVED,
                            event.giftId(),
                            null,
                            locale ->
                                    new Object[] {
                                        nullToEmpty(event.senderNickname()),
                                        nullToEmpty(
                                                localizedItemName(
                                                        event.itemName(),
                                                        event.itemNameEn(),
                                                        event.itemNameAr(),
                                                        event.itemNameJa(),
                                                        event.itemNameZh(),
                                                        locale)),
                                        giftMessageTail(message)
                                    });
                });
    }

    /** LUT-887: 선물 회수(원 결제 환불) — 받는 사람에게. referenceId = 선물 ID. 문구 인자 {0} 아이템명(수신자 locale) */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleShopGiftRevoked(ShopGiftRevokedEvent event) {
        safeHandle(
                "선물 회수",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.GIFT_REVOKED,
                                event.giftId(),
                                null,
                                locale ->
                                        new Object[] {
                                            nullToEmpty(
                                                    localizedItemName(
                                                            event.itemName(),
                                                            event.itemNameEn(),
                                                            event.itemNameAr(),
                                                            event.itemNameJa(),
                                                            event.itemNameZh(),
                                                            locale))
                                        }));
    }

    /** 문구 인자가 null 이면 "null" 이 찍히므로 빈 문자열로 (아이템이 그사이 지워졌을 때 등) */
    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** 선물 메시지를 알림 문장 끝에 붙일 꼬리로 — 없으면 빈 문자열, 있으면 앞 공백 + 큰따옴표로 감싼다(언어와 무관) */
    /**
     * LUT-941: 번역한 DM 본문을 미리보기 길이(30자 + "...")로 자른다 — 이벤트의 {@code getPreviewContent} 와 같은 규칙. 번역하지
     * 않았으면(원문 그대로) 이벤트의 미리보기를 쓴다.
     */
    static String previewOf(String translated, String originalPreview) {
        if (translated == null || translated.isBlank()) {
            return originalPreview;
        }
        return translated.length() > 30 ? translated.substring(0, 30) + "..." : translated;
    }

    static String giftMessageTail(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }
        return " \u201C" + message.trim() + "\u201D";
    }

    /** LUT-516: 장착 아이템 개별 푸시 — 스케줄러가 유저별 발행, 제목=아이템명/본문=어드민 메시지({nickname} 치환) */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleEquippedItemPushDue(EquippedItemPushDueEvent event) {
        safeHandle("장착 아이템 푸시", () -> notificationService.sendEquippedItemPush(event));
    }

    /** 수신자 locale 에 맞는 이름(아이템·칭호·업적·층) 선택 — 미등록 언어는 기본값(ko) 폴백 */
    // ==================== 아바타 아이템 ====================

    /**
     * 아바타 상점 구매 — 산 사람에게. 이름은 받는 사람 언어의 등록된 이름(없으면 대표 이름)이고, 누르면 받는 사람 프로필의 '내 아바타' 탭으로 간다(문구 인자
     * {1} = 받는 사람 유저 ID 는 이동 링크에만 쓰인다). referenceId = 구매 기록 ID.
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleAvatarPartPurchased(AvatarPartPurchasedEvent event) {
        safeHandle(
                "아바타 아이템 구매",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.AVATAR_PART_PURCHASED,
                                event.purchaseId(),
                                null,
                                locale ->
                                        new Object[] {
                                            localizedItemName(
                                                    event.itemName(),
                                                    event.itemNameEn(),
                                                    event.itemNameAr(),
                                                    event.itemNameJa(),
                                                    event.itemNameZh(),
                                                    locale),
                                            event.userId()
                                        }));
    }

    /**
     * 아바타 부위 하나를 사지 않고 받음(운영 지급 등) — 받은 사람에게. referenceId = 부위 ID(유저는 같은 부위를 한 번만 받는다). 커밋 뒤 콜백 안에서
     * 지급하는 경로가 내도 받도록 fallbackExecution 을 켠다(끄면 활성 트랜잭션이 없을 때 이벤트가 조용히 버려진다).
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleAvatarPartGranted(AvatarPartGrantedEvent event) {
        safeHandle(
                "아바타 아이템 획득",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.AVATAR_PART_GRANTED,
                                event.partId(),
                                null,
                                locale ->
                                        avatarGrantedArgs(
                                                localizedItemName(
                                                        event.itemName(),
                                                        event.itemNameEn(),
                                                        event.itemNameAr(),
                                                        event.itemNameJa(),
                                                        event.itemNameZh(),
                                                        locale),
                                                event.userId(),
                                                0)));
    }

    /**
     * 레벨 달성 보상으로 아바타 부위를 받음 — <b>한 번의 레벨업에 알림 한 건</b>. 여러 부위를 함께 받았으면 대표 부위의 이름과 나머지 개수로 한 문장을
     * 만든다("'초록 후드' 외 2개 …"). 알림 종류는 부위 하나를 받았을 때와 같은 AVATAR_PART_GRANTED 이고 referenceId 는 대표 부위의 ID
     * 다 (유저는 같은 부위를 한 번만 받으므로 같은 지급이 두 건이 되지 않는다).
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleAvatarLevelRewardGranted(AvatarLevelRewardGrantedEvent event) {
        safeHandle(
                "아바타 레벨 보상",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.AVATAR_PART_GRANTED,
                                event.partId(),
                                null,
                                locale ->
                                        avatarGrantedArgs(
                                                localizedItemName(
                                                        event.itemName(),
                                                        event.itemNameEn(),
                                                        event.itemNameAr(),
                                                        event.itemNameJa(),
                                                        event.itemNameZh(),
                                                        locale),
                                                event.userId(),
                                                event.otherCount())));
    }

    /**
     * AVATAR_PART_GRANTED 문구의 인자 — {0} 부위 이름(받는 사람 언어) · {1} 받는 사람 유저 ID(이동 링크에만 쓴다) · {2} 함께 받은 다른
     * 부위 수(문구가 "외 N개"를 붙일지 고르는 숫자) · {3} 같은 수의 글자(문장에 찍는 값 — 숫자로 넘기면 언어에 따라 다른 숫자 글자로 바뀐다). <b>네 개를
     * 늘 모두 넘긴다</b> — 문구가 {2}·{3} 을 쓰므로 빠지면 "{2}" 가 그대로 찍힌다.
     */
    private static Object[] avatarGrantedArgs(String itemName, String userId, int otherCount) {
        return new Object[] {itemName, userId, otherCount, String.valueOf(otherCount)};
    }

    private String localizedItemName(
            String name,
            String nameEn,
            String nameAr,
            String nameJa,
            String nameZh,
            Locale locale) {
        return LocaleUtils.getLocalizedText(
                name, nameEn, nameAr, nameJa, nameZh, locale.toLanguageTag());
    }

    // ==================== 구독 (LUT-489) ====================

    /**
     * 데일리 스티펜드 지급 알림 — referenceId=지급일 epochDay 라 스케줄러 재실행·이벤트 재발행에도 하루 1회만 저장/발송된다
     * (SUBSCRIPTION_STIPEND dedup).
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleSubscriptionStipendGranted(SubscriptionStipendGrantedEvent event) {
        safeHandle(
                "구독 스티펜드",
                () ->
                        notificationService.sendNotification(
                                event.userId(),
                                NotificationType.SUBSCRIPTION_STIPEND,
                                event.stipendEpochDay(),
                                null,
                                event.amount()));
    }

    /**
     * LUT-924: 연속 실천 방어권 사용 알림 — 방어된 다음 날 아침(유저 로컬)에 방어권 배치가 발행한다. referenceId = 방어된 날의 epochDay 라
     * 같은 날은 한 번만 저장·발송된다(PRACTICE_SHIELD_USED dedup). 문구 인자 {0} 이번 달 남은 방어권 수.
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePracticeShieldUsed(PracticeShieldUsedEvent event) {
        safeHandle(
                "방어권 사용",
                () ->
                        notificationService.sendNotification(
                                event.userId(),
                                NotificationType.PRACTICE_SHIELD_USED,
                                event.shieldEpochDay(),
                                null,
                                event.shieldsRemaining()));
    }

    // ==================== 레벨 ====================

    /**
     * 레벨업 알림 (LUT-301). referenceId=도달 레벨 — 동일 레벨 재발행에 대한 dedup 키. 여러 레벨을 한 번에 오르면 최종 레벨 하나로 발행된다
     * (UserExperienceService).
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleUserLevelUp(UserLevelUpEvent event) {
        safeHandle(
                "레벨업",
                () ->
                        notificationService.sendNotification(
                                event.userId(),
                                NotificationType.LEVEL_UP,
                                (long) event.newLevel(),
                                null,
                                event.newLevel()));
    }

    // ==================== 친구 ====================

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleFriendRequest(FriendRequestEvent event) {
        safeHandle(
                "친구 요청",
                () ->
                        notificationService.sendNotification(
                                event.targetUserId(),
                                NotificationType.FRIEND_REQUEST,
                                event.friendshipId(),
                                null,
                                event.requesterNickname()));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleFriendRequestAccepted(FriendRequestAcceptedEvent event) {
        safeHandle(
                "친구 수락",
                () ->
                        notificationService.sendNotification(
                                event.requesterId(),
                                NotificationType.FRIEND_ACCEPTED,
                                event.friendshipId(),
                                null,
                                event.accepterNickname()));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleFriendRequestRejected(FriendRequestRejectedEvent event) {
        safeHandle(
                "친구 거절",
                () ->
                        notificationService.sendNotification(
                                event.requesterId(),
                                NotificationType.FRIEND_REJECTED,
                                event.friendshipId(),
                                null,
                                event.rejecterNickname()));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleFriendRequestProcessed(FriendRequestProcessedEvent event) {
        safeHandle(
                "친구 요청 알림 삭제",
                () ->
                        notificationService.deleteByReference(
                                "FRIEND_REQUEST", event.friendshipId()));
    }

    // ==================== 길드 ====================

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildMissionArrived(GuildMissionArrivedEvent event) {
        safeHandleMultiple(
                "길드 미션",
                event.memberIds(),
                null,
                memberId ->
                        notificationService.sendNotification(
                                memberId,
                                NotificationType.GUILD_MISSION_ARRIVED,
                                event.missionId(),
                                null,
                                event.missionTitle()));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildBulletinCreated(GuildBulletinCreatedEvent event) {
        safeHandleMultiple(
                "길드 공지사항",
                event.memberIds(),
                null,
                memberId ->
                        notificationService.sendNotification(
                                memberId,
                                NotificationType.GUILD_BULLETIN,
                                event.postId(),
                                null,
                                event.guildName(),
                                // LUT-941: 게시글 제목을 받는 사람 언어로 (같은 언어끼리는 캐시를 함께 쓴다)
                                textTranslator.translateTitle(
                                        ContentType.GUILD_POST,
                                        event.postId(),
                                        event.postTitle(),
                                        notificationService.recipientLocale(memberId)),
                                event.guildId().toString()));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildChatMessage(GuildChatMessageEvent event) {
        safeHandleMultiple(
                "길드 채팅",
                event.memberIds(),
                event.userId(),
                memberId -> {
                    // LUT-373: 차단 관계면 단체 채팅 알림/푸시도 스킵
                    if (isBlockedInteraction(memberId, event.userId())) return;
                    String preview = event.getPreviewContent();
                    if (preview.isBlank()) {
                        // LUT-590: 사진만 보낸 메시지 — 빈 본문 대신 수신자 언어의 "사진을 보냈습니다"
                        notificationService.sendLocalizedNotification(
                                memberId,
                                NotificationType.GUILD_CHAT,
                                event.messageId(),
                                null,
                                locale ->
                                        new Object[] {
                                            event.guildName(),
                                            event.senderNickname(),
                                            photoPreview(locale),
                                            event.guildId().toString()
                                        });
                        return;
                    }
                    notificationService.sendNotification(
                            memberId,
                            NotificationType.GUILD_CHAT,
                            event.messageId(),
                            null,
                            event.guildName(),
                            event.senderNickname(),
                            preview,
                            event.guildId().toString());
                });
    }

    /**
     * 길드 1:1 DM 알림 (LUT-224). 기존에는 DM이 FCM 푸시만 직접 발송해 알림 레코드가 없었고, 종 레드닷·알림 목록·클릭 이동이 모두 누락되었다.
     * sendNotification 경로로 통일해 레코드 생성 + 실시간 채널 + 푸시를 일괄 처리한다.
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildDirectMessage(GuildDirectMessageEvent event) {
        safeHandle(
                "길드 DM",
                () -> {
                    // LUT-383: 차단 관계 DM 알림 스킵 — 전송단 shadow drop과 이중 방어
                    // (배포 어긋남·이벤트 재발행 등으로 이벤트가 새어 들어와도 여기서 걸러진다)
                    if (isBlockedInteraction(event.recipientId(), event.userId())) {
                        return;
                    }
                    String preview = event.getPreviewContent();
                    if (preview.isBlank()) {
                        // LUT-590: 사진만 보낸 DM — 빈 본문 대신 수신자 언어의 "사진을 보냈습니다"
                        notificationService.sendLocalizedNotification(
                                event.recipientId(),
                                NotificationType.GUILD_DM,
                                event.messageId(),
                                null,
                                locale ->
                                        new Object[] {
                                            event.senderNickname(),
                                            photoPreview(locale),
                                            event.guildId().toString(),
                                            event.userId()
                                        });
                        return;
                    }
                    // LUT-941: DM 본문을 받는 사람 언어로 번역한 뒤 미리보기 길이로 자른다(채팅 번역 스위치를 따른다 — 꺼져 있으면 원문)
                    String translated =
                            textTranslator.translateMessage(
                                    ContentType.DM,
                                    event.messageId(),
                                    event.messageContent(),
                                    notificationService.recipientLocale(event.recipientId()));
                    notificationService.sendNotification(
                            event.recipientId(),
                            NotificationType.GUILD_DM,
                            event.messageId(),
                            null,
                            event.senderNickname(),
                            previewOf(translated, preview),
                            event.guildId().toString(),
                            event.userId());
                });
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildCreationEligible(GuildCreationEligibleEvent event) {
        safeHandle(
                "길드 창설 가능",
                () ->
                        // LUT-626: 문구의 레벨은 템플릿 리터럴(옛 요구 레벨 20)이 아니라 실제 도달 레벨 {0}
                        notificationService.sendNotification(
                                event.userId(),
                                NotificationType.GUILD_CREATION_ELIGIBLE,
                                null,
                                null,
                                event.level()));
    }

    // ==================== 레벨업 탑 (LUT-634) ====================

    /**
     * 층 해제 — towerservice 가 레벨업 커밋 뒤 콜백에서 재발행하므로 {@code fallbackExecution} 필수(LUT-653).
     * referenceId=층 번호(유저당 층마다 1건), 장소명은 DB 4 locale 컬럼이라 수신자 locale 로 고른다. 인자: {0} 층 번호 · {1} 장소명
     * · {2} 도달 레벨
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleTowerFloorUnlocked(TowerFloorUnlockedEvent event) {
        safeHandle(
                "탑 층 해제",
                () ->
                        notificationService.sendLocalizedNotification(
                                event.userId(),
                                NotificationType.TOWER_FLOOR_UNLOCKED,
                                (long) event.floorNumber(),
                                null,
                                locale ->
                                        new Object[] {
                                            String.valueOf(event.floorNumber()),
                                            localizedItemName(
                                                    event.floorName(),
                                                    event.floorNameEn(),
                                                    event.floorNameAr(),
                                                    event.floorNameJa(),
                                                    event.floorNameZh(),
                                                    locale),
                                            String.valueOf(event.level())
                                        }));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildInvitation(GuildInvitationEvent event) {
        if (isBlockedInteraction(event.inviteeId(), event.userId())) return;
        safeHandle(
                "길드 초대",
                () ->
                        notificationService.sendNotification(
                                event.inviteeId(),
                                NotificationType.GUILD_INVITE,
                                event.invitationId(),
                                null,
                                event.inviterNickname(),
                                // LUT-941: 길드 이름을 받는 사람 언어로 (화면의 길드 이름 번역과 같은 캐시)
                                textTranslator.translateTitle(
                                        ContentType.GUILD,
                                        event.guildId(),
                                        event.guildName(),
                                        notificationService.recipientLocale(event.inviteeId()))));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildJoinRequested(GuildJoinRequestedEvent event) {
        safeHandleMultiple(
                "길드 가입 신청",
                event.officerIds(),
                null,
                officerId ->
                        notificationService.sendNotification(
                                officerId,
                                NotificationType.GUILD_JOIN_REQUEST,
                                event.guildId(),
                                null,
                                event.requesterNickname()));
    }

    /** 길드 가입 승인 알림 (LUT-300). 신청자에게 발송, actionUrl은 가입된 길드 홈. */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildJoinApproved(GuildJoinApprovedEvent event) {
        safeHandle(
                "길드 가입 승인",
                () ->
                        notificationService.sendNotification(
                                event.requesterId(),
                                NotificationType.GUILD_JOIN_APPROVED,
                                event.guildId(),
                                null,
                                event.guildName()));
    }

    /** 길드 가입 거절 알림 (LUT-300). 신청자에게 발송, actionUrl은 길드 목록. */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildJoinRejected(GuildJoinRejectedEvent event) {
        safeHandle(
                "길드 가입 거절",
                () ->
                        notificationService.sendNotification(
                                event.requesterId(),
                                NotificationType.GUILD_JOIN_REJECTED,
                                event.guildId(),
                                null,
                                event.guildName()));
    }

    /**
     * LUT-969: 길드 마스터 자동 승계 예고 — 오래 출석하지 않은 마스터에게. 받는 사람이 그 길드의 마스터라 길드 이름은 번역하지 않는다(화면도 내가 마스터인
     * 길드는 원문).
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildMasterChangeNotice(GuildMasterChangeNoticeEvent event) {
        safeHandle(
                "길드 마스터 승계 예고",
                () ->
                        notificationService.sendNotification(
                                event.masterId(),
                                NotificationType.GUILD_MASTER_CHANGE_NOTICE,
                                event.guildId(),
                                null,
                                event.guildName(),
                                String.valueOf(event.daysUntilChange())));
    }

    /**
     * LUT-969: 길드 마스터가 자동 승계로 바뀜 — 새 마스터에게 한 건, 나머지 길드원에게 한 건씩. 길드 이름은 받는 사람 언어로 바꾼다(화면의 길드 이름 번역과
     * 같은 캐시). 새 마스터 닉네임을 못 읽었으면 길드원 알림은 보내지 않는다(이름 없는 문장을 내보내지 않는다).
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleGuildMasterSucceeded(GuildMasterSucceededEvent event) {
        safeHandle(
                "길드 새 마스터",
                () ->
                        notificationService.sendNotification(
                                event.newMasterId(),
                                NotificationType.GUILD_MASTER_ASSIGNED,
                                event.guildId(),
                                null,
                                translatedGuildName(event, event.newMasterId())));

        String nickname = event.newMasterNickname();
        if (nickname == null || nickname.isBlank() || event.memberIds() == null) {
            return;
        }
        safeHandleMultiple(
                "길드 마스터 변경",
                event.memberIds(),
                event.newMasterId(),
                memberId ->
                        notificationService.sendNotification(
                                memberId,
                                NotificationType.GUILD_MASTER_CHANGED,
                                event.guildId(),
                                null,
                                nickname,
                                translatedGuildName(event, memberId)));
    }

    private String translatedGuildName(GuildMasterSucceededEvent event, String recipientId) {
        return textTranslator.translateTitle(
                ContentType.GUILD,
                event.guildId(),
                event.guildName(),
                notificationService.recipientLocale(recipientId));
    }

    // ==================== 소셜 (댓글) ====================

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleFeedComment(FeedCommentEvent event) {
        if (event.userId().equals(event.feedOwnerId())) return;
        if (isBlockedInteraction(event.feedOwnerId(), event.userId())) return;
        safeHandle(
                "피드 댓글",
                () ->
                        notificationService.sendNotification(
                                event.feedOwnerId(),
                                NotificationType.COMMENT_ON_MY_FEED,
                                event.feedId(),
                                null,
                                event.commenterNickname()));
    }

    /**
     * 피드 댓글 대댓글 알림 (QA-73). 발행 측에서 자기 자신은 이미 제외했지만 방어적으로 한 번 더 필터링. 부모 작성자 + 같은 부모에 대댓글 단 다른 유저들
     * 모두에게 알림.
     */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleFeedCommentReply(FeedCommentReplyEvent event) {
        // 부모 작성자 알림
        if (event.parentCommentAuthorId() != null
                && !event.parentCommentAuthorId().equals(event.userId())
                && !isBlockedInteraction(event.parentCommentAuthorId(), event.userId())) {
            safeHandle(
                    "피드 대댓글(부모작성자)",
                    () ->
                            notificationService.sendNotification(
                                    event.parentCommentAuthorId(),
                                    NotificationType.COMMENT_REPLY,
                                    event.feedId(),
                                    null,
                                    event.replierNickname()));
        }
        // 같은 부모에 대댓글 단 다른 유저들 (replier/부모작성자 제외, 중복 제거)
        if (event.threadParticipants() != null && !event.threadParticipants().isEmpty()) {
            safeHandleMultiple(
                    "피드 대댓글(스레드참여자)",
                    event.threadParticipants(),
                    event.userId(),
                    participantId -> {
                        if (isBlockedInteraction(participantId, event.userId())) return;
                        notificationService.sendNotification(
                                participantId,
                                NotificationType.COMMENT_REPLY,
                                event.feedId(),
                                null,
                                event.replierNickname());
                    });
        }
    }

    /** 피드 댓글 좋아요 알림 (QA-73). 자기 자신 댓글 좋아요는 발행 측에서 제외됨. */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleFeedCommentLiked(FeedCommentLikedEvent event) {
        if (event.userId().equals(event.commentAuthorId())) return;
        if (isBlockedInteraction(event.commentAuthorId(), event.userId())) return;
        safeHandle(
                "피드 댓글 좋아요",
                () ->
                        notificationService.sendNotification(
                                event.commentAuthorId(),
                                NotificationType.COMMENT_LIKED,
                                event.feedId(),
                                null,
                                event.likerNickname()));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleMissionAutoEndWarning(MissionAutoEndWarningEvent event) {
        MissionAutoEndMilestone milestone =
                event.milestone() != null ? event.milestone() : MissionAutoEndMilestone.FINAL;
        NotificationType type =
                switch (milestone) {
                    case FIRST -> NotificationType.MISSION_AUTO_END_WARNING_FIRST;
                    case FINAL -> NotificationType.MISSION_AUTO_END_WARNING_FINAL;
                };
        safeHandle(
                "미션 자동종료 임박(" + milestone + ")",
                () ->
                        notificationService.sendNotification(
                                event.userId(),
                                type,
                                event.missionId(),
                                null,
                                event.missionTitle()));
    }

    /** LUT-510: 미션북 미션이 목표시간 초과로 자동 종료됐을 때 (스케줄러 자동 종료 경로에서만 발행) */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleMissionAutoEnded(MissionAutoEndedEvent event) {
        safeHandle(
                "미션 자동 종료",
                () ->
                        notificationService.sendNotification(
                                event.userId(),
                                NotificationType.MISSION_AUTO_ENDED,
                                event.missionId(),
                                null,
                                event.missionTitle()));
    }

    /** LUT-282: 미션 푸시 리마인더 — 유저가 설정한 요일·시각에 MissionReminderScheduler 가 발행 */
    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleMissionReminder(MissionReminderEvent event) {
        safeHandle(
                "미션 리마인더",
                () ->
                        notificationService.sendNotification(
                                event.userId(),
                                NotificationType.MISSION_REMINDER,
                                event.missionId(),
                                null,
                                event.missionTitle()));
    }

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleMissionComment(MissionCommentEvent event) {
        safeHandle(
                "미션 댓글",
                () ->
                        notificationService.sendNotification(
                                event.missionCreatorId(),
                                NotificationType.COMMENT_ON_MY_MISSION,
                                event.missionId(),
                                null,
                                event.commenterNickname(),
                                // LUT-941: 미션 이름을 받는 사람 언어로 (보통 내가 만든 미션이라 같은 언어면 그대로)
                                textTranslator.translateTitle(
                                        ContentType.MISSION,
                                        event.missionId(),
                                        event.missionTitle(),
                                        notificationService.recipientLocale(
                                                event.missionCreatorId()))));
    }

    // ==================== 신고 ====================

    @Async(EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleContentReported(ContentReportedEvent event) {
        try {
            String targetUserId = event.targetUserId();
            String targetTypeDescription = event.targetTypeDescription();

            if (targetUserId != null && !targetUserId.isBlank()) {
                try {
                    notificationService.notifyContentReported(targetUserId, targetTypeDescription);
                } catch (Exception e) {
                    log.warn(
                            "신고 대상 유저 알림 생성 실패: targetUserId={}, error={}",
                            targetUserId,
                            e.getMessage());
                }
            }

            notifyGuildMasterIfApplicable(event, targetUserId);
        } catch (Exception e) {
            log.error("콘텐츠 신고 알림 처리 실패: error={}", e.getMessage(), e);
        }
    }

    private void notifyGuildMasterIfApplicable(ContentReportedEvent event, String targetUserId) {
        String targetType = event.targetType();
        String guildMasterId = null;
        Long guildId = null;

        try {
            if ("GUILD".equals(targetType)) {
                guildId = Long.parseLong(event.targetId());
                guildMasterId = guildQueryFacadeService.getGuildMasterId(guildId);
            } else if ("GUILD_NOTICE".equals(targetType)) {
                Long postId = Long.parseLong(event.targetId());
                var postInfo = guildQueryFacadeService.getGuildInfoByPostId(postId);
                if (postInfo != null) {
                    guildMasterId = postInfo.guildMasterId();
                    guildId = postInfo.guildId();
                }
            }

            if (guildMasterId != null && !guildMasterId.equals(targetUserId)) {
                notificationService.notifyGuildContentReported(
                        guildMasterId, event.targetTypeDescription(), guildId);
            }
        } catch (NumberFormatException e) {
            log.warn(
                    "길드 관련 신고 처리 중 ID 파싱 실패: targetType={}, targetId={}",
                    targetType,
                    event.targetId());
        } catch (Exception e) {
            log.warn("길드 마스터 알림 생성 실패: targetType={}, error={}", targetType, e.getMessage());
        }
    }

    /** LUT-590: 사진만 보낸 메시지의 미리보기 — 수신자 locale 로 현지화(키가 없으면 키 원문) */
    private String photoPreview(Locale locale) {
        return messageSource.getMessage(PHOTO_PREVIEW_KEY, null, PHOTO_PREVIEW_KEY, locale);
    }
}
