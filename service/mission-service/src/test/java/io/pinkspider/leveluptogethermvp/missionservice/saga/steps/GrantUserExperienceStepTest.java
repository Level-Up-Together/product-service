package io.pinkspider.leveluptogethermvp.missionservice.saga.steps;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.UserExperienceDto;
import io.pinkspider.global.saga.SagaStepResult;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus;
import io.pinkspider.leveluptogethermvp.missionservice.saga.MissionCompletionContext;
import java.time.LocalDate;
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
@DisplayName("GrantUserExperienceStep 단위 테스트")
class GrantUserExperienceStepTest {

    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    @InjectMocks private GrantUserExperienceStep grantUserExperienceStep;

    private static final String TEST_USER_ID = "test-user-123";
    private static final Long EXECUTION_ID = 1L;
    private static final int EXP_TO_GRANT = 50;

    private Mission mission;
    private MissionParticipant participant;
    private MissionExecution execution;
    private MissionCompletionContext context;
    private UserExperienceDto userExperience;

    @BeforeEach
    void setUp() {
        mission =
                Mission.builder()
                        .title("30일 운동 챌린지")
                        .description("매일 운동하기")
                        .creatorId(TEST_USER_ID)
                        .status(MissionStatus.IN_PROGRESS)
                        .visibility(MissionVisibility.PUBLIC)
                        .type(MissionType.PERSONAL)
                        .categoryId(1L)
                        .categoryName("운동")
                        .expPerCompletion(EXP_TO_GRANT)
                        .build();
        setId(mission, 1L);

        participant =
                MissionParticipant.builder()
                        .mission(mission)
                        .userId(TEST_USER_ID)
                        .status(ParticipantStatus.IN_PROGRESS)
                        .progress(5)
                        .build();
        setId(participant, 1L);

        execution =
                MissionExecution.builder()
                        .participant(participant)
                        .executionDate(LocalDate.now())
                        .status(ExecutionStatus.COMPLETED)
                        .expEarned(EXP_TO_GRANT)
                        .build();
        setId(execution, EXECUTION_ID);

        context = new MissionCompletionContext(EXECUTION_ID, TEST_USER_ID, null);
        context.setExecution(execution);
        context.setParticipant(participant);
        context.setMission(mission);
        context.setUserExpEarned(EXP_TO_GRANT);

        userExperience = new UserExperienceDto(null, TEST_USER_ID, 5, 100, 500, null, null, null);
    }

    @Test
    @DisplayName("Step 이름이 'GrantUserExperience'이다")
    void getName_returnsCorrectName() {
        assertThat(grantUserExperienceStep.getName()).isEqualTo("GrantUserExperience");
    }

    @Test
    @DisplayName("재시도 횟수가 2회로 설정되어 있다")
    void getMaxRetries_returnsTwo() {
        assertThat(grantUserExperienceStep.getMaxRetries()).isEqualTo(2);
    }

    @Test
    @DisplayName("재시도 딜레이가 500ms로 설정되어 있다")
    void getRetryDelayMs_returns500() {
        assertThat(grantUserExperienceStep.getRetryDelayMs()).isEqualTo(500L);
    }

    @Nested
    @DisplayName("execute 테스트")
    class ExecuteTest {

        @Test
        @DisplayName("정상적으로 사용자 경험치를 지급한다 — 지급 뒤 레벨은 지급 결과에서 받고 다시 조회하지 않는다")
        void execute_success() {
            // given
            UserExperienceDto mockResponse =
                    new UserExperienceDto(null, TEST_USER_ID, 6, 50, 550, null, null, null);

            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience); // 지급 전 레벨 (보상용 + 레벨업 판정)

            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenReturn(mockResponse);

            // when
            SagaStepResult result = grantUserExperienceStep.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(context.getUserLevelBefore()).isEqualTo(5);
            assertThat(context.getUserLevelAfter()).isEqualTo(6);
            assertThat(context.isLeveledUp()).isTrue();

