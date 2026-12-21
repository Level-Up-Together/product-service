package io.pinkspider.leveluptogethermvp.userservice.mypage.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.domain.ContentReviewChecker;
import io.pinkspider.global.enums.ReportTargetType;
import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.event.UserProfileChangedEvent;
import io.pinkspider.global.event.UserWithdrawnEvent;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.dto.GuildMembershipInfo;
import io.pinkspider.global.facade.dto.InProgressMissionDto;
import io.pinkspider.global.facade.dto.PracticeStreakDto;
import io.pinkspider.global.facade.dto.TitleChangeResultDto;
import io.pinkspider.global.facade.dto.UserExperienceDto;
import io.pinkspider.global.facade.dto.UserStatsDto;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.global.translation.TranslationCacheIds;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.global.translation.message.UserMessageTranslator;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.application.UserLevelConfigCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.domain.entity.UserLevelConfig;
import io.pinkspider.leveluptogethermvp.userservice.core.application.UserExistsCacheService;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.entity.Friendship;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.enums.FriendshipStatus;
import io.pinkspider.leveluptogethermvp.userservice.friend.infrastructure.FriendshipRepository;
import io.pinkspider.leveluptogethermvp.userservice.mypage.application.exception.CountrySettingException;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.CountrySettingRequest;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.CountrySettingResponse;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.MyPageResponse;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.MyPageResponse.ProfileInfo;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.ProfileUpdateRequest;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.PublicProfileResponse;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.TitleChangeRequest;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.TitleChangeResponse;
import io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto.UserTitleListResponse;
import io.pinkspider.leveluptogethermvp.userservice.oauth.application.MultiDeviceTokenService;
import io.pinkspider.leveluptogethermvp.userservice.profile.application.UserProfileCacheService;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums.UserStatus;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class MyPageServiceTest {

    @Mock private UserRepository userRepository;

    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    @Mock private FriendshipRepository friendshipRepository;

    @Mock private UserLevelConfigCacheService userLevelConfigCacheService;

    @Mock private ProfileImageStorageService profileImageStorageService;

    @Mock private GuildQueryFacade guildQueryFacadeService;

    @Mock private io.pinkspider.global.facade.MissionQueryFacade missionQueryFacadeService;

    @Mock private MissionCategoryService missionCategoryService;

    @Mock private ContentReviewChecker contentReviewChecker;

    @Mock private ApplicationEventPublisher eventPublisher;

    @Mock private UserMessageTranslator userMessageTranslator;

    @Mock private TranslationService translationService;

    @Mock private MissionTitleTranslationSource missionTitleTranslationSource;

    @Mock private UserProfileCacheService userProfileCacheService;

    @Mock private UserExistsCacheService userExistsCacheService;

    @Mock private MultiDeviceTokenService multiDeviceTokenService;

    @Mock
    private io.pinkspider.leveluptogethermvp.userservice.oauth.application.SocialUnlinkService
            socialUnlinkService;

    @InjectMocks private MyPageService myPageService;

    private static final String TEST_USER_ID = "test-user-123";

    private Users createTestUser(String userId, String nickname) {
        Users user =
                Users.builder()
                        .nickname(nickname)
                        .email(userId + "@test.com")
                        .bio("테스트 자기소개")
                        .build();
        setId(user, userId);
        try {
            java.lang.reflect.Field createdAtField =
                    Users.class.getSuperclass().getDeclaredField("createdAt");
            createdAtField.setAccessible(true);
            createdAtField.set(user, LocalDateTime.now().minusDays(30));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return user;
    }

    private UserTitleDto createTestUserTitleDto(
            Long id,
            String userId,
            Long titleId,
            String name,
            TitleRarity rarity,
            TitlePosition positionType,
            boolean isEquipped,
            TitlePosition equippedPosition) {
        return new UserTitleDto(
                id,
                userId,
                titleId,
                name,
                null,
                null,
                null,
                name + " 설명",
                null,
                null,
                null,
                rarity,
                positionType,
                null,
                null,
                isEquipped,
                equippedPosition,
                null);
    }

    /** LUT-370: 다국어 칭호명이 채워진 DTO — nameEn/nameAr/nameJa 매핑 회귀 검증용 */
    private UserTitleDto createLocalizedUserTitleDto(Long id, TitlePosition position) {
        return new UserTitleDto(
                id,
                TEST_USER_ID,
                id,
                "용감한",
                "Brave",
                "شجاع",
                "勇敢な",
                "설명",
                null,
                null,
                null,
                TitleRarity.RARE,
                position,
                "#FF0000",
                null,
                true,
                position,
                null);
    }

    private UserStatsDto createDefaultUserStats(String userId) {
        return new UserStatsDto(null, userId, 0, 0, 0, 0, 0, null, 0, 0, 0L, 0, 0L, 0);
    }

    /** LUT-257: 진행중 미션 DTO 생성 헬퍼 */
    private InProgressMissionDto createInProgressMissionDto(String visibility, String guildId) {
        return new InProgressMissionDto(
                100L, 10L, "운동", "달리기", visibility, guildId, LocalDateTime.now());
    }

    /** getPublicProfile 공통 스텁 설정 */
    private void stubPublicProfileDefaults(String userId) {
        when(gamificationQueryFacadeService.getEquippedTitlesByUserId(userId))
                .thenReturn(Collections.emptyList());
        when(gamificationQueryFacadeService.getUserLevel(userId)).thenReturn(1);
        when(gamificationQueryFacadeService.getOrCreateUserStats(userId))
                .thenReturn(createDefaultUserStats(userId));
        when(gamificationQueryFacadeService.countUserTitles(userId)).thenReturn(0L);
        // QA-221: 함께한 일수 = 출석일 수
        when(gamificationQueryFacadeService.countAttendanceDays(userId)).thenReturn(1L);
        // LUT-555: 연속 출석 일수
        when(gamificationQueryFacadeService.getCurrentAttendanceStreak(userId)).thenReturn(0);
        when(guildQueryFacadeService.getUserGuildMemberships(userId))
                .thenReturn(Collections.emptyList());
    }

    @Nested
    @DisplayName("getMyPage 테스트")
    class GetMyPageTest {

        @Test
        @DisplayName("마이페이지 정보를 조회한다")
        void getMyPage_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(5);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(null, TEST_USER_ID, 1, 0, 0, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(3L);
            when(userLevelConfigCacheService.getLevelConfigByLevel(2))
                    .thenReturn(UserLevelConfig.builder().requiredExp(100).build());
            when(gamificationQueryFacadeService.calculateRankingPercentile(0L)).thenReturn(50.0);
            // LUT-723: 방어 반영 연속 실천 + 남은 방어권·마지막 방어일
            java.time.LocalDate shielded = java.time.LocalDate.of(2026, 11, 3);
            when(gamificationQueryFacadeService.getPracticeStreak(TEST_USER_ID))
                    .thenReturn(new PracticeStreakDto(4, 9, shielded.plusDays(1), 1, shielded));

            // when
            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getProfile()).isNotNull();
            assertThat(result.getExperience()).isNotNull();
            assertThat(result.getUserInfo()).isNotNull();
            assertThat(result.getUserInfo().getPracticeStreakDays()).isEqualTo(4);
            assertThat(result.getUserInfo().getPracticeShieldsRemaining()).isEqualTo(1);
            assertThat(result.getUserInfo().getLastPracticeShieldDate()).isEqualTo(shielded);
        }

        @org.junit.jupiter.params.ParameterizedTest(name = "누적 완료 {0} → has_completed_mission {1}")
        @org.junit.jupiter.params.provider.CsvSource(
                value = {"NULL, false", "0, false", "1, true", "12, true"},
                nullValues = "NULL")
        @DisplayName("LUT-782: 미션을 한 번이라도 완료했는가")
        void getMyPage_hasCompletedMission(Integer completions, boolean expected) {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(null, TEST_USER_ID, 1, 0, 0, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(
                            new UserStatsDto(
                                    null,
                                    TEST_USER_ID,
                                    completions,
                                    0,
                                    0,
                                    0,
                                    0,
                                    null,
                                    0,
                                    0,
                                    0L,
                                    0,
                                    0L,
                                    0));
            when(userLevelConfigCacheService.getLevelConfigByLevel(2))
                    .thenReturn(UserLevelConfig.builder().requiredExp(100).build());

            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            assertThat(result.getUserInfo().getHasCompletedMission()).isEqualTo(expected);
        }

        @Test
        @DisplayName("존재하지 않는 사용자 조회 시 예외가 발생한다")
        void getMyPage_userNotFound_throwsException() {
            // given
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> myPageService.getMyPage(TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "USER_001");
        }
    }

    @Nested
    @DisplayName("getPublicProfile 테스트")
    class GetPublicProfileTest {

        @Test
        @DisplayName("공개 프로필을 조회한다")
        void getPublicProfile_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getUserId()).isEqualTo(TEST_USER_ID);
            assertThat(result.getIsOwner()).isFalse();
        }

        @Test
        @DisplayName("LUT-340: 친구 수가 프로필 응답에 포함된다")
        void getPublicProfile_includesFriendsCount() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(7);

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getFriendsCount()).isEqualTo(7);
        }

        @Test
        @DisplayName("LUT-555: 연속 출석 일수는 출석 체인(파사드) 값이 프로필 응답에 그대로 실린다")
        void getPublicProfile_includesConsecutiveDays() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(gamificationQueryFacadeService.getCurrentAttendanceStreak(TEST_USER_ID))
                    .thenReturn(23);

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getConsecutiveDays()).isEqualTo(23);
            // user_stats 의 streak 이 아니라 출석 체인 전용 파사드를 쓴다
            verify(gamificationQueryFacadeService).getCurrentAttendanceStreak(TEST_USER_ID);
        }

        @Test
        @DisplayName("LUT-717: 공개 프로필에 연속 실천(현재·최장)이 실리고 조회 실패는 0 으로 보인다")
        void getPublicProfile_practiceStreak() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(gamificationQueryFacadeService.getPracticeStreak(TEST_USER_ID))
                    .thenReturn(new PracticeStreakDto(5, 12, java.time.LocalDate.now()));

            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            assertThat(result.getPracticeStreakDays()).isEqualTo(5);
            assertThat(result.getMaxPracticeStreakDays()).isEqualTo(12);

            // 조회 실패 → 0 (프로필은 열린다)
            when(gamificationQueryFacadeService.getPracticeStreak(TEST_USER_ID))
                    .thenThrow(new RuntimeException("gamification down"));
            PublicProfileResponse fallback = myPageService.getPublicProfile(TEST_USER_ID, null);
            assertThat(fallback.getPracticeStreakDays()).isZero();
            assertThat(fallback.getMaxPracticeStreakDays()).isZero();
        }

        @Test
        @DisplayName("LUT-340: 친구 수는 조회자가 아닌 프로필 주인 기준으로 집계된다")
        void getPublicProfile_friendsCountOfTargetUser() {
            // given
            String viewerId = "viewer-user-id";
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(3);

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            // then
            assertThat(result.getFriendsCount()).isEqualTo(3);
            verify(friendshipRepository).countFriends(TEST_USER_ID);
            verify(friendshipRepository, never()).countFriends(viewerId);
        }

        @Test
        @DisplayName("LUT-340: 친구가 없으면 친구 수는 0이다")
        void getPublicProfile_noFriends_returnsZero() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getFriendsCount()).isZero();
        }

        @Test
        @DisplayName("본인 프로필 조회 시 isOwner가 true이다")
        void getPublicProfile_isOwner() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID);

            // then
            assertThat(result.getIsOwner()).isTrue();
            // LUT-937: 본인 프로필의 자기소개는 원문 — 번역하지 않는다
            assertThat(result.getTranslation()).isNull();
            verifyNoInteractions(userMessageTranslator);
        }

        @Test
        @DisplayName("LUT-937: 다른 사람 프로필의 자기소개를 읽는 사람 언어로 번역해 싣는다")
        void getPublicProfile_translatesBio() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            long cacheId = TranslationCacheIds.ofString(TEST_USER_ID);
            TranslationInfo translated = TranslationInfo.translated("Test bio", "ko", "en");
            when(userMessageTranslator.translate(
                            ContentType.USER_BIO, Map.of(cacheId, "테스트 자기소개"), "en"))
                    .thenReturn(Map.of(cacheId, translated));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, "viewer-1", "en");

            assertThat(result.getTranslation()).isEqualTo(translated);
            assertThat(result.getBio()).isEqualTo("테스트 자기소개");
        }

        /** LUT-945: 공개 길드 하나에 든 프로필 — 길드 이름 번역 테스트용 */
        private void stubProfileWithGuild(GuildMembershipInfo guild) {
            when(userRepository.findById(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUser(TEST_USER_ID, "테스터")));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            when(gamificationQueryFacadeService.countAttendanceDays(TEST_USER_ID)).thenReturn(1L);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(guild));
            when(guildQueryFacadeService.isGuildPublic(guild.guildId())).thenReturn(true);
            when(guildQueryFacadeService.countActiveMembersByGuildIds(List.of(guild.guildId())))
                    .thenReturn(Map.of(guild.guildId(), 3));
        }

        @Test
        @DisplayName("LUT-945: 길드 이름을 읽는 사람 언어로 번역해 길드마다 싣는다 (길드 화면과 같은 캐시)")
        void getPublicProfile_translatesGuildNames() {
            stubProfileWithGuild(new GuildMembershipInfo(5L, "새벽 러닝 크루", null, 2, true, false));
            TranslationInfo translated =
                    TranslationInfo.translated("Dawn Running Crew", null, "ko", "en");
            when(translationService.translateContents(
                            ContentType.GUILD,
                            List.of(new TranslationService.BatchItem(5L, "새벽 러닝 크루", "", "ko")),
                            "en"))
                    .thenReturn(Map.of(5L, translated));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, "viewer-1", "en");

            assertThat(result.getGuilds().get(0).getTranslation()).isEqualTo(translated);
            assertThat(result.getGuilds().get(0).getName()).isEqualTo("새벽 러닝 크루");
        }

        @Test
        @DisplayName("LUT-945: 내 프로필에서 내가 마스터인 길드는 원문 — 번역하지 않는다")
        void getPublicProfile_ownMasterGuild_keepsOriginal() {
            stubProfileWithGuild(new GuildMembershipInfo(5L, "새벽 러닝 크루", null, 2, true, false));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID, "en");

            assertThat(result.getGuilds().get(0).getTranslation()).isNull();
            verifyNoInteractions(translationService);
        }

        @Test
        @DisplayName("LUT-945: 내 프로필이어도 마스터가 아닌 길드는 번역한다")
        void getPublicProfile_ownMemberGuild_translates() {
            stubProfileWithGuild(new GuildMembershipInfo(6L, "朝活クラブ", null, 2, false, false));
            when(translationService.translateContents(eq(ContentType.GUILD), any(), eq("ko")))
                    .thenReturn(
                            Map.of(6L, TranslationInfo.translated("아침 활동 클럽", null, "ja", "ko")));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID, "ko");

            assertThat(result.getGuilds().get(0).getTranslation().getTitle()).isEqualTo("아침 활동 클럽");
        }

        @Test
        @DisplayName("LUT-945: 길드 이름 번역이 실패해도 프로필은 원문으로 응답한다")
        void getPublicProfile_guildTranslationFails_keepsProfile() {
            stubProfileWithGuild(new GuildMembershipInfo(5L, "새벽 러닝 크루", null, 2, false, false));
            when(translationService.translateContents(any(), any(), any()))
                    .thenThrow(new RuntimeException("google down"));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, "viewer-1", "en");

            assertThat(result.getGuilds()).hasSize(1);
            assertThat(result.getGuilds().get(0).getTranslation()).isNull();
        }

        @Test
        @DisplayName("LUT-937: 자기소개가 비어 있으면 번역하지 않는다")
        void getPublicProfile_blankBio_noTranslation() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            user.updateBio("  ");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, "viewer-1", "en");

            assertThat(result.getTranslation()).isNull();
            verifyNoInteractions(userMessageTranslator);
        }

        @Test
        @DisplayName("친구 요청이 거절된 경우 프로필 조회가 정상 동작한다")
        void getPublicProfile_rejectedFriendship_success() {
            // given
            String currentUserId = "current-user-123";
            Users user = createTestUser(TEST_USER_ID, "테스터");

            Friendship rejectedFriendship =
                    Friendship.builder()
                            .userId(currentUserId)
                            .friendId(TEST_USER_ID)
                            .status(FriendshipStatus.REJECTED)
                            .build();
            setId(rejectedFriendship, 1L);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(currentUserId, TEST_USER_ID))
                    .thenReturn(Optional.of(rejectedFriendship));

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, currentUserId);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getUserId()).isEqualTo(TEST_USER_ID);
            assertThat(result.getIsOwner()).isFalse();
            // REJECTED 상태에서는 friendshipStatus가 "NONE"으로 반환되어야 함
            assertThat(result.getFriendshipStatus()).isEqualTo("NONE");
        }

        @Test
        @DisplayName("차단된 경우 프로필 조회 시 BLOCKED 상태가 반환된다")
        void getPublicProfile_blockedFriendship_returnsBlockedStatus() {
            // given
            String currentUserId = "current-user-123";
            Users user = createTestUser(TEST_USER_ID, "테스터");

            Friendship blockedFriendship =
                    Friendship.builder()
                            .userId(currentUserId)
                            .friendId(TEST_USER_ID)
                            .status(FriendshipStatus.BLOCKED)
                            .build();
            setId(blockedFriendship, 1L);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(currentUserId, TEST_USER_ID))
                    .thenReturn(Optional.of(blockedFriendship));

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, currentUserId);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getFriendshipStatus()).isEqualTo("BLOCKED");
        }

        @Test
        @DisplayName("친구 관계가 없는 경우 NONE 상태가 반환된다")
        void getPublicProfile_noFriendship_returnsNoneStatus() {
            // given
            String currentUserId = "current-user-123";
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(currentUserId, TEST_USER_ID))
                    .thenReturn(Optional.empty());

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, currentUserId);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getFriendshipStatus()).isEqualTo("NONE");
        }

        @Test
        @DisplayName("친구 관계 조회 중 예외 발생해도 프로필 조회는 성공한다")
        void getPublicProfile_friendshipQueryError_stillReturnsProfile() {
            // given
            String currentUserId = "current-user-123";
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(currentUserId, TEST_USER_ID))
                    .thenThrow(new RuntimeException("Database connection error"));

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, currentUserId);

            // then - 예외가 발생해도 프로필은 반환되어야 함
            assertThat(result).isNotNull();
            assertThat(result.getUserId()).isEqualTo(TEST_USER_ID);
            // 예외 발생 시 기본값 NONE으로 처리
            assertThat(result.getFriendshipStatus()).isEqualTo("NONE");
        }

        @Test
        @DisplayName("ACCEPTED 상태면 ACCEPTED가 반환된다")
        void getPublicProfile_acceptedFriendship_returnsAcceptedStatus() {
            // given
            String currentUserId = "current-user-123";
            Users user = createTestUser(TEST_USER_ID, "테스터");

            Friendship acceptedFriendship =
                    Friendship.builder()
                            .userId(currentUserId)
                            .friendId(TEST_USER_ID)
                            .status(FriendshipStatus.ACCEPTED)
                            .build();
            setId(acceptedFriendship, 1L);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(currentUserId, TEST_USER_ID))
                    .thenReturn(Optional.of(acceptedFriendship));

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, currentUserId);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getFriendshipStatus()).isEqualTo("ACCEPTED");
        }

        @Test
        @DisplayName("내가 보낸 PENDING 요청이면 PENDING_SENT가 반환된다")
        void getPublicProfile_pendingSent_returnsPendingSentStatus() {
            // given
            String currentUserId = "current-user-123";
            Users user = createTestUser(TEST_USER_ID, "테스터");

            // currentUserId가 요청자, TEST_USER_ID가 수신자
            Friendship pendingFriendship =
                    Friendship.builder()
                            .userId(currentUserId)
                            .friendId(TEST_USER_ID)
                            .status(FriendshipStatus.PENDING)
                            .build();
            setId(pendingFriendship, 1L);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(currentUserId, TEST_USER_ID))
                    .thenReturn(Optional.of(pendingFriendship));

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, currentUserId);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getFriendshipStatus()).isEqualTo("PENDING_SENT");
        }

        @Test
        @DisplayName("내가 받은 PENDING 요청이면 PENDING_RECEIVED와 friendRequestId가 반환된다")
        void getPublicProfile_pendingReceived_returnsPendingReceivedStatus() {
            // given
            String currentUserId = "current-user-123";
            Users user = createTestUser(TEST_USER_ID, "테스터");

            // TEST_USER_ID가 요청자, currentUserId가 수신자
            Friendship pendingFriendship =
                    Friendship.builder()
                            .userId(TEST_USER_ID)
                            .friendId(currentUserId)
                            .status(FriendshipStatus.PENDING)
                            .build();
            setId(pendingFriendship, 99L);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(currentUserId, TEST_USER_ID))
                    .thenReturn(Optional.of(pendingFriendship));

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, currentUserId);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getFriendshipStatus()).isEqualTo("PENDING_RECEIVED");
            assertThat(result.getFriendRequestId()).isEqualTo(99L);
        }
    }

    @Nested
    @DisplayName("LUT-257: getPublicProfile 진행중 미션 노출 판정 테스트")
    class GetPublicProfileInProgressMissionTest {

        @Test
        @DisplayName("진행중인 미션이 없으면 in_progress_mission이 null이다")
        void noInProgressMission_returnsNull() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.empty());

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID);

            // then
            assertThat(result.getInProgressMission()).isNull();
        }

        @Test
        @DisplayName("본인 조회 시 PRIVATE 미션도 전부 노출된다")
        void owner_privateMission_fullyVisible() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PRIVATE", null)));

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID);

            // then
            var mission = result.getInProgressMission();
            assertThat(mission).isNotNull();
            assertThat(mission.getIsVisible()).isTrue();
            assertThat(mission.getMissionId()).isEqualTo(100L);
            assertThat(mission.getTitle()).isEqualTo("달리기");
            assertThat(mission.getVisibility()).isEqualTo("PRIVATE");
        }

        @Test
        @DisplayName("LUT-946: 보이는 진행 중 미션은 이름을 읽는 사람 언어로 번역해 싣는다")
        void visibleMission_translatesTitle() {
            String viewerId = "viewer-1";
            when(userRepository.findById(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUser(TEST_USER_ID, "테스터")));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PUBLIC", null)));
            TranslationInfo translated = TranslationInfo.translated("Running", null, "ko", "en");
            when(missionTitleTranslationSource.translateTitles(List.of(100L), viewerId, "en"))
                    .thenReturn(Map.of(100L, translated));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, viewerId, "en");

            assertThat(result.getInProgressMission().getTranslation()).isEqualTo(translated);
            assertThat(result.getInProgressMission().getTitle()).isEqualTo("달리기");
        }

        @Test
        @DisplayName("LUT-946: 가려진 진행 중 미션은 번역하지 않는다")
        void hiddenMission_notTranslated() {
            String viewerId = "viewer-1";
            when(userRepository.findById(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUser(TEST_USER_ID, "테스터")));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PRIVATE", null)));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, viewerId, "en");

            assertThat(result.getInProgressMission().getIsVisible()).isFalse();
            assertThat(result.getInProgressMission().getTranslation()).isNull();
            verifyNoInteractions(missionTitleTranslationSource);
        }

        @Test
        @DisplayName("LUT-946: 미션 이름 번역이 실패해도 진행 중 미션은 원문으로 내려간다")
        void translationFails_keepsMission() {
            String viewerId = "viewer-1";
            when(userRepository.findById(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUser(TEST_USER_ID, "테스터")));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PUBLIC", null)));
            when(missionTitleTranslationSource.translateTitles(any(), any(), any()))
                    .thenThrow(new RuntimeException("google down"));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, viewerId, "en");

            assertThat(result.getInProgressMission().getTitle()).isEqualTo("달리기");
            assertThat(result.getInProgressMission().getTranslation()).isNull();
        }

        @Test
        @DisplayName("타인이 PUBLIC 미션을 조회하면 노출된다")
        void stranger_publicMission_visible() {
            // given
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PUBLIC", null)));

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            // then
            var mission = result.getInProgressMission();
            assertThat(mission.getIsVisible()).isTrue();
            assertThat(mission.getMissionId()).isEqualTo(100L);
        }

        @Test
        @DisplayName("친구가 FRIENDS_ONLY 미션을 조회하면 노출된다")
        void friend_friendsOnlyMission_visible() {
            // given
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            Friendship friendship =
                    Friendship.builder()
                            .userId(viewerId)
                            .friendId(TEST_USER_ID)
                            .status(FriendshipStatus.ACCEPTED)
                            .build();
            setId(friendship, 1L);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.of(friendship));
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("FRIENDS_ONLY", null)));

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            // then
            assertThat(result.getInProgressMission().getIsVisible()).isTrue();
        }

        @Test
        @DisplayName("친구가 아니면 FRIENDS_ONLY 미션은 마스킹되지만 카테고리는 유지된다")
        void nonFriend_friendsOnlyMission_masked() {
            // given
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("FRIENDS_ONLY", null)));

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            // then
            var mission = result.getInProgressMission();
            assertThat(mission.getIsVisible()).isFalse();
            assertThat(mission.getMissionId()).isNull();
            assertThat(mission.getTitle()).isNull();
            // LUT-283: 카테고리는 마스킹되지 않고 항상 내려간다
            assertThat(mission.getCategoryId()).isEqualTo(10L);
            assertThat(mission.getCategoryName()).isEqualTo("운동");
            // visibility/startedAt은 마스킹되지 않고 유지된다
            assertThat(mission.getVisibility()).isEqualTo("FRIENDS_ONLY");
            assertThat(mission.getStartedAt()).isNotNull();
        }

        @Test
        @DisplayName("같은 길드 소속이면 GUILD_ONLY 미션이 노출된다")
        void sameGuild_guildOnlyMission_visible() {
            // given
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            GuildMembershipInfo sharedGuild =
                    new GuildMembershipInfo(5L, "공유 길드", null, 1, false, false);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            when(gamificationQueryFacadeService.countAttendanceDays(TEST_USER_ID)).thenReturn(1L);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(sharedGuild));
            when(guildQueryFacadeService.isGuildPublic(5L)).thenReturn(true);
            when(guildQueryFacadeService.countActiveMembersByGuildIds(List.of(5L)))
                    .thenReturn(java.util.Map.of(5L, 3));
            when(guildQueryFacadeService.getUserGuildMemberships(viewerId))
                    .thenReturn(List.of(sharedGuild));
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("GUILD_ONLY", "5")));

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            // then
            assertThat(result.getInProgressMission().getIsVisible()).isTrue();
        }

        @Test
        @DisplayName("다른 길드 소속이면 GUILD_ONLY 미션은 마스킹된다")
        void differentGuild_guildOnlyMission_masked() {
            // given
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            GuildMembershipInfo targetGuild =
                    new GuildMembershipInfo(5L, "타겟 길드", null, 1, false, false);
            GuildMembershipInfo viewerGuild =
                    new GuildMembershipInfo(9L, "뷰어 길드", null, 1, false, false);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            when(gamificationQueryFacadeService.countAttendanceDays(TEST_USER_ID)).thenReturn(1L);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(targetGuild));
            when(guildQueryFacadeService.isGuildPublic(5L)).thenReturn(true);
            when(guildQueryFacadeService.countActiveMembersByGuildIds(List.of(5L)))
                    .thenReturn(java.util.Map.of(5L, 3));
            when(guildQueryFacadeService.getUserGuildMemberships(viewerId))
                    .thenReturn(List.of(viewerGuild));
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("GUILD_ONLY", "5")));

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            // then
            assertThat(result.getInProgressMission().getIsVisible()).isFalse();
        }

        @Test
        @DisplayName("FRIENDS_AND_GUILD: 친구이기만 해도(길드 무관) 노출된다")
        void friendsAndGuild_friendOnly_visible() {
            // given
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            Friendship friendship =
                    Friendship.builder()
                            .userId(viewerId)
                            .friendId(TEST_USER_ID)
                            .status(FriendshipStatus.ACCEPTED)
                            .build();
            setId(friendship, 1L);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.of(friendship));
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("FRIENDS_AND_GUILD", null)));

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            // then
            assertThat(result.getInProgressMission().getIsVisible()).isTrue();
        }

        @Test
        @DisplayName("비로그인 조회자에게 PUBLIC 미션은 노출된다")
        void anonymous_publicMission_visible() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PUBLIC", null)));

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getInProgressMission().getIsVisible()).isTrue();
            verify(friendshipRepository, never()).findFriendship(anyString(), anyString());
        }

        @Test
        @DisplayName("비로그인 조회자에게 FRIENDS_ONLY 미션은 마스킹된다")
        void anonymous_friendsOnlyMission_masked() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("FRIENDS_ONLY", null)));

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getInProgressMission().getIsVisible()).isFalse();
            assertThat(result.getInProgressMission().getTitle()).isNull();
            // LUT-283: 비로그인 조회자에게도 카테고리는 내려간다
            assertThat(result.getInProgressMission().getCategoryName()).isEqualTo("운동");
        }

        @Test
        @DisplayName("진행중 미션 조회 실패 시 in_progress_mission은 null이고 프로필은 정상 반환된다")
        void facadeException_inProgressMissionNullButProfileSucceeds() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenThrow(new RuntimeException("facade error"));

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getInProgressMission()).isNull();
        }

        @Test
        @DisplayName("locale과 categoryId가 있으면 카테고리명이 현지화된다")
        void localizedCategoryName_appliedWhenLocaleAndCategoryIdPresent() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PRIVATE", null)));

            MissionCategoryResponse category =
                    MissionCategoryResponse.builder()
                            .id(10L)
                            .name("운동")
                            .nameEn("Exercise")
                            .isActive(true)
                            .build();
            when(missionCategoryService.getCategory(10L)).thenReturn(category);

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID, "en");

            // then
            assertThat(result.getInProgressMission().getCategoryName()).isEqualTo("Exercise");
        }

        @Test
        @DisplayName("LUT-283: 마스킹된 미션도 카테고리명은 현지화되어 내려간다")
        void maskedMission_categoryNameStillLocalized() {
            // given
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PRIVATE", null)));

            MissionCategoryResponse category =
                    MissionCategoryResponse.builder()
                            .id(10L)
                            .name("운동")
                            .nameEn("Exercise")
                            .isActive(true)
                            .build();
            when(missionCategoryService.getCategory(10L)).thenReturn(category);

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, viewerId, "en");

            // then: 미션명은 마스킹, 카테고리명은 현지화되어 유지
            var mission = result.getInProgressMission();
            assertThat(mission.getIsVisible()).isFalse();
            assertThat(mission.getTitle()).isNull();
            assertThat(mission.getCategoryName()).isEqualTo("Exercise");
        }

        @Test
        @DisplayName("카테고리 조회 실패 시 스냅샷 카테고리명으로 폴백한다")
        void localizedCategoryName_fallsBackOnException() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PRIVATE", null)));
            when(missionCategoryService.getCategory(10L))
                    .thenThrow(new IllegalArgumentException("not found"));

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID, "en");

            // then: 스냅샷 이름("운동")으로 폴백
            assertThat(result.getInProgressMission().getCategoryName()).isEqualTo("운동");
        }
    }

    @Nested
    @DisplayName("updateBio 테스트")
    class UpdateBioTest {

        @Test
        @DisplayName("자기소개를 업데이트한다")
        void updateBio_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            String newBio = "새로운 자기소개";

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            ProfileInfo result = myPageService.updateBio(TEST_USER_ID, newBio);

            // then
            assertThat(result).isNotNull();
            verify(userRepository).save(any(Users.class));
            // LUT-937: 고친 자기소개의 옛 번역문을 지운다
            verify(eventPublisher)
                    .publishEvent(
                            TranslationInvalidatedEvent.of(
                                    ContentType.USER_BIO,
                                    TranslationCacheIds.ofString(TEST_USER_ID)));
        }

        @Test
        @DisplayName("LUT-937: 같은 자기소개로 저장하면 번역문을 지우지 않는다")
        void updateBio_same_keepsTranslation() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            myPageService.updateBio(TEST_USER_ID, "테스트 자기소개");

            verify(eventPublisher, never()).publishEvent(any(TranslationInvalidatedEvent.class));
        }

        @Test
        @DisplayName("자기소개가 200자를 초과하면 예외가 발생한다")
        void updateBio_tooLong_throwsException() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            String longBio = "a".repeat(201);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when & then
            assertThatThrownBy(() -> myPageService.updateBio(TEST_USER_ID, longBio))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "BIO_001");
        }
    }

    @Nested
    @DisplayName("updateProfileImage 테스트")
    class UpdateProfileImageTest {

        @Test
        @DisplayName("프로필 이미지 URL을 업데이트한다")
        void updateProfileImage_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            ProfileUpdateRequest request = new ProfileUpdateRequest();
            TestReflectionUtils.setField(
                    request, "profileImageUrl", "https://example.com/new-image.jpg");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(3);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            ProfileInfo result = myPageService.updateProfileImage(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            verify(userRepository).save(any(Users.class));
            verify(userProfileCacheService).evictUserProfileCache(TEST_USER_ID);
            verify(eventPublisher).publishEvent(any(UserProfileChangedEvent.class));
        }
    }

    @Nested
    @DisplayName("getUserTitles 테스트")
    class GetUserTitlesTest {

        @Test
        @DisplayName("보유 칭호 목록을 조회한다")
        void getUserTitles_success() {
            // given
            UserTitleDto userTitle =
                    createTestUserTitleDto(
                            1L,
                            TEST_USER_ID,
                            1L,
                            "테스트 칭호",
                            TitleRarity.COMMON,
                            TitlePosition.LEFT,
                            true,
                            TitlePosition.LEFT);

            when(gamificationQueryFacadeService.getUserTitlesWithTitleInfo(TEST_USER_ID))
                    .thenReturn(List.of(userTitle));

            // when
            UserTitleListResponse result = myPageService.getUserTitles(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getTotalCount()).isEqualTo(1);
            assertThat(result.getEquippedLeftId()).isEqualTo(1L);
        }

        @Test
        @DisplayName("칭호가 없으면 빈 목록을 반환한다")
        void getUserTitles_empty() {
            // given
            when(gamificationQueryFacadeService.getUserTitlesWithTitleInfo(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            // when
            UserTitleListResponse result = myPageService.getUserTitles(TEST_USER_ID);

            // then
            assertThat(result.getTotalCount()).isEqualTo(0);
            assertThat(result.getTitles()).isEmpty();
        }
    }

    @Nested
    @DisplayName("isNicknameAvailable 테스트")
    class IsNicknameAvailableTest {

        @Test
        @DisplayName("사용 가능한 닉네임이면 true를 반환한다")
        void isNicknameAvailable_true() {
            // given
            when(userRepository.existsByNicknameIgnoreCaseAndIdNot("새닉네임", TEST_USER_ID))
                    .thenReturn(false);

            // when
            boolean result = myPageService.isNicknameAvailable("새닉네임", TEST_USER_ID);

            // then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("이미 사용 중인 닉네임이면 false를 반환한다")
        void isNicknameAvailable_false() {
            // given
            when(userRepository.existsByNicknameIgnoreCaseAndIdNot("기존닉네임", TEST_USER_ID))
                    .thenReturn(true);

            // when
            boolean result = myPageService.isNicknameAvailable("기존닉네임", TEST_USER_ID);

            // then
            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("null이나 빈 문자열이면 false를 반환한다")
        void isNicknameAvailable_nullOrEmpty() {
            // when & then
            assertThat(myPageService.isNicknameAvailable(null, TEST_USER_ID)).isFalse();
            assertThat(myPageService.isNicknameAvailable("", TEST_USER_ID)).isFalse();
            assertThat(myPageService.isNicknameAvailable("   ", TEST_USER_ID)).isFalse();
        }

        @Test
        @DisplayName("LUT-705: 방문객 이름(방문객·Visitor)으로 시작하면 중복이 아니어도 false")
        void isNicknameAvailable_reserved() {
            assertThat(myPageService.isNicknameAvailable("방문객1", TEST_USER_ID)).isFalse();
            assertThat(myPageService.isNicknameAvailable("Visitor7", null)).isFalse();
        }
    }

    @Nested
    @DisplayName("updateNickname 테스트")
    class UpdateNicknameTest {

        @Test
        @DisplayName("닉네임을 변경한다")
        void updateNickname_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            String newNickname = "새닉네임";

            when(userRepository.existsByNicknameIgnoreCaseAndIdNot(newNickname, TEST_USER_ID))
                    .thenReturn(false);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.saveAndFlush(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(5);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            ProfileInfo result = myPageService.updateNickname(TEST_USER_ID, newNickname);

            // then
            assertThat(result).isNotNull();
            verify(userRepository).saveAndFlush(any(Users.class));
            verify(userProfileCacheService).evictUserProfileCache(TEST_USER_ID);
            verify(eventPublisher).publishEvent(any(UserProfileChangedEvent.class));
        }

        @Test
        @DisplayName("영문 닉네임으로 변경할 수 있다")
        void updateNickname_english_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            String englishNickname = "TestUser";
            when(userRepository.existsByNicknameIgnoreCaseAndIdNot(englishNickname, TEST_USER_ID))
                    .thenReturn(false);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.saveAndFlush(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            ProfileInfo result = myPageService.updateNickname(TEST_USER_ID, englishNickname);

            // then
            assertThat(result).isNotNull();
            verify(userRepository).saveAndFlush(any(Users.class));
        }

        @Test
        @DisplayName("아랍어 닉네임으로 변경할 수 있다")
        void updateNickname_arabic_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            String arabicNickname = "محمد";
            when(userRepository.existsByNicknameIgnoreCaseAndIdNot(arabicNickname, TEST_USER_ID))
                    .thenReturn(false);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.saveAndFlush(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            ProfileInfo result = myPageService.updateNickname(TEST_USER_ID, arabicNickname);

            // then
            assertThat(result).isNotNull();
            verify(userRepository).saveAndFlush(any(Users.class));
        }

        @Test
        @DisplayName("한글, 영문, 숫자 혼합 닉네임으로 변경할 수 있다")
        void updateNickname_mixed_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            String mixedNickname = "테스트User1";
            when(userRepository.existsByNicknameIgnoreCaseAndIdNot(mixedNickname, TEST_USER_ID))
                    .thenReturn(false);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.saveAndFlush(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            ProfileInfo result = myPageService.updateNickname(TEST_USER_ID, mixedNickname);

            // then
            assertThat(result).isNotNull();
            verify(userRepository).saveAndFlush(any(Users.class));
        }

        @Test
        @DisplayName("닉네임이 2자 미만이면 예외가 발생한다")
        void updateNickname_tooShort_throwsException() {
            // when & then
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, "a"))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_003");
        }

        @Test
        @DisplayName("LUT-705: 방문객 이름으로 시작하는 닉네임은 NICKNAME_006")
        void updateNickname_reserved_throwsException() {
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, "방문객1"))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_006");
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, "VISITOR12"))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_006");
        }

        @Test
        @DisplayName("닉네임이 10자를 초과하면 예외가 발생한다")
        void updateNickname_tooLong_throwsException() {
            // when & then
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, "a".repeat(11)))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_004");
        }

        @Test
        @DisplayName("닉네임에 특수문자가 포함되면 예외가 발생한다")
        void updateNickname_invalidCharacters_throwsException() {
            // when & then
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, "test@#$"))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_005");
        }

        @Test
        @DisplayName("이미 사용 중인 닉네임이면 예외가 발생한다")
        void updateNickname_duplicate_throwsException() {
            // given
            when(userRepository.existsByNicknameIgnoreCaseAndIdNot("중복닉네임", TEST_USER_ID))
                    .thenReturn(true);

            // when & then
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, "중복닉네임"))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_001");
        }

        @Test
        @DisplayName("LUT-873: 동시에 들어온 같은 닉네임으로 DB 유니크 인덱스에 걸리면 NICKNAME_001 로 돌려준다")
        void updateNickname_uniqueIndexViolation_throwsNicknameTaken() {
            // given — 검사는 통과했지만 저장 순간 다른 요청이 먼저 들어온 경우
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.existsByNicknameIgnoreCaseAndIdNot("Kiki", TEST_USER_ID))
                    .thenReturn(false);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.saveAndFlush(any(Users.class)))
                    .thenThrow(
                            new org.springframework.dao.DataIntegrityViolationException(
                                    "could not execute statement",
                                    new RuntimeException(
                                            "duplicate key value violates unique constraint"
                                                    + " \"uk_users_nickname_lower\"")));

            // when & then
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, "Kiki"))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_001");
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("LUT-873: 닉네임 인덱스가 아닌 제약 위반은 그대로 던진다")
        void updateNickname_otherConstraintViolation_rethrown() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.existsByNicknameIgnoreCaseAndIdNot("Kiki", TEST_USER_ID))
                    .thenReturn(false);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.saveAndFlush(any(Users.class)))
                    .thenThrow(
                            new org.springframework.dao.DataIntegrityViolationException(
                                    "could not execute statement",
                                    new RuntimeException("violates constraint \"users_pkey\"")));

            // when & then
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, "Kiki"))
                    .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        }
    }

    @Nested
    @DisplayName("needsNicknameSetup 테스트")
    class NeedsNicknameSetupTest {

        @Test
        @DisplayName("닉네임이 설정되지 않았으면 true를 반환한다")
        void needsNicknameSetup_true() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            TestReflectionUtils.setField(user, "nicknameSet", false);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when
            boolean result = myPageService.needsNicknameSetup(TEST_USER_ID);

            // then
            assertThat(result).isTrue();
        }
    }

    @Nested
    @DisplayName("changeTitles 테스트")
    class ChangeTitlesTest {

        @Test
        @DisplayName("칭호를 변경한다")
        void changeTitles_success() {
            // given
            UserTitleDto leftUserTitle =
                    createTestUserTitleDto(
                            1L,
                            TEST_USER_ID,
                            1L,
                            "좌측칭호",
                            TitleRarity.COMMON,
                            TitlePosition.LEFT,
                            true,
                            TitlePosition.LEFT);
            UserTitleDto rightUserTitle =
                    createTestUserTitleDto(
                            2L,
                            TEST_USER_ID,
                            2L,
                            "우측칭호",
                            TitleRarity.RARE,
                            TitlePosition.RIGHT,
                            true,
                            TitlePosition.RIGHT);

            TitleChangeRequest request = new TitleChangeRequest();
            TestReflectionUtils.setField(request, "leftUserTitleId", 1L);
            TestReflectionUtils.setField(request, "rightUserTitleId", 2L);

            when(gamificationQueryFacadeService.changeTitles(TEST_USER_ID, 1L, 2L))
                    .thenReturn(new TitleChangeResultDto(leftUserTitle, rightUserTitle));

            // when
            TitleChangeResponse result = myPageService.changeTitles(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getMessage()).isEqualTo("칭호가 변경되었습니다.");
            verify(gamificationQueryFacadeService).changeTitles(TEST_USER_ID, 1L, 2L);
        }

        @Test
        @DisplayName("LUT-370: 칭호 변경 응답에 다국어 칭호명(nameEn/nameAr/nameJa)이 매핑된다")
        void changeTitles_mapsLocalizedTitleNames() {
            // given
            UserTitleDto leftUserTitle = createLocalizedUserTitleDto(1L, TitlePosition.LEFT);
            UserTitleDto rightUserTitle = createLocalizedUserTitleDto(2L, TitlePosition.RIGHT);

            TitleChangeRequest request = new TitleChangeRequest();
            TestReflectionUtils.setField(request, "leftUserTitleId", 1L);
            TestReflectionUtils.setField(request, "rightUserTitleId", 2L);

            when(gamificationQueryFacadeService.changeTitles(TEST_USER_ID, 1L, 2L))
                    .thenReturn(new TitleChangeResultDto(leftUserTitle, rightUserTitle));

            // when
            TitleChangeResponse result = myPageService.changeTitles(TEST_USER_ID, request);

            // then
            assertThat(result.getLeftTitle().getNameEn()).isEqualTo("Brave");
            assertThat(result.getLeftTitle().getNameAr()).isEqualTo("شجاع");
            // nameJa 매핑 누락 시 일본어 유저의 칭호가 한국어로 폴백되던 결함 (LUT-370)
            assertThat(result.getLeftTitle().getNameJa()).isEqualTo("勇敢な");
            assertThat(result.getRightTitle().getNameJa()).isEqualTo("勇敢な");
        }

        @Test
        @DisplayName("좌측과 우측에 같은 칭호를 설정하면 예외가 발생한다")
        void changeTitles_sameTitles_throwsException() {
            // given
            TitleChangeRequest request = new TitleChangeRequest();
            TestReflectionUtils.setField(request, "leftUserTitleId", 1L);
            TestReflectionUtils.setField(request, "rightUserTitleId", 1L);

            when(gamificationQueryFacadeService.changeTitles(TEST_USER_ID, 1L, 1L))
                    .thenThrow(new CustomException("TITLE_001", "좌측과 우측에 같은 칭호를 설정할 수 없습니다."));

            // when & then
            assertThatThrownBy(() -> myPageService.changeTitles(TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "TITLE_001");
        }

        @Test
        @DisplayName("다른 사용자의 칭호를 장착하려고 하면 예외가 발생한다")
        void changeTitles_notOwner_throwsException() {
            // given
            TitleChangeRequest request = new TitleChangeRequest();
            TestReflectionUtils.setField(request, "leftUserTitleId", 1L);
            TestReflectionUtils.setField(request, "rightUserTitleId", 2L);

            when(gamificationQueryFacadeService.changeTitles(TEST_USER_ID, 1L, 2L))
                    .thenThrow(new CustomException("TITLE_003", "본인의 칭호만 장착할 수 있습니다."));

            // when & then
            assertThatThrownBy(() -> myPageService.changeTitles(TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "TITLE_003");
        }
    }

    @Nested
    @DisplayName("uploadProfileImage 테스트")
    class UploadProfileImageTest {

        @Test
        @DisplayName("유효하지 않은 이미지 파일이면 예외가 발생한다")
        void uploadProfileImage_invalidFile_throwsException() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            MockMultipartFile invalidFile =
                    new MockMultipartFile("file", "test.txt", "text/plain", "content".getBytes());

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(profileImageStorageService.isValidImage(invalidFile)).thenReturn(false);

            // when & then
            assertThatThrownBy(() -> myPageService.uploadProfileImage(TEST_USER_ID, invalidFile))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "PROFILE_002");
        }

        @Test
        @DisplayName("유효한 이미지를 업로드하면 프로필이 업데이트된다")
        void uploadProfileImage_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            MockMultipartFile validFile =
                    new MockMultipartFile(
                            "file", "test.jpg", "image/jpeg", "image content".getBytes());
            String newImageUrl = "/uploads/profile/test-user-123/new-image.jpg";

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(profileImageStorageService.isValidImage(validFile)).thenReturn(true);
            when(profileImageStorageService.store(validFile, TEST_USER_ID)).thenReturn(newImageUrl);
            when(userRepository.save(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(2);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            ProfileInfo result = myPageService.uploadProfileImage(TEST_USER_ID, validFile);

            // then
            assertThat(result).isNotNull();
            verify(profileImageStorageService).store(validFile, TEST_USER_ID);
            verify(userRepository).save(any(Users.class));
            verify(userProfileCacheService).evictUserProfileCache(TEST_USER_ID);
            verify(eventPublisher).publishEvent((Object) any());
        }

        @Test
        @DisplayName("기존 이미지가 있으면 삭제 후 새 이미지를 저장한다")
        void uploadProfileImage_deleteOldImage() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            String oldImageUrl = "/uploads/profile/test-user-123/old-image.jpg";
            TestReflectionUtils.setField(user, "picture", oldImageUrl);

            MockMultipartFile validFile =
                    new MockMultipartFile(
                            "file", "new.jpg", "image/jpeg", "image content".getBytes());
            String newImageUrl = "/uploads/profile/test-user-123/new-image.jpg";

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(profileImageStorageService.isValidImage(validFile)).thenReturn(true);
            when(profileImageStorageService.store(validFile, TEST_USER_ID)).thenReturn(newImageUrl);
            when(userRepository.save(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            myPageService.uploadProfileImage(TEST_USER_ID, validFile);

            // then
            verify(profileImageStorageService).delete(oldImageUrl);
            verify(profileImageStorageService).store(validFile, TEST_USER_ID);
        }
    }

    @Nested
    @DisplayName("withdrawUser 테스트")
    class WithdrawUserTest {

        @Test
        @DisplayName("회원 탈퇴를 처리한다")
        void withdrawUser_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            myPageService.withdrawUser(TEST_USER_ID);

            // then
            verify(userRepository).save(any(Users.class));
            verify(multiDeviceTokenService).logoutAllDevices(TEST_USER_ID);
            verify(userExistsCacheService).evictUserExistsCache(TEST_USER_ID);
            verify(userProfileCacheService).evictUserProfileCache(TEST_USER_ID);
            // LUT-476: 탈퇴 시 소셜 연동 해제 시도 (best-effort)
            verify(socialUnlinkService).unlinkOnWithdrawal(user);
            // LUT-937: 탈퇴는 자기소개를 지운다 — 그 번역문도 지운다
            verify(eventPublisher)
                    .publishEvent(
                            TranslationInvalidatedEvent.of(
                                    ContentType.USER_BIO,
                                    TranslationCacheIds.ofString(TEST_USER_ID)));
        }

        @Test
        @DisplayName("탈퇴 시 크로스 서비스 정리용 UserWithdrawnEvent를 발행한다 (LUT-287)")
        void withdrawUser_publishesUserWithdrawnEvent() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            myPageService.withdrawUser(TEST_USER_ID);

            // then
            ArgumentCaptor<UserWithdrawnEvent> captor =
                    ArgumentCaptor.forClass(UserWithdrawnEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().userId()).isEqualTo(TEST_USER_ID);
        }

        @Test
        @DisplayName("이미 탈퇴한 사용자면 예외가 발생한다")
        void withdrawUser_alreadyWithdrawn_throwsException() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            TestReflectionUtils.setField(user, "status", UserStatus.WITHDRAWN);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when & then
            assertThatThrownBy(() -> myPageService.withdrawUser(TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "USER_002");
        }

        @Test
        @DisplayName("어드민 즉시 탈퇴는 일반 탈퇴와 같은 정리를 하고 재가입 cool-down 면제를 표시한다 (LUT-584)")
        void withdrawUserByAdmin_marksCooldownExempt() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            myPageService.withdrawUserByAdmin(TEST_USER_ID, 7L, "운영 요청");

            // then
            assertThat(user.getStatus()).isEqualTo(UserStatus.WITHDRAWN);
            assertThat(user.isWithdrawalCooldownExempt()).isTrue();
            assertThat(user.getWithdrawnAt()).isNotNull();
            verify(socialUnlinkService).unlinkOnWithdrawal(user);
            verify(multiDeviceTokenService).logoutAllDevices(TEST_USER_ID);
            verify(userExistsCacheService).evictUserExistsCache(TEST_USER_ID);
            verify(userProfileCacheService).evictUserProfileCache(TEST_USER_ID);
            ArgumentCaptor<UserWithdrawnEvent> captor =
                    ArgumentCaptor.forClass(UserWithdrawnEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().userId()).isEqualTo(TEST_USER_ID);
        }

        @Test
        @DisplayName("일반 탈퇴는 재가입 cool-down 면제를 표시하지 않는다 (LUT-584 회귀)")
        void withdrawUser_doesNotMarkCooldownExempt() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            myPageService.withdrawUser(TEST_USER_ID);

            // then
            assertThat(user.getStatus()).isEqualTo(UserStatus.WITHDRAWN);
            assertThat(user.isWithdrawalCooldownExempt()).isFalse();
        }

        @Test
        @DisplayName("어드민 즉시 탈퇴도 이미 탈퇴한 사용자면 USER_002 예외 (LUT-584)")
        void withdrawUserByAdmin_alreadyWithdrawn_throwsException() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            TestReflectionUtils.setField(user, "status", UserStatus.WITHDRAWN);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when & then
            assertThatThrownBy(() -> myPageService.withdrawUserByAdmin(TEST_USER_ID, 7L, null))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "USER_002");
        }

        @Test
        @DisplayName("탈퇴 시 프로필 이미지가 있으면 삭제한다")
        void withdrawUser_deletesProfileImage() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            String pictureUrl = "/uploads/profile/test-user-123/image.jpg";
            TestReflectionUtils.setField(user, "picture", pictureUrl);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            myPageService.withdrawUser(TEST_USER_ID);

            // then
            verify(profileImageStorageService).delete(pictureUrl);
        }

        @Test
        @DisplayName("탈퇴 시 프로필 이미지가 없으면 삭제를 호출하지 않는다")
        void withdrawUser_noProfileImage_doesNotDelete() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            // picture는 null

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when
            myPageService.withdrawUser(TEST_USER_ID);

            // then
            verify(profileImageStorageService, never()).delete(anyString());
        }

        @Test
        @DisplayName("존재하지 않는 사용자 탈퇴 시 예외가 발생한다")
        void withdrawUser_userNotFound_throwsException() {
            // given
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> myPageService.withdrawUser(TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "USER_001");
        }
    }

    @Nested
    @DisplayName("buildExperienceInfo 분기 테스트")
    class BuildExperienceInfoTest {

        @Test
        @DisplayName("currentExp가 null이면 0으로 처리한다")
        void buildExperienceInfo_currentExpNull_treatedAsZero() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);
            // currentExp = null
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(
                                    null, TEST_USER_ID, 5, null, 200, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            when(userLevelConfigCacheService.getLevelConfigByLevel(6))
                    .thenReturn(UserLevelConfig.builder().requiredExp(300).build());
            when(gamificationQueryFacadeService.calculateRankingPercentile(0L)).thenReturn(50.0);

            // when
            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            // then
            assertThat(result.getExperience().getCurrentExp()).isNull();
            assertThat(result.getExperience().getExpForPercentage()).isEqualTo(0);
            assertThat(result.getExperience().getExpPercentage()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("nextLevelConfig가 null이고 currentConfig도 null이면 기본 공식을 사용한다")
        void buildExperienceInfo_bothConfigNull_usesDefaultFormula() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(
                                    null, TEST_USER_ID, 10, 50, 500, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            // nextLevelConfig = null
            when(userLevelConfigCacheService.getLevelConfigByLevel(11)).thenReturn(null);
            // currentConfig = null
            when(userLevelConfigCacheService.getLevelConfigByLevel(10)).thenReturn(null);
            when(gamificationQueryFacadeService.calculateRankingPercentile(0L)).thenReturn(50.0);

            // when
            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            // then
            // 기본 공식: 100 + (10 - 1) * 50 = 550
            assertThat(result.getExperience().getNextLevelRequiredExp()).isEqualTo(550);
        }

        @Test
        @DisplayName("nextLevelConfig가 null이지만 currentConfig가 있으면 currentConfig를 사용한다")
        void buildExperienceInfo_nextConfigNull_usesCurrentConfig() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(
                                    null, TEST_USER_ID, 10, 50, 500, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            // nextLevelConfig = null
            when(userLevelConfigCacheService.getLevelConfigByLevel(11)).thenReturn(null);
            // currentConfig has requiredExp
            when(userLevelConfigCacheService.getLevelConfigByLevel(10))
                    .thenReturn(UserLevelConfig.builder().requiredExp(450).build());
            when(gamificationQueryFacadeService.calculateRankingPercentile(0L)).thenReturn(50.0);

            // when
            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            // then
            assertThat(result.getExperience().getNextLevelRequiredExp()).isEqualTo(450);
        }

        @Test
        @DisplayName("nextLevelConfig requiredExp가 0이면 currentConfig로 폴백한다")
        void buildExperienceInfo_nextConfigZeroExp_fallbackToCurrentConfig() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(
                                    null, TEST_USER_ID, 3, 50, 150, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            // nextLevelConfig exists but requiredExp = 0
            when(userLevelConfigCacheService.getLevelConfigByLevel(4))
                    .thenReturn(UserLevelConfig.builder().requiredExp(0).build());
            // currentConfig with valid requiredExp
            when(userLevelConfigCacheService.getLevelConfigByLevel(3))
                    .thenReturn(UserLevelConfig.builder().requiredExp(200).build());
            when(gamificationQueryFacadeService.calculateRankingPercentile(0L)).thenReturn(50.0);

            // when
            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            // then
            assertThat(result.getExperience().getNextLevelRequiredExp()).isEqualTo(200);
        }

        @Test
        @DisplayName("expPercentage가 100을 초과하면 100으로 제한한다")
        void buildExperienceInfo_expPercentageCappedAt100() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);
            // currentExp > nextLevelRequiredExp
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(
                                    null, TEST_USER_ID, 1, 150, 150, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            when(userLevelConfigCacheService.getLevelConfigByLevel(2))
                    .thenReturn(UserLevelConfig.builder().requiredExp(100).build());
            when(gamificationQueryFacadeService.calculateRankingPercentile(0L)).thenReturn(50.0);

            // when
            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            // then
            assertThat(result.getExperience().getExpPercentage()).isEqualTo(100.0);
        }
    }

    @Nested
    @DisplayName("buildUserInfo 분기 테스트")
    class BuildUserInfoTest {

        @Test
        @DisplayName("QA-221: 함께한 일수는 경과일이 아닌 출석일 수를 사용한다 (createdAt null 이어도 동일)")
        void buildUserInfo_daysSinceJoined_usesAttendanceCount() {
            // given
            Users user = Users.builder().nickname("테스터").email(TEST_USER_ID + "@test.com").build();
            setId(user, TEST_USER_ID);
            // createdAt을 null로 유지 (set하지 않음)

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(null, TEST_USER_ID, 1, 0, 0, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            // QA-221: 가입 42일차여도 출석은 5일이면 함께한 일수는 5
            when(gamificationQueryFacadeService.countAttendanceDays(TEST_USER_ID)).thenReturn(5L);
            when(userLevelConfigCacheService.getLevelConfigByLevel(2))
                    .thenReturn(UserLevelConfig.builder().requiredExp(100).build());
            when(gamificationQueryFacadeService.calculateRankingPercentile(0L)).thenReturn(50.0);

            // when
            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            // then
            assertThat(result.getUserInfo().getDaysSinceJoined()).isEqualTo(5L);
            // 총 출석 = 출석 기록 수 (함께한 일수와 같은 값)
            assertThat(result.getUserInfo().getTotalAttendanceDays()).isEqualTo(5L);
        }

        @Test
        @DisplayName("QA-158: clearedMissionBooksCount 는 MissionQueryFacade 의 유니크 클리어 카운트를 사용한다")
        void buildUserInfo_clearedMissionBooksCount_fromFacade() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(null, TEST_USER_ID, 1, 0, 0, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            when(userLevelConfigCacheService.getLevelConfigByLevel(2))
                    .thenReturn(UserLevelConfig.builder().requiredExp(100).build());
            when(gamificationQueryFacadeService.calculateRankingPercentile(0L)).thenReturn(50.0);
            // facade 가 유니크 카운트 3 을 반환
            when(missionQueryFacadeService.countClearedMissionBookTemplates(TEST_USER_ID))
                    .thenReturn(3);

            // when
            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            // then
            assertThat(result.getUserInfo().getClearedMissionBooksCount()).isEqualTo(3);
            org.mockito.Mockito.verify(missionQueryFacadeService)
                    .countClearedMissionBookTemplates(TEST_USER_ID);
        }
    }

    @Nested
    @DisplayName("getPublicProfile 칭호 분기 테스트")
    class GetPublicProfileTitleTest {

        @Test
        @DisplayName("LEFT와 RIGHT 칭호가 모두 있을 때 정상 조회된다")
        void getPublicProfile_leftAndRightTitle() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            UserTitleDto leftTitle =
                    createTestUserTitleDto(
                            1L,
                            TEST_USER_ID,
                            1L,
                            "용감한",
                            TitleRarity.RARE,
                            TitlePosition.LEFT,
                            true,
                            TitlePosition.LEFT);
            UserTitleDto rightTitle =
                    createTestUserTitleDto(
                            2L,
                            TEST_USER_ID,
                            2L,
                            "전사",
                            TitleRarity.EPIC,
                            TitlePosition.RIGHT,
                            true,
                            TitlePosition.RIGHT);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftTitle, rightTitle));
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(10);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(5L);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getLeftTitle()).isNotNull();
            assertThat(result.getLeftTitle().getName()).isEqualTo("용감한");
            assertThat(result.getRightTitle()).isNotNull();
            assertThat(result.getRightTitle().getName()).isEqualTo("전사");
        }

        @Test
        @DisplayName("LUT-370: 공개 프로필 칭호에 다국어 칭호명(nameEn/nameAr/nameJa)이 매핑된다")
        void getPublicProfile_mapsLocalizedTitleNames() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            UserTitleDto leftTitle = createLocalizedUserTitleDto(1L, TitlePosition.LEFT);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftTitle));
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(10);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(1L);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getLeftTitle().getNameEn()).isEqualTo("Brave");
            assertThat(result.getLeftTitle().getNameAr()).isEqualTo("شجاع");
            // nameJa 매핑 누락 시 일본어 유저의 칭호가 한국어로 폴백되던 결함 (LUT-370)
            assertThat(result.getLeftTitle().getNameJa()).isEqualTo("勇敢な");
        }

        @Test
        @DisplayName("길드 멤버십이 있을 때 길드 정보가 포함된다")
        void getPublicProfile_withGuildMemberships() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            GuildMembershipInfo guild =
                    new GuildMembershipInfo(
                            1L, "테스트길드", "https://example.com/guild.jpg", 5, false, false);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(5);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(2L);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(guild));
            when(guildQueryFacadeService.isGuildPublic(1L)).thenReturn(true);
            when(guildQueryFacadeService.countActiveMembersByGuildIds(List.of(1L)))
                    .thenReturn(java.util.Map.of(1L, 12));

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getGuilds()).hasSize(1);
            assertThat(result.getGuilds().get(0).getName()).isEqualTo("테스트길드");
            assertThat(result.getGuilds().get(0).getMemberCount()).isEqualTo(12);
        }

        @Test
        @DisplayName("LUT-722: 비공개 길드는 프로필 응답에서 빠진다(본인이 봐도) — 공개 길드만, 비공개만이면 빈 목록")
        void getPublicProfile_excludesPrivateGuilds() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            GuildMembershipInfo open = new GuildMembershipInfo(1L, "공개길드", null, 5, false, false);
            GuildMembershipInfo secret = new GuildMembershipInfo(2L, "비공개길드", null, 3, true, false);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(5);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(open, secret));
            when(guildQueryFacadeService.isGuildPublic(1L)).thenReturn(true);
            when(guildQueryFacadeService.isGuildPublic(2L)).thenReturn(false);
            when(guildQueryFacadeService.countActiveMembersByGuildIds(List.of(1L)))
                    .thenReturn(java.util.Map.of(1L, 7));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID);

            assertThat(result.getGuilds()).extracting("name").containsExactly("공개길드");

            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(secret));
            assertThat(myPageService.getPublicProfile(TEST_USER_ID, "other").getGuilds()).isEmpty();
            verify(guildQueryFacadeService, never()).countActiveMembersByGuildIds(List.of(2L));
        }

        @Test
        @DisplayName("길드 멤버수 map에 guildId가 없으면 0으로 처리된다")
        void getPublicProfile_guildMemberCountMissing_defaultsToZero() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            GuildMembershipInfo guild = new GuildMembershipInfo(99L, "없는길드", null, 1, false, false);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(guild));
            // 멤버수 map에 99L이 없음
            when(guildQueryFacadeService.isGuildPublic(99L)).thenReturn(true);
            when(guildQueryFacadeService.countActiveMembersByGuildIds(List.of(99L)))
                    .thenReturn(java.util.Map.of());

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getGuilds()).hasSize(1);
            assertThat(result.getGuilds().get(0).getMemberCount()).isEqualTo(0);
        }

        @Test
        @DisplayName("QA-221: 공개 프로필의 함께한 일수도 출석일 수를 사용한다")
        void getPublicProfile_createdAtNull_usesToday() {
            // given
            Users user = Users.builder().nickname("신규유저").email("new@test.com").build();
            setId(user, TEST_USER_ID);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result.getDaysSinceJoined()).isEqualTo(1L);
        }
    }

    @Nested
    @DisplayName("getUserTitles 칭호 장착 분기 테스트")
    class GetUserTitlesEquippedBranchTest {

        @Test
        @DisplayName("RIGHT 칭호만 장착된 경우 equippedRightId가 설정된다")
        void getUserTitles_rightTitleEquipped() {
            // given
            UserTitleDto rightTitle =
                    createTestUserTitleDto(
                            2L,
                            TEST_USER_ID,
                            2L,
                            "우측칭호",
                            TitleRarity.RARE,
                            TitlePosition.RIGHT,
                            true,
                            TitlePosition.RIGHT);

            when(gamificationQueryFacadeService.getUserTitlesWithTitleInfo(TEST_USER_ID))
                    .thenReturn(List.of(rightTitle));

            // when
            UserTitleListResponse result = myPageService.getUserTitles(TEST_USER_ID);

            // then
            assertThat(result.getEquippedRightId()).isEqualTo(2L);
            assertThat(result.getEquippedLeftId()).isNull();
        }

        @Test
        @DisplayName("equippedPosition이 null인 칭호는 장착 ID로 설정되지 않는다")
        void getUserTitles_equippedPositionNull_notSetAsEquipped() {
            // given
            UserTitleDto titleWithNullPosition =
                    new UserTitleDto(
                            3L,
                            TEST_USER_ID,
                            3L,
                            "칭호",
                            null,
                            null,
                            null,
                            "설명",
                            null,
                            null,
                            null,
                            TitleRarity.COMMON,
                            TitlePosition.LEFT,
                            null,
                            null,
                            true,
                            null,
                            null // equippedPosition = null
                            );

            when(gamificationQueryFacadeService.getUserTitlesWithTitleInfo(TEST_USER_ID))
                    .thenReturn(List.of(titleWithNullPosition));

            // when
            UserTitleListResponse result = myPageService.getUserTitles(TEST_USER_ID);

            // then
            assertThat(result.getEquippedLeftId()).isNull();
            assertThat(result.getEquippedRightId()).isNull();
        }

        @Test
        @DisplayName("isEquipped가 false인 칭호는 장착 ID로 설정되지 않는다")
        void getUserTitles_notEquipped_notSetAsEquippedId() {
            // given
            UserTitleDto notEquippedTitle =
                    new UserTitleDto(
                            4L,
                            TEST_USER_ID,
                            4L,
                            "미장착칭호",
                            null,
                            null,
                            null,
                            "설명",
                            null,
                            null,
                            null,
                            TitleRarity.COMMON,
                            TitlePosition.LEFT,
                            null,
                            null,
                            false,
                            TitlePosition.LEFT,
                            null);

            when(gamificationQueryFacadeService.getUserTitlesWithTitleInfo(TEST_USER_ID))
                    .thenReturn(List.of(notEquippedTitle));

            // when
            UserTitleListResponse result = myPageService.getUserTitles(TEST_USER_ID);

            // then
            assertThat(result.getEquippedLeftId()).isNull();
        }

        @Test
        @DisplayName("칭호 rarity가 null이면 rarity name이 null이다")
        void getUserTitles_rarityNull_rarityNameNull() {
            // given
            UserTitleDto titleNoRarity =
                    new UserTitleDto(
                            5L,
                            TEST_USER_ID,
                            5L,
                            "무희귀칭호",
                            null,
                            null,
                            null,
                            "설명",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            false,
                            null,
                            null);

            when(gamificationQueryFacadeService.getUserTitlesWithTitleInfo(TEST_USER_ID))
                    .thenReturn(List.of(titleNoRarity));

            // when
            UserTitleListResponse result = myPageService.getUserTitles(TEST_USER_ID);

            // then
            assertThat(result.getTitles().get(0).getRarity()).isNull();
        }
    }

    @Nested
    @DisplayName("isNicknameAvailable userId null 분기 테스트")
    class IsNicknameAvailableUserIdNullTest {

        @Test
        @DisplayName("userId가 null이면 전체 중복을 확인한다")
        void isNicknameAvailable_userIdNull_checksAll() {
            // given
            when(userRepository.existsByNicknameIgnoreCase("신규닉네임")).thenReturn(false);

            // when
            boolean result = myPageService.isNicknameAvailable("신규닉네임", null);

            // then
            assertThat(result).isTrue();
            verify(userRepository).existsByNicknameIgnoreCase("신규닉네임");
            verify(userRepository, never())
                    .existsByNicknameIgnoreCaseAndIdNot(anyString(), anyString());
        }

        @Test
        @DisplayName("userId가 null이고 닉네임이 이미 존재하면 false를 반환한다")
        void isNicknameAvailable_userIdNull_alreadyExists() {
            // given
            when(userRepository.existsByNicknameIgnoreCase("기존닉네임")).thenReturn(true);

            // when
            boolean result = myPageService.isNicknameAvailable("기존닉네임", null);

            // then
            assertThat(result).isFalse();
        }
    }

    @Nested
    @DisplayName("updatePreferredLocale 테스트")
    class UpdatePreferredLocaleTest {

        @Test
        @DisplayName("지원되는 locale로 변경이 성공한다")
        void updatePreferredLocale_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when & then (en은 SupportedLocale에서 지원)
            org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                    () -> myPageService.updatePreferredLocale(TEST_USER_ID, "en"));
            verify(userRepository).save(any(Users.class));
        }

        @Test
        @DisplayName("지원되지 않는 locale이면 예외가 발생한다")
        void updatePreferredLocale_unsupported_throwsException() {
            // when & then
            assertThatThrownBy(() -> myPageService.updatePreferredLocale(TEST_USER_ID, "xx"))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "LOCALE_001");
        }
    }

    @Nested
    @DisplayName("getPreferredLocale 테스트 (LUT-256 쿠키 복원용)")
    class GetPreferredLocaleTest {

        @Test
        @DisplayName("저장된 locale을 반환한다")
        void getPreferredLocale_returnsStoredLocale() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            user.updatePreferredLocale("ja");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when
            String locale = myPageService.getPreferredLocale(TEST_USER_ID);

            // then
            assertThat(locale).isEqualTo("ja");
        }

        @Test
        @DisplayName("locale 미설정(레거시) 유저는 기본값 en을 반환한다")
        void getPreferredLocale_nullLocale_returnsDefault() {
            // given (builder 생성 유저는 preferredLocale 미지정)
            Users user = createTestUser(TEST_USER_ID, "테스터");
            user.updatePreferredLocale(null);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when
            String locale = myPageService.getPreferredLocale(TEST_USER_ID);

            // then
            assertThat(locale).isEqualTo("en");
        }

        @Test
        @DisplayName("존재하지 않는 유저면 예외가 발생한다")
        void getPreferredLocale_userNotFound_throwsException() {
            // given
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> myPageService.getPreferredLocale(TEST_USER_ID))
                    .isInstanceOf(CustomException.class);
        }
    }

    @Nested
    @DisplayName("updatePreferredTimezone 테스트")
    class UpdatePreferredTimezoneTest {

        @Test
        @DisplayName("지원되는 timezone으로 변경이 성공한다")
        void updatePreferredTimezone_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when & then
            org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                    () -> myPageService.updatePreferredTimezone(TEST_USER_ID, "Asia/Seoul"));
            verify(userRepository).save(any(Users.class));
        }

        @Test
        @DisplayName("지원되지 않는 timezone이면 예외가 발생한다")
        void updatePreferredTimezone_unsupported_throwsException() {
            // when & then
            assertThatThrownBy(
                            () ->
                                    myPageService.updatePreferredTimezone(
                                            TEST_USER_ID, "Invalid/Zone"))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "TIMEZONE_001");
        }
    }

    @Nested
    @DisplayName("공개범위 기본 설정 테스트 (LUT-280)")
    class PreferredFeedVisibilityTest {

        @Test
        @DisplayName("유효한 공개범위로 변경이 성공한다")
        void updatePreferredFeedVisibility_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);

            // when & then
            org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                    () -> myPageService.updatePreferredFeedVisibility(TEST_USER_ID, "FRIENDS"));
            assertThat(user.getPreferredFeedVisibility()).isEqualTo("FRIENDS");
            verify(userRepository).save(any(Users.class));
        }

        @Test
        @DisplayName("빈 값이면 예외가 발생한다")
        void updatePreferredFeedVisibility_blank_throwsException() {
            // when & then
            assertThatThrownBy(() -> myPageService.updatePreferredFeedVisibility(TEST_USER_ID, " "))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "VISIBILITY_001");
        }

        @Test
        @DisplayName("FeedVisibility에 없는 값이면 예외가 발생한다")
        void updatePreferredFeedVisibility_invalid_throwsException() {
            // when & then
            assertThatThrownBy(
                            () ->
                                    myPageService.updatePreferredFeedVisibility(
                                            TEST_USER_ID, "EVERYONE"))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "VISIBILITY_002");
        }

        @Test
        @DisplayName("저장된 공개범위를 반환한다")
        void getPreferredFeedVisibility_returnsStoredValue() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");
            user.updatePreferredFeedVisibility("GUILD");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            // when
            String visibility = myPageService.getPreferredFeedVisibility(TEST_USER_ID);

            // then
            assertThat(visibility).isEqualTo("GUILD");
        }

        @Test
        @DisplayName("존재하지 않는 유저면 예외가 발생한다")
        void getPreferredFeedVisibility_userNotFound_throwsException() {
            // given
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> myPageService.getPreferredFeedVisibility(TEST_USER_ID))
                    .isInstanceOf(CustomException.class);
        }
    }

    @Nested
    @DisplayName("updateBio null 분기 테스트")
    class UpdateBioNullTest {

        @Test
        @DisplayName("bio가 null이면 예외 없이 업데이트된다")
        void updateBio_null_success() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            // when
            ProfileInfo result = myPageService.updateBio(TEST_USER_ID, null);

            // then
            assertThat(result).isNotNull();
            verify(userRepository).save(any(Users.class));
        }
    }

    @Nested
    @DisplayName("신고 처리중 상태 통합 테스트")
    class IsUnderReviewIntegrationTest {

        @Test
        @DisplayName("공개 프로필 조회 시 신고 처리중 상태가 true로 반환된다")
        void getPublicProfile_underReview_true() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(contentReviewChecker.isUnderReview(ReportTargetType.USER_PROFILE, TEST_USER_ID))
                    .thenReturn(true);

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getIsUnderReview()).isTrue();
            verify(contentReviewChecker).isUnderReview(ReportTargetType.USER_PROFILE, TEST_USER_ID);
        }

        @Test
        @DisplayName("공개 프로필 조회 시 신고 처리중 상태가 false로 반환된다")
        void getPublicProfile_underReview_false() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(contentReviewChecker.isUnderReview(ReportTargetType.USER_PROFILE, TEST_USER_ID))
                    .thenReturn(false);

            // when
            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, null);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getIsUnderReview()).isFalse();
        }

        @Test
        @DisplayName("본인 프로필 조회 시에도 신고 처리중 상태가 조회된다")
        void getPublicProfile_owner_underReviewCheck() {
            // given
            Users user = createTestUser(TEST_USER_ID, "테스터");

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(contentReviewChecker.isUnderReview(ReportTargetType.USER_PROFILE, TEST_USER_ID))
                    .thenReturn(true);

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID);

            // then
            assertThat(result.getIsOwner()).isTrue();
            assertThat(result.getIsUnderReview()).isTrue();
            verify(contentReviewChecker).isUnderReview(ReportTargetType.USER_PROFILE, TEST_USER_ID);
        }

        @Test
        @DisplayName("다른 사용자 프로필 조회 시 신고 처리중 상태가 조회된다")
        void getPublicProfile_otherUser_underReviewCheck() {
            // given
            String otherUserId = "other-user-456";
            Users user = createTestUser(otherUserId, "다른유저");

            when(userRepository.findById(otherUserId)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(otherUserId);
            when(contentReviewChecker.isUnderReview(ReportTargetType.USER_PROFILE, otherUserId))
                    .thenReturn(true);

            // when
            PublicProfileResponse result =
                    myPageService.getPublicProfile(otherUserId, TEST_USER_ID);

            // then
            assertThat(result.getIsOwner()).isFalse();
            assertThat(result.getIsUnderReview()).isTrue();
            verify(contentReviewChecker).isUnderReview(ReportTargetType.USER_PROFILE, otherUserId);
        }
    }

    @Nested
    @DisplayName("getPublicProfile 칭호/아이템/차단 경계 테스트")
    class GetPublicProfileEdgeTest {

        @Test
        @DisplayName("장착 위치가 null 인 칭호는 좌/우 어디에도 매핑되지 않고, rarity null 은 null 로 내려간다")
        void equippedTitle_nullPosition_andNullRarity() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            UserTitleDto noPosition =
                    createTestUserTitleDto(
                            1L,
                            TEST_USER_ID,
                            1L,
                            "무위치",
                            TitleRarity.RARE,
                            TitlePosition.LEFT,
                            true,
                            null);
            UserTitleDto leftNoRarity =
                    createTestUserTitleDto(
                            2L,
                            TEST_USER_ID,
                            2L,
                            "좌측",
                            null,
                            TitlePosition.LEFT,
                            true,
                            TitlePosition.LEFT);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(noPosition, leftNoRarity));
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(2L);
            when(gamificationQueryFacadeService.countAttendanceDays(TEST_USER_ID)).thenReturn(1L);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID);

            assertThat(result.getRightTitle()).isNull();
            assertThat(result.getLeftTitle()).isNotNull();
            assertThat(result.getLeftTitle().getName()).isEqualTo("좌측");
            assertThat(result.getLeftTitle().getRarity()).isNull();
        }

        @Test
        @DisplayName("장착 아이템은 rarity 유무에 따라 name/null 로 변환되어 응답에 포함된다")
        void equippedItems_mappedWithRarityBranches() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            io.pinkspider.global.facade.dto.UserItemDto withRarity =
                    new io.pinkspider.global.facade.dto.UserItemDto(
                            1L,
                            TEST_USER_ID,
                            10L,
                            "날개",
                            "Wings",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            "BASIC",
                            TitleRarity.RARE,
                            "img.png",
                            "CENTER",
                            null,
                            true,
                            LocalDateTime.now());
            io.pinkspider.global.facade.dto.UserItemDto withoutRarity =
                    new io.pinkspider.global.facade.dto.UserItemDto(
                            2L,
                            TEST_USER_ID,
                            11L,
                            "이펙트",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            "EFFECT",
                            null,
                            null,
                            null,
                            "sparkle",
                            true,
                            LocalDateTime.now());

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(gamificationQueryFacadeService.getEquippedItemsByUserId(TEST_USER_ID))
                    .thenReturn(List.of(withRarity, withoutRarity));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID);

            assertThat(result.getEquippedItems()).hasSize(2);
            assertThat(result.getEquippedItems().get(0).getRarity()).isEqualTo("RARE");
            assertThat(result.getEquippedItems().get(0).getShopItemId()).isEqualTo(10L);
            assertThat(result.getEquippedItems().get(1).getRarity()).isNull();
            assertThat(result.getEquippedItems().get(1).getEffectCode()).isEqualTo("sparkle");
        }

        @Test
        @DisplayName("LUT-367: 상대가 나를 차단한 경우 차단 사실을 숨기고 NONE 을 반환한다")
        void blockedByTarget_returnsNone() {
            String currentUserId = "current-user-123";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            // 차단 행의 주체(userId)가 프로필 주인 = 내가 피차단자
            Friendship blockedByTarget =
                    Friendship.builder()
                            .userId(TEST_USER_ID)
                            .friendId(currentUserId)
                            .status(FriendshipStatus.BLOCKED)
                            .build();
            setId(blockedByTarget, 1L);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(friendshipRepository.findFriendship(currentUserId, TEST_USER_ID))
                    .thenReturn(Optional.of(blockedByTarget));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, currentUserId);

            assertThat(result.getFriendshipStatus()).isEqualTo("NONE");
        }
    }

    @Nested
    @DisplayName("LUT-257: 진행중 미션 노출 판정 경계 테스트")
    class InProgressMissionVisibilityEdgeTest {

        private void stubViewerProfile(
                Users user, String viewerId, List<GuildMembershipInfo> targetGuilds) {
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            when(gamificationQueryFacadeService.countAttendanceDays(TEST_USER_ID)).thenReturn(1L);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(targetGuilds);
            when(friendshipRepository.findFriendship(viewerId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
        }

        @Test
        @DisplayName("FRIENDS_AND_GUILD: 친구가 아니어도 같은 길드면 노출된다")
        void friendsAndGuild_notFriendButSameGuild_visible() {
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            GuildMembershipInfo sharedGuild =
                    new GuildMembershipInfo(5L, "공유 길드", null, 1, false, false);
            stubViewerProfile(user, viewerId, List.of(sharedGuild));
            when(guildQueryFacadeService.isGuildPublic(5L)).thenReturn(true);
            when(guildQueryFacadeService.countActiveMembersByGuildIds(List.of(5L)))
                    .thenReturn(java.util.Map.of(5L, 3));
            when(guildQueryFacadeService.getUserGuildMemberships(viewerId))
                    .thenReturn(List.of(sharedGuild));
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("FRIENDS_AND_GUILD", "5")));

            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            assertThat(result.getInProgressMission().getIsVisible()).isTrue();
        }

        @Test
        @DisplayName("GUILD_ONLY: 대상이 길드가 없으면 조회자 길드를 확인하지 않고 마스킹된다")
        void guildOnly_targetHasNoGuild_masked() {
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            stubViewerProfile(user, viewerId, Collections.emptyList());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("GUILD_ONLY", null)));

            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            assertThat(result.getInProgressMission().getIsVisible()).isFalse();
            assertThat(result.getInProgressMission().getMissionId()).isNull();
            verify(guildQueryFacadeService, never()).getUserGuildMemberships(viewerId);
        }

        @Test
        @DisplayName("PRIVATE 미션은 친구·길드와 무관하게 타인에게 마스킹된다")
        void privateMission_maskedForOthers() {
            String viewerId = "viewer-1";
            Users user = createTestUser(TEST_USER_ID, "테스터");
            stubViewerProfile(user, viewerId, Collections.emptyList());
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PRIVATE", null)));

            PublicProfileResponse result = myPageService.getPublicProfile(TEST_USER_ID, viewerId);

            assertThat(result.getInProgressMission().getIsVisible()).isFalse();
        }

        @Test
        @DisplayName("커스텀 미션(categoryId null)은 locale 이 있어도 스냅샷 카테고리명을 그대로 쓴다")
        void nullCategoryId_usesSnapshotName() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(
                            Optional.of(
                                    new InProgressMissionDto(
                                            100L,
                                            null,
                                            "나만의 카테고리",
                                            "달리기",
                                            "PUBLIC",
                                            null,
                                            LocalDateTime.now())));

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID, "en");

            assertThat(result.getInProgressMission().getCategoryName()).isEqualTo("나만의 카테고리");
            verify(missionCategoryService, never()).getCategory(anyLong());
        }

        @Test
        @DisplayName("카테고리 메타가 없으면(null) 스냅샷 카테고리명으로 폴백한다")
        void categoryNotFound_fallsBackToSnapshot() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);
            when(missionQueryFacadeService.findInProgressMission(eq(TEST_USER_ID), any()))
                    .thenReturn(Optional.of(createInProgressMissionDto("PUBLIC", null)));
            when(missionCategoryService.getCategory(10L)).thenReturn(null);

            PublicProfileResponse result =
                    myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID, "en");

            assertThat(result.getInProgressMission().getCategoryName()).isEqualTo("운동");
        }
    }

    @Nested
    @DisplayName("buildProfileInfo 장착 칭호 분기 테스트")
    class BuildProfileInfoTitlesTest {

        @Test
        @DisplayName("좌/우/무위치 칭호가 각각 매핑되고 rarity null 은 null 로 내려간다")
        void equippedTitles_mappedByPosition() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            UserTitleDto left =
                    createTestUserTitleDto(
                            1L,
                            TEST_USER_ID,
                            1L,
                            "좌측",
                            null,
                            TitlePosition.LEFT,
                            true,
                            TitlePosition.LEFT);
            UserTitleDto right =
                    createTestUserTitleDto(
                            2L,
                            TEST_USER_ID,
                            2L,
                            "우측",
                            TitleRarity.RARE,
                            TitlePosition.RIGHT,
                            true,
                            TitlePosition.RIGHT);
            UserTitleDto none =
                    createTestUserTitleDto(
                            3L,
                            TEST_USER_ID,
                            3L,
                            "무위치",
                            TitleRarity.RARE,
                            TitlePosition.LEFT,
                            true,
                            null);

            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.save(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(left, right, none));
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);

            ProfileInfo result = myPageService.updateBio(TEST_USER_ID, "소개");

            assertThat(result.getLeftTitle().getUserTitleId()).isEqualTo(1L);
            assertThat(result.getLeftTitle().getRarity()).isNull();
            assertThat(result.getRightTitle().getUserTitleId()).isEqualTo(2L);
            assertThat(result.getRightTitle().getRarity()).isEqualTo("RARE");
        }
    }

    @Nested
    @DisplayName("buildExperienceInfo 필요 경험치 폴백 경계 테스트")
    class ExperienceFallbackEdgeTest {

        private void stubMyPageCommon(Users user, int level) {
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(friendshipRepository.countFriends(TEST_USER_ID)).thenReturn(0);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(
                                    null, TEST_USER_ID, level, 50, 200, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(gamificationQueryFacadeService.countUserTitles(TEST_USER_ID)).thenReturn(0L);
            when(gamificationQueryFacadeService.calculateRankingPercentile(0L)).thenReturn(50.0);
        }

        @Test
        @DisplayName("다음 레벨 config 가 없고 현재 config 의 requiredExp 가 0 이면 기본 공식을 사용한다")
        void currentConfigZero_usesDefaultFormula() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            stubMyPageCommon(user, 5);
            when(userLevelConfigCacheService.getLevelConfigByLevel(6)).thenReturn(null);
            when(userLevelConfigCacheService.getLevelConfigByLevel(5))
                    .thenReturn(UserLevelConfig.builder().requiredExp(0).build());

            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            // 100 + (5-1)*50 = 300
            assertThat(result.getExperience().getNextLevelRequiredExp()).isEqualTo(300);
        }

        @Test
        @DisplayName("필요 경험치가 0 이하로 계산되면 퍼센티지는 0 이다")
        void nonPositiveRequiredExp_zeroPercentage() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            // 기본 공식 100 + (level-1)*50 이 0 이 되는 비정상 레벨(-1) — 0 나눗셈 방어 분기
            stubMyPageCommon(user, -1);
            when(userLevelConfigCacheService.getLevelConfigByLevel(0)).thenReturn(null);
            when(userLevelConfigCacheService.getLevelConfigByLevel(-1)).thenReturn(null);

            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            assertThat(result.getExperience().getNextLevelRequiredExp()).isEqualTo(0);
            assertThat(result.getExperience().getExpPercentage()).isEqualTo(0.0);
        }
    }

    @Nested
    @DisplayName("설정/닉네임 입력 경계 테스트")
    class SettingsInputEdgeTest {

        @Test
        @DisplayName("저장된 locale 이 공백이면 기본값 en 을 반환한다")
        void blankPreferredLocale_defaultsToEn() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            TestReflectionUtils.setField(user, "preferredLocale", "   ");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            assertThat(myPageService.getPreferredLocale(TEST_USER_ID)).isEqualTo("en");
        }

        @Test
        @DisplayName("피드 공개범위가 null 이면 예외가 발생한다")
        void nullFeedVisibility_throws() {
            assertThatThrownBy(
                            () -> myPageService.updatePreferredFeedVisibility(TEST_USER_ID, null))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "VISIBILITY_001");
        }

        @Test
        @DisplayName("닉네임이 null 이면 NICKNAME_002 예외가 발생한다")
        void nullNickname_throws() {
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, null))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_002");
        }

        @Test
        @DisplayName("닉네임이 공백이면 NICKNAME_002 예외가 발생한다")
        void blankNickname_throws() {
            assertThatThrownBy(() -> myPageService.updateNickname(TEST_USER_ID, "   "))
                    .isInstanceOf(CustomException.class)
                    .hasFieldOrPropertyWithValue("code", "NICKNAME_002");
        }

        @Test
        @DisplayName("닉네임이 이미 설정된 유저는 needsNicknameSetup 이 false 다")
        void nicknameAlreadySet_false() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            TestReflectionUtils.setField(user, "nicknameSet", true);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            assertThat(myPageService.needsNicknameSetup(TEST_USER_ID)).isFalse();
        }
    }

    @Nested
    @DisplayName("LUT-904: 닉네임 옆 국기 설정")
    class CountrySettingTest {

        private UserProfileChangedEvent captureProfileEvent() {
            ArgumentCaptor<UserProfileChangedEvent> captor =
                    ArgumentCaptor.forClass(UserProfileChangedEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            return captor.getValue();
        }

        @Test
        @DisplayName("소문자 국가를 대문자로 저장하고 표시를 켜면 이벤트에 공개 국가를 싣는다")
        void updateCountry_showFlag_publishesPublicCountry() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(7);

            CountrySettingResponse result =
                    myPageService.updateCountry(
                            TEST_USER_ID, new CountrySettingRequest(" kr ", true));

            assertThat(result.countryCode()).isEqualTo("KR");
            assertThat(result.showCountryFlag()).isTrue();
            assertThat(user.getCountryCode()).isEqualTo("KR");
            assertThat(user.isShowCountryFlag()).isTrue();
            verify(userRepository).save(user);
            verify(userProfileCacheService).evictUserProfileCache(TEST_USER_ID);
            UserProfileChangedEvent event = captureProfileEvent();
            assertThat(event.userId()).isEqualTo(TEST_USER_ID);
            assertThat(event.nickname()).isEqualTo("테스터");
            assertThat(event.level()).isEqualTo(7);
            assertThat(event.countryCode()).isEqualTo("KR");
        }

        @Test
        @DisplayName("국가를 골라도 표시를 끄면 공개 국가는 null — 숨긴 국가는 이벤트로 나가지 않는다")
        void updateCountry_hidden_publishesNullCountry() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            user.updateCountry("KR", true);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getUserLevel(TEST_USER_ID)).thenReturn(1);

            CountrySettingResponse result =
                    myPageService.updateCountry(
                            TEST_USER_ID, new CountrySettingRequest("JP", false));

            assertThat(result.countryCode()).isEqualTo("JP");
            assertThat(result.showCountryFlag()).isFalse();
            assertThat(captureProfileEvent().countryCode()).isNull();
        }

        @Test
        @DisplayName("표시 여부가 빠지면 false 로 본다")
        void updateCountry_missingFlag_isFalse() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            CountrySettingResponse result =
                    myPageService.updateCountry(
                            TEST_USER_ID, new CountrySettingRequest("SA", null));

            assertThat(result.countryCode()).isEqualTo("SA");
            assertThat(result.showCountryFlag()).isFalse();
        }

        @Test
        @DisplayName("국가를 null 로 보내면 국가를 지우고 표시도 끈다")
        void updateCountry_null_clears() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            user.updateCountry("KR", true);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));

            CountrySettingResponse result =
                    myPageService.updateCountry(
                            TEST_USER_ID, new CountrySettingRequest(null, false));

            assertThat(result.countryCode()).isNull();
            assertThat(result.showCountryFlag()).isFalse();
            assertThat(user.getCountryCode()).isNull();
            assertThat(captureProfileEvent().countryCode()).isNull();
        }

        @Test
        @DisplayName("목록에 없는 국가는 030201 로 거절하고 저장하지 않는다")
        void updateCountry_invalidCode_rejected() {
            assertThatThrownBy(
                            () ->
                                    myPageService.updateCountry(
                                            TEST_USER_ID, new CountrySettingRequest("XX", true)))
                    .isInstanceOf(CountrySettingException.class)
                    .hasFieldOrPropertyWithValue("code", "030201")
                    .hasMessage("error.country.invalid_code");

            verify(userRepository, never()).save(any(Users.class));
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("국가 없이(빈 값·null) 표시를 켜면 030202 로 거절한다")
        void updateCountry_flagWithoutCountry_rejected() {
            for (String code : new String[] {null, "", "  "}) {
                assertThatThrownBy(
                                () ->
                                        myPageService.updateCountry(
                                                TEST_USER_ID,
                                                new CountrySettingRequest(code, true)))
                        .isInstanceOf(CountrySettingException.class)
                        .hasFieldOrPropertyWithValue("code", "030202")
                        .hasMessage("error.country.flag_requires_country");
            }
            verify(userRepository, never()).findById(anyString());
        }

        @Test
        @DisplayName("트랜잭션 안이면 프로필 캐시를 커밋 뒤에 한 번 더 비운다")
        void updateCountry_evictsAgainAfterCommit() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            org.springframework.transaction.support.TransactionSynchronizationManager
                    .initSynchronization();
            try {
                myPageService.updateCountry(TEST_USER_ID, new CountrySettingRequest("KR", true));

                verify(userProfileCacheService).evictUserProfileCache(TEST_USER_ID);
                List<org.springframework.transaction.support.TransactionSynchronization> syncs =
                        org.springframework.transaction.support.TransactionSynchronizationManager
                                .getSynchronizations();
                assertThat(syncs).hasSize(1);
                syncs.forEach(
                        org.springframework.transaction.support.TransactionSynchronization
                                ::afterCommit);
                verify(userProfileCacheService, org.mockito.Mockito.times(2))
                        .evictUserProfileCache(TEST_USER_ID);
            } finally {
                org.springframework.transaction.support.TransactionSynchronizationManager
                        .clearSynchronization();
            }
        }

        @Test
        @DisplayName("공개 프로필: 표시를 켠 경우에만 국가, 끄거나 안 고르면 null")
        void publicProfile_countryOnlyWhenShown() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            stubPublicProfileDefaults(TEST_USER_ID);

            assertThat(myPageService.getPublicProfile(TEST_USER_ID, "viewer").getCountryCode())
                    .isNull();

            user.updateCountry("KR", false);
            assertThat(myPageService.getPublicProfile(TEST_USER_ID, "viewer").getCountryCode())
                    .isNull();
            // 본인 조회도 같은 규칙 — 숨긴 국가는 공개 프로필에 없다
            assertThat(myPageService.getPublicProfile(TEST_USER_ID, TEST_USER_ID).getCountryCode())
                    .isNull();

            user.updateCountry("KR", true);
            assertThat(myPageService.getPublicProfile(TEST_USER_ID, "viewer").getCountryCode())
                    .isEqualTo("KR");
        }

        @Test
        @DisplayName("마이페이지 user_info: 표시를 꺼도 고른 국가와 표시 여부를 그대로 내린다")
        void myPage_userInfoCarriesOwnSetting() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            user.updateCountry("JP", false);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(
                            new UserExperienceDto(null, TEST_USER_ID, 1, 0, 0, null, null, null));
            when(gamificationQueryFacadeService.getOrCreateUserStats(TEST_USER_ID))
                    .thenReturn(createDefaultUserStats(TEST_USER_ID));
            when(userLevelConfigCacheService.getLevelConfigByLevel(2))
                    .thenReturn(UserLevelConfig.builder().requiredExp(100).build());

            MyPageResponse result = myPageService.getMyPage(TEST_USER_ID);

            assertThat(result.getUserInfo().getCountryCode()).isEqualTo("JP");
            assertThat(result.getUserInfo().getShowCountryFlag()).isFalse();
        }

        @Test
        @DisplayName("닉네임을 바꿀 때도 지금 공개 국가를 이벤트에 싣는다 (스냅샷이 지워지지 않게)")
        void updateNickname_carriesPublicCountry() {
            Users user = createTestUser(TEST_USER_ID, "테스터");
            user.updateCountry("KR", true);
            when(userRepository.existsByNicknameIgnoreCaseAndIdNot("새닉네임", TEST_USER_ID))
                    .thenReturn(false);
            when(userRepository.findById(TEST_USER_ID)).thenReturn(Optional.of(user));
            when(userRepository.saveAndFlush(any(Users.class))).thenReturn(user);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            myPageService.updateNickname(TEST_USER_ID, "새닉네임");

            assertThat(captureProfileEvent().countryCode()).isEqualTo("KR");
        }
    }
}
