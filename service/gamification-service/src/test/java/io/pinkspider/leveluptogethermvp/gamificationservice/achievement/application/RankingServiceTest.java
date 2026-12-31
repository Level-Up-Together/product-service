package io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.MissionQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.GuildMembershipInfo;
import io.pinkspider.global.facade.dto.InProgressMissionDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.LevelRankingResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.RankingResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Title;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserTitle;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.ExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserTitleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.application.UserItemService;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application.SubscriptionService;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class RankingServiceTest {

    @Mock private UserStatsRepository userStatsRepository;

    @Mock private UserTitleRepository userTitleRepository;

    @Mock private UserExperienceRepository userExperienceRepository;

    @Mock private UserQueryFacade userQueryFacadeService;

    @Mock private ExperienceHistoryRepository experienceHistoryRepository;

    @Mock private MissionQueryFacade missionQueryFacade;

    @Mock private MissionTitleTranslationSource missionTitleTranslationSource;

    @Mock private MissionCategoryService missionCategoryService;

    @Mock private UserItemService userItemService;

    @Mock private GuildQueryFacade guildQueryFacade;

    @Mock private SubscriptionService subscriptionService;

    @InjectMocks private RankingService rankingService;

    private static final String TEST_USER_ID = "test-user-123";

    private UserStats createTestUserStats(Long id, String userId, long rankingPoints) {
        UserStats stats =
                UserStats.builder()
                        .userId(userId)
                        .rankingPoints(rankingPoints)
                        .totalMissionCompletions(10)
                        .maxStreak(5)
                        .totalAchievementsCompleted(3)
                        .build();
        setId(stats, id);
        return stats;
    }

    private UserExperience createTestUserExperience(
            Long id, String userId, int level, int totalExp) {
        UserExperience exp =
                UserExperience.builder()
                        .userId(userId)
                        .currentLevel(level)
                        .currentExp(100)
                        .totalExp(totalExp)
                        .build();
        setId(exp, id);
        return exp;
    }

    @Nested
    @DisplayName("getOverallRanking 테스트")
    class GetOverallRankingTest {

        @Test
        @DisplayName("종합 랭킹을 조회한다")
        void getOverallRanking_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserStats stats1 = createTestUserStats(1L, "user1", 1000L);
            UserStats stats2 = createTestUserStats(2L, "user2", 800L);
            Page<UserStats> statsPage = new PageImpl<>(List.of(stats1, stats2), pageable, 2);

            when(userStatsRepository.findAllByOrderByRankingPointsDesc(pageable))
                    .thenReturn(statsPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user1", "user2")))
                    .thenReturn(List.of("user1", "user2"));
            // LUT-426: 레벨·칭호는 페이지 단위 배치 조회
            when(userExperienceRepository.findByUserIdIn(List.of("user1", "user2")))
                    .thenReturn(
                            List.of(
                                    createTestUserExperience(1L, "user1", 10, 1000),
                                    createTestUserExperience(2L, "user2", 8, 800)));

            // when
            Page<RankingResponse> result = rankingService.getOverallRanking(pageable);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getContent().get(0).getRank()).isEqualTo(1);
            assertThat(result.getContent().get(0).getUserLevel()).isEqualTo(10);
            assertThat(result.getContent().get(1).getRank()).isEqualTo(2);
            assertThat(result.getContent().get(1).getUserLevel()).isEqualTo(8);
            verify(userExperienceRepository, never()).findByUserId(anyString());
            verify(userTitleRepository, never()).findEquippedTitlesByUserId(anyString());
        }

        @Test
        @DisplayName("칭호는 배치 조회 결과로 조합된다 (LUT-426)")
        void getOverallRanking_titlesFromBatch() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserStats stats = createTestUserStats(1L, "user1", 1000L);
            Page<UserStats> statsPage = new PageImpl<>(List.of(stats), pageable, 1);

            Title leftTitle =
                    Title.builder()
                            .name("강인한")
                            .rarity(TitleRarity.UNCOMMON)
                            .positionType(TitlePosition.LEFT)
                            .build();
            UserTitle leftUserTitle =
                    UserTitle.builder()
                            .userId("user1")
                            .title(leftTitle)
                            .isEquipped(true)
                            .equippedPosition(TitlePosition.LEFT)
                            .build();

            when(userStatsRepository.findAllByOrderByRankingPointsDesc(pageable))
                    .thenReturn(statsPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));
            when(userTitleRepository.findEquippedTitlesByUserIdIn(List.of("user1")))
                    .thenReturn(List.of(leftUserTitle));

            // when
            Page<RankingResponse> result = rankingService.getOverallRanking(pageable);

            // then
            assertThat(result.getContent().get(0).getEquippedTitleName()).isEqualTo("강인한");
            assertThat(result.getContent().get(0).getLeftTitleName()).isEqualTo("강인한");
            assertThat(result.getContent().get(0).getLeftTitleRarity())
                    .isEqualTo(TitleRarity.UNCOMMON);
            verify(userTitleRepository, never()).findEquippedTitlesByUserId(anyString());
        }

        @Test
        @DisplayName("장착 아이템 타입·희귀도를 함께 내려주고, 미장착 유저는 빈 배열이다 (LUT-424)")
        void getOverallRanking_withEquippedItemRarities() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserStats stats1 = createTestUserStats(1L, "user1", 1000L);
            UserStats stats2 = createTestUserStats(2L, "user2", 800L);
            Page<UserStats> statsPage = new PageImpl<>(List.of(stats1, stats2), pageable, 2);

            when(userStatsRepository.findAllByOrderByRankingPointsDesc(pageable))
                    .thenReturn(statsPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user1", "user2")))
                    .thenReturn(List.of("user1", "user2"));
            when(userItemService.getEquippedItemRarityMap(List.of("user1", "user2")))
                    .thenReturn(
                            Map.of(
                                    "user1",
                                    List.of(
                                            new EquippedItemRarityDto("HEAD", TitleRarity.EPIC),
                                            new EquippedItemRarityDto("BASIC", TitleRarity.RARE))));

            // when
            Page<RankingResponse> result = rankingService.getOverallRanking(pageable);

            // then
            assertThat(result.getContent().get(0).getEquippedItemRarities())
                    .extracting(EquippedItemRarityDto::itemType)
                    .containsExactlyInAnyOrder("HEAD", "BASIC");
            assertThat(result.getContent().get(1).getEquippedItemRarities()).isEmpty();
        }

        @Test
        @DisplayName("아이템 희귀도 조회가 실패해도 랭킹 응답은 빈 배열로 유지된다 (LUT-424)")
        void getOverallRanking_itemRarityFailure_keepsResponse() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserStats stats = createTestUserStats(1L, "user1", 1000L);
            Page<UserStats> statsPage = new PageImpl<>(List.of(stats), pageable, 1);

            when(userStatsRepository.findAllByOrderByRankingPointsDesc(pageable))
                    .thenReturn(statsPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));
            when(userItemService.getEquippedItemRarityMap(anyList()))
                    .thenThrow(new RuntimeException("db down"));

            // when
            Page<RankingResponse> result = rankingService.getOverallRanking(pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getEquippedItemRarities()).isEmpty();
        }
    }

    @Nested
    @DisplayName("getMissionCompletionRanking 테스트")
    class GetMissionCompletionRankingTest {

        @Test
        @DisplayName("미션 완료 랭킹을 조회한다")
        void getMissionCompletionRanking_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserStats stats = createTestUserStats(1L, "user1", 1000L);
            Page<UserStats> statsPage = new PageImpl<>(List.of(stats), pageable, 1);

            when(userStatsRepository.findAllByOrderByTotalMissionCompletionsDesc(pageable))
                    .thenReturn(statsPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));

            // when
            Page<RankingResponse> result = rankingService.getMissionCompletionRanking(pageable);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("getStreakRanking 테스트")
    class GetStreakRankingTest {

        @Test
        @DisplayName("연속 활동 랭킹을 조회한다")
        void getStreakRanking_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserStats stats = createTestUserStats(1L, "user1", 1000L);
            Page<UserStats> statsPage = new PageImpl<>(List.of(stats), pageable, 1);

            when(userStatsRepository.findAllByOrderByMaxStreakDesc(pageable)).thenReturn(statsPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));

            // when
            Page<RankingResponse> result = rankingService.getStreakRanking(pageable);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("getAchievementRanking 테스트")
    class GetAchievementRankingTest {

        @Test
        @DisplayName("업적 랭킹을 조회한다")
        void getAchievementRanking_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserStats stats = createTestUserStats(1L, "user1", 1000L);
            Page<UserStats> statsPage = new PageImpl<>(List.of(stats), pageable, 1);

            when(userStatsRepository.findAllByOrderByTotalAchievementsCompletedDesc(pageable))
                    .thenReturn(statsPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));

            // when
            Page<RankingResponse> result = rankingService.getAchievementRanking(pageable);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("getMyRanking 테스트")
    class GetMyRankingTest {

        @Test
        @DisplayName("내 랭킹을 조회한다")
        void getMyRanking_success() {
            // given
            UserStats stats = createTestUserStats(1L, TEST_USER_ID, 1000L);
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 10, 1000);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(stats));
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(5L);
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            // when
            RankingResponse result = rankingService.getMyRanking(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getRank()).isEqualTo(5L);
            assertThat(result.getRankingPoints()).isEqualTo(1000L);
        }

        @Test
        @DisplayName("통계가 없으면 기본값을 반환한다")
        void getMyRanking_noStats() {
            // given
            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

            // when
            RankingResponse result = rankingService.getMyRanking(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getRank()).isEqualTo(0L);
            assertThat(result.getRankingPoints()).isEqualTo(0L);
        }
    }

    @Nested
    @DisplayName("getNearbyRanking 테스트")
    class GetNearbyRankingTest {

        @Test
        @DisplayName("주변 랭킹을 조회한다")
        void getNearbyRanking_success() {
            // given
            UserStats stats = createTestUserStats(1L, "user1", 1000L);
            Page<UserStats> statsPage = new PageImpl<>(List.of(stats), PageRequest.of(0, 5), 1);

            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(3L);
            when(userStatsRepository.findAllByOrderByRankingPointsDesc(any(Pageable.class)))
                    .thenReturn(statsPage);

            // when
            List<RankingResponse> result = rankingService.getNearbyRanking(TEST_USER_ID, 2);

            // then
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("랭킹이 없으면 빈 목록을 반환한다")
        void getNearbyRanking_noRank() {
            // given
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(null);

            // when
            List<RankingResponse> result = rankingService.getNearbyRanking(TEST_USER_ID, 2);

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("랭킹이 0이면 빈 목록을 반환한다")
        void getNearbyRanking_zeroRank() {
            // given
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(0L);

            // when
            List<RankingResponse> result = rankingService.getNearbyRanking(TEST_USER_ID, 2);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("getMyLevelRanking 테스트")
    class GetMyLevelRankingTest {

        @Test
        @DisplayName("내 레벨 랭킹을 조회한다")
        void getMyLevelRanking_success() {
            // given
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 15, 5000);

            when(userExperienceRepository.findAll()).thenReturn(List.of(exp));
            when(userQueryFacadeService.getActiveUserIds(any())).thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(
                                    TEST_USER_ID, "테스트닉네임", null, 15, null, null, null));
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userExperienceRepository.calculateLevelRankAmongActiveUsers(
                            eq(15), eq(5000), any()))
                    .thenReturn(10L);

            // when
            LevelRankingResponse result = rankingService.getMyLevelRanking(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getRank()).isEqualTo(10L);
            assertThat(result.getCurrentLevel()).isEqualTo(15);
        }

        @Test
        @DisplayName("경험치가 없으면 기본값을 반환한다")
        void getMyLevelRanking_noExp() {
            // given
            when(userExperienceRepository.findAll()).thenReturn(List.of());
            when(userQueryFacadeService.getActiveUserIds(any())).thenReturn(List.of());
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(TEST_USER_ID, "사용자", null, 1, null, null, null));
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

            // when
            LevelRankingResponse result = rankingService.getMyLevelRanking(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getUserId()).isEqualTo(TEST_USER_ID);
        }
    }

    @Nested
    @DisplayName("getLevelRankingByCategory 테스트")
    class GetLevelRankingByCategoryTest {

        @Test
        @DisplayName("카테고리에 사용자가 없으면 빈 페이지를 반환한다")
        void getLevelRankingByCategory_empty() {
            // given
            String category = "EMPTY_CATEGORY";
            Pageable pageable = PageRequest.of(0, 10);

            when(experienceHistoryRepository.countUsersByCategory(category)).thenReturn(0L);

            // when
            Page<LevelRankingResponse> result =
                    rankingService.getLevelRankingByCategory(category, pageable);

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("카테고리별 레벨 랭킹을 조회한다")
        void getLevelRankingByCategory_success() {
            // given
            String category = "HEALTH";
            Pageable pageable = PageRequest.of(0, 10);
            UserExperience exp = createTestUserExperience(1L, "user1", 10, 1000);

            Object[] row = new Object[] {"user1", 500L};
            List<Object[]> rows = Collections.singletonList(row);
            Page<Object[]> rankingPage = new PageImpl<>(rows, pageable, 1);

            when(experienceHistoryRepository.countUsersByCategory(category)).thenReturn(10L);
            when(experienceHistoryRepository.findUserExpRankingByCategory(
                            eq(category), any(Pageable.class)))
                    .thenReturn(rankingPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1")))
                    .thenReturn(
                            java.util.Map.of(
                                    "user1",
                                    new UserProfileInfo(
                                            "user1", "테스트유저", null, 10, null, null, null)));
            when(userExperienceRepository.findByUserIdIn(List.of("user1")))
                    .thenReturn(List.of(exp));

            // when
            Page<LevelRankingResponse> result =
                    rankingService.getLevelRankingByCategory(category, pageable);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getRank()).isEqualTo(1L);
        }

        @Test
        @DisplayName("경험치 정보가 없어도 카테고리 랭킹을 반환한다")
        void getLevelRankingByCategory_noExpInfo() {
            // given
            String category = "STUDY";
            Pageable pageable = PageRequest.of(0, 10);
            Object[] row = new Object[] {"user2", 300L};
            List<Object[]> rows = Collections.singletonList(row);
            Page<Object[]> rankingPage = new PageImpl<>(rows, pageable, 1);

            when(experienceHistoryRepository.countUsersByCategory(category)).thenReturn(5L);
            when(experienceHistoryRepository.findUserExpRankingByCategory(
                            eq(category), any(Pageable.class)))
                    .thenReturn(rankingPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user2")))
                    .thenReturn(List.of("user2"));
            when(userQueryFacadeService.getUserProfiles(List.of("user2")))
                    .thenReturn(
                            java.util.Map.of(
                                    "user2",
                                    new UserProfileInfo(
                                            "user2", "테스트유저2", null, 1, null, null, null)));

            // when
            Page<LevelRankingResponse> result =
                    rankingService.getLevelRankingByCategory(category, pageable);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getCurrentLevel()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("getLevelRanking 테스트")
    class GetLevelRankingTest {

        @Test
        @DisplayName("전체 레벨 랭킹을 조회한다")
        void getLevelRanking_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserExperience exp1 = createTestUserExperience(1L, "user1", 20, 5000);
            UserExperience exp2 = createTestUserExperience(2L, "user2", 15, 3000);

            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(exp1, exp2));
            when(userQueryFacadeService.getActiveUserIds(List.of("user1", "user2")))
                    .thenReturn(List.of("user1", "user2"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1", "user2")))
                    .thenReturn(
                            java.util.Map.of(
                                    "user1",
                                    new UserProfileInfo("user1", "유저1", null, 20, null, null, null),
                                    "user2",
                                    new UserProfileInfo(
                                            "user2", "유저2", null, 15, null, null, null)));

            // when
            Page<LevelRankingResponse> result = rankingService.getLevelRanking(pageable);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getContent().get(0).getRank()).isEqualTo(1L);
            assertThat(result.getContent().get(0).getCurrentLevel()).isEqualTo(20);
            assertThat(result.getContent().get(1).getRank()).isEqualTo(2L);
        }

        @Test
        @DisplayName("LUT-275: 진행중 미션이 랭킹 응답에 포함되고, PUBLIC 외에는 마스킹된다")
        void getLevelRanking_enrichesInProgressMissions_withMasking() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserExperience exp1 = createTestUserExperience(1L, "user1", 20, 5000);
            UserExperience exp2 = createTestUserExperience(2L, "user2", 15, 3000);

            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(exp1, exp2));
            when(userQueryFacadeService.getActiveUserIds(List.of("user1", "user2")))
                    .thenReturn(List.of("user1", "user2"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1", "user2")))
                    .thenReturn(java.util.Map.of());
            // user1=PUBLIC(노출), user2=PRIVATE(마스킹)
            when(missionQueryFacade.findInProgressMissions(eq(List.of("user1", "user2")), any()))
                    .thenReturn(
                            java.util.Map.of(
                                    "user1",
                                            new InProgressMissionDto(
                                                    11L,
                                                    1L,
                                                    "운동",
                                                    "달리기",
                                                    "PUBLIC",
                                                    null,
                                                    java.time.LocalDateTime.now()),
                                    "user2",
                                            new InProgressMissionDto(
                                                    22L,
                                                    2L,
                                                    "독서",
                                                    "비밀 미션",
                                                    "PRIVATE",
                                                    null,
                                                    java.time.LocalDateTime.now())));

            // when
            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(pageable, null, null);

            // then
            LevelRankingResponse first = result.getContent().get(0);
            assertThat(first.getInProgressMission()).isNotNull();
            assertThat(first.getInProgressMission().getIsVisible()).isTrue();
            assertThat(first.getInProgressMission().getTitle()).isEqualTo("달리기");
            assertThat(first.getInProgressMission().getMissionId()).isEqualTo(11L);

            LevelRankingResponse second = result.getContent().get(1);
            assertThat(second.getInProgressMission()).isNotNull();
            assertThat(second.getInProgressMission().getIsVisible()).isFalse();
            assertThat(second.getInProgressMission().getTitle()).isNull();
            assertThat(second.getInProgressMission().getMissionId()).isNull();
            assertThat(second.getInProgressMission().getVisibility()).isEqualTo("PRIVATE");
        }

        @Test
        @DisplayName("LUT-275: 본인 행은 비공개 미션이어도 상세가 노출된다")
        void getLevelRanking_ownRow_alwaysVisible() {
            Pageable pageable = PageRequest.of(0, 10);
            UserExperience exp1 = createTestUserExperience(1L, "user1", 20, 5000);

            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(exp1));
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1")))
                    .thenReturn(java.util.Map.of());
            when(missionQueryFacade.findInProgressMissions(eq(List.of("user1")), any()))
                    .thenReturn(
                            java.util.Map.of(
                                    "user1",
                                    new InProgressMissionDto(
                                            11L,
                                            1L,
                                            "운동",
                                            "비공개 달리기",
                                            "PRIVATE",
                                            null,
                                            java.time.LocalDateTime.now())));

            // viewer == user1 (본인)
            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(pageable, null, "user1");

            LevelRankingResponse own = result.getContent().get(0);
            assertThat(own.getInProgressMission().getIsVisible()).isTrue();
            assertThat(own.getInProgressMission().getTitle()).isEqualTo("비공개 달리기");
        }

        @Test
        @DisplayName("QA-206: 동점 유저는 목록에서도 공동순위(RANK)로 매겨진다")
        void getLevelRanking_ties_useCompetitionRank() {
            Pageable pageable = PageRequest.of(0, 10);
            UserExperience a = createTestUserExperience(1L, "u1", 1, 100);
            UserExperience b = createTestUserExperience(2L, "u2", 1, 100); // u1과 동점
            UserExperience c = createTestUserExperience(3L, "u3", 1, 50);

            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(a, b, c));
            when(userQueryFacadeService.getActiveUserIds(List.of("u1", "u2", "u3")))
                    .thenReturn(List.of("u1", "u2", "u3"));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());

            Page<LevelRankingResponse> result = rankingService.getLevelRanking(pageable);

            assertThat(result.getContent()).hasSize(3);
            assertThat(result.getContent().get(0).getRank()).isEqualTo(1L);
            assertThat(result.getContent().get(1).getRank()).isEqualTo(1L); // 동점 → 공동 1위
            assertThat(result.getContent().get(2).getRank()).isEqualTo(3L); // 2위 건너뛰고 3위
        }

        @Test
        @DisplayName("QA-206: 탈퇴 유저는 순위 모수에서 제외되고 순번은 연속이다")
        void getLevelRanking_excludesWithdrawn() {
            Pageable pageable = PageRequest.of(0, 10);
            UserExperience a = createTestUserExperience(1L, "active1", 5, 500);
            UserExperience w = createTestUserExperience(2L, "withdrawn1", 5, 400);
            UserExperience b = createTestUserExperience(3L, "active2", 5, 300);

            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(a, w, b));
            when(userQueryFacadeService.getActiveUserIds(
                            List.of("active1", "withdrawn1", "active2")))
                    .thenReturn(List.of("active1", "active2")); // 탈퇴자 제외
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());

            Page<LevelRankingResponse> result = rankingService.getLevelRanking(pageable);

            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getContent().get(0).getUserId()).isEqualTo("active1");
            assertThat(result.getContent().get(0).getRank()).isEqualTo(1L);
            assertThat(result.getContent().get(1).getUserId()).isEqualTo("active2");
            assertThat(result.getContent().get(1).getRank()).isEqualTo(2L); // 탈퇴자 건너뛰어도 연속 2위
            assertThat(result.getContent().get(1).getTotalUsers()).isEqualTo(2L);
        }
    }

    @Nested
    @DisplayName("getMyLevelRankingByCategory 테스트")
    class GetMyLevelRankingByCategoryTest {

        @Test
        @DisplayName("QA-206: 카테고리 내 내 랭킹을 공동순위로 계산한다")
        void getMyLevelRankingByCategory_success() {
            String category = "HEALTH";
            Page<Object[]> rankingPage =
                    new PageImpl<>(
                            List.of(
                                    new Object[] {"top", 1000L},
                                    new Object[] {TEST_USER_ID, 500L},
                                    new Object[] {"low", 100L}));

            when(experienceHistoryRepository.findUserExpRankingByCategory(
                            eq(category), any(Pageable.class)))
                    .thenReturn(rankingPage);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("top", TEST_USER_ID, "low"));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 3, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUserExperience(1L, TEST_USER_ID, 3, 500)));

            LevelRankingResponse result =
                    rankingService.getMyLevelRankingByCategory(TEST_USER_ID, category);

            assertThat(result.getRank()).isEqualTo(2L); // top 1명이 위 → 공동순위 2위
            assertThat(result.getTotalExp()).isEqualTo(500);
            assertThat(result.getTotalUsers()).isEqualTo(3L);
        }

        @Test
        @DisplayName("카테고리 기록이 없으면 최하위로 반환한다")
        void getMyLevelRankingByCategory_noRecord() {
            String category = "STUDY";
            Page<Object[]> rankingPage =
                    new PageImpl<>(Collections.singletonList(new Object[] {"other", 100L}));

            when(experienceHistoryRepository.findUserExpRankingByCategory(
                            eq(category), any(Pageable.class)))
                    .thenReturn(rankingPage);
            when(userQueryFacadeService.getActiveUserIds(anyList())).thenReturn(List.of("other"));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 1, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

            LevelRankingResponse result =
                    rankingService.getMyLevelRankingByCategory(TEST_USER_ID, category);

            assertThat(result.getRank()).isEqualTo(2L); // 활성 1명 + 1 = 최하위 2
            assertThat(result.getTotalExp()).isEqualTo(0);
        }
    }

    @Nested
    @DisplayName("getMyWeeklyLevelRanking / getMyMonthlyLevelRanking 테스트 (LUT-316)")
    class GetMyPeriodLevelRankingTest {

        @Test
        @DisplayName("주간 내 랭킹을 목록과 동일한 공동순위로 계산한다")
        void getMyWeeklyLevelRanking_success() {
            List<Object[]> rows =
                    List.of(
                            new Object[] {"top", 1000L},
                            new Object[] {TEST_USER_ID, 500L},
                            new Object[] {"low", 100L});

            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("top", TEST_USER_ID, "low"));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 3, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUserExperience(1L, TEST_USER_ID, 3, 3500)));

            LevelRankingResponse result =
                    rankingService.getMyWeeklyLevelRanking(TEST_USER_ID, null, "Asia/Seoul");

            assertThat(result.getRank()).isEqualTo(2L); // top 1명이 위 → 공동순위 2위
            assertThat(result.getPeriodExp()).isEqualTo(500L);
            assertThat(result.getTotalExp()).isEqualTo(3500); // 누적 총 경험치는 별도 표기
            assertThat(result.getTotalUsers()).isEqualTo(3L);
        }

        @Test
        @DisplayName("동점 유저가 있으면 같은 순위로 계산한다")
        void getMyWeeklyLevelRanking_tied() {
            List<Object[]> rows =
                    List.of(
                            new Object[] {"top", 1000L},
                            new Object[] {"same", 500L},
                            new Object[] {TEST_USER_ID, 500L});

            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("top", "same", TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 3, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUserExperience(1L, TEST_USER_ID, 3, 3500)));

            LevelRankingResponse result =
                    rankingService.getMyWeeklyLevelRanking(TEST_USER_ID, null, "Asia/Seoul");

            assertThat(result.getRank()).isEqualTo(2L); // 500 동점 → 공동 2위
        }

        @Test
        @DisplayName("탈퇴 유저는 순위 모수에서 제외된다")
        void getMyWeeklyLevelRanking_excludesInactive() {
            List<Object[]> rows =
                    List.of(
                            new Object[] {"withdrawn", 2000L},
                            new Object[] {"top", 1000L},
                            new Object[] {TEST_USER_ID, 500L});

            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("top", TEST_USER_ID)); // withdrawn 은 비활성
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 3, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUserExperience(1L, TEST_USER_ID, 3, 3500)));

            LevelRankingResponse result =
                    rankingService.getMyWeeklyLevelRanking(TEST_USER_ID, null, "Asia/Seoul");

            assertThat(result.getRank()).isEqualTo(2L); // 탈퇴 유저 제외 → top 만 위
            assertThat(result.getTotalUsers()).isEqualTo(2L);
        }

        @Test
        @DisplayName("이번주 기록이 없으면 최하위로 반환한다")
        void getMyWeeklyLevelRanking_noRecord() {
            List<Object[]> rows = Collections.singletonList(new Object[] {"other", 100L});

            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList())).thenReturn(List.of("other"));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 1, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

            LevelRankingResponse result =
                    rankingService.getMyWeeklyLevelRanking(TEST_USER_ID, null, "Asia/Seoul");

            assertThat(result.getRank()).isEqualTo(2L); // 활성 1명 + 1 = 최하위 2
            assertThat(result.getPeriodExp()).isEqualTo(0L);
            assertThat(result.getPercentile()).isEqualTo(100.0);
        }

        @Test
        @DisplayName("월간 내 랭킹도 동일 규칙으로 계산되고, 잘못된 타임존은 기본값으로 폴백한다")
        void getMyMonthlyLevelRanking_success() {
            List<Object[]> rows =
                    List.of(new Object[] {"top", 3000L}, new Object[] {TEST_USER_ID, 1500L});

            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("top", TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 3, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUserExperience(1L, TEST_USER_ID, 3, 3500)));

            LevelRankingResponse result =
                    rankingService.getMyMonthlyLevelRanking(TEST_USER_ID, null, "invalid/zone");

            assertThat(result.getRank()).isEqualTo(2L);
            assertThat(result.getPeriodExp()).isEqualTo(1500L);
            assertThat(result.getTotalUsers()).isEqualTo(2L);
        }
    }

    @Nested
    @DisplayName("칭호 조합 테스트")
    class EquippedTitleTest {

        private UserTitle createUserTitle(
                Long id, String userId, Title title, TitlePosition position) {
            UserTitle userTitle = UserTitle.builder().userId(userId).title(title).build();
            userTitle.equip(position);
            setId(userTitle, id);
            return userTitle;
        }

        private Title createTitle(Long id, String name, TitleRarity rarity) {
            Title title =
                    Title.builder()
                            .name(name)
                            .rarity(rarity)
                            .positionType(TitlePosition.LEFT)
                            .build();
            setId(title, id);
            return title;
        }

        @Test
        @DisplayName("LEFT와 RIGHT 칭호가 모두 있으면 조합한다")
        void getMyRanking_withBothTitles() {
            // given
            UserStats stats = createTestUserStats(1L, TEST_USER_ID, 1000L);
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 10, 1000);

            Title leftTitle = createTitle(1L, "용감한", TitleRarity.RARE);
            Title rightTitle = createTitle(2L, "전사", TitleRarity.EPIC);
            UserTitle leftUserTitle =
                    createUserTitle(1L, TEST_USER_ID, leftTitle, TitlePosition.LEFT);
            UserTitle rightUserTitle =
                    createUserTitle(2L, TEST_USER_ID, rightTitle, TitlePosition.RIGHT);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(stats));
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(5L);
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            RankingResponse result = rankingService.getMyRanking(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getEquippedTitleName()).isEqualTo("용감한 전사");
            assertThat(result.getEquippedTitleRarity()).isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("LEFT 칭호만 있으면 해당 칭호만 반환한다")
        void getMyRanking_withLeftTitleOnly() {
            // given
            UserStats stats = createTestUserStats(1L, TEST_USER_ID, 1000L);
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 10, 1000);

            Title leftTitle = createTitle(1L, "강인한", TitleRarity.COMMON);
            UserTitle leftUserTitle =
                    createUserTitle(1L, TEST_USER_ID, leftTitle, TitlePosition.LEFT);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(stats));
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(5L);
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle));

            // when
            RankingResponse result = rankingService.getMyRanking(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getEquippedTitleName()).isEqualTo("강인한");
            assertThat(result.getEquippedTitleRarity()).isEqualTo(TitleRarity.COMMON);
        }

        @Test
        @DisplayName("RIGHT 칭호만 있으면 해당 칭호만 반환한다")
        void getMyRanking_withRightTitleOnly() {
            // given
            UserStats stats = createTestUserStats(1L, TEST_USER_ID, 1000L);
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 10, 1000);

            Title rightTitle = createTitle(2L, "모험가", TitleRarity.UNCOMMON);
            UserTitle rightUserTitle =
                    createUserTitle(2L, TEST_USER_ID, rightTitle, TitlePosition.RIGHT);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(stats));
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(5L);
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(rightUserTitle));

            // when
            RankingResponse result = rankingService.getMyRanking(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getEquippedTitleName()).isEqualTo("모험가");
            assertThat(result.getEquippedTitleRarity()).isEqualTo(TitleRarity.UNCOMMON);
        }
    }

    @Nested
    @DisplayName("getMyLevelRanking 유저 정보 테스트")
    class GetMyLevelRankingWithUserTest {

        @Test
        @DisplayName("유저 정보와 함께 레벨 랭킹을 조회한다")
        void getMyLevelRanking_withUserInfo() {
            // given
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 15, 5000);

            when(userExperienceRepository.findAll()).thenReturn(List.of(exp));
            when(userQueryFacadeService.getActiveUserIds(any())).thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(
                                    TEST_USER_ID, "테스트닉네임", null, 15, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userExperienceRepository.calculateLevelRankAmongActiveUsers(
                            eq(15), eq(5000), any()))
                    .thenReturn(10L);

            // when
            LevelRankingResponse result = rankingService.getMyLevelRanking(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getRank()).isEqualTo(10L);
            assertThat(result.getNickname()).isEqualTo("테스트닉네임");
        }

        @Test
        @DisplayName("유저가 없어도 레벨 랭킹을 조회한다")
        void getMyLevelRanking_noUser() {
            // given
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 15, 5000);

            when(userExperienceRepository.findAll()).thenReturn(List.of(exp));
            when(userQueryFacadeService.getActiveUserIds(any())).thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(TEST_USER_ID, "사용자", null, 1, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userExperienceRepository.calculateLevelRankAmongActiveUsers(
                            eq(15), eq(5000), any()))
                    .thenReturn(10L);

            // when
            LevelRankingResponse result = rankingService.getMyLevelRanking(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getRank()).isEqualTo(10L);
            assertThat(result.getNickname()).isEqualTo("사용자");
        }
    }

    @Nested
    @DisplayName("LUT-255 다국어")
    class LocaleTest {

        private UserTitle createUserTitleWithEn(
                Long id, String userId, Title title, TitlePosition position) {
            UserTitle userTitle = UserTitle.builder().userId(userId).title(title).build();
            userTitle.equip(position);
            setId(userTitle, id);
            return userTitle;
        }

        private Title createTitleWithEn(
                Long id, String name, String nameEn, TitleRarity rarity, TitlePosition position) {
            Title title =
                    Title.builder()
                            .name(name)
                            .nameEn(nameEn)
                            .rarity(rarity)
                            .positionType(position)
                            .build();
            setId(title, id);
            return title;
        }

        @Test
        @DisplayName("locale=en이면 getMyRanking의 장착 칭호가 영어 조합으로 반환된다")
        void getMyRanking_localeEn_returnsEnglishCombinedTitle() {
            // given
            UserStats stats = createTestUserStats(1L, TEST_USER_ID, 1000L);
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 10, 1000);

            Title leftTitle =
                    createTitleWithEn(1L, "용감한", "Brave", TitleRarity.RARE, TitlePosition.LEFT);
            Title rightTitle =
                    createTitleWithEn(2L, "전사", "Warrior", TitleRarity.EPIC, TitlePosition.RIGHT);
            UserTitle leftUserTitle =
                    createUserTitleWithEn(1L, TEST_USER_ID, leftTitle, TitlePosition.LEFT);
            UserTitle rightUserTitle =
                    createUserTitleWithEn(2L, TEST_USER_ID, rightTitle, TitlePosition.RIGHT);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(stats));
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(5L);
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            RankingResponse result = rankingService.getMyRanking(TEST_USER_ID, "en");

            // then
            assertThat(result.getEquippedTitleName()).isEqualTo("Brave Warrior");
            assertThat(result.getEquippedTitleRarity()).isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("locale=null이면 getMyRanking의 장착 칭호가 한국어 조합으로 반환된다")
        void getMyRanking_localeNull_returnsKoreanCombinedTitle() {
            // given
            UserStats stats = createTestUserStats(1L, TEST_USER_ID, 1000L);
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 10, 1000);

            Title leftTitle =
                    createTitleWithEn(1L, "용감한", "Brave", TitleRarity.RARE, TitlePosition.LEFT);
            Title rightTitle =
                    createTitleWithEn(2L, "전사", "Warrior", TitleRarity.EPIC, TitlePosition.RIGHT);
            UserTitle leftUserTitle =
                    createUserTitleWithEn(1L, TEST_USER_ID, leftTitle, TitlePosition.LEFT);
            UserTitle rightUserTitle =
                    createUserTitleWithEn(2L, TEST_USER_ID, rightTitle, TitlePosition.RIGHT);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(stats));
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(5L);
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            RankingResponse result = rankingService.getMyRanking(TEST_USER_ID, null);

            // then
            assertThat(result.getEquippedTitleName()).isEqualTo("용감한 전사");
        }
    }

    @Nested
    @DisplayName("LUT-1037 구독자 여부(is_subscriber) 테스트")
    class SubscriberFlagTest {

        private static final java.time.LocalDateTime NOW =
                java.time.LocalDateTime.of(2026, 12, 29, 12, 0);

        private InProgressMissionDto mission(long id, java.time.LocalDateTime startedAt) {
            return new InProgressMissionDto(id, 1L, "운동", "달리기", "PUBLIC", null, startedAt);
        }

        /** user1(구독자)·user2(비구독자) 두 명이 든 전체 레벨 랭킹 */
        private void givenLevelRankingOfTwoUsers() {
            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(
                            List.of(
                                    createTestUserExperience(1L, "user1", 20, 5000),
                                    createTestUserExperience(2L, "user2", 15, 3000)));
            when(userQueryFacadeService.getActiveUserIds(List.of("user1", "user2")))
                    .thenReturn(List.of("user1", "user2"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1", "user2")))
                    .thenReturn(Map.of());
        }

        /** TEST_USER_ID 의 주간 내 랭킹(하단 내 랭킹)에 필요한 조회 */
        private void givenMyWeeklyRanking() {
            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(
                            List.of(
                                    new Object[] {"top", 1000L},
                                    new Object[] {TEST_USER_ID, 500L}));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("top", TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 3, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUserExperience(1L, TEST_USER_ID, 3, 3500)));
        }

        @Test
        @DisplayName("전체 레벨 랭킹: 구독자는 true, 아니면 false — 구독 조회는 페이지 유저 전체로 한 번")
        void getLevelRanking_setsIsSubscriber_withSingleBatchLookup() {
            givenLevelRankingOfTwoUsers();
            when(subscriptionService.getEntitledUserIds(List.of("user1", "user2")))
                    .thenReturn(Set.of("user1"));

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(PageRequest.of(0, 10));

            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getIsSubscriber)
                    .containsExactly(true, false);
            // 유저마다 부르지 않는다
            verify(subscriptionService, times(1)).getEntitledUserIds(List.of("user1", "user2"));
            verify(subscriptionService, never()).isEntitled(anyString());
        }

        @Test
        @DisplayName("구독 조회가 실패해도 랭킹은 정상 반환되고 false 다")
        void getLevelRanking_subscriberLookupFails_keepsFalse() {
            givenLevelRankingOfTwoUsers();
            when(subscriptionService.getEntitledUserIds(anyList()))
                    .thenThrow(new RuntimeException("gamification-db unavailable"));

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(PageRequest.of(0, 10));

            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getIsSubscriber)
                    .containsExactly(false, false);
            assertThat(result.getContent().get(0).getRank()).isEqualTo(1L);
        }

        @Test
        @DisplayName("실시간 랭킹(지금 미션 중): 구독자는 true, 아니면 false — 구독 조회는 한 번")
        void getRealtimeRanking_setsIsSubscriber_withSingleBatchLookup() {
            when(missionQueryFacade.findAllInProgressMissions(any()))
                    .thenReturn(
                            Map.of(
                                    "user1", mission(11L, NOW.minusHours(3)),
                                    "user2", mission(22L, NOW.minusHours(1))));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("user1", "user2"));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
            when(subscriptionService.getEntitledUserIds(List.of("user1", "user2")))
                    .thenReturn(Set.of("user2"));

            Page<LevelRankingResponse> result =
                    rankingService.getRealtimeRanking(PageRequest.of(0, 10), null, null);

            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getUserId)
                    .containsExactly("user1", "user2");
            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getIsSubscriber)
                    .containsExactly(false, true);
            verify(subscriptionService, times(1)).getEntitledUserIds(List.of("user1", "user2"));
        }

        @Test
        @DisplayName("주간 랭킹: 구독자는 true, 아니면 false — 구독 조회는 한 번")
        void getWeeklyLevelRanking_setsIsSubscriber_withSingleBatchLookup() {
            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(
                            List.of(new Object[] {"user1", 800L}, new Object[] {"user2", 300L}));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("user1", "user2"));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
            when(subscriptionService.getEntitledUserIds(List.of("user1", "user2")))
                    .thenReturn(Set.of("user1"));

            Page<LevelRankingResponse> result =
                    rankingService.getWeeklyLevelRanking(
                            PageRequest.of(0, 10), null, null, "Asia/Seoul");

            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getIsSubscriber)
                    .containsExactly(true, false);
            verify(subscriptionService, times(1)).getEntitledUserIds(List.of("user1", "user2"));
        }

        @Test
        @DisplayName("월간 랭킹도 같은 경로로 채운다")
        void getMonthlyLevelRanking_setsIsSubscriber() {
            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(List.<Object[]>of(new Object[] {"user1", 800L}));
            when(userQueryFacadeService.getActiveUserIds(anyList())).thenReturn(List.of("user1"));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
            when(subscriptionService.getEntitledUserIds(List.of("user1")))
                    .thenReturn(Set.of("user1"));

            Page<LevelRankingResponse> result =
                    rankingService.getMonthlyLevelRanking(
                            PageRequest.of(0, 10), null, null, "Asia/Seoul");

            assertThat(result.getContent().get(0).getIsSubscriber()).isTrue();
            verify(subscriptionService, times(1)).getEntitledUserIds(List.of("user1"));
        }

        @Test
        @DisplayName("친구 랭킹: 나와 친구의 구독 여부를 한 번에 채운다")
        void getFriendsLevelRanking_setsIsSubscriber_withSingleBatchLookup() {
            when(userQueryFacadeService.getFriendIds("me")).thenReturn(List.of("f1", "f2"));
            when(userQueryFacadeService.getBlockedUserIds("me")).thenReturn(List.of());
            when(userQueryFacadeService.getActiveUserIds(List.of("f1", "f2")))
                    .thenReturn(List.of("f1", "f2"));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
            when(experienceHistoryRepository.findUserExpByPeriodAndUserIdIn(
                            org.mockito.ArgumentMatchers.anyCollection(), any(), any()))
                    .thenReturn(List.of(new Object[] {"f2", 900L}, new Object[] {"me", 400L}));
            when(subscriptionService.getEntitledUserIds(List.of("f2", "me", "f1")))
                    .thenReturn(Set.of("me", "f1"));

            Page<LevelRankingResponse> result =
                    rankingService.getFriendsLevelRanking(
                            "me", false, PageRequest.of(0, 20), null, "Asia/Seoul");

            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getUserId)
                    .containsExactly("f2", "me", "f1");
            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getIsSubscriber)
                    .containsExactly(false, true, true);
            verify(subscriptionService, times(1)).getEntitledUserIds(List.of("f2", "me", "f1"));
        }

        @Test
        @DisplayName("하단 내 랭킹(주간): 내가 구독자면 true — 구독 조회는 나 한 명으로 한 번")
        void getMyWeeklyLevelRanking_subscriber_true() {
            givenMyWeeklyRanking();
            when(subscriptionService.getEntitledUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(Set.of(TEST_USER_ID));

            LevelRankingResponse result =
                    rankingService.getMyWeeklyLevelRanking(TEST_USER_ID, null, "Asia/Seoul");

            assertThat(result.getIsSubscriber()).isTrue();
            assertThat(result.getRank()).isEqualTo(2L);
            verify(subscriptionService, times(1)).getEntitledUserIds(List.of(TEST_USER_ID));
        }

        @Test
        @DisplayName("하단 내 랭킹(월간): 구독자가 아니면 false, 구독 조회가 실패해도 false 이고 순위는 그대로다")
        void getMyMonthlyLevelRanking_nonSubscriberOrLookupFails_false() {
            givenMyWeeklyRanking();
            when(subscriptionService.getEntitledUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(Set.of())
                    .thenThrow(new RuntimeException("gamification-db unavailable"));

            LevelRankingResponse nonSubscriber =
                    rankingService.getMyMonthlyLevelRanking(TEST_USER_ID, null, "Asia/Seoul");
            LevelRankingResponse lookupFailed =
                    rankingService.getMyMonthlyLevelRanking(TEST_USER_ID, null, "Asia/Seoul");

            assertThat(nonSubscriber.getIsSubscriber()).isFalse();
            assertThat(lookupFailed.getIsSubscriber()).isFalse();
            assertThat(lookupFailed.getRank()).isEqualTo(2L);
        }

        @Test
        @DisplayName("내 레벨 랭킹(전체): 내가 구독자면 true")
        void getMyLevelRanking_subscriber_true() {
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 15, 5000);
            when(userExperienceRepository.findAll()).thenReturn(List.of(exp));
            when(userQueryFacadeService.getActiveUserIds(any())).thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 15, null, null, null));
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userExperienceRepository.calculateLevelRankAmongActiveUsers(
                            eq(15), eq(5000), any()))
                    .thenReturn(1L);
            when(subscriptionService.getEntitledUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(Set.of(TEST_USER_ID));

            LevelRankingResponse result = rankingService.getMyLevelRanking(TEST_USER_ID);

            assertThat(result.getIsSubscriber()).isTrue();
            verify(subscriptionService, times(1)).getEntitledUserIds(List.of(TEST_USER_ID));
        }

        @Test
        @DisplayName("카테고리 랭킹·카테고리 내 랭킹도 같은 경로로 채운다")
        void categoryRankings_setIsSubscriber() {
            String category = "HEALTH";
            when(experienceHistoryRepository.countUsersByCategory(category)).thenReturn(1L);
            when(experienceHistoryRepository.findUserExpRankingByCategory(
                            eq(category), any(Pageable.class)))
                    .thenReturn(
                            new PageImpl<>(
                                    Collections.singletonList(new Object[] {TEST_USER_ID, 500L})));
            when(userQueryFacadeService.getActiveUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfiles(List.of(TEST_USER_ID)))
                    .thenReturn(Map.of());
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(new UserProfileInfo(TEST_USER_ID, "나", null, 3, null, null, null));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(createTestUserExperience(1L, TEST_USER_ID, 3, 500)));
            when(subscriptionService.getEntitledUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(Set.of(TEST_USER_ID));

            Page<LevelRankingResponse> list =
                    rankingService.getLevelRankingByCategory(category, PageRequest.of(0, 10));
            LevelRankingResponse mine =
                    rankingService.getMyLevelRankingByCategory(TEST_USER_ID, category);

            assertThat(list.getContent().get(0).getIsSubscriber()).isTrue();
            assertThat(mine.getIsSubscriber()).isTrue();
            // 목록 한 번 + 내 랭킹 한 번
            verify(subscriptionService, times(2)).getEntitledUserIds(List.of(TEST_USER_ID));
        }

        @Test
        @DisplayName("랭킹이 비면 구독 조회를 하지 않는다")
        void emptyRanking_skipsSubscriberLookup() {
            when(missionQueryFacade.findAllInProgressMissions(any())).thenReturn(Map.of());

            Page<LevelRankingResponse> result =
                    rankingService.getRealtimeRanking(PageRequest.of(0, 10), null, null);

            assertThat(result).isEmpty();
            verifyNoInteractions(subscriptionService);
        }
    }

    @Nested
    @DisplayName("getRealtimeRanking 테스트 (LUT-297)")
    class GetRealtimeRankingTest {

        @Test
        @DisplayName("진행중 미션 유저를 오래 진행한 순으로 조회하고 PRIVATE는 마스킹한다")
        void getRealtimeRanking_sortsByStartedAtAsc_withMasking() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            java.time.LocalDateTime now = java.time.LocalDateTime.of(2026, 7, 29, 12, 0);
            when(missionQueryFacade.findAllInProgressMissions(any()))
                    .thenReturn(
                            java.util.Map.of(
                                    "user1",
                                            new InProgressMissionDto(
                                                    11L,
                                                    1L,
                                                    "운동",
                                                    "달리기",
                                                    "PUBLIC",
                                                    null,
                                                    now.minusHours(1)),
                                    "user2",
                                            new InProgressMissionDto(
                                                    22L,
                                                    2L,
                                                    "독서",
                                                    "비밀 미션",
                                                    "PRIVATE",
                                                    null,
                                                    now.minusHours(3))));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("user1", "user2"));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());

            // when
            Page<LevelRankingResponse> result =
                    rankingService.getRealtimeRanking(pageable, null, null);

            // then — 3시간 진행중인 user2가 1위 (started_at 오름차순)
            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getContent().get(0).getUserId()).isEqualTo("user2");
            assertThat(result.getContent().get(0).getRank()).isEqualTo(1L);
            assertThat(result.getContent().get(0).getInProgressMission().getIsVisible()).isFalse();
            assertThat(result.getContent().get(0).getInProgressMission().getTitle()).isNull();
            assertThat(result.getContent().get(1).getUserId()).isEqualTo("user1");
            assertThat(result.getContent().get(1).getInProgressMission().getIsVisible()).isTrue();
            assertThat(result.getContent().get(1).getInProgressMission().getTitle())
                    .isEqualTo("달리기");
        }

        @Test
        @DisplayName("진행중 미션이 없으면 빈 페이지를 반환한다")
        void getRealtimeRanking_empty() {
            when(missionQueryFacade.findAllInProgressMissions(any()))
                    .thenReturn(java.util.Map.of());

            Page<LevelRankingResponse> result =
                    rankingService.getRealtimeRanking(PageRequest.of(0, 10), null, null);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("탈퇴 유저는 실시간 랭킹에서 제외된다")
        void getRealtimeRanking_excludesWithdrawn() {
            java.time.LocalDateTime now = java.time.LocalDateTime.of(2026, 7, 29, 12, 0);
            when(missionQueryFacade.findAllInProgressMissions(any()))
                    .thenReturn(
                            java.util.Map.of(
                                    "active1",
                                            new InProgressMissionDto(
                                                    11L,
                                                    1L,
                                                    "운동",
                                                    "달리기",
                                                    "PUBLIC",
                                                    null,
                                                    now.minusHours(1)),
                                    "withdrawn1",
                                            new InProgressMissionDto(
                                                    22L,
                                                    2L,
                                                    "독서",
                                                    "책읽기",
                                                    "PUBLIC",
                                                    null,
                                                    now.minusHours(2))));
            when(userQueryFacadeService.getActiveUserIds(anyList())).thenReturn(List.of("active1"));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());

            Page<LevelRankingResponse> result =
                    rankingService.getRealtimeRanking(PageRequest.of(0, 10), null, null);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getUserId()).isEqualTo("active1");
            assertThat(result.getContent().get(0).getTotalUsers()).isEqualTo(1L);
        }
    }

    @Nested
    @DisplayName("LUT-946: 진행 중 미션 이름 번역")
    class InProgressMissionTitleTranslationTest {

        private final java.time.LocalDateTime now = java.time.LocalDateTime.of(2026, 12, 9, 8, 0);

        private void realtime(Map<String, InProgressMissionDto> missions) {
            when(missionQueryFacade.findAllInProgressMissions(any())).thenReturn(missions);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(new java.util.ArrayList<>(missions.keySet()));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
        }

        @Test
        @DisplayName("실시간 랭킹: 보이는 미션만 한 번에 번역해 싣고, 가려진 미션은 번역하지 않는다")
        void realtime_translatesVisibleOnly() {
            realtime(
                    Map.of(
                            "user1",
                            new InProgressMissionDto(
                                    11L, 1L, "운동", "새벽 달리기", "PUBLIC", null, now.minusHours(1)),
                            "user2",
                            new InProgressMissionDto(
                                    22L, 2L, "독서", "비밀 미션", "PRIVATE", null, now.minusHours(2))));
            io.pinkspider.global.translation.dto.TranslationInfo translated =
                    io.pinkspider.global.translation.dto.TranslationInfo.translated(
                            "Morning run", null, "ko", "en");
            when(missionTitleTranslationSource.translateTitles(Set.of(11L), "viewer", "en"))
                    .thenReturn(Map.of(11L, translated));

            Page<LevelRankingResponse> result =
                    rankingService.getRealtimeRanking(PageRequest.of(0, 10), "en", "viewer");

            LevelRankingResponse privateUser = result.getContent().get(0);
            LevelRankingResponse publicUser = result.getContent().get(1);
            assertThat(publicUser.getInProgressMission().getTranslation()).isEqualTo(translated);
            assertThat(publicUser.getInProgressMission().getTitle()).isEqualTo("새벽 달리기");
            assertThat(privateUser.getInProgressMission().getTranslation()).isNull();
        }

        @Test
        @DisplayName("레벨 랭킹 목록의 진행 중 미션도 같은 방식으로 번역한다")
        void levelRanking_translatesInProgressMission() {
            UserExperience exp1 = createTestUserExperience(1L, "user1", 20, 5000);
            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(exp1));
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1"))).thenReturn(Map.of());
            when(missionQueryFacade.findInProgressMissions(eq(List.of("user1")), any()))
                    .thenReturn(
                            Map.of(
                                    "user1",
                                    new InProgressMissionDto(
                                            11L, 1L, "운동", "새벽 달리기", "PUBLIC", null, now)));
            io.pinkspider.global.translation.dto.TranslationInfo translated =
                    io.pinkspider.global.translation.dto.TranslationInfo.translated(
                            "Morning run", null, "ko", "ja");
            when(missionTitleTranslationSource.translateTitles(Set.of(11L), null, "ja"))
                    .thenReturn(Map.of(11L, translated));

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(PageRequest.of(0, 10), "ja", null);

            assertThat(result.getContent().get(0).getInProgressMission().getTranslation())
                    .isEqualTo(translated);
        }

        @Test
        @DisplayName("실시간 랭킹: 보이는 미션이 없으면 번역을 부르지 않는다")
        void realtime_noVisible_skips() {
            realtime(
                    Map.of(
                            "user2",
                            new InProgressMissionDto(
                                    22L, 2L, "독서", "비밀 미션", "PRIVATE", null, now.minusHours(2))));

            rankingService.getRealtimeRanking(PageRequest.of(0, 10), "en", null);

            verify(missionTitleTranslationSource, never()).translateTitles(any(), any(), any());
        }

        @Test
        @DisplayName("실시간 랭킹: 번역이 실패해도 원문 미션 이름으로 응답한다")
        void realtime_translationFails_keepsOriginal() {
            realtime(
                    Map.of(
                            "user1",
                            new InProgressMissionDto(
                                    11L, 1L, "운동", "새벽 달리기", "PUBLIC", null, now.minusHours(1))));
            when(missionTitleTranslationSource.translateTitles(any(), any(), any()))
                    .thenThrow(new RuntimeException("google down"));

            Page<LevelRankingResponse> result =
                    rankingService.getRealtimeRanking(PageRequest.of(0, 10), "en", null);

            assertThat(result.getContent().get(0).getInProgressMission().getTitle())
                    .isEqualTo("새벽 달리기");
            assertThat(result.getContent().get(0).getInProgressMission().getTranslation()).isNull();
        }
    }

    @Nested
    @DisplayName("진행중 미션 공개범위 — 프로필(LUT-257)과 같은 규칙 (LUT-848)")
    class InProgressMissionVisibilityTest {

        private static final String VIEWER = "viewer";
        private final java.time.LocalDateTime now = java.time.LocalDateTime.of(2026, 11, 20, 8, 0);

        private InProgressMissionDto mission(long id, String visibility, int hoursAgo) {
            return new InProgressMissionDto(
                    id, 1L, "운동", "미션" + id, visibility, null, now.minusHours(hoursAgo));
        }

        private Page<LevelRankingResponse> realtime(
                String viewerUserId, Map<String, InProgressMissionDto> missions) {
            when(missionQueryFacade.findAllInProgressMissions(any())).thenReturn(missions);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(new java.util.ArrayList<>(missions.keySet()));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
            return rankingService.getRealtimeRanking(PageRequest.of(0, 20), null, viewerUserId);
        }

        private LevelRankingResponse.InProgressMissionInfo missionOf(
                Page<LevelRankingResponse> page, String userId) {
            return page.getContent().stream()
                    .filter(r -> userId.equals(r.getUserId()))
                    .findFirst()
                    .orElseThrow()
                    .getInProgressMission();
        }

        private void guildmates(String... userIds) {
            when(guildQueryFacade.getUserGuildMemberships(VIEWER))
                    .thenReturn(List.of(new GuildMembershipInfo(10L, "길드", null, 1, false, false)));
            when(guildQueryFacade.getActiveMemberUserIds(10L)).thenReturn(List.of(userIds));
        }

        @Test
        @DisplayName("친구공개 미션은 친구에게 미션명이 보이고, 길드는 조회하지 않는다")
        void friendsOnly_visibleToFriend() {
            when(userQueryFacadeService.getFriendIds(VIEWER)).thenReturn(List.of("friend1"));

            Page<LevelRankingResponse> result =
                    realtime(VIEWER, Map.of("friend1", mission(11L, "FRIENDS_ONLY", 1)));

            LevelRankingResponse.InProgressMissionInfo m = missionOf(result, "friend1");
            assertThat(m.getIsVisible()).isTrue();
            assertThat(m.getTitle()).isEqualTo("미션11");
            assertThat(m.getMissionId()).isEqualTo(11L);
            assertThat(m.getCategoryName()).isEqualTo("운동");
            verifyNoInteractions(guildQueryFacade);
        }

        @Test
        @DisplayName("친구가 아니면 친구공개 미션은 가린다")
        void friendsOnly_hiddenFromNonFriend() {
            when(userQueryFacadeService.getFriendIds(VIEWER)).thenReturn(List.of());

            Page<LevelRankingResponse> result =
                    realtime(VIEWER, Map.of("other", mission(11L, "FRIENDS_ONLY", 1)));

            LevelRankingResponse.InProgressMissionInfo m = missionOf(result, "other");
            assertThat(m.getIsVisible()).isFalse();
            assertThat(m.getTitle()).isNull();
            assertThat(m.getMissionId()).isNull();
            assertThat(m.getVisibility()).isEqualTo("FRIENDS_ONLY");
        }

        @Test
        @DisplayName("길드공개 미션은 같은 길드 멤버에게만 보이고, 친구는 조회하지 않는다")
        void guildOnly_visibleToGuildmateOnly() {
            guildmates(VIEWER, "guildmate");

            Page<LevelRankingResponse> result =
                    realtime(
                            VIEWER,
                            Map.of(
                                    "guildmate", mission(11L, "GUILD_ONLY", 1),
                                    "stranger", mission(22L, "GUILD_ONLY", 2)));

            assertThat(missionOf(result, "guildmate").getIsVisible()).isTrue();
            assertThat(missionOf(result, "guildmate").getTitle()).isEqualTo("미션11");
            assertThat(missionOf(result, "stranger").getIsVisible()).isFalse();
            assertThat(missionOf(result, "stranger").getTitle()).isNull();
            verify(userQueryFacadeService, never()).getFriendIds(anyString());
        }

        @Test
        @DisplayName("길드가 없으면 길드공개 미션은 가린다")
        void guildOnly_hiddenWhenViewerHasNoGuild() {
            when(guildQueryFacade.getUserGuildMemberships(VIEWER)).thenReturn(List.of());

            Page<LevelRankingResponse> result =
                    realtime(VIEWER, Map.of("other", mission(11L, "GUILD_ONLY", 1)));

            assertThat(missionOf(result, "other").getIsVisible()).isFalse();
            verify(guildQueryFacade, never()).getActiveMemberUserIds(any());
        }

        @Test
        @DisplayName("친구·길드 공개는 친구 또는 같은 길드면 보인다 — 관계는 목록 한 번에 한 번씩만 조회")
        void friendsAndGuild_friendOrGuildmate() {
            when(userQueryFacadeService.getFriendIds(VIEWER)).thenReturn(List.of("friend1"));
            guildmates("guildmate");

            Page<LevelRankingResponse> result =
                    realtime(
                            VIEWER,
                            Map.of(
                                    "friend1", mission(11L, "FRIENDS_AND_GUILD", 1),
                                    "guildmate", mission(22L, "FRIENDS_AND_GUILD", 2),
                                    "stranger", mission(33L, "FRIENDS_AND_GUILD", 3)));

            assertThat(missionOf(result, "friend1").getIsVisible()).isTrue();
            assertThat(missionOf(result, "guildmate").getIsVisible()).isTrue();
            assertThat(missionOf(result, "guildmate").getTitle()).isEqualTo("미션22");
            assertThat(missionOf(result, "stranger").getIsVisible()).isFalse();
            verify(userQueryFacadeService, times(1)).getFriendIds(VIEWER);
            verify(guildQueryFacade, times(1)).getUserGuildMemberships(VIEWER);
        }

        @Test
        @DisplayName("비공개 미션은 친구에게도 가리고 본인에게만 보인다 — 관계는 조회하지 않는다")
        void private_ownerOnly() {
            Page<LevelRankingResponse> result =
                    realtime(
                            VIEWER,
                            Map.of(
                                    "friend1",
                                    mission(11L, "PRIVATE", 1),
                                    VIEWER,
                                    mission(22L, "PRIVATE", 2)));

            assertThat(missionOf(result, "friend1").getIsVisible()).isFalse();
            assertThat(missionOf(result, VIEWER).getIsVisible()).isTrue();
            assertThat(missionOf(result, VIEWER).getTitle()).isEqualTo("미션22");
            verify(userQueryFacadeService, never()).getFriendIds(anyString());
            verifyNoInteractions(guildQueryFacade);
        }

        @Test
        @DisplayName("비로그인은 전체공개만 보이고 관계를 조회하지 않는다")
        void anonymous_publicOnly() {
            Page<LevelRankingResponse> result =
                    realtime(
                            null,
                            Map.of(
                                    "pub", mission(11L, "PUBLIC", 1),
                                    "friendsOnly", mission(22L, "FRIENDS_ONLY", 2),
                                    "guildOnly", mission(33L, "GUILD_ONLY", 3)));

            assertThat(missionOf(result, "pub").getIsVisible()).isTrue();
            assertThat(missionOf(result, "friendsOnly").getIsVisible()).isFalse();
            assertThat(missionOf(result, "guildOnly").getIsVisible()).isFalse();
            verify(userQueryFacadeService, never()).getFriendIds(anyString());
            verifyNoInteractions(guildQueryFacade);
        }

        @Test
        @DisplayName("관계 조회에 실패하면 가리고 목록은 그대로 내린다")
        void lookupFailure_hides() {
            when(userQueryFacadeService.getFriendIds(VIEWER))
                    .thenThrow(new RuntimeException("user down"));
            when(guildQueryFacade.getUserGuildMemberships(VIEWER))
                    .thenThrow(new RuntimeException("guild down"));

            Page<LevelRankingResponse> result =
                    realtime(
                            VIEWER,
                            Map.of(
                                    "friendsOnly", mission(11L, "FRIENDS_ONLY", 1),
                                    "guildOnly", mission(22L, "GUILD_ONLY", 2)));

            assertThat(result.getContent()).hasSize(2);
            assertThat(missionOf(result, "friendsOnly").getIsVisible()).isFalse();
            assertThat(missionOf(result, "guildOnly").getIsVisible()).isFalse();
        }

        @Test
        @DisplayName("등급 랭킹(enrich 경로)에서도 친구의 친구공개 미션이 보인다")
        void levelRanking_friendsOnly_visibleToFriend() {
            UserExperience exp1 = createTestUserExperience(1L, "friend1", 20, 5000);
            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(exp1));
            when(userQueryFacadeService.getActiveUserIds(List.of("friend1")))
                    .thenReturn(List.of("friend1"));
            when(userQueryFacadeService.getUserProfiles(List.of("friend1"))).thenReturn(Map.of());
            when(missionQueryFacade.findInProgressMissions(eq(List.of("friend1")), any()))
                    .thenReturn(Map.of("friend1", mission(11L, "FRIENDS_ONLY", 1)));
            when(userQueryFacadeService.getFriendIds(VIEWER)).thenReturn(List.of("friend1"));

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(PageRequest.of(0, 10), null, VIEWER);

            LevelRankingResponse.InProgressMissionInfo m = missionOf(result, "friend1");
            assertThat(m.getIsVisible()).isTrue();
            assertThat(m.getTitle()).isEqualTo("미션11");
        }
    }

    @Nested
    @DisplayName("getWeeklyLevelRanking / getMonthlyLevelRanking 테스트 (LUT-297)")
    class GetPeriodLevelRankingTest {

        @Test
        @DisplayName("주간 랭킹은 기간 획득 경험치 순이며 period_exp와 누적 total_exp를 함께 담는다")
        void getWeeklyLevelRanking_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            UserExperience exp1 = createTestUserExperience(1L, "user1", 20, 5000);
            List<Object[]> rows =
                    List.of(new Object[] {"user1", 800L}, new Object[] {"user2", 300L});

            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("user1", "user2"));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());
            when(userExperienceRepository.findByUserIdIn(List.of("user1", "user2")))
                    .thenReturn(List.of(exp1));

            // when
            Page<LevelRankingResponse> result =
                    rankingService.getWeeklyLevelRanking(pageable, null, null, "Asia/Seoul");

            // then
            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getContent().get(0).getUserId()).isEqualTo("user1");
            assertThat(result.getContent().get(0).getRank()).isEqualTo(1L);
            assertThat(result.getContent().get(0).getPeriodExp()).isEqualTo(800L);
            assertThat(result.getContent().get(0).getTotalExp()).isEqualTo(5000); // 우측 표기용 누적
            assertThat(result.getContent().get(1).getPeriodExp()).isEqualTo(300L);
            assertThat(result.getContent().get(1).getTotalExp()).isEqualTo(0);
        }

        @Test
        @DisplayName("주간 경계는 타임존 기준 월요일 자정을 UTC로 변환해 조회한다")
        void getWeeklyLevelRanking_usesMondayBoundaryInTimezone() {
            org.mockito.ArgumentCaptor<java.time.LocalDateTime> startCaptor =
                    org.mockito.ArgumentCaptor.forClass(java.time.LocalDateTime.class);
            org.mockito.ArgumentCaptor<java.time.LocalDateTime> endCaptor =
                    org.mockito.ArgumentCaptor.forClass(java.time.LocalDateTime.class);
            when(experienceHistoryRepository.findUserExpRankingByPeriod(
                            startCaptor.capture(), endCaptor.capture()))
                    .thenReturn(List.of());

            rankingService.getWeeklyLevelRanking(PageRequest.of(0, 10), null, null, "Asia/Seoul");

            // UTC 저장 시각을 KST로 되돌리면 월요일 00:00 이어야 한다
            java.time.ZonedDateTime startKst =
                    startCaptor
                            .getValue()
                            .atZone(java.time.ZoneId.of("UTC"))
                            .withZoneSameInstant(java.time.ZoneId.of("Asia/Seoul"));
            assertThat(startKst.getDayOfWeek()).isEqualTo(java.time.DayOfWeek.MONDAY);
            assertThat(startKst.toLocalTime()).isEqualTo(java.time.LocalTime.MIDNIGHT);
            assertThat(endCaptor.getValue()).isEqualTo(startCaptor.getValue().plusDays(7));
        }

        @Test
        @DisplayName("월간 경계는 타임존 기준 1일 자정이며, 잘못된 타임존은 기본값으로 폴백한다")
        void getMonthlyLevelRanking_usesMonthBoundary_invalidTimezoneFallsBack() {
            org.mockito.ArgumentCaptor<java.time.LocalDateTime> startCaptor =
                    org.mockito.ArgumentCaptor.forClass(java.time.LocalDateTime.class);
            when(experienceHistoryRepository.findUserExpRankingByPeriod(
                            startCaptor.capture(), any()))
                    .thenReturn(List.of());

            rankingService.getMonthlyLevelRanking(
                    PageRequest.of(0, 10), null, null, "Invalid/Zone");

            // 폴백 타임존(Asia/Seoul) 기준 이번달 1일 00:00
            java.time.ZonedDateTime startKst =
                    startCaptor
                            .getValue()
                            .atZone(java.time.ZoneId.of("UTC"))
                            .withZoneSameInstant(java.time.ZoneId.of("Asia/Seoul"));
            assertThat(startKst.getDayOfMonth()).isEqualTo(1);
            assertThat(startKst.toLocalTime()).isEqualTo(java.time.LocalTime.MIDNIGHT);
        }

        @Test
        @DisplayName("기간 내 동점 유저는 공동순위로 매겨진다")
        void getPeriodRanking_ties_useCompetitionRank() {
            List<Object[]> rows =
                    List.of(
                            new Object[] {"u1", 500L},
                            new Object[] {"u2", 500L},
                            new Object[] {"u3", 100L});

            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("u1", "u2", "u3"));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());

            Page<LevelRankingResponse> result =
                    rankingService.getMonthlyLevelRanking(PageRequest.of(0, 10), null, null, null);

            assertThat(result.getContent().get(0).getRank()).isEqualTo(1L);
            assertThat(result.getContent().get(1).getRank()).isEqualTo(1L); // 동점 → 공동 1위
            assertThat(result.getContent().get(2).getRank()).isEqualTo(3L);
        }

        @Test
        @DisplayName("기간 랭킹 목록에 프로필이 있으면 닉네임·이미지를 채운다")
        void getPeriodRanking_withProfile() {
            List<Object[]> rows = Collections.singletonList(new Object[] {"user1", 800L});

            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList())).thenReturn(List.of("user1"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1")))
                    .thenReturn(
                            Map.of(
                                    "user1",
                                    new UserProfileInfo(
                                            "user1",
                                            "주간왕",
                                            "https://img/1.png",
                                            20,
                                            null,
                                            null,
                                            null)));

            Page<LevelRankingResponse> result =
                    rankingService.getWeeklyLevelRanking(
                            PageRequest.of(0, 10), null, null, "Asia/Seoul");

            assertThat(result.getContent().get(0).getNickname()).isEqualTo("주간왕");
            assertThat(result.getContent().get(0).getProfileImageUrl())
                    .isEqualTo("https://img/1.png");
        }
    }

    @Nested
    @DisplayName("분기 보강 — 탈퇴자·빈 페이지·프로필 유무·마스킹·다국어 카테고리")
    class BranchCoverageTest {

        @Test
        @DisplayName("종합 랭킹에서 탈퇴 유저 행은 건너뛰고 순번은 연속이다")
        void getOverallRanking_skipsWithdrawn() {
            Pageable pageable = PageRequest.of(0, 10);
            UserStats stats1 = createTestUserStats(1L, "user1", 1000L);
            UserStats withdrawn = createTestUserStats(2L, "withdrawn", 900L);
            UserStats stats3 = createTestUserStats(3L, "user3", 800L);
            Page<UserStats> statsPage =
                    new PageImpl<>(List.of(stats1, withdrawn, stats3), pageable, 3);

            when(userStatsRepository.findAllByOrderByRankingPointsDesc(pageable))
                    .thenReturn(statsPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("user1", "withdrawn", "user3")))
                    .thenReturn(List.of("user1", "user3"));

            Page<RankingResponse> result = rankingService.getOverallRanking(pageable);

            assertThat(result.getContent())
                    .extracting(RankingResponse::getUserId)
                    .containsExactly("user1", "user3");
            assertThat(result.getContent().get(1).getRank()).isEqualTo(2L);
        }

        @Test
        @DisplayName("종합 랭킹 페이지가 비어 있으면 배치 조회 없이 빈 페이지를 반환한다")
        void getOverallRanking_emptyPage_skipsBatchLookups() {
            Pageable pageable = PageRequest.of(0, 10);
            Page<UserStats> statsPage = new PageImpl<>(List.of(), pageable, 0);

            when(userStatsRepository.findAllByOrderByRankingPointsDesc(pageable))
                    .thenReturn(statsPage);
            when(userQueryFacadeService.getActiveUserIds(List.of())).thenReturn(List.of());

            Page<RankingResponse> result = rankingService.getOverallRanking(pageable);

            assertThat(result.getContent()).isEmpty();
            verify(userExperienceRepository, never()).findByUserIdIn(anyList());
            verify(userTitleRepository, never()).findEquippedTitlesByUserIdIn(anyList());
            verify(userItemService, never()).getEquippedItemRarityMap(anyList());
        }

        @Test
        @DisplayName("레벨 랭킹의 활성 유저가 없으면 아이템·진행중 미션 조회 없이 빈 페이지를 반환한다")
        void getLevelRanking_allWithdrawn_skipsEnrichment() {
            Pageable pageable = PageRequest.of(0, 10);
            UserExperience w = createTestUserExperience(1L, "withdrawn1", 5, 500);

            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(w));
            when(userQueryFacadeService.getActiveUserIds(List.of("withdrawn1")))
                    .thenReturn(List.of());
            when(userQueryFacadeService.getUserProfiles(List.of())).thenReturn(Map.of());

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(pageable, null, null);

            assertThat(result.getContent()).isEmpty();
            assertThat(result.getTotalElements()).isZero();
            verify(userItemService, never()).getEquippedItemRarityMap(anyList());
            verify(missionQueryFacade, never()).findInProgressMissions(anyList(), any());
        }

        @Test
        @DisplayName("카테고리 랭킹은 동점 공동순위를 매기고 프로필이 없으면 닉네임·이미지가 null 이다")
        void getLevelRankingByCategory_ties_andMissingProfile() {
            String category = "HEALTH";
            Pageable pageable = PageRequest.of(0, 10);
            Page<Object[]> rankingPage =
                    new PageImpl<>(
                            List.of(
                                    new Object[] {"u1", 500L},
                                    new Object[] {"u2", 500L},
                                    new Object[] {"u3", 100L}));

            when(experienceHistoryRepository.countUsersByCategory(category)).thenReturn(3L);
            when(experienceHistoryRepository.findUserExpRankingByCategory(
                            eq(category), any(Pageable.class)))
                    .thenReturn(rankingPage);
            when(userQueryFacadeService.getActiveUserIds(List.of("u1", "u2", "u3")))
                    .thenReturn(List.of("u1", "u2", "u3"));
            when(userQueryFacadeService.getUserProfiles(List.of("u1", "u2", "u3")))
                    .thenReturn(
                            Map.of(
                                    "u1",
                                    new UserProfileInfo(
                                            "u1",
                                            "일등",
                                            "https://img/u1.png",
                                            3,
                                            null,
                                            null,
                                            null)));

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRankingByCategory(category, pageable);

            assertThat(result.getContent()).hasSize(3);
            assertThat(result.getContent().get(0).getRank()).isEqualTo(1L);
            assertThat(result.getContent().get(0).getNickname()).isEqualTo("일등");
            assertThat(result.getContent().get(0).getProfileImageUrl())
                    .isEqualTo("https://img/u1.png");
            assertThat(result.getContent().get(1).getRank()).isEqualTo(1L); // 동점 → 공동 1위
            assertThat(result.getContent().get(1).getNickname()).isNull();
            assertThat(result.getContent().get(1).getProfileImageUrl()).isNull();
            assertThat(result.getContent().get(2).getRank()).isEqualTo(3L);
        }

        @Test
        @DisplayName("실시간 랭킹에 프로필·경험치가 있으면 닉네임·이미지·레벨·경험치를 채운다")
        void getRealtimeRanking_withProfileAndExp() {
            java.time.LocalDateTime now = java.time.LocalDateTime.of(2026, 7, 29, 12, 0);
            when(missionQueryFacade.findAllInProgressMissions(any()))
                    .thenReturn(
                            Map.of(
                                    "user1",
                                    new InProgressMissionDto(
                                            11L,
                                            1L,
                                            "운동",
                                            "달리기",
                                            "PUBLIC",
                                            null,
                                            now.minusHours(1))));
            when(userQueryFacadeService.getActiveUserIds(anyList())).thenReturn(List.of("user1"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1")))
                    .thenReturn(
                            Map.of(
                                    "user1",
                                    new UserProfileInfo(
                                            "user1",
                                            "러너",
                                            "https://img/run.png",
                                            12,
                                            null,
                                            null,
                                            null)));
            when(userExperienceRepository.findByUserIdIn(List.of("user1")))
                    .thenReturn(List.of(createTestUserExperience(1L, "user1", 12, 2400)));

            Page<LevelRankingResponse> result =
                    rankingService.getRealtimeRanking(PageRequest.of(0, 10), null, null);

            LevelRankingResponse row = result.getContent().get(0);
            assertThat(row.getNickname()).isEqualTo("러너");
            assertThat(row.getProfileImageUrl()).isEqualTo("https://img/run.png");
            assertThat(row.getCurrentLevel()).isEqualTo(12);
            assertThat(row.getCurrentExp()).isEqualTo(100);
            assertThat(row.getTotalExp()).isEqualTo(2400);
        }

        @Test
        @DisplayName("주간 내 랭킹은 프로필이 없어도(null) 닉네임·이미지 null 로 반환한다")
        void getMyWeeklyLevelRanking_nullProfile() {
            List<Object[]> rows = Collections.singletonList(new Object[] {TEST_USER_ID, 500L});

            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(null);
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

            LevelRankingResponse result =
                    rankingService.getMyWeeklyLevelRanking(TEST_USER_ID, null, "Asia/Seoul");

            assertThat(result.getRank()).isEqualTo(1L);
            assertThat(result.getNickname()).isNull();
            assertThat(result.getProfileImageUrl()).isNull();
            assertThat(result.getCurrentLevel()).isEqualTo(1);
        }

        @Test
        @DisplayName("카테고리 내 내 랭킹은 프로필이 없어도(null) 닉네임·이미지 null 로 반환한다")
        void getMyLevelRankingByCategory_nullProfile() {
            String category = "HEALTH";
            Page<Object[]> rankingPage =
                    new PageImpl<>(Collections.singletonList(new Object[] {TEST_USER_ID, 500L}));

            when(experienceHistoryRepository.findUserExpRankingByCategory(
                            eq(category), any(Pageable.class)))
                    .thenReturn(rankingPage);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(null);
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());

            LevelRankingResponse result =
                    rankingService.getMyLevelRankingByCategory(TEST_USER_ID, category);

            assertThat(result.getRank()).isEqualTo(1L);
            assertThat(result.getNickname()).isNull();
            assertThat(result.getProfileImageUrl()).isNull();
        }

        @Test
        @DisplayName("LUT-275: 다른 유저가 보면 비공개 미션은 마스킹된다 (viewer != owner)")
        void getLevelRanking_otherViewer_privateMasked() {
            Pageable pageable = PageRequest.of(0, 10);
            UserExperience exp1 = createTestUserExperience(1L, "user1", 20, 5000);

            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(exp1));
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1"))).thenReturn(Map.of());
            when(missionQueryFacade.findInProgressMissions(eq(List.of("user1")), any()))
                    .thenReturn(
                            Map.of(
                                    "user1",
                                    new InProgressMissionDto(
                                            11L,
                                            1L,
                                            "운동",
                                            "비공개 달리기",
                                            "PRIVATE",
                                            null,
                                            java.time.LocalDateTime.now())));

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(pageable, null, "someone-else");

            LevelRankingResponse row = result.getContent().get(0);
            assertThat(row.getInProgressMission().getIsVisible()).isFalse();
            assertThat(row.getInProgressMission().getTitle()).isNull();
            assertThat(row.getInProgressMission().getCategoryName()).isNull();
        }

        private void stubSingleUserLevelRankingWithMission(InProgressMissionDto mission) {
            UserExperience exp1 = createTestUserExperience(1L, "user1", 20, 5000);
            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(List.of(exp1));
            when(userQueryFacadeService.getActiveUserIds(List.of("user1")))
                    .thenReturn(List.of("user1"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1"))).thenReturn(Map.of());
            when(missionQueryFacade.findInProgressMissions(eq(List.of("user1")), eq("en")))
                    .thenReturn(Map.of("user1", mission));
        }

        @Test
        @DisplayName("locale 이 있으면 진행중 미션의 카테고리명을 현지화한다")
        void inProgressMission_localizesCategoryName() {
            stubSingleUserLevelRankingWithMission(
                    new InProgressMissionDto(
                            11L, 1L, "운동", "달리기", "PUBLIC", null, java.time.LocalDateTime.now()));
            when(missionCategoryService.getCategory(1L))
                    .thenReturn(
                            io.pinkspider.leveluptogethermvp.metaservice.domain.dto
                                    .MissionCategoryResponse.builder()
                                    .id(1L)
                                    .name("운동")
                                    .nameEn("Exercise")
                                    .build());

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(PageRequest.of(0, 10), "en", null);

            assertThat(result.getContent().get(0).getInProgressMission().getCategoryName())
                    .isEqualTo("Exercise");
        }

        @Test
        @DisplayName("카테고리 조회 결과가 null 이면 원문 카테고리명으로 폴백한다")
        void inProgressMission_categoryNull_fallsBack() {
            stubSingleUserLevelRankingWithMission(
                    new InProgressMissionDto(
                            11L, 1L, "운동", "달리기", "PUBLIC", null, java.time.LocalDateTime.now()));
            when(missionCategoryService.getCategory(1L)).thenReturn(null);

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(PageRequest.of(0, 10), "en", null);

            assertThat(result.getContent().get(0).getInProgressMission().getCategoryName())
                    .isEqualTo("운동");
        }

        @Test
        @DisplayName("카테고리 조회가 실패하면 원문 카테고리명으로 폴백한다")
        void inProgressMission_categoryLookupFails_fallsBack() {
            stubSingleUserLevelRankingWithMission(
                    new InProgressMissionDto(
                            11L, 1L, "운동", "달리기", "PUBLIC", null, java.time.LocalDateTime.now()));
            when(missionCategoryService.getCategory(1L))
                    .thenThrow(new RuntimeException("category db down"));

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(PageRequest.of(0, 10), "en", null);

            assertThat(result.getContent().get(0).getInProgressMission().getCategoryName())
                    .isEqualTo("운동");
        }

        @Test
        @DisplayName("카테고리 ID 가 없으면 locale 이 있어도 조회 없이 원문 카테고리명을 쓴다")
        void inProgressMission_nullCategoryId_skipsLookup() {
            stubSingleUserLevelRankingWithMission(
                    new InProgressMissionDto(
                            11L,
                            null,
                            "기타",
                            "자유 미션",
                            "PUBLIC",
                            null,
                            java.time.LocalDateTime.now()));

            Page<LevelRankingResponse> result =
                    rankingService.getLevelRanking(PageRequest.of(0, 10), "en", null);

            assertThat(result.getContent().get(0).getInProgressMission().getCategoryName())
                    .isEqualTo("기타");
            verify(missionCategoryService, never()).getCategory(any());
        }

        @Test
        @DisplayName("LEFT 칭호 등급이 더 높으면 LEFT 의 등급·색상을 대표값으로 쓴다")
        void getMyRanking_leftRarityHigher_usesLeftColor() {
            UserStats stats = createTestUserStats(1L, TEST_USER_ID, 1000L);
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 10, 1000);
            Title leftTitle =
                    Title.builder()
                            .name("전설의")
                            .rarity(TitleRarity.LEGENDARY)
                            .colorCode("#GOLD")
                            .positionType(TitlePosition.LEFT)
                            .build();
            Title rightTitle =
                    Title.builder()
                            .name("전사")
                            .rarity(TitleRarity.RARE)
                            .colorCode("#BLUE")
                            .positionType(TitlePosition.RIGHT)
                            .build();
            UserTitle left = UserTitle.builder().userId(TEST_USER_ID).title(leftTitle).build();
            left.equip(TitlePosition.LEFT);
            UserTitle right = UserTitle.builder().userId(TEST_USER_ID).title(rightTitle).build();
            right.equip(TitlePosition.RIGHT);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(stats));
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(5L);
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(left, right));

            RankingResponse result = rankingService.getMyRanking(TEST_USER_ID);

            assertThat(result.getEquippedTitleName()).isEqualTo("전설의 전사");
            assertThat(result.getEquippedTitleRarity()).isEqualTo(TitleRarity.LEGENDARY);
            assertThat(result.getEquippedTitleColorCode()).isEqualTo("#GOLD");
        }

        @Test
        @DisplayName("장착 칭호에 LEFT/RIGHT 위치가 없으면 칭호명·등급·색상이 모두 null 이다")
        void getMyRanking_equippedWithoutPosition_returnsNullTitleInfo() {
            UserStats stats = createTestUserStats(1L, TEST_USER_ID, 1000L);
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 10, 1000);
            Title title =
                    Title.builder()
                            .name("고아")
                            .rarity(TitleRarity.RARE)
                            .colorCode("#BLUE")
                            .positionType(TitlePosition.LEFT)
                            .build();
            UserTitle noPosition = UserTitle.builder().userId(TEST_USER_ID).title(title).build();

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(stats));
            when(userStatsRepository.findUserRank(TEST_USER_ID)).thenReturn(5L);
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(noPosition));

            RankingResponse result = rankingService.getMyRanking(TEST_USER_ID);

            assertThat(result.getEquippedTitleName()).isNull();
            assertThat(result.getEquippedTitleRarity()).isNull();
            assertThat(result.getEquippedTitleColorCode()).isNull();
        }
    }

    @Nested
    @DisplayName("getFriendsLevelRanking 테스트 — 친구 랭킹 (LUT-833)")
    class GetFriendsLevelRankingTest {

        private void givenFriends(List<String> friendIds, List<String> blocked) {
            when(userQueryFacadeService.getFriendIds("me")).thenReturn(friendIds);
            when(userQueryFacadeService.getBlockedUserIds("me")).thenReturn(blocked);
            // 빈 목록으로 끝나는 경우에는 프로필을 읽지 않는다
            org.mockito.Mockito.lenient()
                    .when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(java.util.Map.of());
        }

        private void givenExp(Object[]... rows) {
            when(experienceHistoryRepository.findUserExpByPeriodAndUserIdIn(
                            org.mockito.ArgumentMatchers.anyCollection(), any(), any()))
                    .thenReturn(List.of(rows));
        }

        @Test
        @DisplayName("나 + 친구를 기간 경험치 순으로 줄 세운다 — 얻은 것이 없는 친구도 0 으로 들고, 순위는 친구 안에서의 순위다")
        void ranksMeAndFriends() {
            givenFriends(List.of("f1", "f2", "f3"), List.of());
            when(userQueryFacadeService.getActiveUserIds(List.of("f1", "f2", "f3")))
                    .thenReturn(List.of("f1", "f2", "f3"));
            givenExp(
                    new Object[] {"f2", 900L},
                    new Object[] {"me", 400L},
                    new Object[] {"f1", 400L});

            Page<LevelRankingResponse> result =
                    rankingService.getFriendsLevelRanking(
                            "me", false, PageRequest.of(0, 20), null, "Asia/Seoul");

            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getUserId)
                    .containsExactly("f2", "f1", "me", "f3");
            // 동점(f1 · me)은 같은 순위, 그다음은 건너뛴다
            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getRank)
                    .containsExactly(1L, 2L, 2L, 4L);
            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getPeriodExp)
                    .containsExactly(900L, 400L, 400L, 0L);
            assertThat(result.getContent().get(0).getTotalUsers()).isEqualTo(4L);
            assertThat(result.getTotalElements()).isEqualTo(4L);
            // 전체 유저를 훑는 집계는 쓰지 않는다
            verify(experienceHistoryRepository, never()).findUserExpRankingByPeriod(any(), any());
        }

        @Test
        @DisplayName("내가 차단한 유저 · 탈퇴한 유저 · 친구 목록에 섞인 나 자신은 뺀다")
        void excludesBlockedAndWithdrawn() {
            givenFriends(List.of("f1", "blocked", "gone", "me", "f1"), List.of("blocked"));
            when(userQueryFacadeService.getActiveUserIds(List.of("f1", "gone")))
                    .thenReturn(List.of("f1"));
            givenExp(new Object[] {"f1", 10L});
            org.mockito.ArgumentCaptor<java.util.Collection<String>> members =
                    org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);

            Page<LevelRankingResponse> result =
                    rankingService.getFriendsLevelRanking(
                            "me", false, PageRequest.of(0, 20), null, null);

            assertThat(result.getContent())
                    .extracting(LevelRankingResponse::getUserId)
                    .containsExactly("f1", "me");
            verify(experienceHistoryRepository)
                    .findUserExpByPeriodAndUserIdIn(members.capture(), any(), any());
            assertThat(members.getValue()).containsExactlyInAnyOrder("f1", "me");
        }

        @Test
        @DisplayName("친구가 없으면 빈 목록 — 나 혼자만 든 목록은 주지 않는다. 경험치를 조회하지도 않는다")
        void noFriends() {
            givenFriends(List.of(), List.of());
            assertThat(
                            rankingService.getFriendsLevelRanking(
                                    "me", false, PageRequest.of(0, 20), null, null))
                    .isEmpty();

            // 친구가 전부 차단됐거나 탈퇴한 경우도 같다
            givenFriends(List.of("blocked", "gone"), List.of("blocked"));
            when(userQueryFacadeService.getActiveUserIds(List.of("gone"))).thenReturn(List.of());
            assertThat(
                            rankingService.getFriendsLevelRanking(
                                    "me", false, PageRequest.of(0, 20), null, null))
                    .isEmpty();

            verify(experienceHistoryRepository, never())
                    .findUserExpByPeriodAndUserIdIn(
                            org.mockito.ArgumentMatchers.anyCollection(), any(), any());
        }

        @Test
        @DisplayName("주간은 타임존 기준 월요일부터 7일, 월간은 1일부터 한 달을 UTC 로 바꿔 조회한다")
        void periodBoundaries() {
            givenFriends(List.of("f1"), List.of());
            when(userQueryFacadeService.getActiveUserIds(List.of("f1"))).thenReturn(List.of("f1"));
            givenExp();
            org.mockito.ArgumentCaptor<java.time.LocalDateTime> start =
                    org.mockito.ArgumentCaptor.forClass(java.time.LocalDateTime.class);
            org.mockito.ArgumentCaptor<java.time.LocalDateTime> end =
                    org.mockito.ArgumentCaptor.forClass(java.time.LocalDateTime.class);
            java.time.ZoneId seoul = java.time.ZoneId.of("Asia/Seoul");

            rankingService.getFriendsLevelRanking(
                    "me", false, PageRequest.of(0, 20), null, "Asia/Seoul");
            rankingService.getFriendsLevelRanking(
                    "me", true, PageRequest.of(0, 20), null, "Asia/Seoul");

            verify(experienceHistoryRepository, org.mockito.Mockito.times(2))
                    .findUserExpByPeriodAndUserIdIn(
                            org.mockito.ArgumentMatchers.anyCollection(),
                            start.capture(),
                            end.capture());
            java.time.LocalDate monday =
                    java.time.LocalDate.now(seoul).with(java.time.DayOfWeek.MONDAY);
            java.time.LocalDate firstDay = java.time.LocalDate.now(seoul).withDayOfMonth(1);
            assertThat(start.getAllValues().get(0))
                    .isEqualTo(
                            monday.atStartOfDay(seoul)
                                    .withZoneSameInstant(java.time.ZoneOffset.UTC)
                                    .toLocalDateTime());
            assertThat(end.getAllValues().get(0))
                    .isEqualTo(start.getAllValues().get(0).plusDays(7));
            assertThat(start.getAllValues().get(1))
                    .isEqualTo(
                            firstDay.atStartOfDay(seoul)
                                    .withZoneSameInstant(java.time.ZoneOffset.UTC)
                                    .toLocalDateTime());
            assertThat(end.getAllValues().get(1))
                    .isEqualTo(
                            firstDay.plusMonths(1)
                                    .atStartOfDay(seoul)
                                    .withZoneSameInstant(java.time.ZoneOffset.UTC)
                                    .toLocalDateTime());
        }

        @Test
        @DisplayName("페이지 단위로 자른다 — 순위는 전체 친구 목록 기준으로 이어진다")
        void paging() {
            givenFriends(List.of("f1", "f2", "f3"), List.of());
            when(userQueryFacadeService.getActiveUserIds(List.of("f1", "f2", "f3")))
                    .thenReturn(List.of("f1", "f2", "f3"));
            givenExp(
                    new Object[] {"f1", 300L},
                    new Object[] {"f2", 200L},
                    new Object[] {"f3", 100L});

            Page<LevelRankingResponse> second =
                    rankingService.getFriendsLevelRanking(
                            "me", false, PageRequest.of(1, 2), null, null);

            assertThat(second.getContent())
                    .extracting(LevelRankingResponse::getUserId)
                    .containsExactly("f3", "me");
            assertThat(second.getContent())
                    .extracting(LevelRankingResponse::getRank)
                    .containsExactly(3L, 4L);
            assertThat(second.getTotalElements()).isEqualTo(4L);
        }
    }

    @Nested
    @DisplayName("LUT-904: 레벨 랭킹 항목의 공개 국가")
    class PublicCountryTest {

        private UserProfileInfo profile(String userId, String countryCode) {
            return new UserProfileInfo(
                    userId, "닉-" + userId, null, 5, null, null, null, countryCode);
        }

        @Test
        @DisplayName("전체 레벨 랭킹: 프로필의 공개 국가(켠 유저만)를 country_code 로 싣는다")
        void levelRanking() {
            when(userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc())
                    .thenReturn(
                            List.of(
                                    createTestUserExperience(1L, "user1", 20, 5000),
                                    createTestUserExperience(2L, "user2", 15, 3000)));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of("user1", "user2"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1", "user2")))
                    .thenReturn(
                            Map.of(
                                    "user1",
                                    profile("user1", "KR"),
                                    "user2",
                                    profile("user2", null)));

            List<LevelRankingResponse> rows =
                    rankingService.getLevelRanking(PageRequest.of(0, 10)).getContent();

            assertThat(rows.get(0).getCountryCode()).isEqualTo("KR");
            assertThat(rows.get(1).getCountryCode()).isNull();
        }

        @Test
        @DisplayName("내 레벨 랭킹: 프로필의 공개 국가")
        void myLevelRanking() {
            UserExperience exp = createTestUserExperience(1L, TEST_USER_ID, 15, 5000);
            when(userExperienceRepository.findAll()).thenReturn(List.of(exp));
            when(userQueryFacadeService.getActiveUserIds(any())).thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(profile(TEST_USER_ID, "JP"));
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.of(exp));

            assertThat(rankingService.getMyLevelRanking(TEST_USER_ID).getCountryCode())
                    .isEqualTo("JP");
        }

        @Test
        @DisplayName("주간 랭킹·주간 내 랭킹: 프로필의 공개 국가")
        void periodRanking() {
            List<Object[]> rows = Collections.singletonList(new Object[] {TEST_USER_ID, 800L});
            when(experienceHistoryRepository.findUserExpRankingByPeriod(any(), any()))
                    .thenReturn(rows);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfiles(List.of(TEST_USER_ID)))
                    .thenReturn(Map.of(TEST_USER_ID, profile(TEST_USER_ID, "SA")));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(profile(TEST_USER_ID, "SA"));

            assertThat(
                            rankingService
                                    .getWeeklyLevelRanking(
                                            PageRequest.of(0, 10), null, null, "Asia/Seoul")
                                    .getContent()
                                    .get(0)
                                    .getCountryCode())
                    .isEqualTo("SA");
            assertThat(
                            rankingService
                                    .getMyWeeklyLevelRanking(TEST_USER_ID, null, "Asia/Seoul")
                                    .getCountryCode())
                    .isEqualTo("SA");
        }

        @Test
        @DisplayName("카테고리 랭킹·카테고리 내 랭킹: 프로필의 공개 국가")
        void categoryRanking() {
            String category = "HEALTH";
            Page<Object[]> rankingPage =
                    new PageImpl<>(Collections.singletonList(new Object[] {TEST_USER_ID, 500L}));
            when(experienceHistoryRepository.countUsersByCategory(category)).thenReturn(1L);
            when(experienceHistoryRepository.findUserExpRankingByCategory(
                            eq(category), any(Pageable.class)))
                    .thenReturn(rankingPage);
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(TEST_USER_ID));
            when(userQueryFacadeService.getUserProfiles(List.of(TEST_USER_ID)))
                    .thenReturn(Map.of(TEST_USER_ID, profile(TEST_USER_ID, "US")));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(profile(TEST_USER_ID, "US"));

            assertThat(
                            rankingService
                                    .getLevelRankingByCategory(category, PageRequest.of(0, 10))
                                    .getContent()
                                    .get(0)
                                    .getCountryCode())
                    .isEqualTo("US");
            assertThat(
                            rankingService
                                    .getMyLevelRankingByCategory(TEST_USER_ID, category)
                                    .getCountryCode())
                    .isEqualTo("US");
        }

        @Test
        @DisplayName("실시간 랭킹: 프로필의 공개 국가")
        void realtimeRanking() {
            when(missionQueryFacade.findAllInProgressMissions(any()))
                    .thenReturn(
                            Map.of(
                                    "user1",
                                    new InProgressMissionDto(
                                            11L,
                                            1L,
                                            "운동",
                                            "달리기",
                                            "PUBLIC",
                                            null,
                                            java.time.LocalDateTime.now())));
            when(userQueryFacadeService.getActiveUserIds(anyList())).thenReturn(List.of("user1"));
            when(userQueryFacadeService.getUserProfiles(List.of("user1")))
                    .thenReturn(Map.of("user1", profile("user1", "KR")));

            assertThat(
                            rankingService
                                    .getRealtimeRanking(PageRequest.of(0, 10), null, null)
                                    .getContent()
                                    .get(0)
                                    .getCountryCode())
                    .isEqualTo("KR");
        }
    }
}
