package io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.global.event.AchievementCompletedEvent;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.AchievementResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.UserAchievementResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.strategy.AchievementCheckStrategy;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.strategy.AchievementCheckStrategyRegistry;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.strategy.AchievementSyncContext;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Achievement;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserAchievement;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.AchievementRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserAchievementRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserCategoryExperienceRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.UserStatsService;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class AchievementServiceTest {

    @Mock private AchievementRepository achievementRepository;

    @Mock private UserAchievementRepository userAchievementRepository;

    @Mock private UserAchievementCreator userAchievementCreator;

    @Mock private UserStatsService userStatsService;

    @Mock private UserExperienceService userExperienceService;

    @Mock private TitleService titleService;

    @Mock private ApplicationEventPublisher eventPublisher;

    @Mock private AchievementCheckStrategyRegistry strategyRegistry;

    @Mock private AchievementCheckStrategy mockStrategy;

    @Mock private AchievementCacheService achievementCacheService;

    @Mock private UserStatsRepository userStatsRepository;

    @Mock private UserExperienceRepository userExperienceRepository;

    @Mock private UserCategoryExperienceRepository userCategoryExperienceRepository;

    @Mock private GuildQueryFacade guildQueryFacade;

    @Mock private MissionCategoryService missionCategoryService;

    @Mock
    private io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.TitleRepository
            titleRepository;

    @InjectMocks private AchievementService achievementService;

    private static final String TEST_USER_ID = "test-user-123";

    private Achievement createTestAchievement(
            Long id, String name, int targetCount, int rewardExp) {
        Achievement achievement =
                Achievement.builder()
                        .name(name)
                        .description(name + " 설명")
                        .categoryCode("MISSION")
                        .requiredCount(targetCount)
                        .rewardExp(rewardExp)
                        .isActive(true)
                        .isHidden(false)
                        .checkLogicDataSource("USER_STATS")
                        .checkLogicDataField("totalMissionCompletions")
                        .comparisonOperator("GTE")
                        .build();
        setId(achievement, id);
        return achievement;
    }

    private void setLocalizedNames(Achievement achievement) {
        achievement.setNameEn("Complete 10 Missions");
        achievement.setNameAr("أكمل 10 مهام");
        achievement.setNameJa("ミッション10回達成");
        achievement.setNameZh("完成10次任务");
    }

    /** 업적 달성 이벤트가 어드민에 등록된 언어별 이름을 모두 싣는다 — 알림이 받는 사람 언어의 이름을 고른다. */
    private void assertCompletedEventCarriesLocalizedNames() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        List<AchievementCompletedEvent> events =
                captor.getAllValues().stream()
                        .filter(AchievementCompletedEvent.class::isInstance)
                        .map(AchievementCompletedEvent.class::cast)
                        .toList();
        assertThat(events).hasSize(1);
        AchievementCompletedEvent event = events.get(0);
        assertThat(event.userId()).isEqualTo(TEST_USER_ID);
        assertThat(event.achievementId()).isEqualTo(1L);
        assertThat(event.achievementName()).isEqualTo("MISSION_10");
        assertThat(event.achievementNameEn()).isEqualTo("Complete 10 Missions");
        assertThat(event.achievementNameAr()).isEqualTo("أكمل 10 مهام");
        assertThat(event.achievementNameJa()).isEqualTo("ミッション10回達成");
        assertThat(event.achievementNameZh()).isEqualTo("完成10次任务");
    }

    /**
     * LUT-538: 첫 행 생성은 {@link UserAchievementCreator}(REQUIRES_NEW)가 하고, 호출부는 생성 후 재조회로 managed
     * 엔티티를 얻는다. 생성 전에는 조회가 비어 있고 create 호출 뒤에는 행이 잡히는 실제 동작을 모사한다.
     *
     * @return 생성된 행을 담는 홀더 (생성 전에는 null)
     */
    private AtomicReference<UserAchievement> stubCreateThenFound(Achievement achievement) {
        AtomicReference<UserAchievement> row = new AtomicReference<>();
        when(userAchievementRepository.findByUserIdAndAchievementId(
                        TEST_USER_ID, achievement.getId()))
                .thenAnswer(invocation -> Optional.ofNullable(row.get()));
        doAnswer(
                        invocation -> {
                            row.set(
                                    createTestUserAchievement(
                                            1L, TEST_USER_ID, achievement, 0, false));
                            return true;
                        })
                .when(userAchievementCreator)
                .create(TEST_USER_ID, achievement.getId());
        return row;
    }

    private UserAchievement createTestUserAchievement(
            Long id,
            String userId,
            Achievement achievement,
            int currentCount,
            boolean isCompleted) {
        UserAchievement userAchievement =
                UserAchievement.builder()
                        .userId(userId)
                        .achievement(achievement)
                        .currentCount(currentCount)
                        .isCompleted(isCompleted)
                        .isRewardClaimed(false)
                        .build();
        setId(userAchievement, id);
        return userAchievement;
    }

    @Nested
    @DisplayName("getAllAchievements 테스트")
    class GetAllAchievementsTest {

        @Test
        @DisplayName("전체 업적 목록을 조회한다")
        void getAllAchievements_success() {
            // given
            Achievement achievement1 = createTestAchievement(1L, "FIRST_MISSION_COMPLETE", 1, 50);
            Achievement achievement2 = createTestAchievement(2L, "MISSION_COMPLETE_10", 10, 100);

            when(achievementCacheService.getVisibleAchievements())
                    .thenReturn(List.of(achievement1, achievement2));

            // when
            List<AchievementResponse> result = achievementService.getAllAchievements();

            // then
            assertThat(result).hasSize(2);
            assertThat(result.get(0).getName()).isEqualTo("FIRST_MISSION_COMPLETE");
            assertThat(result.get(1).getName()).isEqualTo("MISSION_COMPLETE_10");
        }
    }

    @Nested
    @DisplayName("getAchievementsByCategoryCode 테스트")
    class GetAchievementsByCategoryCodeTest {

        @Test
        @DisplayName("카테고리별 업적을 조회한다")
        void getAchievementsByCategoryCode_success() {
            // given
            Achievement achievement = createTestAchievement(1L, "FIRST_MISSION_COMPLETE", 1, 50);

            when(achievementCacheService.getAchievementsByCategoryCode("MISSION"))
                    .thenReturn(List.of(achievement));

            // when
            List<AchievementResponse> result =
                    achievementService.getAchievementsByCategoryCode("MISSION");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getCategoryCode()).isEqualTo("MISSION");
        }
    }

    @Nested
    @DisplayName("getUserAchievements 테스트")
    class GetUserAchievementsTest {

        @Test
        @DisplayName("사용자의 업적 목록을 조회한다")
        void getUserAchievements_success() {
            // given
            Achievement achievement = createTestAchievement(1L, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findByUserIdWithAchievement(TEST_USER_ID))
                    .thenReturn(List.of(userAchievement));

            // when
            List<UserAchievementResponse> result =
                    achievementService.getUserAchievements(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("FIRST_MISSION_COMPLETE");
        }

        @Test
        @DisplayName("QA-159: 응답에 보상 칭호 이름/등급과 check_logic 식별 필드가 채워진다")
        void getUserAchievements_QA159_rewardTitleAndCheckLogic() {
            // given: rewardTitleId=10, checkLogicTypeId=5, dataField=guildJoinCount 인 길드 가입 업적
            Achievement achievement =
                    Achievement.builder()
                            .name("길드 첫 가입")
                            .description("길드에 최초 가입")
                            .categoryCode("GUILD")
                            .requiredCount(1)
                            .rewardExp(50)
                            .isActive(true)
                            .isHidden(false)
                            .checkLogicTypeId(5L)
                            .checkLogicDataSource("USER_STATS")
                            .checkLogicDataField("guildJoinCount")
                            .comparisonOperator("GTE")
                            .rewardTitleId(10L)
                            .build();
            setId(achievement, 1L);
            UserAchievement ua = createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Title title =
                    io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Title
                            .builder()
                            .name("최초의")
                            .rarity(io.pinkspider.global.enums.TitleRarity.LEGENDARY)
                            .build();
            setId(title, 10L);

            when(userAchievementRepository.findByUserIdWithAchievement(TEST_USER_ID))
                    .thenReturn(List.of(ua));
            when(titleRepository.findAllById(java.util.Set.of(10L))).thenReturn(List.of(title));

            // when
            List<UserAchievementResponse> result =
                    achievementService.getUserAchievements(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            UserAchievementResponse r = result.get(0);
            assertThat(r.getRewardTitleId()).isEqualTo(10L);
            assertThat(r.getRewardTitleName()).isEqualTo("최초의");
            assertThat(r.getRewardTitleRarity())
                    .isEqualTo(io.pinkspider.global.enums.TitleRarity.LEGENDARY);
            assertThat(r.getCheckLogicTypeId()).isEqualTo(5L);
            assertThat(r.getCheckLogicDataField()).isEqualTo("guildJoinCount");
        }

        @Test
        @DisplayName("QA-149: mission_category_name 컬럼이 NULL 이어도 메타에서 lookup 한 이름이 응답에 채워진다")
        void getUserAchievements_missionCategoryName_filledFromMeta() {
            // given: achievement.missionCategoryName 은 NULL, mission_category_id=5 만 저장된 데이터.
            //        메타에 id=5 가 "독서" 로 등록되어 있으면 응답에 "독서" 가 채워져야 한다.
            Achievement achievement =
                    Achievement.builder()
                            .name("Reading 카테고리 경험치 7500")
                            .description("Reading 카테고리에서 경험치 7500을 획득하세요")
                            .categoryCode("MISSION")
                            .requiredCount(7500)
                            .rewardExp(0)
                            .isActive(true)
                            .isHidden(false)
                            .checkLogicDataSource("USER_CATEGORY_EXPERIENCE")
                            .checkLogicDataField("categoryExp")
                            .comparisonOperator("GTE")
                            .missionCategoryId(5L)
                            .build();
            setId(achievement, 267L);
            UserAchievement ua =
                    createTestUserAchievement(1221L, TEST_USER_ID, achievement, 686, false);

            when(userAchievementRepository.findByUserIdWithAchievement(TEST_USER_ID))
                    .thenReturn(List.of(ua));
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(
                            List.of(
                                    MissionCategoryResponse.builder()
                                            .id(5L)
                                            .name("독서")
                                            .isActive(true)
                                            .build()));

            // when
            List<UserAchievementResponse> result =
                    achievementService.getUserAchievements(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getMissionCategoryId()).isEqualTo(5L);
            assertThat(result.get(0).getMissionCategoryName()).isEqualTo("독서");
        }

        @Test
        @DisplayName(
                "QA-145: USER_CATEGORY_EXPERIENCE 업적 중 mission_category_id 가 메타에 없으면 응답에서 제외된다")
        void getUserAchievements_orphanedCategoryAchievement_filteredOut() {
            // given: 활성 메타 카테고리는 1(운동), 11(기타) 뿐. id=6 은 메타에서 사라진 옛 카테고리.
            Achievement aliveCategoryAchievement = createCategoryAchievement(1L, "운동 마스터", 1L);
            Achievement orphanedCategoryAchievement =
                    createCategoryAchievement(2L, "사회활동 1000", 6L);
            Achievement nonCategoryAchievement =
                    createTestAchievement(3L, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement ua1 =
                    createTestUserAchievement(1L, TEST_USER_ID, aliveCategoryAchievement, 1, true);
            UserAchievement ua2 =
                    createTestUserAchievement(
                            2L, TEST_USER_ID, orphanedCategoryAchievement, 1, false);
            UserAchievement ua3 =
                    createTestUserAchievement(3L, TEST_USER_ID, nonCategoryAchievement, 1, true);

            when(userAchievementRepository.findByUserIdWithAchievement(TEST_USER_ID))
                    .thenReturn(List.of(ua1, ua2, ua3));
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(
                            List.of(
                                    MissionCategoryResponse.builder()
                                            .id(1L)
                                            .name("운동")
                                            .isActive(true)
                                            .build(),
                                    MissionCategoryResponse.builder()
                                            .id(11L)
                                            .name("기타")
                                            .isActive(true)
                                            .build()));

            // when
            List<UserAchievementResponse> result =
                    achievementService.getUserAchievements(TEST_USER_ID);

            // then: 사라진 카테고리(id=6) 업적만 제외, 다른 dataSource 업적은 영향 없음
            assertThat(result)
                    .extracting(UserAchievementResponse::getName)
                    .containsExactlyInAnyOrder("운동 마스터", "FIRST_MISSION_COMPLETE");
        }

        private Achievement createCategoryAchievement(
                Long id, String name, Long missionCategoryId) {
            Achievement achievement =
                    Achievement.builder()
                            .name(name)
                            .description(name + " 설명")
                            .categoryCode("MISSION")
                            .requiredCount(1000)
                            .rewardExp(100)
                            .isActive(true)
                            .isHidden(false)
                            .checkLogicDataSource("USER_CATEGORY_EXPERIENCE")
                            .checkLogicDataField("categoryExp")
                            .comparisonOperator("GTE")
                            .missionCategoryId(missionCategoryId)
                            .build();
            setId(achievement, id);
            return achievement;
        }
    }

    @Nested
    @DisplayName("claimReward 테스트")
    class ClaimRewardTest {

        @Test
        @DisplayName("업적 보상을 수령한다")
        void claimReward_success() {
            // given
            Long achievementId = 1L;
            Achievement achievement =
                    createTestAchievement(achievementId, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findByUserIdAndAchievementId(
                            TEST_USER_ID, achievementId))
                    .thenReturn(Optional.of(userAchievement));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(1);

            // when
            UserAchievementResponse result =
                    achievementService.claimReward(TEST_USER_ID, achievementId);

            // then
            assertThat(result).isNotNull();
            assertThat(userAchievement.getIsRewardClaimed()).isTrue();
            verify(userExperienceService)
                    .addExperience(
                            eq(TEST_USER_ID),
                            eq(50),
                            eq(ExpSourceType.ACHIEVEMENT),
                            eq(achievementId),
                            anyString(),
                            eq("기타"));
        }

        @Test
        @DisplayName("완료하지 않은 업적을 수령하면 예외가 발생한다")
        void claimReward_notCompleted_throwsException() {
            // given
            Long achievementId = 1L;
            Achievement achievement =
                    createTestAchievement(achievementId, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 0, false);

            when(userAchievementRepository.findByUserIdAndAchievementId(
                            TEST_USER_ID, achievementId))
                    .thenReturn(Optional.of(userAchievement));

            // when & then
            assertThatThrownBy(() -> achievementService.claimReward(TEST_USER_ID, achievementId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("업적을 완료하지 않았습니다.");
            verify(userExperienceService, never())
                    .addExperience(any(), anyInt(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("이미 수령된 업적(원자적 가드 0 반환)이면 예외가 발생하고 보상을 재지급하지 않는다")
        void claimReward_alreadyClaimedByGuard_throwsException() {
            // given: 다른 경로(이벤트 즉시 수령/홈 sync)가 먼저 수령해 markRewardClaimed 가 0을 반환
            Long achievementId = 1L;
            Achievement achievement =
                    createTestAchievement(achievementId, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findByUserIdAndAchievementId(
                            TEST_USER_ID, achievementId))
                    .thenReturn(Optional.of(userAchievement));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(0);

            // when & then
            assertThatThrownBy(() -> achievementService.claimReward(TEST_USER_ID, achievementId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("이미 보상을 수령했습니다.");
            verify(userExperienceService, never())
                    .addExperience(any(), anyInt(), any(), any(), any(), any());
            verify(titleService, never()).grantTitle(any(), any());
        }

        @Test
        @DisplayName("칭호 보상이 있으면 칭호를 부여한다")
        void claimReward_withTitleReward() {
            // given
            Long achievementId = 1L;
            Long rewardTitleId = 10L;
            Achievement achievement =
                    createTestAchievement(achievementId, "FIRST_MISSION_COMPLETE", 1, 50);
            achievement.setRewardTitleId(rewardTitleId);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findByUserIdAndAchievementId(
                            TEST_USER_ID, achievementId))
                    .thenReturn(Optional.of(userAchievement));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(1);

            // when
            achievementService.claimReward(TEST_USER_ID, achievementId);

            // then
            verify(titleService).grantTitle(TEST_USER_ID, rewardTitleId);
        }

        @Test
        @DisplayName("존재하지 않는 업적을 수령하면 예외가 발생한다")
        void claimReward_notFound_throwsException() {
            // given
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 999L))
                    .thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> achievementService.claimReward(TEST_USER_ID, 999L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("업적을 찾을 수 없습니다.");
        }
    }

    @Nested
    @DisplayName("syncUserAchievements 테스트")
    class SyncUserAchievementsTest {

        @Test
        @DisplayName("업적 동기화 시 모든 동적 업적을 체크한다")
        void syncUserAchievements_checksAllDynamicAchievements() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_COMPLETE_10", 10, 100);

            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(
                            any(AchievementSyncContext.class), any(Achievement.class)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(
                            any(AchievementSyncContext.class), any(Achievement.class)))
                    .thenReturn(5);
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            // LUT-538: 생성은 creator(REQUIRES_NEW)가 하고, 호출부는 생성 후 재조회로 managed 엔티티를 얻는다
            AtomicReference<UserAchievement> createdRow = new AtomicReference<>();
            when(userAchievementRepository.findByUserIdAndAchievementId(anyString(), anyLong()))
                    .thenAnswer(invocation -> Optional.ofNullable(createdRow.get()));
            doAnswer(
                            invocation -> {
                                createdRow.set(
                                        createTestUserAchievement(
                                                1L, TEST_USER_ID, achievement, 0, false));
                                return true;
                            })
                    .when(userAchievementCreator)
                    .create(anyString(), anyLong());
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            verify(achievementCacheService).getAchievementsWithCheckLogic();
            verify(strategyRegistry).getStrategy("USER_STATS");
        }
    }

    @Nested
    @DisplayName("checkAllDynamicAchievements 테스트")
    class CheckAllDynamicAchievementsTest {

        @Test
        @DisplayName("조건이 충족되면 업적을 완료 처리한다")
        void checkAllDynamicAchievements_completesAchievement() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_COMPLETE_10", 10, 100);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, false);

            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(true);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(15);
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(userAchievement));

            // when
            achievementService.checkAllDynamicAchievements(TEST_USER_ID);

            // then
            verify(mockStrategy).checkCondition(any(AchievementSyncContext.class), eq(achievement));
            assertThat(userAchievement.getCurrentCount()).isEqualTo(15);
            assertThat(userAchievement.getIsCompleted()).isTrue();
        }

        @Test
        @DisplayName("이미 완료된 업적은 스킵한다")
        void checkAllDynamicAchievements_skipsCompletedAchievement() {
            // given
            Achievement achievement = createTestAchievement(1L, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement completedAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(completedAchievement));
            // 이미 완료된 행은 currentCount stale 보정만 수행 — fetchCurrentValue 호출은 OK, checkCondition 은 호출되지
            // 않아야 함
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(1);

            // when
            achievementService.checkAllDynamicAchievements(TEST_USER_ID);

            // then
            verify(mockStrategy, never())
                    .checkCondition(any(AchievementSyncContext.class), any(Achievement.class));
        }

        @Test
        @DisplayName("Strategy가 없는 데이터 소스는 스킵한다")
        void checkAllDynamicAchievements_skipsUnknownDataSource() {
            // given
            Achievement achievement = createTestAchievement(1L, "UNKNOWN_ACHIEVEMENT", 1, 50);

            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(null);
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.checkAllDynamicAchievements(TEST_USER_ID);

            // then
            verify(userAchievementRepository, never())
                    .findByUserIdAndAchievementId(anyString(), anyLong());
        }
    }

    @Nested
    @DisplayName("autoClaimRewards 테스트")
    class AutoClaimRewardsTest {

        @Test
        @DisplayName("수령 가능한 업적 보상을 자동으로 수령한다")
        void autoClaimRewards_claimsAllClaimable() {
            // given
            Achievement achievement = createTestAchievement(1L, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement claimableAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of(claimableAchievement));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(1);
            when(userAchievementRepository.save(any(UserAchievement.class)))
                    .thenReturn(claimableAchievement);

            // when
            achievementService.autoClaimRewards(TEST_USER_ID);

            // then
            assertThat(claimableAchievement.getIsRewardClaimed()).isTrue();
            verify(userExperienceService)
                    .addExperience(
                            eq(TEST_USER_ID),
                            eq(50),
                            eq(ExpSourceType.ACHIEVEMENT),
                            eq(1L),
                            anyString(),
                            eq("기타"));
            verify(userAchievementRepository).save(claimableAchievement);
        }

        @Test
        @DisplayName("이미 다른 경로에서 수령된 업적(가드 0 반환)은 보상을 재지급하지 않는다")
        void autoClaimRewards_alreadyClaimedByGuard_skips() {
            // given: 이벤트 즉시 수령이 먼저 처리해 markRewardClaimed 가 0을 반환
            Achievement achievement = createTestAchievement(1L, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement claimableAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of(claimableAchievement));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(0);

            // when
            achievementService.autoClaimRewards(TEST_USER_ID);

            // then: 경험치/칭호 재지급 없음
            verify(userExperienceService, never())
                    .addExperience(any(), anyInt(), any(), any(), any(), any());
            verify(titleService, never()).grantTitle(any(), any());
            verify(userAchievementRepository, never()).save(any(UserAchievement.class));
        }
    }

    @Nested
    @DisplayName("getCompletedAchievements 테스트")
    class GetCompletedAchievementsTest {

        @Test
        @DisplayName("완료된 업적 목록을 조회한다")
        void getCompletedAchievements_success() {
            // given
            Achievement achievement = createTestAchievement(1L, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement completedAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findCompletedByUserId(TEST_USER_ID))
                    .thenReturn(List.of(completedAchievement));

            // when
            List<UserAchievementResponse> result =
                    achievementService.getCompletedAchievements(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getIsCompleted()).isTrue();
        }
    }

    @Nested
    @DisplayName("getClaimableAchievements 테스트")
    class GetClaimableAchievementsTest {

        @Test
        @DisplayName("수령 가능한 업적 목록을 조회한다")
        void getClaimableAchievements_success() {
            // given
            Achievement achievement = createTestAchievement(1L, "FIRST_MISSION_COMPLETE", 1, 50);
            UserAchievement claimableAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of(claimableAchievement));

            // when
            List<UserAchievementResponse> result =
                    achievementService.getClaimableAchievements(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
        }
    }

    @Nested
    @DisplayName("getAchievementsByMissionCategoryId 테스트")
    class GetAchievementsByMissionCategoryIdTest {

        @Test
        @DisplayName("미션 카테고리 ID로 업적을 조회한다")
        void getAchievementsByMissionCategoryId_success() {
            // given
            Long missionCategoryId = 1L;
            Achievement achievement =
                    createTestAchievement(1L, "CATEGORY_MISSION_COMPLETE", 10, 100);

            when(achievementCacheService.getAchievementsByMissionCategoryId(missionCategoryId))
                    .thenReturn(List.of(achievement));

            // when
            List<AchievementResponse> result =
                    achievementService.getAchievementsByMissionCategoryId(missionCategoryId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("CATEGORY_MISSION_COMPLETE");
        }

        @Test
        @DisplayName("해당 카테고리의 업적이 없으면 빈 목록을 반환한다")
        void getAchievementsByMissionCategoryId_empty() {
            // given
            Long missionCategoryId = 999L;
            when(achievementCacheService.getAchievementsByMissionCategoryId(missionCategoryId))
                    .thenReturn(List.of());

            // when
            List<AchievementResponse> result =
                    achievementService.getAchievementsByMissionCategoryId(missionCategoryId);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("getInProgressAchievements 테스트")
    class GetInProgressAchievementsTest {

        @Test
        @DisplayName("진행 중인 업적 목록을 조회한다")
        void getInProgressAchievements_success() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_COMPLETE_10", 10, 100);
            UserAchievement inProgressAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, false);

            when(userAchievementRepository.findInProgressByUserId(TEST_USER_ID))
                    .thenReturn(List.of(inProgressAchievement));

            // when
            List<UserAchievementResponse> result =
                    achievementService.getInProgressAchievements(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getIsCompleted()).isFalse();
            assertThat(result.get(0).getCurrentCount()).isEqualTo(5);
        }

        @Test
        @DisplayName("진행 중인 업적이 없으면 빈 목록을 반환한다")
        void getInProgressAchievements_empty() {
            // given
            when(userAchievementRepository.findInProgressByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            List<UserAchievementResponse> result =
                    achievementService.getInProgressAchievements(TEST_USER_ID);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("checkAchievementsByDataSource 테스트")
    class CheckAchievementsByDataSourceTest {

        @Test
        @DisplayName("특정 데이터 소스의 업적을 체크한다")
        void checkAchievementsByDataSource_success() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_COMPLETE_10", 10, 100);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(10);
            // LUT-538: 생성 전엔 비어 있고, creator 가 행을 만든 뒤 재조회에서 잡힌다
            AtomicReference<UserAchievement> createdRow = new AtomicReference<>();
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenAnswer(invocation -> Optional.ofNullable(createdRow.get()));
            doAnswer(
                            invocation -> {
                                createdRow.set(
                                        createTestUserAchievement(
                                                1L, TEST_USER_ID, achievement, 0, false));
                                return true;
                            })
                    .when(userAchievementCreator)
                    .create(TEST_USER_ID, 1L);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then
            verify(achievementCacheService).getAchievementsByDataSource("USER_STATS");
            verify(strategyRegistry).getStrategy("USER_STATS");
        }

        @Test
        @DisplayName("Strategy가 없으면 스킵한다")
        void checkAchievementsByDataSource_noStrategy() {
            // given
            when(strategyRegistry.getStrategy("UNKNOWN_SOURCE")).thenReturn(null);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "UNKNOWN_SOURCE");

            // then
            verify(achievementRepository, never())
                    .findByCheckLogicDataSourceAndIsActiveTrue(anyString());
        }

        @Test
        @DisplayName("업적 완료 시 보상을 즉시 자동 수령한다 (홈 sync 대기 없음)")
        void checkAchievementsByDataSource_completedAchievement_claimsImmediately() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_COMPLETE_10", 10, 100);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, false);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(10);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(userAchievement));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(1);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: 완료 처리 + 즉시 보상 수령
            assertThat(userAchievement.getIsCompleted()).isTrue();
            assertThat(userAchievement.getIsRewardClaimed()).isTrue();
            verify(userExperienceService)
                    .addExperience(
                            eq(TEST_USER_ID),
                            eq(100),
                            eq(ExpSourceType.ACHIEVEMENT),
                            eq(1L),
                            anyString(),
                            eq("기타"));
        }

        @Test
        @DisplayName("업적 완료 시 즉시 수령이 실패해도 완료 처리는 유지된다")
        void checkAchievementsByDataSource_immediateClaimFails_completionKept() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_COMPLETE_10", 10, 100);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, false);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(10);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(userAchievement));
            when(userAchievementRepository.markRewardClaimed(1L))
                    .thenThrow(new RuntimeException("DB 오류"));

            // when: 예외가 전파되지 않아야 함
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: 완료 상태는 유지 (보상은 다음 홈 sync 의 autoClaimRewards 가 재시도)
            assertThat(userAchievement.getIsCompleted()).isTrue();
            verify(userExperienceService, never())
                    .addExperience(any(), anyInt(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("이미 다른 경로에서 수령된 업적(가드 0 반환)은 즉시 수령 시 보상을 재지급하지 않는다")
        void checkAchievementsByDataSource_guardReturnsZero_noDoubleReward() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_COMPLETE_10", 10, 100);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, false);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(10);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(userAchievement));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(0);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then
            verify(userExperienceService, never())
                    .addExperience(any(), anyInt(), any(), any(), any(), any());
            verify(titleService, never()).grantTitle(any(), any());
        }
    }

    // =============================================
    // 추가 테스트: 미커버 분기 커버
    // =============================================

    @Nested
    @DisplayName("checkAndUpdateAchievementDynamic 분기 테스트")
    class CheckAndUpdateAchievementDynamicTest {

        @Test
        @DisplayName("비활성 업적은 조건 체크 없이 스킵한다")
        void dynamic_inactiveAchievement_skips() {
            // given
            Achievement achievement = createTestAchievement(1L, "INACTIVE_ACH", 10, 0);
            achievement.setIsActive(false);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then
            verify(mockStrategy, never()).checkCondition(anyString(), any(Achievement.class));
            verify(userAchievementRepository, never())
                    .findByUserIdAndAchievementId(anyString(), anyLong());
        }

        @Test
        @DisplayName("이미 완료된 업적 — currentCount가 stale할 때 Number값으로 갱신한다")
        void dynamic_alreadyCompleted_staleSyncWithNumber() {
            // given
            Achievement achievement = createTestAchievement(1L, "COMPLETED_ACH", 5, 0);
            UserAchievement completedUa =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, true);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(completedUa));
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(8);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: currentCount가 8로 갱신
            assertThat(completedUa.getCurrentCount()).isEqualTo(8);
            verify(mockStrategy, never()).checkCondition(anyString(), any(Achievement.class));
        }

        @Test
        @DisplayName("이미 완료된 업적 — fetchCurrentValue가 Number가 아니면 갱신하지 않는다")
        void dynamic_alreadyCompleted_nonNumberValueSkips() {
            // given
            Achievement achievement = createTestAchievement(1L, "COMPLETED_BOOL_ACH", 1, 0);
            UserAchievement completedUa =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(completedUa));
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement))
                    .thenReturn("NOT_A_NUMBER");

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: currentCount 변화 없음
            assertThat(completedUa.getCurrentCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("이미 완료된 업적 — currentCount가 이미 최신값과 같으면 setCount를 호출하지 않는다")
        void dynamic_alreadyCompleted_noOpWhenCountUnchanged() {
            // given
            Achievement achievement = createTestAchievement(1L, "COMPLETED_ACH", 5, 0);
            UserAchievement completedUa =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, true);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(completedUa));
            // 현재값과 동일한 5 반환
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(5);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: isCompleted 상태 유지, setCount는 호출되지만 값은 동일
            assertThat(completedUa.getIsCompleted()).isTrue();
        }

        @Test
        @DisplayName("조건 충족 — fetchCurrentValue가 Number일 때 진행도를 갱신하고 완료 처리한다")
        void dynamic_conditionMet_numberValue_completesAchievement() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 50);
            setLocalizedNames(achievement);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            stubCreateThenFound(achievement);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(10);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then
            verify(userStatsService).recordAchievementCompleted(TEST_USER_ID);
            assertCompletedEventCarriesLocalizedNames();
        }

        @Test
        @DisplayName("조건 충족 — fetchCurrentValue가 Boolean true일 때 count를 1로 설정한다")
        void dynamic_conditionMet_booleanValue_setsCountTo1() {
            // given
            Achievement achievement = createTestAchievement(1L, "BOOLEAN_ACH", 1, 30);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            stubCreateThenFound(achievement);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement))
                    .thenReturn(Boolean.TRUE);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: count가 1로 설정되어 requiredCount(1)에 도달 → 완료
            verify(userStatsService).recordAchievementCompleted(TEST_USER_ID);
        }

        @Test
        @DisplayName("조건 충족 — isHidden 업적은 이벤트를 발행하지 않는다")
        void dynamic_conditionMet_hiddenAchievement_noEventPublished() {
            // given
            Achievement achievement = createTestAchievement(1L, "HIDDEN_ACH", 1, 0);
            achievement.setIsHidden(true);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            stubCreateThenFound(achievement);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(1);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: 완료 처리는 되지만 이벤트 발행은 없음
            verify(userStatsService).recordAchievementCompleted(TEST_USER_ID);
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("조건 충족 — 기존 userAchievement가 존재하면 새로 생성하지 않는다")
        void dynamic_conditionMet_existingUserAchievement_usesExisting() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 7, false);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(existing));
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(10);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: saveAndFlush 호출 없음 (기존 엔티티 재사용)
            verify(userAchievementRepository, never()).saveAndFlush(any());
            assertThat(existing.getCurrentCount()).isEqualTo(10);
            assertThat(existing.getIsCompleted()).isTrue();
        }

        @Test
        @DisplayName("조건 미충족 — fetchCurrentValue가 Number일 때 진행도를 갱신한다")
        void dynamic_conditionNotMet_numberValue_updatesProgress() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            stubCreateThenFound(achievement);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(false);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(5);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: 완료 처리 없음, 이벤트 없음
            verify(userStatsService, never()).recordAchievementCompleted(any());
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("조건 미충족 — fetchCurrentValue가 Number가 아니면 진행도를 갱신하지 않는다")
        void dynamic_conditionNotMet_nonNumberValue_noUpdate() {
            // given
            Achievement achievement = createTestAchievement(1L, "BOOL_ACH", 1, 0);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.empty());
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(false);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement))
                    .thenReturn(Boolean.FALSE);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then: saveAndFlush 호출 없음 (Number가 아니므로 UserAchievement 생성 안 됨)
            verify(userAchievementRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("조건 미충족 — 기존 userAchievement가 있으면 재사용하여 진행도를 갱신한다")
        void dynamic_conditionNotMet_existingUserAchievement_updatesProgress() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 3, false);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(existing));
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(false);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(6);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then
            assertThat(existing.getCurrentCount()).isEqualTo(6);
            verify(userAchievementRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("LUT-538: 동시 요청이 먼저 생성해 중복 예외가 나도 그 행을 재조회해 진행도를 갱신한다")
        void dynamic_raceCondition_duplicateKey_fallbackToExisting() {
            // given — 신규 가입 직후 업적 동기화가 여러 요청에서 동시에 도는 상황.
            // creator(REQUIRES_NEW)가 중복 예외를 올리고, 호출부는 상대가 만든 행을 재조회해 쓴다.
            // 예전엔 같은 트랜잭션에서 saveAndFlush 가 터져 세션이 오염되고 동기화 전체가 실패했다.
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement createdByOther =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 0, false);
            AtomicReference<UserAchievement> row = new AtomicReference<>();

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(10);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenAnswer(invocation -> Optional.ofNullable(row.get()));
            doAnswer(
                            invocation -> {
                                row.set(createdByOther);
                                throw new DataIntegrityViolationException("duplicate key");
                            })
                    .when(userAchievementCreator)
                    .create(TEST_USER_ID, 1L);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then — 예외가 전파되지 않고 상대가 만든 행의 진행도가 갱신된다
            assertThat(createdByOther.getCurrentCount()).isEqualTo(10);
        }

        @Test
        @DisplayName("LUT-719: 생성이 false(ON CONFLICT 0행)로 돌아오면 재조회한 상대의 행을 갱신한다 — 예외·ERROR 로그 없음")
        void getOrCreate_requeriesWhenInsertIfAbsentReturnsFalse() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement createdByOther =
                    createTestUserAchievement(99L, TEST_USER_ID, achievement, 0, false);
            AtomicReference<UserAchievement> row = new AtomicReference<>();

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(10);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenAnswer(invocation -> Optional.ofNullable(row.get()));
            doAnswer(
                            invocation -> {
                                row.set(createdByOther);
                                return false;
                            })
                    .when(userAchievementCreator)
                    .create(TEST_USER_ID, 1L);

            // when
            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            // then
            assertThat(createdByOther.getCurrentCount()).isEqualTo(10);
        }
    }

    @Nested
    @DisplayName("checkAndUpdateAchievementWithContext 분기 테스트")
    class CheckAndUpdateAchievementWithContextTest {

        private UserStats buildUserStats() {
            return UserStats.builder().userId(TEST_USER_ID).totalMissionCompletions(10).build();
        }

        private void setupBuildSyncContextMocks() {
            when(userStatsRepository.findByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(buildUserStats()));
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userCategoryExperienceRepository.findByUserIdOrderByTotalExpDesc(TEST_USER_ID))
                    .thenReturn(List.of());
            when(guildQueryFacade.getUserGuildMemberships(TEST_USER_ID)).thenReturn(List.of());
        }

        @Test
        @DisplayName("비활성 업적은 컨텍스트 기반 체크에서도 스킵한다")
        void withCtx_inactiveAchievement_skips() {
            // given
            Achievement achievement = createTestAchievement(1L, "INACTIVE_ACH", 5, 0);
            achievement.setIsActive(false);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            verify(mockStrategy, never())
                    .checkCondition(any(AchievementSyncContext.class), any(Achievement.class));
        }

        @Test
        @DisplayName("이미 완료된 업적 — stale currentCount를 Number값으로 갱신한다")
        void withCtx_alreadyCompleted_staleSyncWithNumber() {
            // given
            Achievement achievement = createTestAchievement(1L, "COMPLETED_ACH", 5, 0);
            UserAchievement completedUa =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, true);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(completedUa));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(9);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            assertThat(completedUa.getCurrentCount()).isEqualTo(9);
            verify(mockStrategy, never())
                    .checkCondition(any(AchievementSyncContext.class), any(Achievement.class));
        }

        @Test
        @DisplayName("이미 완료된 업적 — currentCount 최신값과 동일하면 setCount 변경 없음")
        void withCtx_alreadyCompleted_noOpWhenCountSame() {
            // given
            Achievement achievement = createTestAchievement(1L, "COMPLETED_ACH", 5, 0);
            UserAchievement completedUa =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, true);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(completedUa));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(5);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then: isCompleted 상태 유지
            assertThat(completedUa.getIsCompleted()).isTrue();
            assertThat(completedUa.getCurrentCount()).isEqualTo(5);
        }

        @Test
        @DisplayName("이미 완료된 업적 — fetchCurrentValue가 Number가 아니면 갱신하지 않는다")
        void withCtx_alreadyCompleted_nonNumberSkips() {
            // given
            Achievement achievement = createTestAchievement(1L, "COMPLETED_BOOL", 1, 0);
            UserAchievement completedUa =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(completedUa));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn("TEXT");
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then: count 변화 없음
            assertThat(completedUa.getCurrentCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("조건 충족 — Number 반환값으로 진행도 갱신하고 완료 처리한다")
        void withCtx_conditionMet_numberValue_completesAchievement() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 50);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(true);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(10);
            stubCreateThenFound(achievement);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());
            setLocalizedNames(achievement);

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            verify(userStatsService).recordAchievementCompleted(TEST_USER_ID);
            assertCompletedEventCarriesLocalizedNames();
        }

        @Test
        @DisplayName("조건 충족 — Boolean true 반환값으로 count를 1로 설정하고 완료 처리한다")
        void withCtx_conditionMet_booleanValue_setsCountTo1() {
            // given
            Achievement achievement = createTestAchievement(1L, "BOOLEAN_ACH", 1, 30);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(true);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(Boolean.TRUE);
            stubCreateThenFound(achievement);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            verify(userStatsService).recordAchievementCompleted(TEST_USER_ID);
        }

        @Test
        @DisplayName("조건 충족 — fetchCurrentValue가 Number/Boolean 모두 아니면 완료 처리를 하지 않는다")
        void withCtx_conditionMet_unknownValueType_doesNotComplete() {
            // given
            // 기존 userAchievement가 있으면 getOrCreate 없이 바로 fetchCurrentValue 분기로 진입
            Achievement achievement = createTestAchievement(1L, "UNKNOWN_TYPE_ACH", 1, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 0, false);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(existing));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(true);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn("UNKNOWN");
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then: 완료 처리 없음 (Number/Boolean이 아니므로 return)
            verify(userStatsService, never()).recordAchievementCompleted(any());
        }

        @Test
        @DisplayName("조건 충족 — isHidden 업적은 이벤트를 발행하지 않는다")
        void withCtx_conditionMet_hiddenAchievement_noEventPublished() {
            // given
            Achievement achievement = createTestAchievement(1L, "HIDDEN_CTX_ACH", 1, 0);
            achievement.setIsHidden(true);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(true);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(1);
            stubCreateThenFound(achievement);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            verify(userStatsService).recordAchievementCompleted(TEST_USER_ID);
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("조건 충족 — currentCount가 이미 최신값과 동일하면 setCount를 호출하지 않는다")
        void withCtx_conditionMet_noOpWhenCountUnchanged() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 10, true);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(existing));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            // 이미 완료된 행 → fetchCurrentValue 호출 경로 (stale 보정)
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(10);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then: count 변화 없음, checkCondition 호출 없음
            assertThat(existing.getCurrentCount()).isEqualTo(10);
            verify(mockStrategy, never())
                    .checkCondition(any(AchievementSyncContext.class), any(Achievement.class));
        }

        @Test
        @DisplayName("조건 충족 — 기존 userAchievement가 있으면 getOrCreate 없이 재사용한다")
        void withCtx_conditionMet_existingUserAchievement_usesExisting() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 7, false);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(existing));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(true);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(10);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            assertThat(existing.getCurrentCount()).isEqualTo(10);
            assertThat(existing.getIsCompleted()).isTrue();
            verify(userAchievementRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("조건 미충족 — Number값으로 진행도만 갱신한다")
        void withCtx_conditionNotMet_numberValue_updatesProgress() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(4);
            stubCreateThenFound(achievement);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            verify(userStatsService, never()).recordAchievementCompleted(any());
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("조건 미충족 — Number가 아닌 값이면 UserAchievement를 생성하지 않는다")
        void withCtx_conditionNotMet_nonNumberValue_noCreate() {
            // given
            Achievement achievement = createTestAchievement(1L, "BOOL_ACH", 1, 0);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(Boolean.FALSE);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then: saveAndFlush 없음
            verify(userAchievementRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("조건 미충족 — 기존 userAchievement가 있으면 재사용하여 count를 갱신한다")
        void withCtx_conditionNotMet_existingUserAchievement_updatesCount() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 3, false);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(existing));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(6);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            assertThat(existing.getCurrentCount()).isEqualTo(6);
            verify(userAchievementRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("조건 미충족 — count가 동일하면 setCount를 호출하지 않는다")
        void withCtx_conditionNotMet_noOpWhenCountSame() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 6, false);

            setupBuildSyncContextMocks();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(existing));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(6);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            achievementService.syncUserAchievements(TEST_USER_ID);

            // then: 값 동일하므로 상태 변화 없음
            assertThat(existing.getCurrentCount()).isEqualTo(6);
            assertThat(existing.getIsCompleted()).isFalse();
        }
    }

    @Nested
    @DisplayName("buildSyncContext 분기 테스트")
    class BuildSyncContextTest {

        @Test
        @DisplayName("UserStats, UserExperience가 없어도 컨텍스트를 생성한다")
        void buildSyncContext_allOptionalAbsent() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userCategoryExperienceRepository.findByUserIdOrderByTotalExpDesc(TEST_USER_ID))
                    .thenReturn(List.of());
            when(guildQueryFacade.getUserGuildMemberships(TEST_USER_ID)).thenReturn(List.of());
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(0);
            stubCreateThenFound(achievement);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when & then: 예외 없이 정상 동작
            assertThat(achievementService.syncUserAchievements(TEST_USER_ID)).isTrue();
        }

        @Test
        @DisplayName("길드 마스터가 있으면 컨텍스트에 guildMaster=true로 설정된다")
        void buildSyncContext_guildMasterPresent() {
            // given
            Achievement achievement = createTestAchievement(1L, "GUILD_MASTER_ACH", 1, 0);
            io.pinkspider.global.facade.dto.GuildMembershipInfo masterInfo =
                    new io.pinkspider.global.facade.dto.GuildMembershipInfo(
                            1L, "테스트 길드", null, 1, true, false);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userCategoryExperienceRepository.findByUserIdOrderByTotalExpDesc(TEST_USER_ID))
                    .thenReturn(List.of());
            when(guildQueryFacade.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(masterInfo));
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(0);
            stubCreateThenFound(achievement);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when & then: guildMaster 여부가 컨텍스트에 포함되어 정상 실행
            assertThat(achievementService.syncUserAchievements(TEST_USER_ID)).isTrue();
        }

        @Test
        @DisplayName("guildQueryFacade 예외 발생 시 guildMaster=false로 컨텍스트를 생성한다")
        void buildSyncContext_guildFacadeException_defaultsToFalse() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userCategoryExperienceRepository.findByUserIdOrderByTotalExpDesc(TEST_USER_ID))
                    .thenReturn(List.of());
            when(guildQueryFacade.getUserGuildMemberships(TEST_USER_ID))
                    .thenThrow(new RuntimeException("서비스 연결 실패"));
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(0);
            stubCreateThenFound(achievement);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when: 예외 발생해도 guildMaster=false로 정상 진행
            assertThat(achievementService.syncUserAchievements(TEST_USER_ID)).isTrue();
        }

        @Test
        @DisplayName("guildQueryFacade가 null을 반환하면 guildMaster=false로 설정한다")
        void buildSyncContext_guildFacadeReturnsNull_defaultsToFalse() {
            // given
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userCategoryExperienceRepository.findByUserIdOrderByTotalExpDesc(TEST_USER_ID))
                    .thenReturn(List.of());
            when(guildQueryFacade.getUserGuildMemberships(TEST_USER_ID)).thenReturn(null);
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of());
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(0);
            stubCreateThenFound(achievement);
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when & then
            assertThat(achievementService.syncUserAchievements(TEST_USER_ID)).isTrue();
        }
    }

    @Nested
    @DisplayName("claimReward / claimRewardInternal 추가 분기 테스트")
    class ClaimRewardAdditionalTest {

        @Test
        @DisplayName("rewardExp가 0이면 경험치 지급을 호출하지 않는다")
        void claimReward_zeroExp_noExpGranted() {
            // given
            Long achievementId = 2L;
            Achievement achievement = createTestAchievement(achievementId, "ZERO_EXP_ACH", 1, 0);
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findByUserIdAndAchievementId(
                            TEST_USER_ID, achievementId))
                    .thenReturn(Optional.of(userAchievement));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(1);

            // when
            achievementService.claimReward(TEST_USER_ID, achievementId);

            // then: 경험치 지급 없음
            verify(userExperienceService, never())
                    .addExperience(any(), anyInt(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("rewardTitleId가 null이면 칭호 부여를 호출하지 않는다")
        void claimReward_noTitle_noGrantTitle() {
            // given
            Long achievementId = 3L;
            Achievement achievement = createTestAchievement(achievementId, "NO_TITLE_ACH", 1, 100);
            // rewardTitleId = null (기본값)
            UserAchievement userAchievement =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findByUserIdAndAchievementId(
                            TEST_USER_ID, achievementId))
                    .thenReturn(Optional.of(userAchievement));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(1);

            // when
            achievementService.claimReward(TEST_USER_ID, achievementId);

            // then
            verify(titleService, never()).grantTitle(any(), any());
        }

        @Test
        @DisplayName("autoClaimRewards — rewardExp가 0이면 경험치 지급 없이 저장한다")
        void autoClaimRewards_zeroExp_noExpGranted() {
            // given
            Achievement achievement = createTestAchievement(1L, "ZERO_EXP_ACH", 1, 0);
            UserAchievement claimable =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of(claimable));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(1);
            when(userAchievementRepository.save(any())).thenReturn(claimable);

            // when
            achievementService.autoClaimRewards(TEST_USER_ID);

            // then
            verify(userExperienceService, never())
                    .addExperience(any(), anyInt(), any(), any(), any(), any());
            verify(userAchievementRepository).save(claimable);
        }

        @Test
        @DisplayName("autoClaimRewards — rewardTitleId가 있으면 칭호를 부여한다")
        void autoClaimRewards_withTitle_grantsTitle() {
            // given
            Achievement achievement = createTestAchievement(1L, "TITLE_ACH", 1, 0);
            achievement.setRewardTitleId(99L);
            UserAchievement claimable =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of(claimable));
            when(userAchievementRepository.markRewardClaimed(1L)).thenReturn(1);
            when(userAchievementRepository.save(any())).thenReturn(claimable);

            // when
            achievementService.autoClaimRewards(TEST_USER_ID);

            // then
            verify(titleService).grantTitle(TEST_USER_ID, 99L);
        }

        @Test
        @DisplayName("autoClaimRewards — claimRewardInternal에서 예외 발생 시 다른 업적은 계속 처리한다")
        void autoClaimRewards_exceptionInOne_continuesWithOthers() {
            // given
            Achievement ach1 = createTestAchievement(1L, "ACH_1", 1, 0);
            Achievement ach2 = createTestAchievement(2L, "ACH_2", 1, 50);
            UserAchievement claimable1 = createTestUserAchievement(1L, TEST_USER_ID, ach1, 1, true);
            UserAchievement claimable2 = createTestUserAchievement(2L, TEST_USER_ID, ach2, 1, true);

            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of(claimable1, claimable2));
            // ach1은 수령 처리 중 예외 발생
            when(userAchievementRepository.markRewardClaimed(1L))
                    .thenThrow(new RuntimeException("DB 오류"));
            when(userAchievementRepository.markRewardClaimed(2L)).thenReturn(1);
            when(userAchievementRepository.save(any())).thenReturn(claimable2);

            // when
            achievementService.autoClaimRewards(TEST_USER_ID);

            // then: ach2 보상은 정상 수령
            assertThat(claimable2.getIsRewardClaimed()).isTrue();
        }

        @Test
        @DisplayName("syncUserAchievements — buildSyncContext 내 예외 발생 시 false를 반환한다")
        void syncUserAchievements_internalException_returnsFalse() {
            // given
            // buildSyncContext 순서: userStatsRepo → userExperienceRepo → categoryExpRepo →
            // guildFacade → findAllByUserIdForSync
            // findAllByUserIdForSync에서 예외 발생 → syncUserAchievements catch → false 반환
            // guildQueryFacade는 Mockito 기본값(빈 List)이므로 별도 stubbing 불필요
            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userCategoryExperienceRepository.findByUserIdOrderByTotalExpDesc(TEST_USER_ID))
                    .thenReturn(List.of());
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenThrow(new RuntimeException("DB 연결 실패"));

            // when
            boolean result = achievementService.syncUserAchievements(TEST_USER_ID);

            // then
            assertThat(result).isFalse();
        }
    }

    @Nested
    @DisplayName("LUT-255 다국어")
    class LocaleTest {

        @Test
        @DisplayName("locale=en이면 getAllAchievements 응답의 이름/카테고리명이 영어로 채워진다")
        void getAllAchievements_localeEn_returnsEnglishNameAndCategory() {
            // given
            Achievement achievement =
                    Achievement.builder()
                            .name("첫 미션 완료")
                            .nameEn("First Mission Complete")
                            .description("첫 미션을 완료하세요")
                            .descriptionEn("Complete your first mission")
                            .categoryCode("MISSION")
                            .missionCategoryId(5L)
                            .requiredCount(1)
                            .rewardExp(50)
                            .isActive(true)
                            .isHidden(false)
                            .checkLogicDataSource("USER_STATS")
                            .checkLogicDataField("totalMissionCompletions")
                            .comparisonOperator("GTE")
                            .build();
            setId(achievement, 1L);

            when(achievementCacheService.getVisibleAchievements()).thenReturn(List.of(achievement));
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(
                            List.of(
                                    MissionCategoryResponse.builder()
                                            .id(5L)
                                            .name("독서")
                                            .nameEn("Reading")
                                            .isActive(true)
                                            .build()));

            // when
            List<AchievementResponse> result = achievementService.getAllAchievements("en");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("First Mission Complete");
            assertThat(result.get(0).getDescription()).isEqualTo("Complete your first mission");
            assertThat(result.get(0).getMissionCategoryName()).isEqualTo("Reading");
        }

        @Test
        @DisplayName("locale=null이면 getAllAchievements 응답이 한국어로 채워진다")
        void getAllAchievements_localeNull_returnsKorean() {
            // given
            Achievement achievement =
                    Achievement.builder()
                            .name("첫 미션 완료")
                            .nameEn("First Mission Complete")
                            .description("첫 미션을 완료하세요")
                            .descriptionEn("Complete your first mission")
                            .categoryCode("MISSION")
                            .missionCategoryId(5L)
                            .requiredCount(1)
                            .rewardExp(50)
                            .isActive(true)
                            .isHidden(false)
                            .checkLogicDataSource("USER_STATS")
                            .checkLogicDataField("totalMissionCompletions")
                            .comparisonOperator("GTE")
                            .build();
            setId(achievement, 1L);

            when(achievementCacheService.getVisibleAchievements()).thenReturn(List.of(achievement));
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(
                            List.of(
                                    MissionCategoryResponse.builder()
                                            .id(5L)
                                            .name("독서")
                                            .nameEn("Reading")
                                            .isActive(true)
                                            .build()));

            // when
            List<AchievementResponse> result = achievementService.getAllAchievements(null);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("첫 미션 완료");
            assertThat(result.get(0).getDescription()).isEqualTo("첫 미션을 완료하세요");
            assertThat(result.get(0).getMissionCategoryName()).isEqualTo("독서");
        }

        @Test
        @DisplayName("locale=en이면 getUserAchievements의 rewardTitleName이 영어로 채워진다")
        void getUserAchievements_localeEn_rewardTitleNameEnglish() {
            // given
            Achievement achievement =
                    Achievement.builder()
                            .name("길드 첫 가입")
                            .description("길드에 최초 가입")
                            .categoryCode("GUILD")
                            .requiredCount(1)
                            .rewardExp(50)
                            .isActive(true)
                            .isHidden(false)
                            .checkLogicDataSource("USER_STATS")
                            .checkLogicDataField("guildJoinCount")
                            .comparisonOperator("GTE")
                            .rewardTitleId(10L)
                            .build();
            setId(achievement, 1L);
            UserAchievement ua = createTestUserAchievement(1L, TEST_USER_ID, achievement, 1, true);

            io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Title title =
                    io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Title
                            .builder()
                            .name("최초의")
                            .nameEn("The First")
                            .rarity(io.pinkspider.global.enums.TitleRarity.LEGENDARY)
                            .build();
            setId(title, 10L);

            when(userAchievementRepository.findByUserIdWithAchievement(TEST_USER_ID))
                    .thenReturn(List.of(ua));
            when(titleRepository.findAllById(java.util.Set.of(10L))).thenReturn(List.of(title));

            // when
            List<UserAchievementResponse> result =
                    achievementService.getUserAchievements(TEST_USER_ID, "en");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getRewardTitleName()).isEqualTo("The First");
        }
    }

    @Nested
    @DisplayName("분기 보강 — 목록 필터·null currentCount·Boolean false·null 컬렉션")
    class BranchCoverageTest {

        private Achievement createCategoryAchievement(
                Long id, String name, Long missionCategoryId) {
            Achievement achievement =
                    Achievement.builder()
                            .name(name)
                            .description(name + " 설명")
                            .categoryCode("MISSION")
                            .requiredCount(1000)
                            .rewardExp(100)
                            .isActive(true)
                            .isHidden(false)
                            .checkLogicDataSource("USER_CATEGORY_EXPERIENCE")
                            .checkLogicDataField("categoryExp")
                            .comparisonOperator("GTE")
                            .missionCategoryId(missionCategoryId)
                            .build();
            setId(achievement, id);
            return achievement;
        }

        private UserAchievement createUserAchievementWithNullCount(
                Long id, Achievement achievement, boolean isCompleted) {
            UserAchievement ua =
                    UserAchievement.builder()
                            .userId(TEST_USER_ID)
                            .achievement(achievement)
                            .currentCount(null)
                            .isCompleted(isCompleted)
                            .isRewardClaimed(false)
                            .build();
            setId(ua, id);
            return ua;
        }

        private void stubSyncContext() {
            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userCategoryExperienceRepository.findByUserIdOrderByTotalExpDesc(TEST_USER_ID))
                    .thenReturn(List.of());
            when(guildQueryFacade.getUserGuildMemberships(TEST_USER_ID)).thenReturn(List.of());
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());
        }

        @Test
        @DisplayName("getAllAchievements — 메타에 없는 카테고리 업적은 제외되고, 카테고리 ID 없는 업적은 유지된다")
        void getAllAchievements_filtersOrphaned_keepsNullCategoryId() {
            Achievement orphaned = createCategoryAchievement(1L, "사라진 카테고리", 99L);
            Achievement nullCategory = createCategoryAchievement(2L, "카테고리 미지정", null);
            Achievement alive = createCategoryAchievement(3L, "운동 마스터", 1L);

            when(missionCategoryService.getActiveCategories())
                    .thenReturn(
                            List.of(
                                    MissionCategoryResponse.builder()
                                            .id(1L)
                                            .name("운동")
                                            .isActive(true)
                                            .build()));
            when(achievementCacheService.getVisibleAchievements())
                    .thenReturn(List.of(orphaned, nullCategory, alive));

            List<AchievementResponse> result = achievementService.getAllAchievements();

            assertThat(result)
                    .extracting(AchievementResponse::getName)
                    .containsExactly("카테고리 미지정", "운동 마스터");
        }

        @Test
        @DisplayName("getAchievementsByCategoryCode — 숨김 업적과 메타에 없는 카테고리 업적은 제외된다")
        void getAchievementsByCategoryCode_filtersHiddenAndOrphaned() {
            Achievement hidden = createTestAchievement(1L, "HIDDEN", 1, 0);
            hidden.setIsHidden(true);
            Achievement orphaned = createCategoryAchievement(2L, "사라진 카테고리", 99L);
            Achievement visible = createTestAchievement(3L, "VISIBLE", 1, 0);

            when(achievementCacheService.getAchievementsByCategoryCode("MISSION"))
                    .thenReturn(List.of(hidden, orphaned, visible));

            List<AchievementResponse> result =
                    achievementService.getAchievementsByCategoryCode("MISSION");

            assertThat(result).extracting(AchievementResponse::getName).containsExactly("VISIBLE");
        }

        @Test
        @DisplayName("getAchievementsByMissionCategoryId — 숨김 업적과 메타에 없는 카테고리 업적은 제외된다")
        void getAchievementsByMissionCategoryId_filtersHiddenAndOrphaned() {
            Achievement hidden = createCategoryAchievement(1L, "숨김", 1L);
            hidden.setIsHidden(true);
            Achievement orphaned = createCategoryAchievement(2L, "사라진 카테고리", 99L);
            Achievement visible = createCategoryAchievement(3L, "운동 마스터", 1L);

            when(missionCategoryService.getActiveCategories())
                    .thenReturn(
                            List.of(
                                    MissionCategoryResponse.builder()
                                            .id(1L)
                                            .name("운동")
                                            .isActive(true)
                                            .build()));
            when(achievementCacheService.getAchievementsByMissionCategoryId(1L))
                    .thenReturn(List.of(hidden, orphaned, visible));

            List<AchievementResponse> result =
                    achievementService.getAchievementsByMissionCategoryId(1L);

            assertThat(result).extracting(AchievementResponse::getName).containsExactly("운동 마스터");
        }

        @Test
        @DisplayName("buildSyncContext — 카테고리 경험치·유저 업적 조회가 null 이어도 빈 목록으로 컨텍스트를 만든다")
        void buildSyncContext_nullCollections_fallbackToEmpty() {
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);

            when(userStatsRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userExperienceRepository.findByUserId(TEST_USER_ID)).thenReturn(Optional.empty());
            when(userCategoryExperienceRepository.findByUserIdOrderByTotalExpDesc(TEST_USER_ID))
                    .thenReturn(null);
            when(guildQueryFacade.getUserGuildMemberships(TEST_USER_ID)).thenReturn(List.of());
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID)).thenReturn(null);
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn("NA");
            when(userAchievementRepository.findClaimableByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            assertThat(achievementService.syncUserAchievements(TEST_USER_ID)).isTrue();
            verify(userAchievementRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("ctx 경로 — 이미 완료된 행의 currentCount 가 null 이면 최신값으로 채운다")
        void withCtx_alreadyCompleted_nullCount_isFilled() {
            Achievement achievement = createTestAchievement(1L, "COMPLETED_ACH", 5, 0);
            UserAchievement completed = createUserAchievementWithNullCount(1L, achievement, true);

            stubSyncContext();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(completed));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(7);

            achievementService.syncUserAchievements(TEST_USER_ID);

            assertThat(completed.getCurrentCount()).isEqualTo(7);
            assertThat(completed.getIsCompleted()).isTrue();
            verify(userStatsService, never()).recordAchievementCompleted(any());
        }

        @Test
        @DisplayName("ctx 경로 — 조건 충족이지만 fetchCurrentValue 가 Boolean false 면 완료 처리하지 않는다")
        void withCtx_conditionMet_booleanFalse_doesNotComplete() {
            Achievement achievement = createTestAchievement(1L, "BOOL_FALSE", 1, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 0, false);

            stubSyncContext();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(existing));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(true);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(Boolean.FALSE);

            achievementService.syncUserAchievements(TEST_USER_ID);

            assertThat(existing.getCurrentCount()).isZero();
            assertThat(existing.getIsCompleted()).isFalse();
            verify(userStatsService, never()).recordAchievementCompleted(any());
        }

        @Test
        @DisplayName("ctx 경로 — 조건 충족 + currentCount null 이면 값을 채우고, 목표 미달이면 완료하지 않는다")
        void withCtx_conditionMet_nullCount_filledButNotCompleted() {
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement existing = createUserAchievementWithNullCount(1L, achievement, false);

            stubSyncContext();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(existing));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(true);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(4);

            achievementService.syncUserAchievements(TEST_USER_ID);

            assertThat(existing.getCurrentCount()).isEqualTo(4);
            assertThat(existing.getIsCompleted()).isFalse();
            verify(userStatsService, never()).recordAchievementCompleted(any());
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("ctx 경로 — 조건 충족이지만 count 가 동일하고 목표 미달이면 setCount·완료 모두 없다")
        void withCtx_conditionMet_sameCount_notCompleted_noop() {
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 5, false);

            stubSyncContext();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(existing));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(true);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(5);

            achievementService.syncUserAchievements(TEST_USER_ID);

            assertThat(existing.getCurrentCount()).isEqualTo(5);
            assertThat(existing.getIsCompleted()).isFalse();
            verify(userStatsService, never()).recordAchievementCompleted(any());
        }

        @Test
        @DisplayName("ctx 경로 — 조건 미충족 + currentCount null 이면 Number 값으로 채운다")
        void withCtx_conditionNotMet_nullCount_isFilled() {
            Achievement achievement = createTestAchievement(1L, "MISSION_10", 10, 0);
            UserAchievement existing = createUserAchievementWithNullCount(1L, achievement, false);

            stubSyncContext();
            when(userAchievementRepository.findAllByUserIdForSync(TEST_USER_ID))
                    .thenReturn(List.of(existing));
            when(achievementCacheService.getAchievementsWithCheckLogic())
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(mockStrategy.checkCondition(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(false);
            when(mockStrategy.fetchCurrentValue(any(AchievementSyncContext.class), eq(achievement)))
                    .thenReturn(3);

            achievementService.syncUserAchievements(TEST_USER_ID);

            assertThat(existing.getCurrentCount()).isEqualTo(3);
            assertThat(existing.getIsCompleted()).isFalse();
        }

        @Test
        @DisplayName("dynamic 경로 — 이미 완료된 행의 currentCount 가 null 이면 최신값으로 채운다")
        void dynamic_alreadyCompleted_nullCount_isFilled() {
            Achievement achievement = createTestAchievement(1L, "COMPLETED_ACH", 5, 0);
            UserAchievement completed = createUserAchievementWithNullCount(1L, achievement, true);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(completed));
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn(9);

            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            assertThat(completed.getCurrentCount()).isEqualTo(9);
            verify(mockStrategy, never()).checkCondition(anyString(), any(Achievement.class));
        }

        @Test
        @DisplayName("dynamic 경로 — 조건 충족이지만 fetchCurrentValue 가 Boolean false 면 count 변경·완료가 없다")
        void dynamic_conditionMet_booleanFalse_noCompletion() {
            Achievement achievement = createTestAchievement(1L, "BOOL_FALSE", 1, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 0, false);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(existing));
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement))
                    .thenReturn(Boolean.FALSE);

            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            assertThat(existing.getCurrentCount()).isZero();
            assertThat(existing.getIsCompleted()).isFalse();
            verify(userStatsService, never()).recordAchievementCompleted(any());
        }

        @Test
        @DisplayName("dynamic 경로 — 조건 충족이지만 fetchCurrentValue 가 Number/Boolean 이 아니면 완료하지 않는다")
        void dynamic_conditionMet_unknownType_noCompletion() {
            Achievement achievement = createTestAchievement(1L, "UNKNOWN_TYPE", 1, 0);
            UserAchievement existing =
                    createTestUserAchievement(1L, TEST_USER_ID, achievement, 0, false);

            when(achievementCacheService.getAchievementsByDataSource("USER_STATS"))
                    .thenReturn(List.of(achievement));
            when(strategyRegistry.getStrategy("USER_STATS")).thenReturn(mockStrategy);
            when(userAchievementRepository.findByUserIdAndAchievementId(TEST_USER_ID, 1L))
                    .thenReturn(Optional.of(existing));
            when(mockStrategy.checkCondition(TEST_USER_ID, achievement)).thenReturn(true);
            when(mockStrategy.fetchCurrentValue(TEST_USER_ID, achievement)).thenReturn("TEXT");

            achievementService.checkAchievementsByDataSource(TEST_USER_ID, "USER_STATS");

            assertThat(existing.getCurrentCount()).isZero();
            verify(userStatsService, never()).recordAchievementCompleted(any());
            verify(eventPublisher, never()).publishEvent(any());
        }
    }
}
