package io.pinkspider.leveluptogethermvp.missionservice.saga;

import io.pinkspider.global.saga.SagaContext;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.FeedVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant;
import io.pinkspider.leveluptogethermvp.missionservice.domain.policy.MissionExpPolicy;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/**
 * 미션 완료 Saga 통합 컨텍스트
 *
 * <p>일반 미션(MissionExecution)과 고정 미션(DailyMissionInstance) 모두 처리 isPinned 플래그로 분기
 */
@Getter
@Setter
public class MissionCompletionContext extends SagaContext {

    public static final String SAGA_TYPE = "MISSION_COMPLETION";

    // === Common Input Data ===
    private String userId;
    private String note;
    private boolean shareToFeed = false;
    private boolean pinned = false;
    private FeedVisibility feedVisibility = FeedVisibility.PRIVATE;

    // === Regular Mission Input ===
    private Long executionId;

    // === Pinned Mission Input ===
    private Long instanceId;

    // === Common Loaded Data ===
    private MissionParticipant participant;
    private Mission mission;

    // === Regular Loaded Data ===
    private MissionExecution execution;

    // === Pinned Loaded Data ===
    private DailyMissionInstance instance;
    private String missionTitle;
    private Long categoryId;
    private String categoryName;
    private LocalDate instanceDate;

    // === Common Calculated Data ===
    private int userExpEarned;

    /** SIMPLE 일일 EXP 한도(10회) 도달 여부. true면 완료는 되지만 EXP=0으로 처리됨. */
    private boolean dailySimpleExpCapped;

    /** LUT-568: 이번 완료로 도달한 체크 일일 마일스톤 수(3/5). 미도달이면 0. */
    private int milestoneCount;

    /** LUT-568: 이번 완료로 지급할 마일스톤 보너스 경험치. 미도달이면 0. */
    private int milestoneBonusExp;

    /** LUT-860: 이번 지급에서 누적 마이너스 경험치(미션 취소로 생긴 빚)를 갚느라 덜 받은 양 */
    private int expDeducted;

    // === Regular-only Calculated Data ===
    private int guildExpEarned;
    private Long guildId;

    // === Common Feed Data ===
    private Long createdFeedId;

    // === Common Result Data ===
    /** 이번 완료의 경험치를 주기 전 레벨 — 미션 경험치 지급 Step 이 채운다 */
    private Integer userLevelBefore;

    /** 이번 완료의 경험치(미션 경험치 + 일일 마일스톤 보너스)를 모두 준 뒤 레벨 — 지급 Step 들이 지급 결과로 채운다 */
    private Integer userLevelAfter;

    // === Regular-only Result Data ===
    private Long userExperienceHistoryId;
    private Long guildExperienceHistoryId;
    private boolean fullCompletionBonusGranted;
    private int fullCompletionBonusExp;

    // === Pinned-only Result Data ===
    private Long nextInstanceId;

    // === Regular mission constructor ===
    public MissionCompletionContext(String userId) {
        super(SAGA_TYPE, userId);
        this.userId = userId;
    }

    public MissionCompletionContext(Long executionId, String userId, String note) {
        super(SAGA_TYPE, userId);
        this.executionId = executionId;
        this.userId = userId;
        this.note = note;
    }

    public MissionCompletionContext(
            Long executionId, String userId, String note, boolean shareToFeed) {
        super(SAGA_TYPE, userId);
        this.executionId = executionId;
        this.userId = userId;
        this.note = note;
        this.shareToFeed = shareToFeed;
    }

    public MissionCompletionContext(
            Long executionId, String userId, String note, FeedVisibility feedVisibility) {
        super(SAGA_TYPE, userId);
        this.executionId = executionId;
        this.userId = userId;
        this.note = note;
        this.feedVisibility = feedVisibility;
        this.shareToFeed = feedVisibility != FeedVisibility.PRIVATE;
    }

    // === Pinned mission factory ===
    public static MissionCompletionContext forPinned(
            Long instanceId, String userId, String note, boolean shareToFeed) {
        MissionCompletionContext ctx = new MissionCompletionContext(userId);
        ctx.instanceId = instanceId;
        ctx.note = note;
        ctx.shareToFeed = shareToFeed;
        ctx.pinned = true;
        return ctx;
    }

    public static MissionCompletionContext forPinned(
            Long instanceId, String userId, String note, FeedVisibility feedVisibility) {
        MissionCompletionContext ctx = new MissionCompletionContext(userId);
        ctx.instanceId = instanceId;
        ctx.note = note;
        ctx.feedVisibility = feedVisibility;
        ctx.shareToFeed = feedVisibility != FeedVisibility.PRIVATE;
        ctx.pinned = true;
        return ctx;
    }

    /**
     * LUT-568: 당일 체크 완료 누계(이번 완료 포함)가 마일스톤에 도달했으면 보너스를 기록한다. 완료 Step 이 호출하고
     * GrantDailyMilestoneBonusStep 이 지급한다.
     */
    public void markDailyMilestone(long simpleCompletionsToday) {
        int milestone = MissionExpPolicy.milestoneReached(simpleCompletionsToday);
        if (milestone > 0) {
            this.milestoneCount = milestone;
            this.milestoneBonusExp = MissionExpPolicy.MILESTONE_BONUS_EXP;
        }
    }

    /**
     * 이번 완료로 레벨이 올랐는가 — 완료 응답의 {@code leveled_up}. 지급 Step 이 남긴 전후 레벨로 판정하며, 한쪽이라도 모르면(지급 결과에 레벨이
     * 없음 등) 올랐다고 보지 않는다. 완료 응답을 만들려고 경험치를 다시 조회하지 않는다.
     */
    public boolean isLeveledUp() {
        return userLevelBefore != null
                && userLevelAfter != null
                && userLevelAfter > userLevelBefore;
    }

    /**
     * 길드 미션 여부 확인.
     *
     * <p>QA-194: 고정 길드 미션도 길드 경험치/멤버 통계 등 길드 단위 보상이 필요하므로 pinned 여부와 무관하게 mission 자체가 길드 미션인지로
     * 판단한다.
     */
    public boolean isGuildMission() {
        return mission != null && mission.isGuildMission() && mission.getGuildId() != null;
    }

    /** 보상 데이터 키 상수 (regular + pinned 통합) */
    public static class CompensationKeys {
        // Common
        public static final String USER_EXP_BEFORE = "userExpBefore";
        public static final String USER_LEVEL_BEFORE = "userLevelBefore";
        public static final String USER_STATS_BEFORE = "userStatsBefore";
        // Regular only
        public static final String GUILD_EXP_BEFORE = "guildExpBefore";
        public static final String GUILD_LEVEL_BEFORE = "guildLevelBefore";
        public static final String EXECUTION_STATUS_BEFORE = "executionStatusBefore";
        public static final String PARTICIPANT_PROGRESS_BEFORE = "participantProgressBefore";
        public static final String PARTICIPANT_STATUS_BEFORE = "participantStatusBefore";
        // Pinned only
        public static final String INSTANCE_STATUS_BEFORE = "instanceStatusBefore";
    }
}
