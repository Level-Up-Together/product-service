package io.pinkspider.leveluptogethermvp.missionservice.saga;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.saga.SagaEventPublisher;
import io.pinkspider.global.saga.SagaResult;
import io.pinkspider.global.saga.SagaStepResult;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionExecutionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.CompleteExecutionStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.CompletePinnedInstanceStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.CreateFeedFromMissionStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.CreateNextPinnedInstanceStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.GrantDailyMilestoneBonusStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.GrantGuildExperienceStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.GrantMissionBookDiamondStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.GrantUserExperienceStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.LoadMissionDataStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.LoadPinnedMissionDataStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.UpdateParticipantProgressStep;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.UpdateUserStatsStep;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("MissionCompletionSaga 통합 테스트")
class MissionCompletionSagaTest {

    // Regular-only steps
    @Mock private LoadMissionDataStep loadMissionDataStep;
    @Mock private CompleteExecutionStep completeExecutionStep;
    @Mock private UpdateParticipantProgressStep updateParticipantProgressStep;
    @Mock private GrantGuildExperienceStep grantGuildExperienceStep;

    // Pinned-only steps
    @Mock private LoadPinnedMissionDataStep loadPinnedMissionDataStep;
    @Mock private CompletePinnedInstanceStep completePinnedInstanceStep;
    @Mock private CreateNextPinnedInstanceStep createNextPinnedInstanceStep;

    // Unified steps
    @Mock private GrantUserExperienceStep grantUserExperienceStep;
    @Mock private GrantDailyMilestoneBonusStep grantDailyMilestoneBonusStep;
    @Mock private GrantMissionBookDiamondStep grantMissionBookDiamondStep;
    @Mock private UpdateUserStatsStep updateUserStatsStep;
    @Mock private CreateFeedFromMissionStep createFeedFromMissionStep;

    @Mock private SagaEventPublisher sagaEventPublisher;
    @Mock private org.springframework.context.ApplicationEventPublisher eventPublisher;
    @Mock private io.pinkspider.global.facade.TowerQueryFacade towerQueryFacade;

    private MissionCompletionSaga missionCompletionSaga;

    // 테스트용 동기 Executor - tail Step 이 즉시 실행되도록 함
    private final java.util.concurrent.Executor directExecutor = Runnable::run;

    @BeforeEach
    void setUpSaga() {
        // MissionCompletionSaga 수동 생성 (tail Executor 주입을 위해)
        missionCompletionSaga =
                new MissionCompletionSaga(
                        loadMissionDataStep,
                        completeExecutionStep,
                        updateParticipantProgressStep,
                        grantGuildExperienceStep,
                        loadPinnedMissionDataStep,
                        completePinnedInstanceStep,
                        createNextPinnedInstanceStep,
                        grantUserExperienceStep,
                        grantDailyMilestoneBonusStep,
                        grantMissionBookDiamondStep,
                        updateUserStatsStep,
                        createFeedFromMissionStep,
                        sagaEventPublisher,
                        eventPublisher,
                        towerQueryFacade,
                        directExecutor);
    }

    private static final String TEST_USER_ID = "test-user-123";
    private static final Long EXECUTION_ID = 1L;
    private static final Long INSTANCE_ID = 2L;

    private Mission mission;
    private MissionParticipant participant;
    private MissionExecution execution;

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
                        .expPerCompletion(50)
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
                        .status(ExecutionStatus.IN_PROGRESS)
                        .build();
        setId(execution, EXECUTION_ID);
        execution.setStartedAt(LocalDateTime.now().minusMinutes(30));

        // === Regular-only steps ===
        configureStep(loadMissionDataStep, "LoadMissionData", true, ctx -> !ctx.isPinned());
        configureStep(completeExecutionStep, "CompleteExecution", true, ctx -> !ctx.isPinned());
        configureStep(
                updateParticipantProgressStep,
                "UpdateParticipantProgress",
                true,
                ctx -> !ctx.isPinned());
        configureStep(
                grantGuildExperienceStep,
                "GrantGuildExperience",
                true,
                MissionCompletionContext::isGuildMission);

        // === Pinned-only steps ===
        configureStep(
                loadPinnedMissionDataStep,
                "LoadPinnedMissionData",
                true,
                MissionCompletionContext::isPinned);
        configureStep(
                completePinnedInstanceStep,
                "CompletePinnedInstance",
                true,
                MissionCompletionContext::isPinned);
        configureStep(
                createNextPinnedInstanceStep,
                "CreateNextPinnedInstance",
                true,
                MissionCompletionContext::isPinned);

