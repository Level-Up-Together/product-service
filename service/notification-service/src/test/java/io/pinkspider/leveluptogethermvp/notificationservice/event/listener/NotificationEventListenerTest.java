package io.pinkspider.leveluptogethermvp.notificationservice.event.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.avatar.event.AvatarLevelRewardGrantedEvent;
import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.global.event.AchievementCompletedEvent;
import io.pinkspider.global.event.AvatarPartGrantedEvent;
import io.pinkspider.global.event.AvatarPartPurchasedEvent;
import io.pinkspider.global.event.ContentReportedEvent;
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
import io.pinkspider.global.event.GuildMissionArrivedEvent;
import io.pinkspider.global.event.LevelRewardItemGrantedEvent;
import io.pinkspider.global.event.MissionAutoEndMilestone;
import io.pinkspider.global.event.MissionAutoEndWarningEvent;
import io.pinkspider.global.event.MissionAutoEndedEvent;
import io.pinkspider.global.event.MissionCommentEvent;
import io.pinkspider.global.event.MissionReminderEvent;
import io.pinkspider.global.event.PracticeShieldUsedEvent;
import io.pinkspider.global.event.SeasonRewardItemGrantedEvent;
import io.pinkspider.global.event.ShopItemPurchasedEvent;
import io.pinkspider.global.event.SubscriptionStipendGrantedEvent;
import io.pinkspider.global.event.TitleAcquiredEvent;
import io.pinkspider.global.event.TowerFloorUnlockedEvent;
import io.pinkspider.global.event.UserLevelUpEvent;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationTextTranslator;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationEventListener 테스트")
class NotificationEventListenerTest {

    @Mock private NotificationService notificationService;

    @Mock private GuildQueryFacade guildQueryFacadeService;

    @Mock private io.pinkspider.global.facade.UserQueryFacade userQueryFacadeService;

    @Mock private org.springframework.context.MessageSource messageSource;

    @Mock private NotificationTextTranslator textTranslator;

    @InjectMocks private NotificationEventListener eventListener;

    /** LUT-941: 기본은 번역하지 않음(받은 글 그대로) — 번역을 보는 테스트만 따로 정한다 */
    @BeforeEach
    void identityTranslation() {
        lenient()
                .when(textTranslator.translateTitle(any(), any(), any(), any()))
                .thenAnswer(inv -> inv.getArgument(2));
        lenient()
                .when(textTranslator.translateMessage(any(), any(), any(), any()))
                .thenAnswer(inv -> inv.getArgument(2));
    }

    private static final String REPORTER_ID = "reporter-123";
    private static final String TARGET_USER_ID = "target-user-456";
    private static final String GUILD_MASTER_ID = "guild-master-789";
    private static final String SENDER_ID = "sender-user-100";
    private static final String MEMBER_ID_1 = "member-user-101";
    private static final String MEMBER_ID_2 = "member-user-102";
    private static final String INVITEE_ID = "invitee-user-200";
    private static final String MISSION_CREATOR_ID = "mission-creator-300";

    // ==================== 미션 리마인더 (LUT-282) ====================

    @Nested
    @DisplayName("미션 리마인더 이벤트 처리")
    class HandleMissionReminderTest {

        @Test
        @DisplayName("리마인더 이벤트 발생 시 MISSION_REMINDER 알림 서비스 호출")
        void shouldCallNotificationServiceOnMissionReminder() {
            MissionReminderEvent event = new MissionReminderEvent("user-123", 10L, "아침 운동");
            eventListener.handleMissionReminder(event);
            verify(notificationService)
                    .sendNotification(
                            eq("user-123"),
                            eq(NotificationType.MISSION_REMINDER),
                            eq(10L),
                            isNull(),
                            eq("아침 운동"));
        }

        @Test
        @DisplayName("알림 서비스 실패해도 예외를 던지지 않음")
        void shouldNotThrowExceptionOnNotificationFailure() {
            MissionReminderEvent event = new MissionReminderEvent("user-123", 10L, "아침 운동");
            doThrow(new RuntimeException("알림 전송 실패"))
                    .when(notificationService)
                    .sendNotification(
                            anyString(),
                            eq(NotificationType.MISSION_REMINDER),
                            anyLong(),
                            isNull(),
                            anyString());
            eventListener.handleMissionReminder(event);
        }
    }

    // ==================== 미션 자동 종료 (LUT-510) ====================

    @Nested
    @DisplayName("미션 자동 종료 이벤트 처리")
    class HandleMissionAutoEndedTest {

        @Test
        @DisplayName("자동 종료 이벤트 발생 시 MISSION_AUTO_ENDED 알림 서비스 호출")
        void shouldCallNotificationServiceOnMissionAutoEnded() {
            MissionAutoEndedEvent event = new MissionAutoEndedEvent("user-123", 10L, "아침 운동");
            eventListener.handleMissionAutoEnded(event);
            verify(notificationService)
                    .sendNotification(
                            eq("user-123"),
                            eq(NotificationType.MISSION_AUTO_ENDED),
                            eq(10L),
                            isNull(),
                            eq("아침 운동"));
        }

        @Test
        @DisplayName("알림 서비스 실패해도 예외를 던지지 않음")
        void shouldNotThrowExceptionOnMissionAutoEndedFailure() {
            MissionAutoEndedEvent event = new MissionAutoEndedEvent("user-123", 10L, "아침 운동");
            doThrow(new RuntimeException("알림 전송 실패"))
                    .when(notificationService)
                    .sendNotification(
                            anyString(),
                            eq(NotificationType.MISSION_AUTO_ENDED),
                            anyLong(),
                            isNull(),
                            anyString());
            eventListener.handleMissionAutoEnded(event);
        }
    }

    @Nested
    @DisplayName("장착 아이템 푸시 이벤트 처리 (LUT-516)")
    class HandleEquippedItemPushDueTest {

        private io.pinkspider.global.event.EquippedItemPushDueEvent event() {
            return new io.pinkspider.global.event.EquippedItemPushDueEvent(
                    "user-123",
                    100L,
                    1L,
                    "시련의 장미",
                    "Rose",
                    "وردة",
                    "バラ",
                    "부르고 있어요",
                    "en",
                    "ar",
                    "ja",
                    "/mypage/alarm");
        }

        @Test
        @DisplayName("이벤트 발생 시 sendEquippedItemPush 를 호출한다")
        void shouldCallNotificationService() {
            io.pinkspider.global.event.EquippedItemPushDueEvent e = event();
            eventListener.handleEquippedItemPushDue(e);
            verify(notificationService).sendEquippedItemPush(e);
        }

        @Test
        @DisplayName("알림 서비스 실패해도 예외를 던지지 않는다")
        void shouldNotThrowOnFailure() {
            doThrow(new RuntimeException("실패"))
                    .when(notificationService)
                    .sendEquippedItemPush(org.mockito.ArgumentMatchers.any());
            eventListener.handleEquippedItemPushDue(event());
        }
    }

    // ==================== 칭호/업적 ====================

    @Nested
    @DisplayName("칭호 획득 이벤트 처리")
    class HandleTitleAcquiredTest {

        @SuppressWarnings("unchecked")
        private Function<Locale, Object[]> captureLocalizedArgs() {
            ArgumentCaptor<Function<Locale, Object[]>> captor =
                    ArgumentCaptor.forClass(Function.class);
            verify(notificationService)
                    .sendLocalizedNotification(
                            eq("user-123"),
                            eq(NotificationType.TITLE_ACQUIRED),
                            eq(1L),
                            eq("rarity:LEGENDARY"),
                            captor.capture());
            return captor.getValue();
        }

        @Test
        @DisplayName("칭호 이름은 어드민에 등록된 받는 사람 언어의 이름으로 나간다")
        void shouldUseRecipientLocaleTitleName() {
            TitleAcquiredEvent event =
                    new TitleAcquiredEvent(
                            "user-123",
                            1L,
                            "응원단",
                            "Cheer Squad",
                            "فريق التشجيع",
                            "応援団",
                            "啦啦队",
                            "LEGENDARY");

            eventListener.handleTitleAcquired(event);

            Function<Locale, Object[]> args = captureLocalizedArgs();
            assertThat(args.apply(Locale.KOREAN)).containsExactly("응원단");
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("Cheer Squad");
            assertThat(args.apply(Locale.JAPANESE)).containsExactly("応援団");
            assertThat(args.apply(Locale.forLanguageTag("ar"))).containsExactly("فريق التشجيع");
            assertThat(args.apply(Locale.forLanguageTag("zh"))).containsExactly("啦啦队");
        }

        @Test
        @DisplayName("그 언어 이름이 어드민에 비어 있으면 대표 이름(한국어)으로 나간다")
        void shouldFallBackToDefaultTitleName() {
            TitleAcquiredEvent event =
                    new TitleAcquiredEvent(
                            "user-123", 1L, "응원단", "Cheer Squad", null, " ", null, "LEGENDARY");

            eventListener.handleTitleAcquired(event);

            Function<Locale, Object[]> args = captureLocalizedArgs();
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("Cheer Squad");
            assertThat(args.apply(Locale.JAPANESE)).containsExactly("응원단");
            assertThat(args.apply(Locale.forLanguageTag("ar"))).containsExactly("응원단");
            assertThat(args.apply(Locale.forLanguageTag("zh"))).containsExactly("응원단");
        }

        @Test
        @DisplayName("언어별 이름이 없는 예전 이벤트는 대표 이름으로 나간다")
        void shouldUseDefaultNameForLegacyEvent() {
            TitleAcquiredEvent event =
                    new TitleAcquiredEvent("user-123", 1L, "전설적인 모험가", "LEGENDARY");

            eventListener.handleTitleAcquired(event);

            Function<Locale, Object[]> args = captureLocalizedArgs();
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("전설적인 모험가");
            assertThat(args.apply(Locale.KOREAN)).containsExactly("전설적인 모험가");
        }

        @Test
        @DisplayName("알림 서비스 실패해도 예외를 던지지 않음")
        void shouldNotThrowExceptionOnNotificationFailure() {
            TitleAcquiredEvent event =
                    new TitleAcquiredEvent("user-123", 1L, "전설적인 모험가", "LEGENDARY");
            doThrow(new RuntimeException("알림 전송 실패"))
                    .when(notificationService)
                    .sendLocalizedNotification(
                            anyString(),
                            eq(NotificationType.TITLE_ACQUIRED),
                            anyLong(),
                            anyString(),
                            any(Function.class));
            eventListener.handleTitleAcquired(event);
        }
    }

    // ==================== 아이템 획득 (LUT-410) ====================

