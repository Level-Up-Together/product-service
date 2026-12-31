package io.pinkspider.leveluptogethermvp.statsservice.guildstats.application;

import io.pinkspider.leveluptogethermvp.statsservice.activity.config.UserActivityProperties;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklySource;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.policy.GuildWeeklyCalculator;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.policy.GuildWeeklyPeriod;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.ExcludedUsers;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source.GamificationSourceReader;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source.GuildSourceReader;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source.MissionSourceReader;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source.UserSourceReader;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

/**
 * LUT-1000: 길드 주간 성과 — 스냅샷·캐시 없이 요청 때 DB 4곳(user·guild·mission·gamification)을 읽어 계산한다(미션 통계와 같은
 * 방식).
 *
 * <p>운영 집계 스크립트(SQL 레포 {@code guild_weekly_report/}, LUT-961)와 같은 SQL 여섯 개를 원천 리더로 읽고, 그 스크립트의 합치는
 * 규칙을 옮긴 {@link GuildWeeklyCalculator} 가 숫자를 낸다 — 같은 DB·같은 주면 스크립트와 같은 숫자다. 뺄 계정은 SQL 이 아니라 계산 쪽에서
 * 뺀다(뺀 수를 응답에 싣는다).
 *
 * <p>유저·길드 가입 행을 전부 읽으므로 유저 수에 비례해 느려진다. 느려지면 그때 스냅샷을 둔다.
 */
@Service
@RequiredArgsConstructor
public class GuildWeeklyStatsService {

    private final UserSourceReader userReader;
    private final GuildSourceReader guildReader;
    private final MissionSourceReader missionReader;
    private final GamificationSourceReader gamificationReader;
    private final UserActivityProperties activityProperties;

    /**
     * @param week 기준 주 안의 아무 날짜(KST) — 그 주의 월요일로 맞춘다. null 이면 지난주
     * @param today 오늘(KST)
     */
    public GuildWeeklyStatsResponse weekly(@Nullable LocalDate week, LocalDate today) {
        GuildWeeklyPeriod period = GuildWeeklyPeriod.of(week, today);
        LocalDate weekStart = period.weekStart();
        GuildWeeklySource source =
                new GuildWeeklySource(
                        userReader.findGuildWeeklyUsers(weekStart),
                        guildReader.findGuildWeeklyGuilds(weekStart),
                        guildReader.findGuildWeeklyMemberships(weekStart),
                        guildReader.findGuildWeeklyPoints(weekStart),
                        missionReader.findGuildWeeklyCompletions(weekStart),
                        gamificationReader.findGuildWeeklyAttendance(weekStart));
        ExcludedUsers excluded = ExcludedUsers.of(activityProperties.getExcludedUserIds());
        return GuildWeeklyCalculator.calculate(period, source, excluded.ids());
    }
}