            verify(gamificationQueryFacadeService)
                    .addExperienceOnce(
                            TEST_USER_ID,
                            EXP_TO_GRANT,
                            ExpSourceType.MISSION_EXECUTION,
                            mission.getId(),
                            "미션 수행 완료: 30일 운동 챌린지",
                            mission.getCategoryId(),
                            "운동",
                            "MISSION_COMPLETE:E" + EXECUTION_ID);
            // 지급 전 한 번만 읽는다 — 지급 뒤 레벨은 지급 결과가 준 값을 쓴다
            verify(gamificationQueryFacadeService, times(1))
                    .getOrCreateUserExperience(TEST_USER_ID);
        }

        @Test
        @DisplayName("레벨이 그대로면 전후 레벨이 같다 — 레벨업 아님")
        void execute_sameLevel_notLeveledUp() {
            // given
            UserExperienceDto granted =
                    new UserExperienceDto(null, TEST_USER_ID, 5, 150, 550, null, null, null);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenReturn(granted);

            // when
            SagaStepResult result = grantUserExperienceStep.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(context.getUserLevelBefore()).isEqualTo(5);
            assertThat(context.getUserLevelAfter()).isEqualTo(5);
            assertThat(context.isLeveledUp()).isFalse();
        }

        @Test
        @DisplayName("다시 실행되면 처음 읽은 지급 전 레벨을 그대로 둔다 — 앞선 시도의 지급이 커밋됐어도 레벨업으로 판정한다")
        void execute_retry_keepsFirstLevelBefore() {
            // given — 첫 시도: 지급은 커밋됐는데 호출이 실패로 돌아왔다. 두 번째 시도: 같은 키라 그 지급 직후의 레벨(6)을 돌려받는다
            UserExperienceDto granted =
                    new UserExperienceDto(null, TEST_USER_ID, 6, 50, 650, null, null, null);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenThrow(new RuntimeException("응답 유실"))
                    .thenReturn(granted);

            // when
            SagaStepResult first = grantUserExperienceStep.execute(context);
            SagaStepResult second = grantUserExperienceStep.execute(context);

            // then
            assertThat(first.isSuccess()).isFalse();
            assertThat(second.isSuccess()).isTrue();
            assertThat(context.getUserLevelBefore()).isEqualTo(5);
            assertThat(context.getUserLevelAfter()).isEqualTo(6);
            assertThat(context.isLeveledUp()).isTrue();
            verify(gamificationQueryFacadeService, times(1))
                    .getOrCreateUserExperience(TEST_USER_ID);
        }

        @Test
        @DisplayName("첫 시도에서 지급 전 레벨을 읽지 못했으면 다시 실행될 때 다시 읽는다")
        void execute_retry_readsLevelBeforeAgainWhenUnknown() {
            // given
            UserExperienceDto granted =
                    new UserExperienceDto(null, TEST_USER_ID, 6, 50, 650, null, null, null);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenThrow(new RuntimeException("조회 실패"))
                    .thenReturn(userExperience);
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenThrow(new RuntimeException("지급 실패"))
                    .thenReturn(granted);

            // when
            grantUserExperienceStep.execute(context);
            SagaStepResult second = grantUserExperienceStep.execute(context);

            // then
            assertThat(second.isSuccess()).isTrue();
            assertThat(context.getUserLevelBefore()).isEqualTo(5);
            assertThat(context.isLeveledUp()).isTrue();
            verify(gamificationQueryFacadeService, times(2))
                    .getOrCreateUserExperience(TEST_USER_ID);
        }

        @Test
        @DisplayName("한 번에 두 레벨 이상 오르면 지급 뒤 레벨은 최종 레벨이다")
        void execute_multiLevel_afterIsFinalLevel() {
            // given
            UserExperienceDto granted =
                    new UserExperienceDto(null, TEST_USER_ID, 8, 10, 900, null, null, null);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenReturn(granted);

            // when
            grantUserExperienceStep.execute(context);

            // then
            assertThat(context.getUserLevelAfter()).isEqualTo(8);
            assertThat(context.isLeveledUp()).isTrue();
        }

