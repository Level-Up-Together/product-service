package io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source;

/** LUT-1000: 길드 주간 성과의 (길드, 유저)별 그 주 활동 포인트 합 (guild_db {@code guild_member_daily_point}) */
public record GuildWeeklyPoints(long guildId, String userId, long weekPoints) {}