    @Nested
    @DisplayName("아이템 획득 이벤트 처리")
    class HandleItemAcquiredTest {

        @SuppressWarnings("unchecked")
        private Function<Locale, Object[]> captureLocalizedArgs(
                NotificationType type, Long itemId) {
            ArgumentCaptor<Function<Locale, Object[]>> captor =
                    ArgumentCaptor.forClass(Function.class);
            verify(notificationService)
                    .sendLocalizedNotification(
                            eq("user-123"), eq(type), eq(itemId), isNull(), captor.capture());
            return captor.getValue();
        }

        @Test
        @DisplayName("상점 구매 이벤트 발생 시 ITEM_PURCHASED 알림을 수신자 locale 아이템명으로 호출")
        void shouldCallNotificationServiceOnShopItemPurchased() {
            ShopItemPurchasedEvent event =
                    new ShopItemPurchasedEvent(
                            "user-123", 3L, "메딕의 날개", "Medic Wings", "أجنحة المسعف", "メディックの翼");

            eventListener.handleShopItemPurchased(event);

            Function<Locale, Object[]> args =
                    captureLocalizedArgs(NotificationType.ITEM_PURCHASED, 3L);
            assertThat(args.apply(Locale.KOREAN)[0]).isEqualTo("메딕의 날개");
            assertThat(args.apply(Locale.ENGLISH)[0]).isEqualTo("Medic Wings");
            assertThat(args.apply(Locale.JAPANESE)[0]).isEqualTo("メディックの翼");
            assertThat(args.apply(Locale.forLanguageTag("ar"))[0]).isEqualTo("أجنحة المسعف");
        }

        @Test
        @DisplayName(
                "아바타 구매 이벤트 — AVATAR_PART_PURCHASED 알림을 구매 기록 ID 로, 받는 사람 언어의 이름과 유저 ID(이동 링크용)로"
                        + " 보낸다")
        void shouldNotifyAvatarPartPurchased() {
            AvatarPartPurchasedEvent event =
                    new AvatarPartPurchasedEvent(
                            "user-123", 700L, 31L, "초록 후드", "Green hoodie", null, "緑のパーカー", "绿色卫衣");

            eventListener.handleAvatarPartPurchased(event);

            Function<Locale, Object[]> args =
                    captureLocalizedArgs(NotificationType.AVATAR_PART_PURCHASED, 700L);
            assertThat(args.apply(Locale.KOREAN)).containsExactly("초록 후드", "user-123");
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("Green hoodie", "user-123");
            assertThat(args.apply(Locale.JAPANESE)[0]).isEqualTo("緑のパーカー");
            assertThat(args.apply(Locale.forLanguageTag("zh"))[0]).isEqualTo("绿色卫衣");
            // 그 언어 이름이 없으면 대표 이름(한국어)
            assertThat(args.apply(Locale.forLanguageTag("ar"))[0]).isEqualTo("초록 후드");
            // 인자 {1} 이 이동 링크의 유저 ID 가 된다
            assertThat(
                            NotificationType.AVATAR_PART_PURCHASED.resolveActionUrl(
                                    700L, args.apply(Locale.KOREAN)))
                    .isEqualTo("/profile/user-123?tab=avatar");
        }

        @Test
        @DisplayName("아바타 획득 이벤트 — AVATAR_PART_GRANTED 알림을 부위 ID 로, 받는 사람 언어의 이름과 유저 ID 로 보낸다")
        void shouldNotifyAvatarPartGranted() {
            AvatarPartGrantedEvent event =
                    new AvatarPartGrantedEvent(
                            "user-123", 44L, "밀짚모자", "Straw hat", null, null, null, 5);

            eventListener.handleAvatarPartGranted(event);

            Function<Locale, Object[]> args =
                    captureLocalizedArgs(NotificationType.AVATAR_PART_GRANTED, 44L);
            // {2}·{3} = 함께 받은 다른 부위 수(숫자·글자) — 하나만 받았으니 0. 문구가 이 둘을 쓰므로 늘 넘긴다
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("Straw hat", "user-123", 0, "0");
            assertThat(args.apply(Locale.JAPANESE)).containsExactly("밀짚모자", "user-123", 0, "0");
            assertThat(
                            NotificationType.AVATAR_PART_GRANTED.resolveActionUrl(
                                    44L, args.apply(Locale.ENGLISH)))
                    .isEqualTo("/profile/user-123?tab=avatar");
        }

        @Test
        @DisplayName(
                "아바타 레벨 보상 이벤트 — AVATAR_PART_GRANTED 알림 한 건을 대표 부위 ID 로, 대표 부위의 이름과 나머지 개수로 보낸다")
        void shouldNotifyAvatarLevelRewardGranted() {
            AvatarLevelRewardGrantedEvent event =
                    new AvatarLevelRewardGrantedEvent(
                            "user-123", 5, 44L, "밀짚모자", "Straw hat", null, "麦わら帽子", null, 2);

            eventListener.handleAvatarLevelRewardGranted(event);

            Function<Locale, Object[]> args =
                    captureLocalizedArgs(NotificationType.AVATAR_PART_GRANTED, 44L);
            assertThat(args.apply(Locale.KOREAN)).containsExactly("밀짚모자", "user-123", 2, "2");
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("Straw hat", "user-123", 2, "2");
            assertThat(args.apply(Locale.JAPANESE)[0]).isEqualTo("麦わら帽子");
            // 그 언어 이름이 없으면 대표 이름(한국어)
            assertThat(args.apply(Locale.forLanguageTag("zh"))[0]).isEqualTo("밀짚모자");
            assertThat(
                            NotificationType.AVATAR_PART_GRANTED.resolveActionUrl(
                                    44L, args.apply(Locale.KOREAN)))
                    .isEqualTo("/profile/user-123?tab=avatar");
        }

        @Test
        @DisplayName(
                "아바타 획득 알림 두 리스너는 커밋 뒤에 돌고 트랜잭션 밖에서 발행된 이벤트도 받는다(fallbackExecution) — 끄면 레벨업"
                        + " 처리처럼 커밋 뒤 콜백 안에서 낸 이벤트가 오류 없이 버려진다")
        void avatarGrantedListenersFallBack() throws NoSuchMethodException {
            for (java.lang.reflect.Method method :
                    List.of(
                            NotificationEventListener.class.getMethod(
                                    "handleAvatarLevelRewardGranted",
                                    AvatarLevelRewardGrantedEvent.class),
                            NotificationEventListener.class.getMethod(
                                    "handleAvatarPartGranted", AvatarPartGrantedEvent.class))) {
                org.springframework.transaction.event.TransactionalEventListener declared =
                        method.getAnnotation(
                                org.springframework.transaction.event.TransactionalEventListener
                                        .class);

                assertThat(declared.phase())
                        .isEqualTo(
                                org.springframework.transaction.event.TransactionPhase
                                        .AFTER_COMMIT);
                assertThat(declared.fallbackExecution()).isTrue();
            }
        }

        @Test
        @DisplayName("아바타 레벨 보상 알림이 실패해도 예외를 밖으로 내지 않는다")
        void avatarLevelRewardFailureIsSwallowed() {
            doThrow(new RuntimeException("boom"))
                    .when(notificationService)
                    .sendLocalizedNotification(
                            eq("user-123"),
                            eq(NotificationType.AVATAR_PART_GRANTED),
                            eq(44L),
                            isNull(),
                            any());

            eventListener.handleAvatarLevelRewardGranted(
                    new AvatarLevelRewardGrantedEvent(
                            "user-123", 5, 44L, "밀짚모자", null, null, null, null, 0));

            verify(notificationService)
                    .sendLocalizedNotification(
                            eq("user-123"),
                            eq(NotificationType.AVATAR_PART_GRANTED),
                            eq(44L),
                            isNull(),
                            any());
        }

        @Test
        @DisplayName("시즌 보상 이벤트 발생 시 SEASON_REWARD_ITEM 알림을 호출하고 미등록 언어는 기본명으로 폴백")
        void shouldCallNotificationServiceOnSeasonRewardItemGranted() {
            SeasonRewardItemGrantedEvent event =
                    new SeasonRewardItemGrantedEvent("user-123", 77L, "우승 날개", null, null, null);

            eventListener.handleSeasonRewardItemGranted(event);

            Function<Locale, Object[]> args =
                    captureLocalizedArgs(NotificationType.SEASON_REWARD_ITEM, 77L);
            assertThat(args.apply(Locale.ENGLISH)[0]).isEqualTo("우승 날개");
            assertThat(args.apply(Locale.KOREAN)[0]).isEqualTo("우승 날개");
        }

        @Test
        @DisplayName("알림 서비스 실패해도 예외를 던지지 않음")
        void shouldNotThrowExceptionOnNotificationFailure() {
            ShopItemPurchasedEvent event =
                    new ShopItemPurchasedEvent("user-123", 3L, "메딕의 날개", null, null, null);
            doThrow(new RuntimeException("알림 전송 실패"))
                    .when(notificationService)
                    .sendLocalizedNotification(
                            anyString(),
                            eq(NotificationType.ITEM_PURCHASED),
                            anyLong(),
                            isNull(),
                            any(Function.class));
            eventListener.handleShopItemPurchased(event);
        }
    }

    @Nested
    @DisplayName("업적 달성 이벤트 처리")
    class HandleAchievementCompletedTest {

        @SuppressWarnings("unchecked")
        private Function<Locale, Object[]> captureLocalizedArgs() {
            ArgumentCaptor<Function<Locale, Object[]>> captor =
                    ArgumentCaptor.forClass(Function.class);
            verify(notificationService)
                    .sendLocalizedNotification(
                            eq("user-123"),
                            eq(NotificationType.ACHIEVEMENT_COMPLETED),
                            eq(1L),
                            isNull(),
                            captor.capture());
            return captor.getValue();
        }

        @Test
        @DisplayName("업적 이름은 어드민에 등록된 받는 사람 언어의 이름으로 나간다")
        void shouldUseRecipientLocaleAchievementName() {
            AchievementCompletedEvent event =
                    new AchievementCompletedEvent(
                            "user-123",
                            1L,
                            "좋아요 50개 주기",
                            "Give 50 Likes",
                            "أعطِ 50 إعجابًا",
                            "いいねを50回送る",
                            "点赞50次");

            eventListener.handleAchievementCompleted(event);

            Function<Locale, Object[]> args = captureLocalizedArgs();
            assertThat(args.apply(Locale.KOREAN)).containsExactly("좋아요 50개 주기");
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("Give 50 Likes");
            assertThat(args.apply(Locale.JAPANESE)).containsExactly("いいねを50回送る");
            assertThat(args.apply(Locale.forLanguageTag("ar"))).containsExactly("أعطِ 50 إعجابًا");
            assertThat(args.apply(Locale.forLanguageTag("zh"))).containsExactly("点赞50次");
        }

