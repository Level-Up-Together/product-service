package io.pinkspider.leveluptogethermvp.missionservice.saga.steps;

import io.pinkspider.global.enums.GuildExpSourceType;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.dto.GuildExpInfo;
import io.pinkspider.global.saga.SagaStep;
import io.pinkspider.global.saga.SagaStepResult;
import io.pinkspider.leveluptogethermvp.missionservice.saga.MissionCompletionContext;
import io.pinkspider.leveluptogethermvp.missionservice.saga.MissionGrantKeys;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Step 4: 길드 경험치 지급 (길드 미션인 경우에만) */
@Slf4j
@Component
@RequiredArgsConstructor
public class GrantGuildExperienceStep implements SagaStep<MissionCompletionContext> {

    private final GuildQueryFacade guildQueryFacadeService;

    @Override
    public String getName() {
        return "GrantGuildExperience";
    }

    @Override
    public int getMaxRetries() {
        return 2; // 2회 재시도
    }

    @Override
    public long getRetryDelayMs() {
        return 500L;
    }

    @Override
    public Predicate<MissionCompletionContext> shouldExecute() {
        // 길드 미션인 경우에만 실행
        return MissionCompletionContext::isGuildMission;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SagaStepResult execute(MissionCompletionContext context) {
        Long guildId = context.getGuildId();
        int expToGrant = context.getGuildExpEarned();
        String userId = context.getUserId();

        log.debug(
                "Granting guild experience: guildId={}, exp={}, contributor={}",
                guildId,
                expToGrant,
                userId);

        try {
            // 현재 상태 저장 (보상용)
            GuildExpInfo guildExpInfo = guildQueryFacadeService.getGuildExpInfo(guildId);
            if (guildExpInfo == null) {
                log.warn("Guild not found: {}", guildId);
                return SagaStepResult.failure("길드를 찾을 수 없습니다: " + guildId);
            }

            context.addCompensationData(
                    MissionCompletionContext.CompensationKeys.GUILD_EXP_BEFORE,
                    guildExpInfo.currentExp());
            context.addCompensationData(
                    MissionCompletionContext.CompensationKeys.GUILD_LEVEL_BEFORE,
                    guildExpInfo.currentLevel());

            // 길드 경험치 지급 — 멱등 키로 한 번만. Step 이 다시 실행돼도 경험치·활동 포인트가 두 번 쌓이지 않는다
            guildQueryFacadeService.addGuildExperienceOnce(
                    guildId,
                    expToGrant,
                    GuildExpSourceType.GUILD_MISSION_EXECUTION,
                    context.getMission().getId(),
                    userId,
                    "길드 미션 수행: " + context.getMission().getTitle(),
                    MissionGrantKeys.guildExp(context));

            log.info(
                    "Guild experience granted: guildId={}, exp={}, contributor={}",
                    guildId,
                    expToGrant,
                    userId);

            return SagaStepResult.success("길드 경험치 지급 완료", expToGrant);

        } catch (Exception e) {
            log.error("Failed to grant guild experience: {}", e.getMessage(), e);
            return SagaStepResult.failure(e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SagaStepResult compensate(MissionCompletionContext context) {
        if (!context.isGuildMission()) {
            return SagaStepResult.success("Not a guild mission - no compensation needed");
        }

        Long guildId = context.getGuildId();
        int expGranted = context.getGuildExpEarned();

        log.debug("Compensating guild experience: guildId={}, exp={}", guildId, expGranted);

        try {
            // 지급 키로 되돌린다 — 지급 행에 적힌 금액을 빼고 키를 "사용 끝"으로 바꾼다. 이미 되돌렸으면 아무것도 하지 않는다
            boolean reverted =
                    guildQueryFacadeService.revertGuildExperienceGrant(
                            guildId, MissionGrantKeys.guildExp(context), "미션 완료 보상 - 길드 경험치 환수");

            log.info(
                    "Guild experience compensated: guildId={}, exp={}, reverted={}",
                    guildId,
                    expGranted,
                    reverted);
            return SagaStepResult.success("길드 경험치 환수 완료");

        } catch (Exception e) {
            log.error(
                    "Failed to compensate guild experience: guildId={}, error={}",
                    guildId,
                    e.getMessage());
            return SagaStepResult.failure("길드 경험치 환수 실패", e);
        }
    }
}
