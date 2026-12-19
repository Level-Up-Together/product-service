package io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source;

/**
 * LUT-1000: 길드 주간 성과의 길드 1행 (guild_db) — 활성 길드 중 기준일 끝(KST)까지 만들어진 길드.
 *
 * @param banned 신고로 정지된 길드(표에는 넣고 표시만 한다)
 * @param totalPoint 누적 활동 포인트 — 조회 시점 값
 */
public record GuildWeeklyGuild(
        long guildId, String name, boolean banned, int currentLevel, long totalPoint) {}