        // === Unified steps ===
        configureStep(grantUserExperienceStep, "GrantUserExperience", true, ctx -> true);
        // LUT-568: 체크 일일 마일스톤 보너스는 도달 기록이 있을 때만 실행
        configureStep(
                grantDailyMilestoneBonusStep,
                "GrantDailyMilestoneBonus",
                true,
                ctx -> ctx.getMilestoneBonusExp() > 0);
        when(grantDailyMilestoneBonusStep.execute(any()))
                .thenReturn(SagaStepResult.success("마일스톤 보너스 지급"));
        configureStep(grantMissionBookDiamondStep, "GrantMissionBookDiamond", false, ctx -> true);
        configureStep(updateUserStatsStep, "UpdateUserStats", false, ctx -> true);
        configureStep(createFeedFromMissionStep, "CreateFeedFromMission", false, ctx -> true);

        // QA-220 step은 흐름 테스트 대상이 아니므로 기본 성공 stub (LENIENT)
        when(grantMissionBookDiamondStep.execute(any()))
                .thenReturn(SagaStepResult.success("다이아 지급 스킵"));
    }

    private void configureStep(
            io.pinkspider.global.saga.SagaStep<MissionCompletionContext> step,
            String name,
            boolean mandatory,
            java.util.function.Predicate<MissionCompletionContext> predicate) {
        when(step.getName()).thenReturn(name);
        when(step.shouldExecute()).thenReturn(predicate);
        when(step.isMandatory()).thenReturn(mandatory);
        when(step.getMaxRetries()).thenReturn(0);
        when(step.getRetryDelayMs()).thenReturn(1000L);
    }

    @Nested
    @DisplayName("일반 미션 정상 흐름 테스트")
    class RegularSuccessFlowTest {

        @Test
        @DisplayName("모든 Step이 성공하면 Saga가 성공한다")
        void execute_successWhenAllStepsSucceed() {
            // given
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                ctx.setUserExpEarned(50);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any())).thenReturn(SagaStepResult.success("완료 처리됨"));
            when(grantUserExperienceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("경험치 지급됨"));
            when(updateParticipantProgressStep.execute(any()))
                    .thenReturn(SagaStepResult.success("진행도 업데이트됨"));
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계 업데이트됨"));
            when(createFeedFromMissionStep.execute(any()))
                    .thenReturn(SagaStepResult.success("피드 스킵"));

            // when
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, "완료 메모");

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getContext()).isNotNull();
            assertThat(result.getContext().getExecution()).isEqualTo(execution);

            // Regular steps 실행 확인
            verify(loadMissionDataStep).execute(any());
            verify(completeExecutionStep).execute(any());
            verify(grantUserExperienceStep).execute(any());
            verify(updateParticipantProgressStep).execute(any());
            verify(updateUserStatsStep).execute(any());
            verify(createFeedFromMissionStep).execute(any());

            // 길드 미션이 아니므로 GrantGuildExperience는 실행되지 않음
            verify(grantGuildExperienceStep, never()).execute(any());

            // Pinned steps는 실행되지 않음
            verify(loadPinnedMissionDataStep, never()).execute(any());
            verify(completePinnedInstanceStep, never()).execute(any());
            verify(createNextPinnedInstanceStep, never()).execute(any());
        }
    }

    @Nested
    @DisplayName("tail 비동기 분리 테스트")
    class TailAsyncSplitTest {

        @Test
        @DisplayName("tail Step(다이아·통계·피드)은 동기 Saga 응답 이후 실행된다")
        void execute_tailStepsRunAfterSyncSagaReturns() {
            // given - 실행을 큐에 쌓아두는 Executor 로 응답 시점과 tail 실행 시점을 분리
            java.util.List<Runnable> queued = new java.util.ArrayList<>();
            MissionCompletionSaga deferredSaga =
                    new MissionCompletionSaga(
                            loadMissionDataStep,
                            completeExecutionStep,
                            updateParticipantProgressStep,
                            grantGuildExperienceStep,
                            loadPinnedMissionDataStep,
                            completePinnedInstanceStep,
                            createNextPinnedInstanceStep,
                            grantUserExperienceStep,
                            grantDailyMilestoneBonusStep,
                            grantMissionBookDiamondStep,
                            updateUserStatsStep,
                            createFeedFromMissionStep,
                            sagaEventPublisher,
                            eventPublisher,
                            towerQueryFacade,
                            queued::add);

            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                ctx.setUserExpEarned(50);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any())).thenReturn(SagaStepResult.success("완료 처리됨"));
            when(grantUserExperienceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("경험치 지급됨"));
            when(updateParticipantProgressStep.execute(any()))
                    .thenReturn(SagaStepResult.success("진행도 업데이트됨"));
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계 업데이트됨"));
            when(createFeedFromMissionStep.execute(any()))
                    .thenReturn(SagaStepResult.success("피드 스킵"));

            // when - 동기 Saga 만 실행된 시점
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga_deferredExecute(deferredSaga);

            // then - 응답은 성공이지만 tail Step 은 아직 미실행
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getContext().getExecution()).isEqualTo(execution);
            verify(grantMissionBookDiamondStep, never()).execute(any());
            verify(updateUserStatsStep, never()).execute(any());
            verify(createFeedFromMissionStep, never()).execute(any());
            assertThat(queued).hasSize(1);

            // when - tail 실행
            queued.forEach(Runnable::run);

            // then - tail Step 실행 확인
            verify(grantMissionBookDiamondStep).execute(any());
            verify(updateUserStatsStep).execute(any());
            verify(createFeedFromMissionStep).execute(any());
        }

        private SagaResult<MissionCompletionContext> missionCompletionSaga_deferredExecute(
                MissionCompletionSaga saga) {
            return saga.execute(EXECUTION_ID, TEST_USER_ID, "완료 메모");
        }

        @Test
        @DisplayName("동기 구간(필수 Step) 실패 시 tail Step 은 실행되지 않는다")
        void execute_tailStepsNotRunWhenSyncSagaFails() {
            // given
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any())).thenReturn(SagaStepResult.success("완료 처리됨"));
            when(grantUserExperienceStep.execute(any()))
                    .thenReturn(SagaStepResult.failure(new RuntimeException("경험치 지급 실패")));
            when(loadMissionDataStep.compensate(any())).thenReturn(SagaStepResult.success("보상됨"));
            when(completeExecutionStep.compensate(any())).thenReturn(SagaStepResult.success("보상됨"));

            // when
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, "완료 메모");

            // then
            assertThat(result.isSuccess()).isFalse();
            verify(grantMissionBookDiamondStep, never()).execute(any());
            verify(updateUserStatsStep, never()).execute(any());
            verify(createFeedFromMissionStep, never()).execute(any());
        }
    }

    @Nested
    @DisplayName("일반 미션 실패 및 보상 흐름 테스트")
    class RegularFailureAndCompensationFlowTest {

        @Test
        @DisplayName("필수 Step이 실패하면 이전 Step들이 보상된다")
        void execute_compensatesWhenMandatoryStepFails() {
            // given
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any())).thenReturn(SagaStepResult.success("완료 처리됨"));
            when(grantUserExperienceStep.execute(any()))
                    .thenReturn(SagaStepResult.failure("경험치 지급 실패"));
            when(grantUserExperienceStep.isMandatory()).thenReturn(true);

            // 보상 메서드
            when(completeExecutionStep.compensate(any()))
                    .thenReturn(SagaStepResult.success("완료 보상됨"));
            when(loadMissionDataStep.compensate(any()))
                    .thenReturn(SagaStepResult.success("로드 보상됨"));

            // when
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, null);

            // then
            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessage()).contains("경험치 지급 실패");

            // 성공한 Step들이 보상됨을 확인
            verify(completeExecutionStep).compensate(any());
            verify(loadMissionDataStep).compensate(any());

            // 실패 후 Step들은 실행되지 않음
            verify(grantGuildExperienceStep, never()).execute(any());
            verify(updateParticipantProgressStep, never()).execute(any());
        }

        @Test
        @DisplayName("첫 번째 Step 실패 시 보상 없이 바로 실패 반환")
        void execute_noCompensationWhenFirstStepFails() {
            // given
            when(loadMissionDataStep.execute(any()))
                    .thenReturn(SagaStepResult.failure("수행 기록을 찾을 수 없습니다"));

            // when
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(999L, TEST_USER_ID, null);

            // then
            assertThat(result.isSuccess()).isFalse();
            assertThat(result.getMessage()).contains("수행 기록을 찾을 수 없습니다");

            // 다른 Step들은 실행되지 않음
            verify(completeExecutionStep, never()).execute(any());
            verify(grantUserExperienceStep, never()).execute(any());
        }

        @Test
        @DisplayName("선택적 Step 실패는 전체 Saga를 실패시키지 않는다")
        void execute_continuesWhenOptionalStepFails() {
            // given
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any())).thenReturn(SagaStepResult.success("완료 처리됨"));
            when(grantUserExperienceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("경험치 지급됨"));
            when(grantGuildExperienceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("길드 경험치 스킵"));
            when(updateParticipantProgressStep.execute(any()))
                    .thenReturn(SagaStepResult.success("진행도 업데이트됨"));

            // 선택적 Step 실패
            when(updateUserStatsStep.execute(any()))
                    .thenReturn(SagaStepResult.failure("통계 업데이트 실패"));
            when(updateUserStatsStep.isMandatory()).thenReturn(false);

            when(createFeedFromMissionStep.execute(any()))
                    .thenReturn(SagaStepResult.success("피드 스킵"));

            // when
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, null);

            // then
            assertThat(result.isSuccess()).isTrue();

            // 실패한 선택적 Step 이후에도 계속 실행됨
            verify(createFeedFromMissionStep).execute(any());
        }
    }

    @Nested
    @DisplayName("고정 미션 정상 흐름 테스트")
    class PinnedSuccessFlowTest {

        @Test
        @DisplayName("고정 미션 모든 Step이 성공하면 Saga가 성공한다")
        void executePinned_successWhenAllStepsSucceed() {
            // given
            Mission pinnedMission =
                    Mission.builder()
                            .title("매일 30분 운동")
                            .description("운동하기")
                            .creatorId(TEST_USER_ID)
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .expPerCompletion(50)
                            .isPinned(true)
                            .build();
            setId(pinnedMission, 10L);

            MissionParticipant pinnedParticipant =
                    MissionParticipant.builder()
                            .mission(pinnedMission)
                            .userId(TEST_USER_ID)
                            .status(ParticipantStatus.ACCEPTED)
                            .build();
            setId(pinnedParticipant, 10L);

            DailyMissionInstance instance =
                    DailyMissionInstance.createFrom(pinnedParticipant, LocalDate.now());
            setId(instance, INSTANCE_ID);

            when(loadPinnedMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setInstance(instance);
                                ctx.setParticipant(pinnedParticipant);
                                ctx.setMission(pinnedMission);
                                ctx.setUserExpEarned(50);
                                ctx.setMissionTitle(pinnedMission.getTitle());
                                ctx.setInstanceDate(LocalDate.now());
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completePinnedInstanceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("인스턴스 완료"));
            when(grantUserExperienceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("경험치 지급됨"));
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계 업데이트됨"));
            when(createFeedFromMissionStep.execute(any()))
                    .thenReturn(SagaStepResult.success("피드 스킵"));
            when(createNextPinnedInstanceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("다음 인스턴스 생성"));

            // when
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.executePinned(INSTANCE_ID, TEST_USER_ID, "완료");

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getContext().isPinned()).isTrue();

            // Pinned steps 실행 확인
            verify(loadPinnedMissionDataStep).execute(any());
            verify(completePinnedInstanceStep).execute(any());
            verify(createNextPinnedInstanceStep).execute(any());

            // Unified steps 실행 확인
            verify(grantUserExperienceStep).execute(any());
            verify(updateUserStatsStep).execute(any());
            verify(createFeedFromMissionStep).execute(any());

            // Regular-only steps는 실행되지 않음
            verify(loadMissionDataStep, never()).execute(any());
            verify(completeExecutionStep, never()).execute(any());
            verify(updateParticipantProgressStep, never()).execute(any());
        }
    }

    @Nested
    @DisplayName("체크 일일 마일스톤 보너스 흐름 (LUT-568)")
    class DailyMilestoneFlowTest {

        private void stubSuccessfulRegularFlow(boolean markMilestone) {
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setUserExpEarned(10);
                                if (markMilestone) {
                                    ctx.markDailyMilestone(3);
                                }
                                return SagaStepResult.success("완료 처리 성공");
                            });
            when(grantUserExperienceStep.execute(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("경험치 지급 성공"));
            when(updateParticipantProgressStep.execute(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("진행도 업데이트 성공"));
            when(updateUserStatsStep.execute(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("통계 업데이트 성공"));
            when(createFeedFromMissionStep.execute(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("피드 생성 스킵"));
        }

        @Test
        @DisplayName("완료 Step 이 마일스톤을 기록하면 보너스 Step 이 실행되고 응답에 보너스가 실린다")
        void milestoneMarked_runsBonusStepAndExposesInResponse() {
            // given
            stubSuccessfulRegularFlow(true);

            // when
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, null);

            // then
            assertThat(result.isSuccess()).isTrue();
            verify(grantDailyMilestoneBonusStep).execute(any(MissionCompletionContext.class));

            var response = missionCompletionSaga.toResponse(result);
            assertThat(response.getMilestoneBonusExp()).isEqualTo(20);
            assertThat(response.getMilestoneCount()).isEqualTo(3);
        }

        @Test
        @DisplayName("마일스톤 미도달이면 보너스 Step 은 실행되지 않고 응답 필드도 비어 있다")
        void milestoneNotMarked_skipsBonusStep() {
            // given
            stubSuccessfulRegularFlow(false);

            // when
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, null);

            // then
            assertThat(result.isSuccess()).isTrue();
            verify(grantDailyMilestoneBonusStep, never())
                    .execute(any(MissionCompletionContext.class));

            var response = missionCompletionSaga.toResponse(result);
            assertThat(response.getMilestoneBonusExp()).isNull();
            assertThat(response.getMilestoneCount()).isNull();
        }

        @Test
        @DisplayName("보너스 지급이 실패하면 필수 Step 이라 Saga 가 실패하고 앞 Step 이 보상된다")
        void bonusStepFails_sagaFailsAndCompensates() {
            // given
            stubSuccessfulRegularFlow(true);
            when(grantDailyMilestoneBonusStep.execute(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.failure("gamification 장애"));
            when(grantUserExperienceStep.compensate(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("환수"));
            when(completeExecutionStep.compensate(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("복원"));
            when(loadMissionDataStep.compensate(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("없음"));

            // when
            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, null);

            // then
            assertThat(result.isSuccess()).isFalse();
            verify(grantUserExperienceStep).compensate(any(MissionCompletionContext.class));
            verify(completeExecutionStep).compensate(any(MissionCompletionContext.class));
        }
    }

    @Nested
    @DisplayName("toResponse 테스트")
    class ToResponseTest {

        @Test
        @DisplayName("성공한 일반 미션 Saga 결과에서 MissionExecutionResponse를 추출한다")
        void toResponse_extractsResponseFromSuccessResult() {
            // given
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any())).thenReturn(SagaStepResult.success("완료"));
            when(grantUserExperienceStep.execute(any())).thenReturn(SagaStepResult.success("경험치"));
            when(grantGuildExperienceStep.execute(any())).thenReturn(SagaStepResult.success("길드"));
            when(updateParticipantProgressStep.execute(any()))
                    .thenReturn(SagaStepResult.success("진행도"));
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계"));
            when(createFeedFromMissionStep.execute(any())).thenReturn(SagaStepResult.success("피드"));

            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, null);

            // when
            var response = missionCompletionSaga.toResponse(result);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getId()).isEqualTo(EXECUTION_ID);
            // LUT-860: 누적 마이너스 경험치를 갚지 않았으면 exp_deducted 는 싣지 않는다
            assertThat(response.getExpDeducted()).isNull();
        }

        @Test
        @DisplayName("LUT-860: 지급 Step 이 누적 마이너스 경험치를 갚았으면(expDeducted > 0) 일반 미션 응답에 싣는다")
        void toResponse_exposesExpDeducted() {
            // given
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any())).thenReturn(SagaStepResult.success("완료"));
            when(grantUserExperienceStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExpDeducted(15);
                                return SagaStepResult.success("경험치");
                            });
            when(updateParticipantProgressStep.execute(any()))
                    .thenReturn(SagaStepResult.success("진행도"));
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계"));
            when(createFeedFromMissionStep.execute(any())).thenReturn(SagaStepResult.success("피드"));

            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, null);

            // when
            var response = missionCompletionSaga.toResponse(result);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getExpDeducted()).isEqualTo(15);
        }

        @Test
        @DisplayName("LUT-860: 고정 미션 응답도 expDeducted > 0 일 때만 싣는다")
        void toPinnedResponse_exposesExpDeductedOnlyWhenPositive() {
            // given
            Mission pinnedMission =
                    Mission.builder()
                            .title("매일 운동")
                            .description("운동하기")
                            .creatorId(TEST_USER_ID)
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .expPerCompletion(50)
                            .isPinned(true)
                            .build();
            setId(pinnedMission, 10L);
            MissionParticipant pinnedParticipant =
                    MissionParticipant.builder()
                            .mission(pinnedMission)
                            .userId(TEST_USER_ID)
                            .status(ParticipantStatus.ACCEPTED)
                            .build();
            setId(pinnedParticipant, 10L);
            DailyMissionInstance instance =
                    DailyMissionInstance.createFrom(pinnedParticipant, LocalDate.now());
            setId(instance, INSTANCE_ID);

            when(loadPinnedMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setInstance(instance);
                                ctx.setParticipant(pinnedParticipant);
                                ctx.setMission(pinnedMission);
                                ctx.setUserExpEarned(50);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completePinnedInstanceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("완료"));
            // 첫 완료는 20 을 갚고, 두 번째 완료는 갚을 것이 없다
            java.util.concurrent.atomic.AtomicInteger deducted =
                    new java.util.concurrent.atomic.AtomicInteger(20);
            when(grantUserExperienceStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExpDeducted(deducted.getAndSet(0));
                                return SagaStepResult.success("경험치");
                            });
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계"));
            when(createFeedFromMissionStep.execute(any())).thenReturn(SagaStepResult.success("피드"));
            when(createNextPinnedInstanceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("다음"));

            // when
            var withDebt =
                    missionCompletionSaga.toPinnedResponse(
                            missionCompletionSaga.executePinned(INSTANCE_ID, TEST_USER_ID, null));
            var withoutDebt =
                    missionCompletionSaga.toPinnedResponse(
                            missionCompletionSaga.executePinned(INSTANCE_ID, TEST_USER_ID, null));

            // then
            assertThat(withDebt.getExpDeducted()).isEqualTo(20);
            assertThat(withoutDebt.getExpDeducted()).isNull();
        }

        @Test
        @DisplayName("성공한 고정 미션 Saga 결과에서 DailyMissionInstanceResponse를 추출한다")
        void toPinnedResponse_extractsResponseFromSuccessResult() {
            // given
            Mission pinnedMission =
                    Mission.builder()
                            .title("매일 운동")
                            .description("운동하기")
                            .creatorId(TEST_USER_ID)
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .expPerCompletion(50)
                            .isPinned(true)
                            .build();
            setId(pinnedMission, 10L);

            MissionParticipant pinnedParticipant =
                    MissionParticipant.builder()
                            .mission(pinnedMission)
                            .userId(TEST_USER_ID)
                            .status(ParticipantStatus.ACCEPTED)
                            .build();
            setId(pinnedParticipant, 10L);

            DailyMissionInstance instance =
                    DailyMissionInstance.createFrom(pinnedParticipant, LocalDate.now());
            setId(instance, INSTANCE_ID);

            when(loadPinnedMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setInstance(instance);
                                ctx.setParticipant(pinnedParticipant);
                                ctx.setMission(pinnedMission);
                                ctx.setUserExpEarned(50);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completePinnedInstanceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("완료"));
            when(grantUserExperienceStep.execute(any())).thenReturn(SagaStepResult.success("경험치"));
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계"));
            when(createFeedFromMissionStep.execute(any())).thenReturn(SagaStepResult.success("피드"));
            when(createNextPinnedInstanceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("다음"));

            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.executePinned(INSTANCE_ID, TEST_USER_ID, null);

            // when
            var response = missionCompletionSaga.toPinnedResponse(result);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getId()).isEqualTo(INSTANCE_ID);
        }
    }

    @Nested
    @DisplayName("완료 응답의 레벨업 정보 (leveled_up · new_level)")
    class LevelUpResponseTest {

        /** 미션 경험치 지급 Step 이 전후 레벨을 남기는 일반 미션 흐름 */
        private void stubRegularFlow(
                Integer levelBefore, Integer levelAfterMission, boolean markMilestone) {
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setUserExpEarned(10);
                                if (markMilestone) {
                                    ctx.markDailyMilestone(3);
                                }
                                return SagaStepResult.success("완료 처리 성공");
                            });
            when(grantUserExperienceStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setUserLevelBefore(levelBefore);
                                ctx.setUserLevelAfter(levelAfterMission);
                                return SagaStepResult.success("경험치 지급 성공");
                            });
            when(updateParticipantProgressStep.execute(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("진행도 업데이트 성공"));
            when(updateUserStatsStep.execute(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("통계 업데이트 성공"));
            when(createFeedFromMissionStep.execute(any(MissionCompletionContext.class)))
                    .thenReturn(SagaStepResult.success("피드 생성 스킵"));
        }

        private MissionExecutionResponse completeRegular() {
            return missionCompletionSaga.toResponse(
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, null));
        }

        @Test
        @DisplayName("이번 완료로 레벨이 오르면 leveled_up=true, new_level=새 레벨")
        void regular_leveledUp() {
            stubRegularFlow(1, 2, false);

            MissionExecutionResponse response = completeRegular();

            assertThat(response.getLeveledUp()).isTrue();
            assertThat(response.getNewLevel()).isEqualTo(2);
        }

        @Test
        @DisplayName("한 번에 두 레벨 이상 오르면 new_level 은 최종 레벨이다")
        void regular_multiLevel_finalLevel() {
            stubRegularFlow(1, 3, false);

            MissionExecutionResponse response = completeRegular();

            assertThat(response.getLeveledUp()).isTrue();
            assertThat(response.getNewLevel()).isEqualTo(3);
        }

        @Test
        @DisplayName("레벨이 그대로면 leveled_up=false 이고 new_level 은 싣지 않는다")
        void regular_notLeveledUp() {
            stubRegularFlow(2, 2, false);

            MissionExecutionResponse response = completeRegular();

            assertThat(response.getLeveledUp()).isFalse();
            assertThat(response.getNewLevel()).isNull();
        }

        @Test
        @DisplayName("미션 경험치로는 그대로였어도 일일 마일스톤 보너스로 오르면 leveled_up=true")
        void regular_milestoneBonusLevelsUp() {
            stubRegularFlow(1, 1, true);
            when(grantDailyMilestoneBonusStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setUserLevelAfter(2);
                                return SagaStepResult.success("마일스톤 보너스 지급");
                            });

            MissionExecutionResponse response = completeRegular();

            assertThat(response.getMilestoneBonusExp()).isEqualTo(20);
            assertThat(response.getLeveledUp()).isTrue();
            assertThat(response.getNewLevel()).isEqualTo(2);
        }

        @Test
        @DisplayName("전후 레벨을 알 수 없어도 완료 응답은 만들어진다 — leveled_up=false")
        void regular_levelUnknown_stillResponds() {
            stubRegularFlow(1, null, false);

            MissionExecutionResponse response = completeRegular();

            assertThat(response).isNotNull();
            assertThat(response.getId()).isEqualTo(EXECUTION_ID);
            assertThat(response.getLeveledUp()).isFalse();
            assertThat(response.getNewLevel()).isNull();
        }

        @Test
        @DisplayName("고정 미션 완료 결과도 같은 값을 싣고, MissionExecutionResponse 로 옮겨도 남는다")
        void pinned_leveledUpAndNot() {
            // given
            Mission pinnedMission =
                    Mission.builder()
                            .title("매일 운동")
                            .description("운동하기")
                            .creatorId(TEST_USER_ID)
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .expPerCompletion(50)
                            .isPinned(true)
                            .build();
            setId(pinnedMission, 10L);
            MissionParticipant pinnedParticipant =
                    MissionParticipant.builder()
                            .mission(pinnedMission)
                            .userId(TEST_USER_ID)
                            .status(ParticipantStatus.ACCEPTED)
                            .build();
            setId(pinnedParticipant, 10L);
            DailyMissionInstance instance =
                    DailyMissionInstance.createFrom(pinnedParticipant, LocalDate.now());
            setId(instance, INSTANCE_ID);

            when(loadPinnedMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setInstance(instance);
                                ctx.setParticipant(pinnedParticipant);
                                ctx.setMission(pinnedMission);
                                ctx.setUserExpEarned(50);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completePinnedInstanceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("완료"));
            // 첫 완료는 4 → 5 로 오르고, 두 번째 완료는 5 그대로다
            java.util.concurrent.atomic.AtomicInteger levelBefore =
                    new java.util.concurrent.atomic.AtomicInteger(4);
            when(grantUserExperienceStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setUserLevelBefore(levelBefore.getAndSet(5));
                                ctx.setUserLevelAfter(5);
                                return SagaStepResult.success("경험치");
                            });
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계"));
            when(createFeedFromMissionStep.execute(any())).thenReturn(SagaStepResult.success("피드"));
            when(createNextPinnedInstanceStep.execute(any()))
                    .thenReturn(SagaStepResult.success("다음"));

            // when
            var leveled =
                    missionCompletionSaga.toPinnedResponse(
                            missionCompletionSaga.executePinned(INSTANCE_ID, TEST_USER_ID, null));
            var same =
                    missionCompletionSaga.toPinnedResponse(
                            missionCompletionSaga.executePinned(INSTANCE_ID, TEST_USER_ID, null));

            // then
            assertThat(leveled.getLeveledUp()).isTrue();
            assertThat(leveled.getNewLevel()).isEqualTo(5);
            assertThat(same.getLeveledUp()).isFalse();
            assertThat(same.getNewLevel()).isNull();

            // 완료 API 는 고정 미션 결과를 MissionExecutionResponse 로 옮겨 내린다
            MissionExecutionResponse converted =
                    MissionExecutionResponse.fromDailyInstance(leveled);
            assertThat(converted.getLeveledUp()).isTrue();
            assertThat(converted.getNewLevel()).isEqualTo(5);
            MissionExecutionResponse convertedSame =
                    MissionExecutionResponse.fromDailyInstance(same);
            assertThat(convertedSame.getLeveledUp()).isFalse();
            assertThat(convertedSame.getNewLevel()).isNull();
        }
    }

    @Nested
    @DisplayName("LUT-632 탑 연동")
    class TowerIntegrationTest {

        @Test
        @DisplayName("일반 미션 완료 성공 시 수행 종료 이벤트(COMPLETED, REGULAR)를 내고 완료 응답에 탑 자리를 싣는다")
        void execute_publishesEndedEventAndTowerSeat() {
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                ctx.setUserExpEarned(50);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any())).thenReturn(SagaStepResult.success("완료"));
            when(grantUserExperienceStep.execute(any())).thenReturn(SagaStepResult.success("EXP"));
            when(updateParticipantProgressStep.execute(any()))
                    .thenReturn(SagaStepResult.success("진행도"));
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계"));
            when(createFeedFromMissionStep.execute(any())).thenReturn(SagaStepResult.success("피드"));
            when(towerQueryFacade.findMissionSeat(
                            TEST_USER_ID,
                            mission.getId(),
                            EXECUTION_ID,
                            io.pinkspider.global.event.MissionExecutionStartedEvent.KIND_REGULAR))
                    .thenReturn(
                            java.util.Optional.of(
                                    new io.pinkspider.global.facade.dto.TowerMissionSeatDto(
                                            2, true, 3)));

            SagaResult<MissionCompletionContext> result =
                    missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, "메모");
            MissionExecutionResponse response = missionCompletionSaga.toResponse(result);

            assertThat(result.isSuccess()).isTrue();
            org.mockito.ArgumentCaptor<Object> captor =
                    org.mockito.ArgumentCaptor.forClass(Object.class);
            verify(eventPublisher, org.mockito.Mockito.atLeastOnce())
                    .publishEvent(captor.capture());
            io.pinkspider.global.event.MissionExecutionEndedEvent ended =
                    captor.getAllValues().stream()
                            .filter(
                                    io.pinkspider.global.event.MissionExecutionEndedEvent.class
                                            ::isInstance)
                            .map(io.pinkspider.global.event.MissionExecutionEndedEvent.class::cast)
                            .findFirst()
                            .orElseThrow();
            assertThat(ended.userId()).isEqualTo(TEST_USER_ID);
            assertThat(ended.executionId()).isEqualTo(EXECUTION_ID);
            assertThat(ended.executionKind())
                    .isEqualTo(
                            io.pinkspider.global.event.MissionExecutionStartedEvent.KIND_REGULAR);
            assertThat(ended.reason())
                    .isEqualTo(
                            io.pinkspider.global.event.MissionExecutionEndedEvent.EndReason
                                    .COMPLETED);
            assertThat(response.getTowerSeat()).isNotNull();
            assertThat(response.getTowerSeat().floorNumber()).isEqualTo(2);
            assertThat(response.getTowerSeat().autoSeated()).isTrue();
            assertThat(response.getTowerSeat().cheerCount()).isEqualTo(3);
        }

        @Test
        @DisplayName("탑 자리가 없거나 조회가 실패해도 완료 응답은 만들어진다 (tower_seat null)")
        void execute_towerSeatMissingOrFailing() {
            when(loadMissionDataStep.execute(any(MissionCompletionContext.class)))
                    .thenAnswer(
                            invocation -> {
                                MissionCompletionContext ctx = invocation.getArgument(0);
                                ctx.setExecution(execution);
                                ctx.setParticipant(participant);
                                ctx.setMission(mission);
                                return SagaStepResult.success("데이터 로드 성공");
                            });
            when(completeExecutionStep.execute(any())).thenReturn(SagaStepResult.success("완료"));
            when(grantUserExperienceStep.execute(any())).thenReturn(SagaStepResult.success("EXP"));
            when(updateParticipantProgressStep.execute(any()))
                    .thenReturn(SagaStepResult.success("진행도"));
            when(updateUserStatsStep.execute(any())).thenReturn(SagaStepResult.success("통계"));
            when(createFeedFromMissionStep.execute(any())).thenReturn(SagaStepResult.success("피드"));
            when(towerQueryFacade.findMissionSeat(any(), any(), any(), any()))
                    .thenThrow(new RuntimeException("tower down"));

            MissionExecutionResponse response =
                    missionCompletionSaga.toResponse(
                            missionCompletionSaga.execute(EXECUTION_ID, TEST_USER_ID, null));

            assertThat(response).isNotNull();
            assertThat(response.getTowerSeat()).isNull();
        }
    }
}