        @Test
        @DisplayName("언어별 이름이 없으면 대표 이름(한국어)으로 나간다")
        void shouldFallBackToDefaultAchievementName() {
            AchievementCompletedEvent event =
                    new AchievementCompletedEvent("user-123", 1L, "첫 미션 완료");

            eventListener.handleAchievementCompleted(event);

            Function<Locale, Object[]> args = captureLocalizedArgs();
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("첫 미션 완료");
            assertThat(args.apply(Locale.forLanguageTag("zh"))).containsExactly("첫 미션 완료");
        }

        @Test
        @DisplayName("알림 서비스 실패해도 예외를 던지지 않음")
        void shouldNotThrowExceptionOnNotificationFailure() {
            AchievementCompletedEvent event =
                    new AchievementCompletedEvent("user-123", 1L, "첫 미션 완료");
            doThrow(new RuntimeException("알림 전송 실패"))
                    .when(notificationService)
                    .sendLocalizedNotification(
                            anyString(),
                            eq(NotificationType.ACHIEVEMENT_COMPLETED),
                            anyLong(),
                            isNull(),
                            any(Function.class));
            eventListener.handleAchievementCompleted(event);
        }
    }

    // ==================== 친구 ====================

    @Nested
    @DisplayName("친구 요청 이벤트 처리")
    class HandleFriendRequestTest {

        @Test
        @DisplayName("친구 요청 이벤트 발생 시 알림 서비스 호출")
        void shouldCallNotificationServiceOnFriendRequest() {
            FriendRequestEvent event =
                    new FriendRequestEvent("requester-123", "target-456", "테스트유저", 1L);
            eventListener.handleFriendRequest(event);
            verify(notificationService)
                    .sendNotification(
                            eq("target-456"),
                            eq(NotificationType.FRIEND_REQUEST),
                            eq(1L),
                            isNull(),
                            eq("테스트유저"));
        }
    }

    @Nested
    @DisplayName("친구 요청 수락 이벤트 처리")
    class HandleFriendRequestAcceptedTest {

        @Test
        @DisplayName("친구 요청 수락 이벤트 발생 시 알림 서비스 호출")
        void shouldCallNotificationServiceOnFriendRequestAccepted() {
            FriendRequestAcceptedEvent event =
                    new FriendRequestAcceptedEvent("accepter-123", "requester-456", "수락자닉네임", 1L);
            eventListener.handleFriendRequestAccepted(event);
            verify(notificationService)
                    .sendNotification(
                            eq("requester-456"),
                            eq(NotificationType.FRIEND_ACCEPTED),
                            eq(1L),
                            isNull(),
                            eq("수락자닉네임"));
        }
    }

    @Nested
    @DisplayName("친구 요청 거절 이벤트 처리")
    class HandleFriendRequestRejectedTest {

        @Test
        @DisplayName("친구 요청 거절 이벤트 발생 시 알림 서비스 호출")
        void shouldCallNotificationServiceOnFriendRequestRejected() {
            FriendRequestRejectedEvent event =
                    new FriendRequestRejectedEvent("rejecter-123", "requester-456", "거절자닉네임", 1L);
            eventListener.handleFriendRequestRejected(event);
            verify(notificationService)
                    .sendNotification(
                            eq("requester-456"),
                            eq(NotificationType.FRIEND_REJECTED),
                            eq(1L),
                            isNull(),
                            eq("거절자닉네임"));
        }
    }

    @Nested
    @DisplayName("친구 요청 처리 완료 이벤트")
    class HandleFriendRequestProcessedTest {

        @Test
        @DisplayName("친구 요청 처리 완료 시 알림 삭제 호출")
        void shouldDeleteNotificationOnFriendRequestProcessed() {
            FriendRequestProcessedEvent event = new FriendRequestProcessedEvent("user-123", 1L);
            eventListener.handleFriendRequestProcessed(event);
            verify(notificationService).deleteByReference(eq("FRIEND_REQUEST"), eq(1L));
        }
    }

    // ==================== 길드 ====================

    @Nested
    @DisplayName("길드 미션 도착 이벤트 처리")
    class HandleGuildMissionArrivedTest {

        @Test
        @DisplayName("길드 미션 도착 이벤트 발생 시 각 멤버에게 알림 전송")
        void shouldNotifyAllMembersOnGuildMissionArrived() {
            List<String> memberIds = List.of("member-1", "member-2", "member-3");
            GuildMissionArrivedEvent event =
                    new GuildMissionArrivedEvent("creator-123", memberIds, 1L, "테스트 미션");
            eventListener.handleGuildMissionArrived(event);
            verify(notificationService, times(3))
                    .sendNotification(
                            anyString(),
                            eq(NotificationType.GUILD_MISSION_ARRIVED),
                            eq(1L),
                            isNull(),
                            eq("테스트 미션"));
        }

        @Test
        @DisplayName("일부 멤버 알림 실패해도 나머지는 계속 처리")
        void shouldContinueOnPartialFailure() {
            List<String> memberIds = List.of("member-1", "member-2", "member-3");
            GuildMissionArrivedEvent event =
                    new GuildMissionArrivedEvent("creator-123", memberIds, 1L, "테스트 미션");
            doThrow(new RuntimeException("알림 실패"))
                    .when(notificationService)
                    .sendNotification(
                            eq("member-2"),
                            eq(NotificationType.GUILD_MISSION_ARRIVED),
                            anyLong(),
                            any(),
                            any());
            eventListener.handleGuildMissionArrived(event);
            verify(notificationService, times(3))
                    .sendNotification(
                            anyString(),
                            eq(NotificationType.GUILD_MISSION_ARRIVED),
                            eq(1L),
                            isNull(),
                            eq("테스트 미션"));
        }
    }

    @Nested
    @DisplayName("길드 공지사항 등록 이벤트 처리")
    class HandleGuildBulletinCreatedTest {

        @Test
        @DisplayName("길드 공지사항 등록 이벤트 발생 시 각 멤버에게 알림 전송")
        void shouldNotifyAllMembersOnGuildBulletinCreated() {
            List<String> memberIds = List.of("member-1", "member-2", "member-3");
            GuildBulletinCreatedEvent event =
                    new GuildBulletinCreatedEvent(
                            "author-123", memberIds, 1L, "테스트 길드", 10L, "중요 공지사항");
            eventListener.handleGuildBulletinCreated(event);
            verify(notificationService, times(3))
                    .sendNotification(
                            anyString(),
                            eq(NotificationType.GUILD_BULLETIN),
                            eq(10L),
                            isNull(),
                            eq("테스트 길드"),
                            eq("중요 공지사항"),
                            eq("1"));
        }
    }

    @Nested
    @DisplayName("길드 채팅 메시지 이벤트 처리")
    class HandleGuildChatMessageTest {

        @Test
        @DisplayName("발송자 본인 제외하고 멤버들에게 알림을 생성한다")
        void handleGuildChatMessage_success_notifiesAllMembersExceptSender() {
            Long guildId = 100L;
            Long messageId = 1L;
            List<String> memberIds = Arrays.asList(SENDER_ID, MEMBER_ID_1, MEMBER_ID_2);
            GuildChatMessageEvent event =
                    new GuildChatMessageEvent(
                            SENDER_ID,
                            "발송자닉네임",
                            guildId,
                            "테스트 길드",
                            messageId,
                            "안녕하세요",
                            memberIds,
                            LocalDateTime.now());
            eventListener.handleGuildChatMessage(event);
            verify(notificationService)
                    .sendNotification(
                            eq(MEMBER_ID_1),
                            eq(NotificationType.GUILD_CHAT),
                            eq(messageId),
                            isNull(),
                            eq("테스트 길드"),
                            eq("발송자닉네임"),
                            eq("안녕하세요"),
                            eq(guildId.toString()));
            verify(notificationService)
                    .sendNotification(
                            eq(MEMBER_ID_2),
                            eq(NotificationType.GUILD_CHAT),
                            eq(messageId),
                            isNull(),
                            eq("테스트 길드"),
                            eq("발송자닉네임"),
                            eq("안녕하세요"),
                            eq(guildId.toString()));
            verify(notificationService, never())
                    .sendNotification(
                            eq(SENDER_ID),
                            eq(NotificationType.GUILD_CHAT),
                            anyLong(),
                            any(),
                            any(),
                            any(),
                            any(),
                            any());
        }

        @Test
        @DisplayName("LUT-373: 차단 관계인 멤버에게는 길드 채팅 알림을 보내지 않는다")
        void handleGuildChatMessage_blockedMember_skipsNotification() {
            Long guildId = 100L;
            Long messageId = 1L;
            List<String> memberIds = Arrays.asList(SENDER_ID, MEMBER_ID_1, MEMBER_ID_2);
            when(userQueryFacadeService.isBlockedBetween(MEMBER_ID_1, SENDER_ID)).thenReturn(true);
            when(userQueryFacadeService.isBlockedBetween(MEMBER_ID_2, SENDER_ID)).thenReturn(false);

            GuildChatMessageEvent event =
                    new GuildChatMessageEvent(
                            SENDER_ID,
                            "발송자닉네임",
                            guildId,
                            "테스트 길드",
                            messageId,
                            "안녕하세요",
                            memberIds,
                            LocalDateTime.now());
            eventListener.handleGuildChatMessage(event);

            verify(notificationService, never())
                    .sendNotification(
                            eq(MEMBER_ID_1),
                            eq(NotificationType.GUILD_CHAT),
                            anyLong(),
                            any(),
                            any(),
                            any(),
                            any(),
                            any());
            verify(notificationService)
                    .sendNotification(
                            eq(MEMBER_ID_2),
                            eq(NotificationType.GUILD_CHAT),
                            eq(messageId),
                            isNull(),
                            eq("테스트 길드"),
                            eq("발송자닉네임"),
                            eq("안녕하세요"),
                            eq(guildId.toString()));
        }
    }

    @Nested
    @DisplayName("길드 DM 이벤트 처리 (LUT-224)")
    class HandleGuildDirectMessageTest {

