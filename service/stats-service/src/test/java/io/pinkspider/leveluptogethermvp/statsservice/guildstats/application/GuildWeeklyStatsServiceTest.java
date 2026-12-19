package io.pinkspider.leveluptogethermvp.statsservice.guildstats.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.statsservice.activity.config.UserActivityProperties;
import io.pinkspider.leveluptogethermvp.statsservice.api.exception.StatsInvalidParamException;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.ExcludedAccounts;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyAttendance;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyCompletions;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyGuild;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyMembership;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyPoints;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyUser;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source.GamificationSourceReader;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source.GuildSourceReader;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source.MissionSourceReader;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source.UserSourceReader;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("GuildWeeklyStatsService 테스트 (LUT-1000)")
class GuildWeeklyStatsServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);
    private static final LocalDate WEEK_START = LocalDate.of(2026, 12, 7);
    private static final LocalDateTime LONG_AGO = LocalDateTime.of(2026, 2, 1, 0, 0);

    @Mock private UserSourceReader userReader;
    @Mock private GuildSourceReader guildReader;
    @Mock private MissionSourceReader missionReader;
    @Mock private GamificationSourceReader gamificationReader;

    private UserActivityProperties properties;
    private GuildWeeklyStatsService service;

    @BeforeEach
    void setUp() {
        properties = new UserActivityProperties();
        properties.setExcludedUserIds(Set.of("staff"));
        service =
                new GuildWeeklyStatsService(
                        userReader, guildReader, missionReader, gamificationReader, properties);
    }

    private static GuildWeeklyUser user(String id) {
        return new GuildWeeklyUser(id, LONG_AGO, LONG_AGO.toLocalDate(), false, false, false);
    }

    private void stubSource(LocalDate weekStart) {
        when(userReader.findGuildWeeklyUsers(weekStart))
                .thenReturn(List.of(user("member"), user("staff")));
        when(guildReader.findGuildWeeklyGuilds(weekStart))
                .thenReturn(List.of(new GuildWeeklyGuild(1, "새벽 러닝 크루", false, 3, 420)));
        when(guildReader.findGuildWeeklyMemberships(weekStart))
                .thenReturn(
                        List.of(
                                new GuildWeeklyMembership(
                                        1, "member", true, false, LONG_AGO, false),
                                new GuildWeeklyMembership(
                                        1, "staff", true, false, LONG_AGO, false)));
        when(guildReader.findGuildWeeklyPoints(weekStart))
                .thenReturn(
                        List.of(
                                new GuildWeeklyPoints(1, "member", 5),
                                new GuildWeeklyPoints(1, "staff", 6)));
        when(missionReader.findGuildWeeklyCompletions(weekStart))
                .thenReturn(
                        List.of(
                                new GuildWeeklyCompletions("member", "1", 2, 1, 4, 1),
                                new GuildWeeklyCompletions("staff", "1", 9, 0, 9, 0)));
        when(gamificationReader.findGuildWeeklyAttendance(weekStart))
                .thenReturn(List.of(new GuildWeeklyAttendance("member", 3, 10)));
    }

    @Test
    @DisplayName("요청 날짜가 든 주의 월요일로 원천 여섯 묶음을 읽고, 제외 목록(설정)의 유저를 뺀다")
    void readsSixSourcesForTheSnappedWeek() {
        stubSource(WEEK_START);

        // 12-10(목) → 12-07(월) 주
        GuildWeeklyStatsResponse r = service.weekly(LocalDate.of(2026, 12, 10), TODAY);

        assertThat(r.weekStart()).isEqualTo(WEEK_START);
        assertThat(r.refDate()).isEqualTo(LocalDate.of(2026, 12, 13));
        assertThat(r.weekComplete()).isTrue();
        assertThat(r.attributionFinal()).isFalse();
        assertThat(r.attributionFinalDate()).isEqualTo(LocalDate.of(2026, 12, 21));
        // staff 는 설정의 제외 목록 — SQL 이 아니라 계산에서 빠지고, 뺀 수로 나온다
        assertThat(r.excludedAccounts()).isEqualTo(new ExcludedAccounts(1, 0, 0));
        assertThat(r.total().eligibleUsers()).isEqualTo(1);
        assertThat(r.guilds()).hasSize(1);
        assertThat(r.guilds().get(0).guildName()).isEqualTo("새벽 러닝 크루");
        assertThat(r.guilds().get(0).currentLevel()).isEqualTo(3);
        assertThat(r.guilds().get(0).totalPoint()).isEqualTo(420);
        assertThat(r.guilds().get(0).members()).isEqualTo(1);
        assertThat(r.guilds().get(0).weekPoints()).isEqualTo(5);
        assertThat(r.guilds().get(0).guildMissionCompletions()).isEqualTo(2);
        assertThat(r.guilds().get(0).guildMissionCompletions30d()).isEqualTo(4);
        assertThat(r.guilds().get(0).attended7dRate()).isEqualTo(1.0);
        verify(userReader).findGuildWeeklyUsers(WEEK_START);
        verify(guildReader).findGuildWeeklyGuilds(WEEK_START);
        verify(guildReader).findGuildWeeklyMemberships(WEEK_START);
        verify(guildReader).findGuildWeeklyPoints(WEEK_START);
        verify(missionReader).findGuildWeeklyCompletions(WEEK_START);
        verify(gamificationReader).findGuildWeeklyAttendance(WEEK_START);
    }

    @Test
    @DisplayName("날짜가 없으면 지난주를 읽는다 — 제외 목록이 비어 있어도(null) 그대로 계산한다")
    void defaultsToLastWeek() {
        properties.setExcludedUserIds(null);
        stubSource(WEEK_START);

        GuildWeeklyStatsResponse r = service.weekly(null, TODAY);

        assertThat(r.weekStart()).isEqualTo(WEEK_START);
        assertThat(r.excludedAccounts()).isEqualTo(new ExcludedAccounts(0, 0, 0));
        assertThat(r.guilds().get(0).members()).isEqualTo(2);
        assertThat(r.guilds().get(0).weekPoints()).isEqualTo(11);
    }

    @Test
    @DisplayName("아직 시작하지 않은 주는 DB 를 읽기 전에 400 100101")
    void futureWeekFailsBeforeReading() {
        assertThatThrownBy(() -> service.weekly(LocalDate.of(2026, 12, 21), TODAY))
                .isInstanceOf(StatsInvalidParamException.class)
                .hasFieldOrPropertyWithValue("name", "week");
        verifyNoInteractions(userReader, guildReader, missionReader, gamificationReader);
    }
}