        @Test
        @DisplayName("지급 결과가 null 이면 지급 뒤 레벨을 모른다 — Step 은 성공하고 레벨업으로 보지 않는다")
        void execute_nullGrantResult_levelAfterUnknown() {
            // given — 앞선 시도가 남긴 값이 있어도 지운다
            context.setUserLevelAfter(9);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenReturn(null);

            // when
            SagaStepResult result = grantUserExperienceStep.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(context.getUserLevelAfter()).isNull();
            assertThat(context.isLeveledUp()).isFalse();
        }

        @Test
        @DisplayName("지급 전 레벨 조회가 실패해도 경험치는 지급하고 Step 은 성공한다 — 레벨업으로 보지 않는다")
        void execute_levelBeforeLookupFails_stillGrants() {
            // given
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenThrow(new RuntimeException("조회 오류"));
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenReturn(
                            new UserExperienceDto(
                                    null, TEST_USER_ID, 6, 50, 550, null, null, null));

            // when
            SagaStepResult result = grantUserExperienceStep.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            verify(gamificationQueryFacadeService)
                    .addExperienceOnce(
                            TEST_USER_ID,
                            EXP_TO_GRANT,
                            ExpSourceType.MISSION_EXECUTION,
                            mission.getId(),
                            "미션 수행 완료: 30일 운동 챌린지",
                            mission.getCategoryId(),
                            "운동",
                            "MISSION_COMPLETE:E" + EXECUTION_ID);
            assertThat(context.getUserLevelBefore()).isNull();
            assertThat(context.getUserLevelAfter()).isEqualTo(6);
            assertThat(context.isLeveledUp()).isFalse();
        }

        @Test
        @DisplayName("LUT-860: 지급 결과의 expDeducted 를 context 에 넣는다")
        void execute_storesExpDeductedInContext() {
            // given — 50 을 주면서 누적 마이너스 경험치 20 을 갚았다
            UserExperienceDto granted =
                    new UserExperienceDto(null, TEST_USER_ID, 5, 130, 530, null, null, null, 20, 0);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenReturn(granted);

            // when
            SagaStepResult result = grantUserExperienceStep.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(context.getExpDeducted()).isEqualTo(20);
        }

        @Test
        @DisplayName("LUT-860: 지급 결과가 null 이면 expDeducted 는 0 이다")
        void execute_nullGrantResult_expDeductedZero() {
            // given
            context.setExpDeducted(99);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenReturn(null);

            // when
            SagaStepResult result = grantUserExperienceStep.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(context.getExpDeducted()).isZero();
        }

        @Test
        @DisplayName("LUT-860: 지급 결과의 expDeducted 필드가 null 이면 0 이다")
        void execute_nullExpDeductedField_zero() {
            // given
            context.setExpDeducted(99);
            UserExperienceDto granted =
                    new UserExperienceDto(
                            null, TEST_USER_ID, 5, 150, 550, null, null, null, null, null);
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenReturn(granted);

            // when
            SagaStepResult result = grantUserExperienceStep.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(context.getExpDeducted()).isZero();
        }

        @Test
        @DisplayName("경험치 지급 실패 시 에러를 반환한다")
        void execute_failsWhenServiceThrowsException() {
            // given
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);

