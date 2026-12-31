package io.pinkspider.leveluptogethermvp.missionservice.saga.steps;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.UserExperienceDto;
import io.pinkspider.global.saga.SagaStep;
import io.pinkspider.global.saga.SagaStepResult;
import io.pinkspider.leveluptogethermvp.missionservice.saga.MissionCompletionContext;
import io.pinkspider.leveluptogethermvp.missionservice.saga.MissionGrantKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 사용자 경험치 지급 (일반 미션 + 고정 미션 통합) */
@Slf4j
@Component
@RequiredArgsConstructor
public class GrantUserExperienceStep implements SagaStep<MissionCompletionContext> {

    private final GamificationQueryFacade gamificationQueryFacadeService;

    @Override
    public String getName() {
        return "GrantUserExperience";
    }

    @Override
    public int getMaxRetries() {
        return 2;
    }

    @Override
    public long getRetryDelayMs() {
        return 500L;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SagaStepResult execute(MissionCompletionContext context) {
        String userId = context.getUserId();
        int expToGrant = context.getUserExpEarned();

        log.debug(
                "Granting user experience: userId={}, exp={}, pinned={}",
                userId,
                expToGrant,
                context.isPinned());

        try {
            // 지급 전 레벨 — 완료 응답의 레벨업 판정에 쓴다 (읽지 못해도 지급은 한다).
            // 이 Step 이 다시 실행될 때는 처음 읽은 값을 그대로 둔다 — 앞선 시도의 지급이 이미 커밋됐다면 지금 읽는 레벨은 지급 뒤의 레벨이다.
            if (context.getUserLevelBefore() == null) {
                context.setUserLevelBefore(readLevelBefore(context, userId));
            }

            // 카테고리 정보 및 설명 (일반/고정 분기)
            Long categoryId;
            String categoryName;
            String description;

            if (context.isPinned()) {
                categoryId = context.getCategoryId();
                categoryName = context.getCategoryName();
                description = "고정 미션 수행 완료: " + context.getMissionTitle();
            } else {
                categoryId = context.getMission().getCategoryId();
                categoryName = context.getMission().getCategoryName();
                description = "미션 수행 완료: " + context.getMission().getTitle();
            }

            // 경험치 지급 — 멱등 키로 한 번만. 지급은 커밋됐는데 그 뒤에 호출이 실패해 이 Step 이 다시 실행돼도 두 번 오르지 않는다
            UserExperienceDto granted =
                    gamificationQueryFacadeService.addExperienceOnce(
                            userId,
                            expToGrant,
                            ExpSourceType.MISSION_EXECUTION,
                            context.getMission().getId(),
                            description,
                            categoryId,
                            categoryName,
                            MissionGrantKeys.missionExp(context));
            // LUT-860: 누적 마이너스 경험치를 갚느라 덜 받은 양 — 완료 응답(exp_deducted)과 보상에 쓴다
            context.setExpDeducted(
                    granted != null && granted.expDeducted() != null ? granted.expDeducted() : 0);

            // 지급 뒤 레벨은 지급 결과가 준 값을 쓴다 — 다시 조회하지 않는다(같은 키의 재실행도 그 지급 직후의 레벨을 돌려준다).
            // 결과에 레벨이 없으면 모르는 것으로 둔다(레벨업 아님).
            context.setUserLevelAfter(granted != null ? granted.currentLevel() : null);

            log.info(
                    "User experience granted: userId={}, exp={}, level: {} -> {}, pinned={}",
                    userId,
                    expToGrant,
                    context.getUserLevelBefore(),
                    context.getUserLevelAfter(),
                    context.isPinned());

            return SagaStepResult.success("사용자 경험치 지급 완료", expToGrant);

        } catch (Exception e) {
            log.error("Failed to grant user experience: {}", e.getMessage(), e);
            return SagaStepResult.failure(e);
        }
    }

    /**
     * 지급 전 레벨을 읽는다(지급 전 상태도 보상 데이터로 남긴다). 이 값은 완료 응답의 레벨업 판정에만 쓰이므로, 조회가 실패해도 완료를 막지 않는다 — 모르는
     * 것(null)으로 두고 지급을 이어 가며, 응답은 레벨업 아님으로 나간다.
     */
    private Integer readLevelBefore(MissionCompletionContext context, String userId) {
        try {
            UserExperienceDto currentExp =
                    gamificationQueryFacadeService.getOrCreateUserExperience(userId);
            context.addCompensationData(
                    MissionCompletionContext.CompensationKeys.USER_EXP_BEFORE,
                    currentExp.currentExp());
            context.addCompensationData(
                    MissionCompletionContext.CompensationKeys.USER_LEVEL_BEFORE,
                    currentExp.currentLevel());
            return currentExp.currentLevel();
        } catch (Exception e) {
            log.warn(
                    "지급 전 레벨 조회 실패 — 경험치는 지급하고 레벨업 판정만 건너뛴다: userId={}, error={}",
                    userId,
                    e.getMessage());
            return null;
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SagaStepResult compensate(MissionCompletionContext context) {
        String userId = context.getUserId();
        int expGranted = context.getUserExpEarned();

        log.debug("Compensating user experience: userId={}, exp={}", userId, expGranted);

        try {
            Long categoryId;
            String description;

            if (context.isPinned()) {
                categoryId = context.getCategoryId();
                description = "고정 미션 완료 보상 - 경험치 환수";
            } else {
                categoryId = context.getMission().getCategoryId();
                description = "미션 완료 보상 - 경험치 환수";
            }

            // 지급 키로 되돌린다 — 지급 행에 적힌 금액과 갚은 누적 마이너스 경험치(LUT-860)로 되돌리고 키를 "사용 끝"으로 바꾼다.
            // 이미 되돌렸으면 아무것도 하지 않는다(두 번 빠지지 않는다). 되돌린 뒤에는 같은 수행을 다시 완료할 수 있다.
            boolean reverted =
                    gamificationQueryFacadeService.revertExperienceGrant(
                            userId, MissionGrantKeys.missionExp(context), description, categoryId);

            log.info(
                    "User experience compensated: userId={}, exp={}, reverted={}",
                    userId,
                    expGranted,
                    reverted);
            return SagaStepResult.success("사용자 경험치 환수 완료");

        } catch (Exception e) {
            log.error(
                    "Failed to compensate user experience: userId={}, error={}",
                    userId,
                    e.getMessage());
            return SagaStepResult.failure("경험치 환수 실패", e);
        }
    }
}
