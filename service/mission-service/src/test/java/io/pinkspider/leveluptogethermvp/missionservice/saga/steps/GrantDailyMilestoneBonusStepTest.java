package io.pinkspider.leveluptogethermvp.missionservice.saga.steps;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.UserExperienceDto;
import io.pinkspider.global.saga.SagaStepResult;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import io.pinkspider.leveluptogethermvp.missionservice.domain.policy.MissionExpPolicy;
import io.pinkspider.leveluptogethermvp.missionservice.saga.MissionCompletionContext;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("GrantDailyMilestoneBonusStep 단위 테스트 (LUT-568)")
class GrantDailyMilestoneBonusStepTest {

    @Mock private GamificationQueryFacade gamificationQueryFacade;

    @InjectMocks private GrantDailyMilestoneBonusStep step;

    private static final String TEST_USER_ID = "test-user-123";
    private static final LocalDate EXECUTION_DATE = LocalDate.of(2026, 12, 27);

    private MissionCompletionContext context;

    @BeforeEach
    void setUp() {
        context = new MissionCompletionContext(1L, TEST_USER_ID, null);
        // 보너스의 멱등 키는 수행 날짜(일일 한도와 같은 경계)로 만든다
        context.setExecution(
                MissionExecution.builder()
                        .executionDate(EXECUTION_DATE)
                        .status(ExecutionStatus.COMPLETED)
                        .build());
    }

    private static String milestoneKey(int milestone) {
        return "MILESTONE:" + TEST_USER_ID + ":" + EXECUTION_DATE + ":" + milestone;
    }

    @Test
    @DisplayName("Step 이름·재시도 설정")
    void metadata() {
        assertThat(step.getName()).isEqualTo("GrantDailyMilestoneBonus");
        assertThat(step.getMaxRetries()).isEqualTo(2);
        assertThat(step.getRetryDelayMs()).isEqualTo(500L);
        assertThat(step.isMandatory()).isTrue();
    }

    @Nested
    @DisplayName("shouldExecute")
    class ShouldExecuteTest {

        @Test
        @DisplayName("마일스톤 도달 기록이 있을 때만 실행된다")
        void onlyWhenMilestoneMarked() {
            assertThat(step.shouldExecute().test(context)).isFalse();

            context.markDailyMilestone(3);
            assertThat(step.shouldExecute().test(context)).isTrue();
        }

        @Test
        @DisplayName("고정 미션 컨텍스트도 동일하게 판정한다")
        void pinnedContext() {
            MissionCompletionContext pinned =
                    MissionCompletionContext.forPinned(10L, TEST_USER_ID, null, false);
            assertThat(step.shouldExecute().test(pinned)).isFalse();
            pinned.markDailyMilestone(5);
            assertThat(step.shouldExecute().test(pinned)).isTrue();
        }
    }

    @Nested
    @DisplayName("execute")
    class ExecuteTest {

        @Test
        @DisplayName("3개 달성: DAILY_MISSION_MILESTONE / sourceId=3 / 20 EXP / 기본 카테고리로 지급한다")
        void execute_milestone3() {
            context.markDailyMilestone(3);

            SagaStepResult result = step.execute(context);

            assertThat(result.isSuccess()).isTrue();
            verify(gamificationQueryFacade)
                    .addExperienceOnce(
                            TEST_USER_ID,
                            MissionExpPolicy.MILESTONE_BONUS_EXP,
                            ExpSourceType.DAILY_MISSION_MILESTONE,
                            3L,
                            "일일 체크 미션 3개 달성 보너스",
                            null,
                            MissionExpPolicy.MILESTONE_CATEGORY_NAME,
                            milestoneKey(3));
        }

        @Test
        @DisplayName("5개 달성: sourceId=5 로 지급한다")
        void execute_milestone5() {
            context.markDailyMilestone(5);

            SagaStepResult result = step.execute(context);

            assertThat(result.isSuccess()).isTrue();
            verify(gamificationQueryFacade)
                    .addExperienceOnce(
                            TEST_USER_ID,
                            MissionExpPolicy.MILESTONE_BONUS_EXP,
                            ExpSourceType.DAILY_MISSION_MILESTONE,
                            5L,
                            "일일 체크 미션 5개 달성 보너스",
                            null,
                            MissionExpPolicy.MILESTONE_CATEGORY_NAME,
                            milestoneKey(5));
        }

        @Test
        @DisplayName("보너스로 레벨이 오르면 지급 뒤 레벨을 고친다 — 완료 응답의 레벨업 판정이 보너스까지 반영한다")
        void execute_bonusLevelsUp_updatesLevelAfter() {
            // given — 미션 경험치로는 레벨 1 그대로였다
            context.markDailyMilestone(3);
            context.setUserLevelBefore(1);
            context.setUserLevelAfter(1);
            stubGrantResult(new UserExperienceDto(null, TEST_USER_ID, 2, 5, 105, null, null, null));

            // when
            SagaStepResult result = step.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(context.getUserLevelAfter()).isEqualTo(2);
            assertThat(context.isLeveledUp()).isTrue();
        }