            doThrow(new RuntimeException("DB 오류"))
                    .when(gamificationQueryFacadeService)
                    .addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString());

            // when
            SagaStepResult result = grantUserExperienceStep.execute(context);

            // then
            assertThat(result.isSuccess()).isFalse();
        }

        @Test
        @DisplayName("isPinned=true이면 context의 categoryId/categoryName을 사용한다")
        void execute_pinned_usesPinnedCategoryInfo() {
            // given
            MissionCompletionContext pinnedContext =
                    MissionCompletionContext.forPinned(1L, TEST_USER_ID, null, false);
            pinnedContext.setMission(mission);
            pinnedContext.setCategoryId(99L);
            pinnedContext.setCategoryName("독서");
            pinnedContext.setMissionTitle("매일 독서 30분");
            pinnedContext.setUserExpEarned(EXP_TO_GRANT);

            UserExperienceDto afterExp =
                    new UserExperienceDto(null, TEST_USER_ID, 6, 50, 550, null, null, null);

            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);
            when(gamificationQueryFacadeService.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            anyString()))
                    .thenReturn(afterExp);

            // when
            SagaStepResult result = grantUserExperienceStep.execute(pinnedContext);

            // then
            assertThat(result.isSuccess()).isTrue();
            verify(gamificationQueryFacadeService)
                    .addExperienceOnce(
                            TEST_USER_ID,
                            EXP_TO_GRANT,
                            ExpSourceType.MISSION_EXECUTION,
                            mission.getId(),
                            "고정 미션 수행 완료: 매일 독서 30분",
                            99L,
                            "독서",
                            "MISSION_COMPLETE:P1");
        }
    }

    @Nested
    @DisplayName("compensate 테스트")
    class CompensateTest {

        @Test
        @DisplayName("지급 키로 경험치를 환수한다 — 금액은 넘기지 않는다(지급 행에 적힌 값으로 되돌린다)")
        void compensate_success() {
            // given
            when(gamificationQueryFacadeService.revertExperienceGrant(
                            anyString(), anyString(), anyString(), any()))
                    .thenReturn(true);

            // when
            SagaStepResult result = grantUserExperienceStep.compensate(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            verify(gamificationQueryFacadeService)
                    .revertExperienceGrant(
                            TEST_USER_ID,
                            "MISSION_COMPLETE:E" + EXECUTION_ID,
                            "미션 완료 보상 - 경험치 환수",
                            mission.getCategoryId());
        }

        @Test
        @DisplayName("되돌릴 지급이 없으면(이미 되돌림) 그대로 성공한다 — 두 번 빠지지 않는다")
        void compensate_nothingToRevert_success() {
            // given
            when(gamificationQueryFacadeService.revertExperienceGrant(
                            anyString(), anyString(), anyString(), any()))
                    .thenReturn(false);

            // when
            SagaStepResult result = grantUserExperienceStep.compensate(context);

            // then
            assertThat(result.isSuccess()).isTrue();
        }

        @Test
        @DisplayName("지급과 환수가 같은 키를 쓴다")
        void compensate_usesSameKeyAsGrant() {
            // given
            when(gamificationQueryFacadeService.getOrCreateUserExperience(TEST_USER_ID))
                    .thenReturn(userExperience);
            ArgumentCaptor<String> grantKey = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> revertKey = ArgumentCaptor.forClass(String.class);

            // when
            grantUserExperienceStep.execute(context);
            grantUserExperienceStep.compensate(context);

            // then
            verify(gamificationQueryFacadeService)
                    .addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            any(),
                            anyString(),
                            grantKey.capture());
            verify(gamificationQueryFacadeService)
                    .revertExperienceGrant(anyString(), revertKey.capture(), anyString(), any());
            assertThat(revertKey.getValue()).isEqualTo(grantKey.getValue());
        }

        @Test
        @DisplayName("경험치 환수 실패 시 에러를 반환한다")
        void compensate_failsWhenServiceThrowsException() {
            // given
            doThrow(new RuntimeException("DB 오류"))
                    .when(gamificationQueryFacadeService)
                    .revertExperienceGrant(anyString(), anyString(), anyString(), any());

            // when
            SagaStepResult result = grantUserExperienceStep.compensate(context);

            // then
            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessage()).contains("경험치 환수 실패");
        }

        @Test
        @DisplayName("isPinned=true이면 인스턴스 키와 context 의 categoryId 로 환수한다")
        void compensate_pinned_usesPinnedKeyAndCategory() {
            // given
            MissionCompletionContext pinnedContext =
                    MissionCompletionContext.forPinned(1L, TEST_USER_ID, null, false);
            pinnedContext.setMission(mission);
            pinnedContext.setCategoryId(99L);
            pinnedContext.setCategoryName("독서");
            pinnedContext.setUserExpEarned(EXP_TO_GRANT);

            // when
            SagaStepResult result = grantUserExperienceStep.compensate(pinnedContext);

            // then
            assertThat(result.isSuccess()).isTrue();
            verify(gamificationQueryFacadeService)
                    .revertExperienceGrant(
                            TEST_USER_ID, "MISSION_COMPLETE:P1", "고정 미션 완료 보상 - 경험치 환수", 99L);
        }
    }
}
