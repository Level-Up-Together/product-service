package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto;

import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyAttendance;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyCompletions;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyGuild;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyMembership;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyPoints;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyUser;
import java.util.List;

/**
 * LUT-1000: 길드 주간 성과의 원천 여섯 묶음 — DB 사이 조인이 안 되므로 DB 마다 한 번씩 읽어 온 행(운영 집계 스크립트의 CSV 6개와 같다).
 *
 * @param users user_db — 기준일까지 가입한 유저 전원(뺄 계정 포함)
 * @param guilds guild_db — 활성 길드, 길드 번호 순
 * @param memberships guild_db — 길드 가입 행 전부
 * @param points guild_db — 그 주 활동 포인트
 * @param completions mission_db — 그 주·30일 미션 완료
 * @param attendance gamification_db — 7일·30일 출석
 */
public record GuildWeeklySource(
        List<GuildWeeklyUser> users,
        List<GuildWeeklyGuild> guilds,
        List<GuildWeeklyMembership> memberships,
        List<GuildWeeklyPoints> points,
        List<GuildWeeklyCompletions> completions,
        List<GuildWeeklyAttendance> attendance) {}