        @Test
        @DisplayName("지급 결과가 null 이면 미션 경험치 지급이 남긴 레벨을 그대로 둔다")
        void execute_nullGrantResult_keepsLevelAfter() {
            // given
            context.markDailyMilestone(3);
            context.setUserLevelBefore(1);
            context.setUserLevelAfter(2);
            stubGrantResult(null);

            // when
            SagaStepResult result = step.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(context.getUserLevelAfter()).isEqualTo(2);
        }

        @Test
        @DisplayName("지급 결과에 레벨이 없으면 미션 경험치 지급이 남긴 레벨을 그대로 둔다")
        void execute_grantResultWithoutLevel_keepsLevelAfter() {
            // given
            context.markDailyMilestone(5);
            context.setUserLevelBefore(1);
            context.setUserLevelAfter(2);
            stubGrantResult(
                    new UserExperienceDto(null, TEST_USER_ID, null, 5, 105, null, null, null));

            // when
            SagaStepResult result = step.execute(context);

            // then
            assertThat(result.isSuccess()).isTrue();
            assertThat(context.getUserLevelAfter()).isEqualTo(2);
        }

        private void stubGrantResult(UserExperienceDto granted) {
            when(gamificationQueryFacade.addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            isNull(),
                            anyString(),
                            anyString()))
                    .thenReturn(granted);
        }

        @Test
        @DisplayName("지급 실패 시 failure 를 반환한다 (필수 Step 이라 Saga 보상으로 이어진다)")
        void execute_failure() {
            context.markDailyMilestone(3);
            doThrow(new RuntimeException("DB 오류"))
                    .when(gamificationQueryFacade)
                    .addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            isNull(),
                            anyString(),
                            anyString());

            SagaStepResult result = step.execute(context);

            assertThat(result.isSuccess()).isFalse();
        }
    }

    @Nested
    @DisplayName("멱등 키")
    class GrantKeyTest {

        @Test
        @DisplayName("고정 미션은 인스턴스 날짜로 키를 만든다")
        void pinned_usesInstanceDate() {
            MissionCompletionContext pinned =
                    MissionCompletionContext.forPinned(10L, TEST_USER_ID, null, false);
            pinned.setInstanceDate(LocalDate.of(2026, 12, 25));
            pinned.markDailyMilestone(5);

            SagaStepResult result = step.execute(pinned);

            assertThat(result.isSuccess()).isTrue();
            verify(gamificationQueryFacade)
                    .addExperienceOnce(
                            anyString(),
                            anyInt(),
                            any(ExpSourceType.class),
                            anyLong(),
                            anyString(),
                            isNull(),
                            anyString(),
                            eq("MILESTONE:" + TEST_USER_ID + ":2026-12-25:5"));
        }

        @Test
        @DisplayName("수행 날짜를 모르면 지급하지 않고 failure 를 반환한다 — 키 없는 지급으로 내려가지 않는다")
        void missingDate_fails() {
            MissionCompletionContext noDate = new MissionCompletionContext(1L, TEST_USER_ID, null);
            noDate.markDailyMilestone(3);

            SagaStepResult result = step.execute(noDate);

            assertThat(result.isSuccess()).isFalse();
            verifyNoInteractions(gamificationQueryFacade);
        }
    }

    @Nested
    @DisplayName("compensate")
    class CompensateTest {

        @Test
        @DisplayName("지급 키로 보너스를 환수한다")
        void compensate_success() {
            context.markDailyMilestone(3);
            when(gamificationQueryFacade.revertExperienceGrant(
                            anyString(), anyString(), anyString(), isNull()))
                    .thenReturn(true);

            SagaStepResult result = step.compensate(context);

            assertThat(result.isSuccess()).isTrue();
            verify(gamificationQueryFacade)
                    .revertExperienceGrant(
                            TEST_USER_ID, milestoneKey(3), "일일 체크 미션 마일스톤 보너스 환수", null);
        }

        @Test
        @DisplayName("되돌릴 지급이 없으면(이미 되돌림) 그대로 성공한다")
        void compensate_nothingToRevert_success() {
            context.markDailyMilestone(5);

            SagaStepResult result = step.compensate(context);

            assertThat(result.isSuccess()).isTrue();
            verify(gamificationQueryFacade)
                    .revertExperienceGrant(
                            TEST_USER_ID, milestoneKey(5), "일일 체크 미션 마일스톤 보너스 환수", null);
        }

        @Test
        @DisplayName("환수 실패 시 failure 를 반환한다")
        void compensate_failure() {
            context.markDailyMilestone(3);
            doThrow(new RuntimeException("DB 오류"))
                    .when(gamificationQueryFacade)
                    .revertExperienceGrant(anyString(), anyString(), anyString(), isNull());

            SagaStepResult result = step.compensate(context);

            assertThat(result.isSuccess()).isFalse();
        }
    }
}