        @Test
        @DisplayName("DM 수신자에게 알림을 생성한다")
        void handleGuildDirectMessage_success_notifiesRecipient() {
            Long guildId = 100L;
            Long conversationId = 5L;
            Long messageId = 77L;
            GuildDirectMessageEvent event =
                    new GuildDirectMessageEvent(
                            SENDER_ID,
                            "발송자닉네임",
                            guildId,
                            conversationId,
                            messageId,
                            "DM 내용입니다",
                            MEMBER_ID_1,
                            LocalDateTime.now());
            eventListener.handleGuildDirectMessage(event);
            verify(notificationService)
                    .sendNotification(
                            eq(MEMBER_ID_1), eq(NotificationType.GUILD_DM),
                            eq(messageId), isNull(),
                            eq("발송자닉네임"), eq("DM 내용입니다"),
                            eq(guildId.toString()), eq(SENDER_ID));
        }

        @Test
        @DisplayName("LUT-383: 차단 관계 DM은 알림을 생성하지 않는다 (이중 방어)")
        void handleGuildDirectMessage_blocked_skips() {
            GuildDirectMessageEvent event =
                    new GuildDirectMessageEvent(
                            SENDER_ID,
                            "발송자닉네임",
                            100L,
                            5L,
                            79L,
                            "차단 관계 DM",
                            MEMBER_ID_1,
                            LocalDateTime.now());
            when(userQueryFacadeService.isBlockedBetween(MEMBER_ID_1, SENDER_ID)).thenReturn(true);

            eventListener.handleGuildDirectMessage(event);

            verify(notificationService, never())
                    .sendNotification(
                            eq(MEMBER_ID_1),
                            eq(NotificationType.GUILD_DM),
                            anyLong(),
                            any(),
                            any(),
                            any(),
                            any(),
                            any());
        }

        @Test
        @DisplayName("30자 초과 DM은 미리보기로 잘려서 알림에 담긴다")
        void handleGuildDirectMessage_longContent_truncatedPreview() {
            String longContent = "가".repeat(40);
            GuildDirectMessageEvent event =
                    new GuildDirectMessageEvent(
                            SENDER_ID,
                            "발송자닉네임",
                            100L,
                            5L,
                            78L,
                            longContent,
                            MEMBER_ID_1,
                            LocalDateTime.now());
            eventListener.handleGuildDirectMessage(event);
            verify(notificationService)
                    .sendNotification(
                            eq(MEMBER_ID_1), eq(NotificationType.GUILD_DM),
                            eq(78L), isNull(),
                            eq("발송자닉네임"), eq("가".repeat(30) + "..."),
                            eq("100"), eq(SENDER_ID));
        }
    }

    @Nested
    @DisplayName("길드 창설 가능 이벤트 처리")
    class HandleGuildCreationEligibleTest {

        @Test
        @DisplayName("길드 창설 가능 레벨 도달 이벤트 처리 시 유저에게 알림을 생성한다")
        void handleGuildCreationEligible_success_createsNotification() {
            GuildCreationEligibleEvent event =
                    new GuildCreationEligibleEvent(TARGET_USER_ID, 2, LocalDateTime.now());
            eventListener.handleGuildCreationEligible(event);
            // LUT-626: 도달 레벨을 메시지 인자 {0} 로 넘긴다
            verify(notificationService)
                    .sendNotification(
                            eq(TARGET_USER_ID),
                            eq(NotificationType.GUILD_CREATION_ELIGIBLE),
                            isNull(),
                            isNull(),
                            eq(2));
        }
    }

    @Nested
    @DisplayName("길드 초대 이벤트 처리")
    class HandleGuildInvitationTest {

        @Test
        @DisplayName("길드 초대 이벤트 처리 시 초대받은 유저에게 알림을 생성한다")
        void handleGuildInvitation_success_createsNotification() {
            GuildInvitationEvent event =
                    new GuildInvitationEvent(
                            GUILD_MASTER_ID,
                            INVITEE_ID,
                            "마스터닉네임",
                            100L,
                            "테스트 길드",
                            1L,
                            LocalDateTime.now());
            eventListener.handleGuildInvitation(event);
            verify(notificationService)
                    .sendNotification(
                            eq(INVITEE_ID), eq(NotificationType.GUILD_INVITE),
                            eq(1L), isNull(),
                            eq("마스터닉네임"), eq("테스트 길드"));
        }

        @Test
        @DisplayName("LUT-367: 차단 관계면 길드 초대 알림을 보내지 않는다")
        void handleGuildInvitation_blocked_skipsNotification() {
            when(userQueryFacadeService.isBlockedBetween(INVITEE_ID, GUILD_MASTER_ID))
                    .thenReturn(true);
            GuildInvitationEvent event =
                    new GuildInvitationEvent(
                            GUILD_MASTER_ID,
                            INVITEE_ID,
                            "마스터닉네임",
                            100L,
                            "테스트 길드",
                            1L,
                            LocalDateTime.now());

            eventListener.handleGuildInvitation(event);

            verifyNoInteractions(notificationService);
        }

        @Test
        @DisplayName("초대자 ID가 null이면 차단 조회 없이 알림을 보낸다")
        void handleGuildInvitation_nullInviter_skipsBlockCheck() {
            GuildInvitationEvent event =
                    new GuildInvitationEvent(
                            null, INVITEE_ID, "마스터닉네임", 100L, "테스트 길드", 1L, LocalDateTime.now());

            eventListener.handleGuildInvitation(event);

            verify(userQueryFacadeService, never()).isBlockedBetween(any(), any());
            verify(notificationService)
                    .sendNotification(
                            eq(INVITEE_ID), eq(NotificationType.GUILD_INVITE),
                            eq(1L), isNull(),
                            eq("마스터닉네임"), eq("테스트 길드"));
        }

        @Test
        @DisplayName("초대받은 유저 ID가 null이면 차단 조회 없이 진행한다")
        void handleGuildInvitation_nullInvitee_skipsBlockCheck() {
            GuildInvitationEvent event =
                    new GuildInvitationEvent(
                            GUILD_MASTER_ID,
                            null,
                            "마스터닉네임",
                            100L,
                            "테스트 길드",
                            1L,
                            LocalDateTime.now());

            eventListener.handleGuildInvitation(event);

            verify(userQueryFacadeService, never()).isBlockedBetween(any(), any());
            verify(notificationService)
                    .sendNotification(
                            isNull(), eq(NotificationType.GUILD_INVITE),
                            eq(1L), isNull(),
                            eq("마스터닉네임"), eq("테스트 길드"));
        }
    }

    @Nested
    @DisplayName("길드 가입 신청 이벤트 처리")
    class HandleGuildJoinRequestedTest {

        @Test
        @DisplayName("가입 신청 이벤트 처리 시 마스터/부마스터 모두에게 알림을 생성한다")
        void handleGuildJoinRequested_notifiesAllOfficers() {
            GuildJoinRequestedEvent event =
                    new GuildJoinRequestedEvent(
                            TARGET_USER_ID,
                            "신청자닉네임",
                            100L,
                            "테스트 길드",
                            1L,
                            java.util.List.of(GUILD_MASTER_ID, "sub-master-id"));
            eventListener.handleGuildJoinRequested(event);
            verify(notificationService)
                    .sendNotification(
                            eq(GUILD_MASTER_ID),
                            eq(NotificationType.GUILD_JOIN_REQUEST),
                            eq(100L),
                            isNull(),
                            eq("신청자닉네임"));
            verify(notificationService)
                    .sendNotification(
                            eq("sub-master-id"),
                            eq(NotificationType.GUILD_JOIN_REQUEST),
                            eq(100L),
                            isNull(),
                            eq("신청자닉네임"));
        }

        @Test
        @DisplayName("officerIds가 비어 있으면 어떤 알림도 생성하지 않는다")
        void handleGuildJoinRequested_emptyOfficers_skipsNotification() {
            GuildJoinRequestedEvent event =
                    new GuildJoinRequestedEvent(
                            TARGET_USER_ID, "신청자닉네임", 100L, "테스트 길드", 1L, java.util.List.of());
            eventListener.handleGuildJoinRequested(event);
            verify(notificationService, never())
                    .sendNotification(
                            anyString(),
                            eq(NotificationType.GUILD_JOIN_REQUEST),
                            anyLong(),
                            any(),
                            any());
        }
    }

    @Nested
    @DisplayName("길드 가입 승인/거절 이벤트 처리 (LUT-300)")
    class HandleGuildJoinDecidedTest {

        @Test
        @DisplayName("가입 승인 이벤트 처리 시 신청자에게 승인 알림을 생성한다")
        void handleGuildJoinApproved_notifiesRequester() {
            GuildJoinApprovedEvent event =
                    new GuildJoinApprovedEvent(TARGET_USER_ID, 100L, "테스트 길드");
            eventListener.handleGuildJoinApproved(event);
            verify(notificationService)
                    .sendNotification(
                            eq(TARGET_USER_ID),
                            eq(NotificationType.GUILD_JOIN_APPROVED),
                            eq(100L),
                            isNull(),
                            eq("테스트 길드"));
        }

        @Test
        @DisplayName("가입 거절 이벤트 처리 시 신청자에게 거절 알림을 생성한다")
        void handleGuildJoinRejected_notifiesRequester() {
            GuildJoinRejectedEvent event =
                    new GuildJoinRejectedEvent(TARGET_USER_ID, 100L, "테스트 길드");
            eventListener.handleGuildJoinRejected(event);
            verify(notificationService)
                    .sendNotification(
                            eq(TARGET_USER_ID),
                            eq(NotificationType.GUILD_JOIN_REJECTED),
                            eq(100L),
                            isNull(),
                            eq("테스트 길드"));
        }

        @Test
        @DisplayName("알림 생성 중 예외가 발생해도 전파하지 않는다")
        void handleGuildJoinApproved_exceptionNotPropagated() {
            doThrow(new RuntimeException("알림 생성 실패"))
                    .when(notificationService)
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
            GuildJoinApprovedEvent event =
                    new GuildJoinApprovedEvent(TARGET_USER_ID, 100L, "테스트 길드");
            eventListener.handleGuildJoinApproved(event);
        }
    }

    @Nested
    @DisplayName("레벨업 이벤트 처리 (LUT-301)")
    class HandleUserLevelUpTest {

        @Test
        @DisplayName("레벨업 이벤트 처리 시 도달 레벨을 referenceId·메시지 인자로 알림을 생성한다")
        void handleUserLevelUp_notifiesUser() {
            UserLevelUpEvent event = new UserLevelUpEvent(TARGET_USER_ID, 7, 3500L);
            eventListener.handleUserLevelUp(event);
            verify(notificationService)
                    .sendNotification(
                            eq(TARGET_USER_ID),
                            eq(NotificationType.LEVEL_UP),
                            eq(7L),
                            isNull(),
                            eq(7));
        }

