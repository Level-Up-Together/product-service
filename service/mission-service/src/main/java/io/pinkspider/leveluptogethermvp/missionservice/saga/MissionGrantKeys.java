package io.pinkspider.leveluptogethermvp.missionservice.saga;

import java.time.LocalDate;

/**
 * 미션 완료가 주는 지급(유저 경험치 · 체크 일일 마일스톤 보너스 · 길드 경험치)의 멱등 키.
 *
 * <p>지급 단계는 이 키로 지급한다. 같은 키의 지급은 한 번만 반영되므로, 지급은 커밋됐는데 그 뒤에 호출이 실패해 단계가 다시 실행돼도 두 번 오르지 않는다. 지급을
 * 되돌리는 두 곳 — 완료 Saga 의 보상과 완료한 수행 취소 — 은 같은 키를 "사용 끝"으로 바꾼다. 같은 수행은 다시 완료될 수 있어서, 되돌린 뒤에는 같은 키로 다시
 * 지급돼야 하기 때문이다. <b>지급을 되돌리는 새 경로를 만들면 이 키도 "사용 끝"으로 바꿀 것</b> — 안 바꾸면 그 수행을 다시 완료해도 경험치가 나오지 않는다.
 *
 * <ul>
 *   <li>미션 경험치: {@code MISSION_COMPLETE:E{수행 ID}} / {@code MISSION_COMPLETE:P{인스턴스 ID}}
 *   <li>마일스톤 보너스: {@code MILESTONE:{유저 ID}:{수행 날짜}:{3|5}} — 날짜는 일일 한도와 같은 경계(수행의 executionDate ·
 *       인스턴스의 instanceDate)
 *   <li>길드 경험치: {@code GUILD_MISSION:E{수행 ID}} / {@code GUILD_MISSION:P{인스턴스 ID}}
 * </ul>
 *
 * 일반 미션의 수행 ID 와 고정 미션의 인스턴스 ID 는 서로 다른 표의 ID 라 겹칠 수 있다. 그래서 E · P 로 나눈다.
 */
public final class MissionGrantKeys {

    private static final String MISSION_EXP = "MISSION_COMPLETE:";
    private static final String MILESTONE = "MILESTONE:";
    private static final String GUILD_EXP = "GUILD_MISSION:";

    private MissionGrantKeys() {}

    /**
     * @param pinned 고정 미션인가
     * @param recordId 수행 ID(일반) 또는 인스턴스 ID(고정)
     */
    public static String missionExp(boolean pinned, Long recordId) {
        return MISSION_EXP + record(pinned, recordId);
    }

    public static String milestoneBonus(String userId, LocalDate date, int milestone) {
        if (userId == null || date == null) {
            throw new IllegalStateException("milestone grant key needs user and date");
        }
        return MILESTONE + userId + ":" + date + ":" + milestone;
    }

    /**
     * @param pinned 고정 미션인가
     * @param recordId 수행 ID(일반) 또는 인스턴스 ID(고정)
     */
    public static String guildExp(boolean pinned, Long recordId) {
        return GUILD_EXP + record(pinned, recordId);
    }

    public static String missionExp(MissionCompletionContext context) {
        return missionExp(context.isPinned(), recordIdOf(context));
    }

    public static String milestoneBonus(MissionCompletionContext context) {
        return milestoneBonus(
                context.getUserId(), recordDateOf(context), context.getMilestoneCount());
    }

    public static String guildExp(MissionCompletionContext context) {
        return guildExp(context.isPinned(), recordIdOf(context));
    }

    private static String record(boolean pinned, Long recordId) {
        if (recordId == null) {
            throw new IllegalStateException("grant key needs execution or instance id");
        }
        return (pinned ? "P" : "E") + recordId;
    }

    private static Long recordIdOf(MissionCompletionContext context) {
        if (context.isPinned()) {
            if (context.getInstanceId() != null) {
                return context.getInstanceId();
            }
            return context.getInstance() != null ? context.getInstance().getId() : null;
        }
        if (context.getExecutionId() != null) {
            return context.getExecutionId();
        }
        return context.getExecution() != null ? context.getExecution().getId() : null;
    }

    private static LocalDate recordDateOf(MissionCompletionContext context) {
        if (context.isPinned()) {
            if (context.getInstanceDate() != null) {
                return context.getInstanceDate();
            }
            return context.getInstance() != null ? context.getInstance().getInstanceDate() : null;
        }
        return context.getExecution() != null ? context.getExecution().getExecutionDate() : null;
    }
}
