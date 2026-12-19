package io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source;

/**
 * LUT-1000: 길드 주간 성과의 유저별 출석 날 수 (gamification_db) — 기준일까지 30일 안에 출석한 유저만 나온다.
 *
 * @param days7d 기준일까지 7일(= 기준 주) 안에 출석한 날 수
 * @param days30d 기준일까지 30일 안에 출석한 날 수
 */
public record GuildWeeklyAttendance(String userId, int days7d, int days30d) {}