        @Test
        @DisplayName("알림 생성 중 예외가 발생해도 전파하지 않는다")
        void handleUserLevelUp_exceptionNotPropagated() {
            doThrow(new RuntimeException("알림 생성 실패"))
                    .when(notificationService)
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
            UserLevelUpEvent event = new UserLevelUpEvent(TARGET_USER_ID, 7, 3500L);
            eventListener.handleUserLevelUp(event);
        }
    }

    // ==================== 소셜 (댓글) ====================

    @Nested
    @DisplayName("피드 댓글 이벤트 처리")
    class HandleFeedCommentTest {

        @Test
        @DisplayName("피드 댓글 이벤트 발생 시 피드 주인에게 알림 전송")
        void shouldNotifyFeedOwnerOnComment() {
            FeedCommentEvent event =
                    new FeedCommentEvent("commenter-123", "owner-456", "댓글러닉네임", 1L);
            eventListener.handleFeedComment(event);
            verify(notificationService)
                    .sendNotification(
                            eq("owner-456"),
                            eq(NotificationType.COMMENT_ON_MY_FEED),
                            eq(1L),
                            isNull(),
                            eq("댓글러닉네임"));
        }

        @Test
        @DisplayName("자기 글에 자신이 댓글 달면 알림 전송하지 않음")
        void shouldNotNotifyWhenCommentingOnOwnFeed() {
            FeedCommentEvent event = new FeedCommentEvent("user-123", "user-123", "유저닉네임", 1L);
            eventListener.handleFeedComment(event);
            verify(notificationService, never())
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
        }

        @Test
        @DisplayName("LUT-367: 차단 관계면 댓글 알림을 보내지 않는다")
        void shouldSkipWhenBlocked() {
            org.mockito.Mockito.when(
                            userQueryFacadeService.isBlockedBetween("owner-456", "commenter-123"))
                    .thenReturn(true);
            FeedCommentEvent event =
                    new FeedCommentEvent("commenter-123", "owner-456", "댓글러닉네임", 1L);

            eventListener.handleFeedComment(event);

            verify(notificationService, never())
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
        }

        @Test
        @DisplayName("LUT-367: 차단 조회가 실패해도 알림은 정상 전송된다")
        void shouldNotifyWhenBlockCheckFails() {
            org.mockito.Mockito.when(
                            userQueryFacadeService.isBlockedBetween(anyString(), anyString()))
                    .thenThrow(new RuntimeException("facade error"));
            FeedCommentEvent event =
                    new FeedCommentEvent("commenter-123", "owner-456", "댓글러닉네임", 1L);

            eventListener.handleFeedComment(event);

            verify(notificationService)
                    .sendNotification(
                            eq("owner-456"),
                            eq(NotificationType.COMMENT_ON_MY_FEED),
                            eq(1L),
                            isNull(),
                            eq("댓글러닉네임"));
        }
    }

    @Nested
    @DisplayName("피드 대댓글 이벤트 처리 (QA-73)")
    class HandleFeedCommentReplyTest {

        @Test
        @DisplayName("부모 댓글 작성자와 스레드 참여자 모두에게 알림을 보낸다 (작성자 본인 제외)")
        void shouldNotifyParentAuthorAndThreadParticipants() {
            FeedCommentReplyEvent event =
                    new FeedCommentReplyEvent(
                            "replier-1",
                            "대댓글러",
                            "parent-author",
                            List.of("participant-1", "replier-1"),
                            10L,
                            20L,
                            30L);

            eventListener.handleFeedCommentReply(event);

            verify(notificationService)
                    .sendNotification(
                            eq("parent-author"),
                            eq(NotificationType.COMMENT_REPLY),
                            eq(10L),
                            isNull(),
                            eq("대댓글러"));
            verify(notificationService)
                    .sendNotification(
                            eq("participant-1"),
                            eq(NotificationType.COMMENT_REPLY),
                            eq(10L),
                            isNull(),
                            eq("대댓글러"));
            verify(notificationService, never())
                    .sendNotification(
                            eq("replier-1"), any(NotificationType.class), anyLong(), any(), any());
        }

        @Test
        @DisplayName("부모 작성자가 null이고 참여자가 null이면 아무 알림도 보내지 않는다")
        void shouldSkipWhenParentAuthorNullAndNoParticipants() {
            FeedCommentReplyEvent event =
                    new FeedCommentReplyEvent("replier-1", "대댓글러", null, null, 10L, 20L, 30L);

            eventListener.handleFeedCommentReply(event);

            verify(notificationService, never())
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
        }

        @Test
        @DisplayName("부모 작성자가 본인이고 참여자가 비어 있으면 아무 알림도 보내지 않는다")
        void shouldSkipWhenParentAuthorIsSelfAndParticipantsEmpty() {
            FeedCommentReplyEvent event =
                    new FeedCommentReplyEvent(
                            "replier-1", "대댓글러", "replier-1", List.of(), 10L, 20L, 30L);

            eventListener.handleFeedCommentReply(event);

            verify(notificationService, never())
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
        }

        @Test
        @DisplayName("LUT-367: 차단 관계인 부모 작성자·참여자에게는 알림을 보내지 않는다")
        void shouldSkipBlockedRecipients() {
            when(userQueryFacadeService.isBlockedBetween("parent-author", "replier-1"))
                    .thenReturn(true);
            when(userQueryFacadeService.isBlockedBetween("participant-1", "replier-1"))
                    .thenReturn(true);
            when(userQueryFacadeService.isBlockedBetween("participant-2", "replier-1"))
                    .thenReturn(false);
            FeedCommentReplyEvent event =
                    new FeedCommentReplyEvent(
                            "replier-1",
                            "대댓글러",
                            "parent-author",
                            List.of("participant-1", "participant-2"),
                            10L,
                            20L,
                            30L);

            eventListener.handleFeedCommentReply(event);

            verify(notificationService, never())
                    .sendNotification(
                            eq("parent-author"),
                            any(NotificationType.class),
                            anyLong(),
                            any(),
                            any());
            verify(notificationService, never())
                    .sendNotification(
                            eq("participant-1"),
                            any(NotificationType.class),
                            anyLong(),
                            any(),
                            any());
            verify(notificationService)
                    .sendNotification(
                            eq("participant-2"),
                            eq(NotificationType.COMMENT_REPLY),
                            eq(10L),
                            isNull(),
                            eq("대댓글러"));
        }
    }

    @Nested
    @DisplayName("피드 댓글 좋아요 이벤트 처리 (QA-73)")
    class HandleFeedCommentLikedTest {

        @Test
        @DisplayName("댓글 작성자에게 좋아요 알림을 보낸다")
        void shouldNotifyCommentAuthor() {
            FeedCommentLikedEvent event =
                    new FeedCommentLikedEvent("liker-1", "좋아요러", "author-1", 10L, 20L);

            eventListener.handleFeedCommentLiked(event);

            verify(notificationService)
                    .sendNotification(
                            eq("author-1"),
                            eq(NotificationType.COMMENT_LIKED),
                            eq(10L),
                            isNull(),
                            eq("좋아요러"));
        }

        @Test
        @DisplayName("자기 댓글에 좋아요를 누르면 알림을 보내지 않는다")
        void shouldSkipSelfLike() {
            FeedCommentLikedEvent event =
                    new FeedCommentLikedEvent("user-1", "유저", "user-1", 10L, 20L);

            eventListener.handleFeedCommentLiked(event);

            verify(notificationService, never())
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
        }

        @Test
        @DisplayName("LUT-367: 차단 관계면 좋아요 알림을 보내지 않는다")
        void shouldSkipWhenBlocked() {
            when(userQueryFacadeService.isBlockedBetween("author-1", "liker-1")).thenReturn(true);
            FeedCommentLikedEvent event =
                    new FeedCommentLikedEvent("liker-1", "좋아요러", "author-1", 10L, 20L);

            eventListener.handleFeedCommentLiked(event);

            verify(notificationService, never())
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
        }
    }

    @Nested
    @DisplayName("미션 자동종료 임박 이벤트 처리")
    class HandleMissionAutoEndWarningTest {

        @Test
        @DisplayName("FIRST 마일스톤이면 1차 경고 알림을 보낸다")
        void shouldSendFirstWarning() {
            MissionAutoEndWarningEvent event =
                    new MissionAutoEndWarningEvent(
                            "user-1", 100L, "미션", MissionAutoEndMilestone.FIRST);

            eventListener.handleMissionAutoEndWarning(event);

            verify(notificationService)
                    .sendNotification(
                            eq("user-1"),
                            eq(NotificationType.MISSION_AUTO_END_WARNING_FIRST),
                            eq(100L),
                            isNull(),
                            eq("미션"));
        }

        @Test
        @DisplayName("FINAL 마일스톤이면 최종 경고 알림을 보낸다")
        void shouldSendFinalWarning() {
            MissionAutoEndWarningEvent event =
                    new MissionAutoEndWarningEvent(
                            "user-1", 100L, "미션", MissionAutoEndMilestone.FINAL);

            eventListener.handleMissionAutoEndWarning(event);

            verify(notificationService)
                    .sendNotification(
                            eq("user-1"),
                            eq(NotificationType.MISSION_AUTO_END_WARNING_FINAL),
                            eq(100L),
                            isNull(),
                            eq("미션"));
        }

        @Test
        @DisplayName("마일스톤이 null이면 FINAL로 폴백한다")
        void shouldFallbackToFinalWhenMilestoneNull() {
            MissionAutoEndWarningEvent event =
                    new MissionAutoEndWarningEvent("user-1", 100L, "미션", null);

            eventListener.handleMissionAutoEndWarning(event);

            verify(notificationService)
                    .sendNotification(
                            eq("user-1"),
                            eq(NotificationType.MISSION_AUTO_END_WARNING_FINAL),
                            eq(100L),
                            isNull(),
                            eq("미션"));
        }
    }

    @Nested
    @DisplayName("미션 댓글 이벤트 처리")
    class HandleMissionCommentTest {

        @Test
        @DisplayName("미션 댓글 이벤트 처리 시 미션 생성자에게 알림을 생성한다")
        void handleMissionComment_success_createsNotification() {
            MissionCommentEvent event =
                    new MissionCommentEvent(
                            TARGET_USER_ID,
                            MISSION_CREATOR_ID,
                            "댓글작성자닉네임",
                            100L,
                            "테스트 미션 제목",
                            LocalDateTime.now());
            eventListener.handleMissionComment(event);
            verify(notificationService)
                    .sendNotification(
                            eq(MISSION_CREATOR_ID), eq(NotificationType.COMMENT_ON_MY_MISSION),
                            eq(100L), isNull(),
                            eq("댓글작성자닉네임"), eq("테스트 미션 제목"));
        }
    }

