package io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source;

/**
 * LUT-1000: 길드 주간 성과의 (유저, 길드)별 미션 완료 수 (mission_db) — 완료의 정의는 KPI 와 같다.
 *
 * @param guildId 길드 미션이면 그 길드({@code mission.guild_id} 문자열 그대로), 길드 미션이 아닌 미션(개인·미션북)의 합이면 null
 * @param weekCompletions 그 주(KST 월~일)에 완료한 수
 * @param weekAutoCompletions 그중 4시간 자동 종료
 * @param d30Completions 기준일까지 30일에 완료한 수
 * @param d30AutoCompletions 그중 자동 종료
 */
public record GuildWeeklyCompletions(
        String userId,
        String guildId,
        int weekCompletions,
        int weekAutoCompletions,
        int d30Completions,
        int d30AutoCompletions) {}