    // ==================== 신고 ====================

    @Nested
    @DisplayName("handleContentReported 테스트")
    class HandleContentReportedTest {

        @Test
        @DisplayName("targetUserId가 있을 때 신고 당한 유저에게 알림을 생성한다")
        void handleContentReported_withTargetUserId_createsNotification() {
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID,
                            "FEED",
                            "feed-123",
                            TARGET_USER_ID,
                            "피드",
                            LocalDateTime.now());
            eventListener.handleContentReported(event);
            verify(notificationService).notifyContentReported(TARGET_USER_ID, "피드");
        }

        @Test
        @DisplayName("targetUserId가 null일 때 알림을 생성하지 않는다")
        void handleContentReported_withNullTargetUserId_doesNotCreateNotification() {
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID, "FEED", "feed-123", null, "피드", LocalDateTime.now());
            eventListener.handleContentReported(event);
            verify(notificationService, never()).notifyContentReported(anyString(), anyString());
        }

        @Test
        @DisplayName("GUILD 타입 신고 시 길드 마스터에게도 알림을 생성한다")
        void handleContentReported_guildType_notifiesGuildMaster() {
            Long guildId = 100L;
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID,
                            "GUILD",
                            String.valueOf(guildId),
                            TARGET_USER_ID,
                            "길드",
                            LocalDateTime.now());
            when(guildQueryFacadeService.getGuildMasterId(guildId)).thenReturn(GUILD_MASTER_ID);
            eventListener.handleContentReported(event);
            verify(notificationService).notifyContentReported(TARGET_USER_ID, "길드");
            verify(notificationService).notifyGuildContentReported(GUILD_MASTER_ID, "길드", guildId);
        }

        @Test
        @DisplayName("GUILD_NOTICE 타입 신고 시 길드 마스터에게도 알림을 생성한다")
        void handleContentReported_guildNoticeType_notifiesGuildMaster() {
            Long postId = 1L;
            Long guildId = 100L;
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID,
                            "GUILD_NOTICE",
                            String.valueOf(postId),
                            TARGET_USER_ID,
                            "길드 공지",
                            LocalDateTime.now());
            var postInfo =
                    new io.pinkspider.global.facade.dto.GuildPostInfo(guildId, GUILD_MASTER_ID);
            when(guildQueryFacadeService.getGuildInfoByPostId(postId)).thenReturn(postInfo);
            eventListener.handleContentReported(event);
            verify(notificationService).notifyContentReported(TARGET_USER_ID, "길드 공지");
            verify(notificationService)
                    .notifyGuildContentReported(GUILD_MASTER_ID, "길드 공지", guildId);
        }

        @Test
        @DisplayName("신고 당한 유저가 길드 마스터일 때 중복 알림을 생성하지 않는다")
        void handleContentReported_targetUserIsGuildMaster_noDuplicateNotification() {
            Long guildId = 100L;
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID,
                            "GUILD",
                            String.valueOf(guildId),
                            TARGET_USER_ID,
                            "길드",
                            LocalDateTime.now());
            when(guildQueryFacadeService.getGuildMasterId(guildId)).thenReturn(TARGET_USER_ID);
            eventListener.handleContentReported(event);
            verify(notificationService).notifyContentReported(TARGET_USER_ID, "길드");
            verify(notificationService, never())
                    .notifyGuildContentReported(anyString(), anyString(), anyLong());
        }

        @Test
        @DisplayName("FEED 타입 신고 시 길드 마스터 알림을 생성하지 않는다")
        void handleContentReported_feedType_noGuildMasterNotification() {
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID,
                            "FEED",
                            "feed-123",
                            TARGET_USER_ID,
                            "피드",
                            LocalDateTime.now());
            eventListener.handleContentReported(event);
            verify(notificationService).notifyContentReported(TARGET_USER_ID, "피드");
            verify(notificationService, never())
                    .notifyGuildContentReported(anyString(), anyString(), anyLong());
        }

        @Test
        @DisplayName("targetUserId가 공백이면 신고 대상 알림을 생성하지 않는다")
        void handleContentReported_blankTargetUserId_doesNotCreateNotification() {
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID, "FEED", "feed-123", "   ", "피드", LocalDateTime.now());
            eventListener.handleContentReported(event);
            verify(notificationService, never()).notifyContentReported(anyString(), anyString());
        }

        @Test
        @DisplayName("신고 대상 유저 알림 실패해도 길드 마스터 알림은 진행한다")
        void handleContentReported_targetNotifyFails_stillNotifiesGuildMaster() {
            Long guildId = 100L;
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID,
                            "GUILD",
                            String.valueOf(guildId),
                            TARGET_USER_ID,
                            "길드",
                            LocalDateTime.now());
            doThrow(new RuntimeException("fail"))
                    .when(notificationService)
                    .notifyContentReported(TARGET_USER_ID, "길드");
            when(guildQueryFacadeService.getGuildMasterId(guildId)).thenReturn(GUILD_MASTER_ID);
            eventListener.handleContentReported(event);
            verify(notificationService).notifyGuildContentReported(GUILD_MASTER_ID, "길드", guildId);
        }

        @Test
        @DisplayName("GUILD_NOTICE 신고에서 게시글 정보가 없으면 길드 마스터 알림을 생성하지 않는다")
        void handleContentReported_guildNoticeWithoutPostInfo_noGuildMasterNotification() {
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID,
                            "GUILD_NOTICE",
                            "1",
                            TARGET_USER_ID,
                            "길드 공지",
                            LocalDateTime.now());
            when(guildQueryFacadeService.getGuildInfoByPostId(1L)).thenReturn(null);
            eventListener.handleContentReported(event);
            verify(notificationService).notifyContentReported(TARGET_USER_ID, "길드 공지");
            verify(notificationService, never())
                    .notifyGuildContentReported(anyString(), anyString(), anyLong());
        }

        @Test
        @DisplayName("GUILD 신고의 targetId가 숫자가 아니면 파싱 실패를 삼키고 종료한다")
        void handleContentReported_guildInvalidId_swallowsParseError() {
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID,
                            "GUILD",
                            "not-a-number",
                            TARGET_USER_ID,
                            "길드",
                            LocalDateTime.now());
            eventListener.handleContentReported(event);
            verify(notificationService).notifyContentReported(TARGET_USER_ID, "길드");
            verify(notificationService, never())
                    .notifyGuildContentReported(anyString(), anyString(), anyLong());
        }

        @Test
        @DisplayName("길드 마스터 조회가 실패해도 예외를 전파하지 않는다")
        void handleContentReported_guildMasterLookupFails_swallowsError() {
            ContentReportedEvent event =
                    new ContentReportedEvent(
                            REPORTER_ID, "GUILD", "100", TARGET_USER_ID, "길드", LocalDateTime.now());
            when(guildQueryFacadeService.getGuildMasterId(100L))
                    .thenThrow(new RuntimeException("facade down"));
            eventListener.handleContentReported(event);
            verify(notificationService, never())
                    .notifyGuildContentReported(anyString(), anyString(), anyLong());
        }
    }

    // ==================== 구독 스티펜드 (LUT-489) ====================

    @Nested
    @DisplayName("구독 데일리 스티펜드 지급 이벤트 처리")
    class HandleSubscriptionStipendGrantedTest {

        @Test
        @DisplayName("지급일 epochDay 를 referenceId 로 스티펜드 알림을 생성한다 — 하루 1회 dedup 키")
        void handleSubscriptionStipendGranted_notifiesUser() {
            SubscriptionStipendGrantedEvent event =
                    new SubscriptionStipendGrantedEvent(TARGET_USER_ID, 20345L, 1);
            eventListener.handleSubscriptionStipendGranted(event);
            verify(notificationService)
                    .sendNotification(
                            eq(TARGET_USER_ID),
                            eq(NotificationType.SUBSCRIPTION_STIPEND),
                            eq(20345L),
                            isNull(),
                            eq(1));
        }

        @Test
        @DisplayName("알림 생성 중 예외가 발생해도 전파하지 않는다")
        void handleSubscriptionStipendGranted_exceptionNotPropagated() {
            doThrow(new RuntimeException("알림 생성 실패"))
                    .when(notificationService)
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
            SubscriptionStipendGrantedEvent event =
                    new SubscriptionStipendGrantedEvent(TARGET_USER_ID, 20345L, 1);
            eventListener.handleSubscriptionStipendGranted(event);
        }

        @Test
        @DisplayName("LUT-924: 방어된 날의 epochDay 를 referenceId 로, 남은 방어권 수를 문구 인자로 방어권 사용 알림을 만든다")
        void handlePracticeShieldUsed_notifiesUser() {
            PracticeShieldUsedEvent event = new PracticeShieldUsedEvent(TARGET_USER_ID, 20762L, 1);
            eventListener.handlePracticeShieldUsed(event);
            verify(notificationService)
                    .sendNotification(
                            eq(TARGET_USER_ID),
                            eq(NotificationType.PRACTICE_SHIELD_USED),
                            eq(20762L),
                            isNull(),
                            eq(1));
        }

        @Test
        @DisplayName("LUT-924: 방어권 사용 알림 생성 중 예외가 발생해도 전파하지 않는다")
        void handlePracticeShieldUsed_exceptionNotPropagated() {
            doThrow(new RuntimeException("알림 생성 실패"))
                    .when(notificationService)
                    .sendNotification(
                            anyString(), any(NotificationType.class), anyLong(), any(), any());
            eventListener.handlePracticeShieldUsed(
                    new PracticeShieldUsedEvent(TARGET_USER_ID, 20762L, 0));
        }
    }

    // ==================== LUT-590: 사진만 보낸 채팅·DM 미리보기 ====================

    @Nested
    @DisplayName("사진만 보낸 채팅·DM 푸시 미리보기 (LUT-590)")
    class PhotoOnlyPreviewTest {

        @SuppressWarnings("unchecked")
        private Function<Locale, Object[]> captureArgs(
                String recipient, NotificationType type, Long id) {
            ArgumentCaptor<Function<Locale, Object[]>> captor =
                    ArgumentCaptor.forClass(Function.class);
            verify(notificationService)
                    .sendLocalizedNotification(
                            eq(recipient), eq(type), eq(id), isNull(), captor.capture());
            return captor.getValue();
        }

        @Test
        @DisplayName("DM 본문이 비면 수신자 언어의 '사진을 보냈습니다' 로 보낸다")
        void dm_imageOnly_usesLocalizedPhotoText() {
            org.mockito.Mockito.when(
                            messageSource.getMessage(
                                    eq("notification.preview.photo"),
                                    isNull(),
                                    eq("notification.preview.photo"),
                                    eq(Locale.ENGLISH)))
                    .thenReturn("Sent a photo.");
            GuildDirectMessageEvent event =
                    new GuildDirectMessageEvent(
                            SENDER_ID,
                            "발송자",
                            100L,
                            5L,
                            77L,
                            null,
                            MEMBER_ID_1,
                            LocalDateTime.now());

            eventListener.handleGuildDirectMessage(event);

            Object[] args =
                    captureArgs(MEMBER_ID_1, NotificationType.GUILD_DM, 77L).apply(Locale.ENGLISH);
            assertThat(args).containsExactly("발송자", "Sent a photo.", "100", SENDER_ID);
            verify(notificationService, never())
                    .sendNotification(any(), any(), any(), any(), any(Object[].class));
        }

        @Test
        @DisplayName("길드 채팅 본문이 비면 수신자 언어의 '사진을 보냈습니다' 로 보낸다")
        void guildChat_imageOnly_usesLocalizedPhotoText() {
            org.mockito.Mockito.when(
                            messageSource.getMessage(
                                    eq("notification.preview.photo"),
                                    isNull(),
                                    eq("notification.preview.photo"),
                                    eq(Locale.KOREAN)))
                    .thenReturn("사진을 보냈습니다.");
            GuildChatMessageEvent event =
                    new GuildChatMessageEvent(
                            SENDER_ID,
                            "발송자",
                            100L,
                            "테스트길드",
                            88L,
                            "",
                            List.of(MEMBER_ID_1),
                            LocalDateTime.now());

            eventListener.handleGuildChatMessage(event);

            Object[] args =
                    captureArgs(MEMBER_ID_1, NotificationType.GUILD_CHAT, 88L).apply(Locale.KOREAN);
            assertThat(args).containsExactly("테스트길드", "발송자", "사진을 보냈습니다.", "100");
        }
    }

    // ==================== LUT-593: 레벨 보상 아이템 ====================

    @Nested
    @DisplayName("레벨 도달 보상 아이템 지급 알림 (LUT-593)")
    class HandleLevelRewardItemGrantedTest {

        @Test
        @SuppressWarnings("unchecked")
        @DisplayName("성장의 새싹 지급 이벤트 → ITEM_GRANTED 알림을 수신자 locale 아이템명으로 보낸다")
        void sendsItemGrantedWithLocalizedName() {
            LevelRewardItemGrantedEvent event =
                    new LevelRewardItemGrantedEvent(
                            "user-123", 6L, "성장의 새싹", "Sprout of Growth", "برعم النمو", "成長の芽", 5);

            eventListener.handleLevelRewardItemGranted(event);

            ArgumentCaptor<Function<Locale, Object[]>> captor =
                    ArgumentCaptor.forClass(Function.class);
            verify(notificationService)
                    .sendLocalizedNotification(
                            eq("user-123"),
                            eq(NotificationType.ITEM_GRANTED),
                            eq(6L),
                            isNull(),
                            captor.capture());
            Function<Locale, Object[]> args = captor.getValue();
            assertThat(args.apply(Locale.KOREAN)[0]).isEqualTo("성장의 새싹");
            assertThat(args.apply(Locale.ENGLISH)[0]).isEqualTo("Sprout of Growth");
            assertThat(args.apply(Locale.JAPANESE)[0]).isEqualTo("成長の芽");
            assertThat(args.apply(Locale.forLanguageTag("ar"))[0]).isEqualTo("برعم النمو");
        }
    }

    @Nested
    @DisplayName("탑 층 해제 이벤트 처리 (LUT-634)")
    class HandleTowerFloorUnlockedTest {

        @Test
        @DisplayName("referenceId=층 번호, 인자는 층 번호·수신자 locale 장소명·도달 레벨")
        void handleTowerFloorUnlocked_localizedFloorName() {
            TowerFloorUnlockedEvent event =
                    new TowerFloorUnlockedEvent(
                            TARGET_USER_ID,
                            3,
                            "별빛 천문대",
                            "Starlight Observatory",
                            null,
                            "星の天文台",
                            10);
            eventListener.handleTowerFloorUnlocked(event);

            @SuppressWarnings("unchecked")
            ArgumentCaptor<Function<Locale, Object[]>> captor =
                    ArgumentCaptor.forClass(Function.class);
            verify(notificationService)
                    .sendLocalizedNotification(
                            eq(TARGET_USER_ID),
                            eq(NotificationType.TOWER_FLOOR_UNLOCKED),
                            eq(3L),
                            isNull(),
                            captor.capture());
            Function<Locale, Object[]> args = captor.getValue();
            assertThat(args.apply(Locale.KOREAN)).containsExactly("3", "별빛 천문대", "10");
            assertThat(args.apply(Locale.ENGLISH))
                    .containsExactly("3", "Starlight Observatory", "10");
            assertThat(args.apply(Locale.JAPANESE)).containsExactly("3", "星の天文台", "10");
            // 아랍어 번역이 없으면 기본(한국어) 이름
            assertThat(args.apply(Locale.forLanguageTag("ar")))
                    .containsExactly("3", "별빛 천문대", "10");
        }

        @Test
        @DisplayName("알림 생성 실패는 삼킨다")
        void handleTowerFloorUnlocked_swallowsFailure() {
            doThrow(new RuntimeException("fail"))
                    .when(notificationService)
                    .sendLocalizedNotification(
                            anyString(),
                            eq(NotificationType.TOWER_FLOOR_UNLOCKED),
                            anyLong(),
                            isNull(),
                            any(Function.class));
            eventListener.handleTowerFloorUnlocked(
                    new TowerFloorUnlockedEvent(TARGET_USER_ID, 2, "이름", null, null, null, 5));
        }
    }

    // ==================== LUT-887: 선물하기 ====================

    @Nested
    @DisplayName("선물 도착·회수 알림 (LUT-887)")
    class HandleShopGiftTest {

        @SuppressWarnings("unchecked")
        private Function<Locale, Object[]> captureArgs(NotificationType type, Long giftId) {
            ArgumentCaptor<Function<Locale, Object[]>> captor =
                    ArgumentCaptor.forClass(Function.class);
            verify(notificationService)
                    .sendLocalizedNotification(
                            eq("recipient-1"), eq(type), eq(giftId), isNull(), captor.capture());
            return captor.getValue();
        }

        @Test
        @DisplayName(
                "선물 도착 → 받는 사람에게 GIFT_RECEIVED, referenceId=선물 ID, 인자는 보낸 사람·locale 아이템명·메시지 꼬리")
        void giftReceived_withMessage() {
            eventListener.handleShopGiftReceived(
                    new io.pinkspider.global.event.ShopGiftReceivedEvent(
                            "recipient-1",
                            501L,
                            "sender-1",
                            "보낸이",
                            7L,
                            "별빛 날개",
                            "Starlight Wings",
                            "أجنحة",
                            "星の翼",
                            " 생일 축하해 "));

            Function<Locale, Object[]> args = captureArgs(NotificationType.GIFT_RECEIVED, 501L);
            assertThat(args.apply(Locale.KOREAN))
                    .containsExactly("보낸이", "별빛 날개", " \u201C생일 축하해\u201D");
            assertThat(args.apply(Locale.ENGLISH)[1]).isEqualTo("Starlight Wings");
            assertThat(args.apply(Locale.JAPANESE)[1]).isEqualTo("星の翼");
            assertThat(args.apply(Locale.forLanguageTag("ar"))[1]).isEqualTo("أجنحة");
        }

        @Test
        @DisplayName("메시지가 없으면 꼬리는 빈 문자열, 닉네임·아이템명이 없어도 \"null\" 이 찍히지 않는다")
        void giftReceived_withoutMessage() {
            eventListener.handleShopGiftReceived(
                    new io.pinkspider.global.event.ShopGiftReceivedEvent(
                            "recipient-1",
                            502L,
                            "sender-1",
                            null,
                            7L,
                            null,
                            null,
                            null,
                            null,
                            null));

            Function<Locale, Object[]> args = captureArgs(NotificationType.GIFT_RECEIVED, 502L);
            assertThat(args.apply(Locale.KOREAN)).containsExactly("", "", "");
            assertThat(NotificationEventListener.giftMessageTail("   ")).isEmpty();
        }

        @Test
        @DisplayName("선물 회수 → 받는 사람에게 GIFT_REVOKED, referenceId=선물 ID, 인자는 locale 아이템명")
        void giftRevoked() {
            eventListener.handleShopGiftRevoked(
                    new io.pinkspider.global.event.ShopGiftRevokedEvent(
                            "recipient-1", 501L, 7L, "별빛 날개", "Starlight Wings", null, null));

            Function<Locale, Object[]> args = captureArgs(NotificationType.GIFT_REVOKED, 501L);
            assertThat(args.apply(Locale.KOREAN)).containsExactly("별빛 날개");
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("Starlight Wings");
            // 등록되지 않은 언어는 기본 이름으로
            assertThat(args.apply(Locale.JAPANESE)).containsExactly("별빛 날개");
        }

        @Test
        @DisplayName("회수된 선물의 아이템이 지워졌으면 이름은 빈 문자열")
        void giftRevoked_itemDeleted() {
            eventListener.handleShopGiftRevoked(
                    new io.pinkspider.global.event.ShopGiftRevokedEvent(
                            "recipient-1", 503L, 7L, null, null, null, null));

            Function<Locale, Object[]> args = captureArgs(NotificationType.GIFT_REVOKED, 503L);
            assertThat(args.apply(Locale.ENGLISH)).containsExactly("");
        }
    }

    // ==================== 알림 문장 안 사용자 글 번역 (LUT-941) ====================

    @Nested
    @DisplayName("LUT-941: 끼워 넣는 사용자 글을 받는 사람 언어로")
    class TranslateUserTextTest {

        @Test
        @DisplayName("길드 공지: 게시글 제목을 멤버마다 그 사람 언어로 번역해 넣는다")
        void bulletin_translatesPostTitle() {
            when(notificationService.recipientLocale("member-1")).thenReturn(Locale.ENGLISH);
            when(textTranslator.translateTitle(
                            ContentType.GUILD_POST, 10L, "중요 공지사항", Locale.ENGLISH))
                    .thenReturn("Important notice");

            eventListener.handleGuildBulletinCreated(
                    new GuildBulletinCreatedEvent(
                            "author-123", List.of("member-1"), 1L, "테스트 길드", 10L, "중요 공지사항"));

            verify(notificationService)
                    .sendNotification(
                            eq("member-1"),
                            eq(NotificationType.GUILD_BULLETIN),
                            eq(10L),
                            isNull(),
                            eq("테스트 길드"),
                            eq("Important notice"),
                            eq("1"));
        }

        @Test
        @DisplayName("DM: 본문 전체를 번역한 뒤 미리보기 길이(30자 + ...)로 자른다")
        void dm_translatesThenTruncates() {
            when(notificationService.recipientLocale(MEMBER_ID_1)).thenReturn(Locale.ENGLISH);
            when(textTranslator.translateMessage(
                            ContentType.DM, 77L, "오늘 저녁에 같이 달리기 할래요?", Locale.ENGLISH))
                    .thenReturn("Do you want to go running together this evening?");

            eventListener.handleGuildDirectMessage(
                    new GuildDirectMessageEvent(
                            SENDER_ID,
                            "발송자닉네임",
                            5L,
                            9L,
                            77L,
                            "오늘 저녁에 같이 달리기 할래요?",
                            MEMBER_ID_1,
                            LocalDateTime.now()));

            verify(notificationService)
                    .sendNotification(
                            eq(MEMBER_ID_1),
                            eq(NotificationType.GUILD_DM),
                            eq(77L),
                            isNull(),
                            eq("발송자닉네임"),
                            eq("Do you want to go running toge..."),
                            eq("5"),
                            eq(SENDER_ID));
        }

        @Test
        @DisplayName("길드 초대: 길드 이름을 받는 사람 언어로")
        void invite_translatesGuildName() {
            when(notificationService.recipientLocale(INVITEE_ID)).thenReturn(Locale.JAPANESE);
            when(textTranslator.translateTitle(ContentType.GUILD, 3L, "새벽 러닝 크루", Locale.JAPANESE))
                    .thenReturn("夜明けランニングクルー");

            eventListener.handleGuildInvitation(
                    new GuildInvitationEvent(
                            GUILD_MASTER_ID, INVITEE_ID, "마스터닉네임", 3L, "새벽 러닝 크루", 44L));

            verify(notificationService)
                    .sendNotification(
                            eq(INVITEE_ID),
                            eq(NotificationType.GUILD_INVITE),
                            eq(44L),
                            isNull(),
                            eq("마스터닉네임"),
                            eq("夜明けランニングクルー"));
        }

        @Test
        @DisplayName("미션 댓글: 미션 이름을 받는 사람 언어로")
        void missionComment_translatesTitle() {
            when(notificationService.recipientLocale(MISSION_CREATOR_ID))
                    .thenReturn(Locale.ENGLISH);
            when(textTranslator.translateTitle(ContentType.MISSION, 8L, "아침 운동", Locale.ENGLISH))
                    .thenReturn("Morning workout");

            eventListener.handleMissionComment(
                    new MissionCommentEvent(
                            TARGET_USER_ID,
                            MISSION_CREATOR_ID,
                            "댓글작성자닉네임",
                            8L,
                            "아침 운동",
                            LocalDateTime.now()));

            verify(notificationService)
                    .sendNotification(
                            eq(MISSION_CREATOR_ID),
                            eq(NotificationType.COMMENT_ON_MY_MISSION),
                            eq(8L),
                            isNull(),
                            eq("댓글작성자닉네임"),
                            eq("Morning workout"));
        }

        @Test
        @DisplayName("선물: 메시지를 받는 사람 언어로 번역해 꼬리에 넣는다")
        void gift_translatesMessage() {
            when(notificationService.recipientLocale("recipient-1")).thenReturn(Locale.ENGLISH);
            when(textTranslator.translateMessage(
                            ContentType.GIFT_MESSAGE, 501L, "생일 축하해", Locale.ENGLISH))
                    .thenReturn("Happy birthday");

            eventListener.handleShopGiftReceived(
                    new io.pinkspider.global.event.ShopGiftReceivedEvent(
                            "recipient-1",
                            501L,
                            "sender-1",
                            "보낸이",
                            7L,
                            "별빛 날개",
                            "Starlight Wings",
                            null,
                            null,
                            "생일 축하해"));

            ArgumentCaptor<Function<Locale, Object[]>> captor =
                    ArgumentCaptor.forClass(Function.class);
            verify(notificationService)
                    .sendLocalizedNotification(
                            eq("recipient-1"),
                            eq(NotificationType.GIFT_RECEIVED),
                            eq(501L),
                            isNull(),
                            captor.capture());
            assertThat(captor.getValue().apply(Locale.ENGLISH)[2])
                    .isEqualTo(" \u201CHappy birthday\u201D");
        }

        @Test
        @DisplayName("미리보기: 번역문이 없으면 이벤트의 미리보기, 30자를 넘으면 자른다")
        void previewOf() {
            assertThat(NotificationEventListener.previewOf(null, "원래 미리보기")).isEqualTo("원래 미리보기");
            assertThat(NotificationEventListener.previewOf(" ", "원래 미리보기")).isEqualTo("원래 미리보기");
            assertThat(NotificationEventListener.previewOf("short", "x")).isEqualTo("short");
            assertThat(NotificationEventListener.previewOf("a".repeat(31), "x"))
                    .isEqualTo("a".repeat(30) + "...");
        }
    }

    @Nested
    @DisplayName("길드 마스터 자동 승계 알림 (LUT-969)")
    class GuildMasterSuccessionTest {

        private static final Long GUILD_ID = 77L;
        private static final String NEW_MASTER_ID = "new-master-400";

        private io.pinkspider.global.event.GuildMasterSucceededEvent succeeded(
                String nickname, List<String> memberIds) {
            return new io.pinkspider.global.event.GuildMasterSucceededEvent(
                    NEW_MASTER_ID,
                    nickname,
                    GUILD_MASTER_ID,
                    GUILD_ID,
                    "새벽 러닝",
                    memberIds,
                    "INACTIVE");
        }

        @Test
        @DisplayName("예고: 오래 출석하지 않은 마스터에게 길드 이름(원문)과 남은 일수를 넘겨 알린다")
        void changeNotice_notifiesMaster() {
            eventListener.handleGuildMasterChangeNotice(
                    new io.pinkspider.global.event.GuildMasterChangeNoticeEvent(
                            GUILD_MASTER_ID, GUILD_ID, "새벽 러닝", 7));

            verify(notificationService)
                    .sendNotification(
                            eq(GUILD_MASTER_ID),
                            eq(NotificationType.GUILD_MASTER_CHANGE_NOTICE),
                            eq(GUILD_ID),
                            isNull(),
                            eq("새벽 러닝"),
                            eq("7"));
            // 자기 길드 이름은 번역하지 않는다
            verify(textTranslator, never()).translateTitle(any(), any(), any(), any());
        }

        @Test
        @DisplayName("승계: 새 마스터에게 한 건, 나머지 길드원에게 한 건씩 — 길드 이름은 받는 사람 언어로 바꾼다")
        void succeeded_notifiesNewMasterAndMembers() {
            // 받는 사람마다 언어를 묻는다 — 한 사람만 영어, 나머지는 정해 두지 않는다(그래서 lenient)
            lenient()
                    .when(notificationService.recipientLocale(MEMBER_ID_1))
                    .thenReturn(java.util.Locale.ENGLISH);
            lenient()
                    .when(
                            textTranslator.translateTitle(
                                    eq(io.pinkspider.global.translation.enums.ContentType.GUILD),
                                    eq(GUILD_ID),
                                    eq("새벽 러닝"),
                                    eq(java.util.Locale.ENGLISH)))
                    .thenReturn("Dawn Running");

            // 목록에 새 마스터가 섞여 와도 길드원 알림은 보내지 않는다
            eventListener.handleGuildMasterSucceeded(
                    succeeded("밥", List.of(MEMBER_ID_1, NEW_MASTER_ID, MEMBER_ID_2)));

            verify(notificationService)
                    .sendNotification(
                            eq(NEW_MASTER_ID),
                            eq(NotificationType.GUILD_MASTER_ASSIGNED),
                            eq(GUILD_ID),
                            isNull(),
                            eq("새벽 러닝"));
            verify(notificationService)
                    .sendNotification(
                            eq(MEMBER_ID_1),
                            eq(NotificationType.GUILD_MASTER_CHANGED),
                            eq(GUILD_ID),
                            isNull(),
                            eq("밥"),
                            eq("Dawn Running"));
            verify(notificationService)
                    .sendNotification(
                            eq(MEMBER_ID_2),
                            eq(NotificationType.GUILD_MASTER_CHANGED),
                            eq(GUILD_ID),
                            isNull(),
                            eq("밥"),
                            eq("새벽 러닝"));
            verify(notificationService, never())
                    .sendNotification(
                            eq(NEW_MASTER_ID),
                            eq(NotificationType.GUILD_MASTER_CHANGED),
                            any(),
                            any(),
                            any(),
                            any());
        }

        @Test
        @DisplayName("승계: 새 마스터 닉네임을 못 읽었거나 알릴 길드원 목록이 없으면 새 마스터에게만 알린다")
        void succeeded_withoutNicknameOrMembers_notifiesNewMasterOnly() {
            eventListener.handleGuildMasterSucceeded(succeeded(null, List.of(MEMBER_ID_1)));
            eventListener.handleGuildMasterSucceeded(succeeded(" ", List.of(MEMBER_ID_1)));
            eventListener.handleGuildMasterSucceeded(succeeded("밥", null));

            verify(notificationService, times(3))
                    .sendNotification(
                            eq(NEW_MASTER_ID),
                            eq(NotificationType.GUILD_MASTER_ASSIGNED),
                            eq(GUILD_ID),
                            isNull(),
                            eq("새벽 러닝"));
            verify(notificationService, never())
                    .sendNotification(
                            any(),
                            eq(NotificationType.GUILD_MASTER_CHANGED),
                            any(),
                            any(),
                            any(),
                            any());
        }

        @Test
        @DisplayName("승계: 새 마스터 알림이 실패해도 길드원 알림은 보낸다")
        void succeeded_newMasterFailure_stillNotifiesMembers() {
            doThrow(new RuntimeException("push down"))
                    .when(notificationService)
                    .sendNotification(
                            eq(NEW_MASTER_ID),
                            eq(NotificationType.GUILD_MASTER_ASSIGNED),
                            any(),
                            any(),
                            any());

            eventListener.handleGuildMasterSucceeded(succeeded("밥", List.of(MEMBER_ID_1)));

            verify(notificationService)
                    .sendNotification(
                            eq(MEMBER_ID_1),
                            eq(NotificationType.GUILD_MASTER_CHANGED),
                            eq(GUILD_ID),
                            isNull(),
                            eq("밥"),
                            eq("새벽 러닝"));
        }
    }
}
