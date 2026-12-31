package io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyAttendance;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyCompletions;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyGuild;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyMembership;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyPoints;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyUser;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * LUT-1000: 길드 주간 성과 원천 리더 — 행 매핑과 바인딩 값. SQL 여섯 개는 운영 집계 스크립트(SQL 레포 {@code
 * guild_weekly_report/})를 옮긴 것이고 H2 로는 돌릴 수 없어(PostgreSQL 전용 문법), 여기서는 정의를 가르는 조각만 고정한다 — 실제 실행은
 * PostgreSQL 에서 원본 파일과 결과를 견줘 확인했다({@code docs/KPI_STATS.md} "길드 주간 성과").
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("길드 주간 성과 원천 리더 (LUT-1000)")
class GuildWeeklySourceReadersTest {

    private static final LocalDate WEEK_START = LocalDate.of(2026, 12, 7);

    private static final List<String> ALL_QUERIES =
            List.of(
                    UserSourceReader.GUILD_WEEKLY_USERS,
                    GuildSourceReader.GUILD_WEEKLY_GUILDS,
                    GuildSourceReader.GUILD_WEEKLY_MEMBERSHIPS,
                    GuildSourceReader.GUILD_WEEKLY_POINTS,
                    MissionSourceReader.GUILD_WEEKLY_COMPLETIONS,
                    GamificationSourceReader.GUILD_WEEKLY_ATTENDANCE);

    @Mock private NamedParameterJdbcTemplate jdbc;

    /** RowMapper 쿼리 — 결과 행을 차례로 매핑해 돌려주고, 바인딩 값이 기준 주의 월요일 하나인지 본다 */
    @SuppressWarnings("unchecked")
    private <T> void mapRows(String sql, ResultSet... rows) {
        when(jdbc.query(eq(sql), eq(Map.of("weekStart", WEEK_START)), any(RowMapper.class)))
                .thenAnswer(
                        inv -> {
                            RowMapper<T> mapper = inv.getArgument(2);
                            List<T> mapped = new ArrayList<>();
                            for (int i = 0; i < rows.length; i++) {
                                mapped.add(mapper.mapRow(rows[i], i));
                            }
                            return mapped;
                        });
    }

    @Test
    @DisplayName("유저 — 가입 시각(글자 → 시각)·가입일(KST)·그 주 가입·테스트 계정·탈퇴 여부")
    void users() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("user_id")).thenReturn("u1");
        when(rs.getString("signup_at_utc")).thenReturn("2026-12-08T01:02:03.000456");
        when(rs.getObject("signup_date_kst", LocalDate.class))
                .thenReturn(LocalDate.of(2026, 12, 8));
        when(rs.getBoolean("signed_up_in_week")).thenReturn(true);
        when(rs.getBoolean("is_test")).thenReturn(false);
        when(rs.getBoolean("is_withdrawn")).thenReturn(true);
        mapRows(UserSourceReader.GUILD_WEEKLY_USERS, rs);

        assertThat(new UserSourceReader(jdbc).findGuildWeeklyUsers(WEEK_START))
                .containsExactly(
                        new GuildWeeklyUser(
                                "u1",
                                LocalDateTime.of(2026, 12, 8, 1, 2, 3, 456_000),
                                LocalDate.of(2026, 12, 8),
                                true,
                                false,
                                true));
    }

    @Test
    @DisplayName("길드 — 번호·이름·정지 여부·레벨·누적 포인트")
    void guilds() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("guild_id")).thenReturn(12L);
        when(rs.getString("guild_name")).thenReturn("새벽 러닝 크루");
        when(rs.getBoolean("is_banned")).thenReturn(true);
        when(rs.getInt("current_level")).thenReturn(3);
        when(rs.getLong("total_point")).thenReturn(420L);
        mapRows(GuildSourceReader.GUILD_WEEKLY_GUILDS, rs);

        assertThat(new GuildSourceReader(jdbc).findGuildWeeklyGuilds(WEEK_START))
                .containsExactly(new GuildWeeklyGuild(12L, "새벽 러닝 크루", true, 3, 420L));
    }

    @Test
    @DisplayName("길드 가입 행 — 판정 값 그대로, 처음 든 시각이 없으면 null")
    void memberships() throws Exception {
        ResultSet joined = mock(ResultSet.class);
        when(joined.getLong("guild_id")).thenReturn(1L);
        when(joined.getString("user_id")).thenReturn("u1");
        when(joined.getBoolean("member_at_ref")).thenReturn(true);
        when(joined.getBoolean("joined_in_week")).thenReturn(true);
        when(joined.getString("first_joined_at_utc")).thenReturn("2026-12-09T03:00:00.500000");
        when(joined.getBoolean("is_founder")).thenReturn(true);
        ResultSet noTime = mock(ResultSet.class);
        when(noTime.getLong("guild_id")).thenReturn(2L);
        when(noTime.getString("user_id")).thenReturn("u2");
        when(noTime.getBoolean("member_at_ref")).thenReturn(false);
        when(noTime.getBoolean("joined_in_week")).thenReturn(false);
        when(noTime.getString("first_joined_at_utc")).thenReturn(null);
        when(noTime.getBoolean("is_founder")).thenReturn(false);
        mapRows(GuildSourceReader.GUILD_WEEKLY_MEMBERSHIPS, joined, noTime);

        assertThat(new GuildSourceReader(jdbc).findGuildWeeklyMemberships(WEEK_START))
                .containsExactly(
                        new GuildWeeklyMembership(
                                1L,
                                "u1",
                                true,
                                true,
                                LocalDateTime.of(2026, 12, 9, 3, 0, 0, 500_000_000),
                                true),
                        new GuildWeeklyMembership(2L, "u2", false, false, null, false));
    }

    @Test
    @DisplayName("활동 포인트 — (길드, 유저)별 그 주 합")
    void points() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("guild_id")).thenReturn(1L);
        when(rs.getString("user_id")).thenReturn("u1");
        when(rs.getLong("week_points")).thenReturn(9L);
        mapRows(GuildSourceReader.GUILD_WEEKLY_POINTS, rs);

        assertThat(new GuildSourceReader(jdbc).findGuildWeeklyPoints(WEEK_START))
                .containsExactly(new GuildWeeklyPoints(1L, "u1", 9L));
    }

    @Test
    @DisplayName("미션 완료 — 길드 미션은 mission.guild_id 글자 그대로, 길드 미션이 아니면 길드가 null")
    void completions() throws Exception {
        ResultSet personal = mock(ResultSet.class);
        when(personal.getString("user_id")).thenReturn("u1");
        when(personal.getString("guild_id")).thenReturn(null);
        when(personal.getInt("week_completions")).thenReturn(2);
        when(personal.getInt("week_auto_completions")).thenReturn(1);
        when(personal.getInt("d30_completions")).thenReturn(4);
        when(personal.getInt("d30_auto_completions")).thenReturn(1);
        ResultSet guild = mock(ResultSet.class);
        when(guild.getString("user_id")).thenReturn("u1");
        when(guild.getString("guild_id")).thenReturn("12");
        when(guild.getInt("week_completions")).thenReturn(0);
        when(guild.getInt("week_auto_completions")).thenReturn(0);
        when(guild.getInt("d30_completions")).thenReturn(3);
        when(guild.getInt("d30_auto_completions")).thenReturn(2);
        mapRows(MissionSourceReader.GUILD_WEEKLY_COMPLETIONS, personal, guild);

        assertThat(new MissionSourceReader(jdbc).findGuildWeeklyCompletions(WEEK_START))
                .containsExactly(
                        new GuildWeeklyCompletions("u1", null, 2, 1, 4, 1),
                        new GuildWeeklyCompletions("u1", "12", 0, 0, 3, 2));
    }

    @Test
    @DisplayName("출석 — 유저별 7일·30일 출석 날 수")
    void attendance() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("user_id")).thenReturn("u1");
        when(rs.getInt("days_7d")).thenReturn(2);
        when(rs.getInt("days_30d")).thenReturn(11);
        mapRows(GamificationSourceReader.GUILD_WEEKLY_ATTENDANCE, rs);

        assertThat(new GamificationSourceReader(jdbc).findGuildWeeklyAttendance(WEEK_START))
                .containsExactly(new GuildWeeklyAttendance("u1", 2, 11));
    }

    @Test
    @DisplayName("바인딩 값은 기준 주의 월요일(weekStart) 하나 — 날짜로 넘긴다")
    @SuppressWarnings("unchecked")
    void bindsWeekStartOnly() {
        new GuildSourceReader(jdbc).findGuildWeeklyPoints(WEEK_START);

        ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
        verify(jdbc)
                .query(
                        eq(GuildSourceReader.GUILD_WEEKLY_POINTS),
                        params.capture(),
                        any(RowMapper.class));
        assertThat(params.getValue()).containsOnly(Map.entry("weekStart", WEEK_START));
    }

    @Test
    @DisplayName("여섯 쿼리 모두 기준 주를 날짜로 한 번 받고, 뺄 계정을 SQL 에서 빼지 않는다(계산 쪽이 한 곳에서 뺀다)")
    void queriesTakeTheWeekOnceAndDoNotExcludeAccounts() {
        assertThat(ALL_QUERIES)
                .allSatisfy(
                        sql -> {
                            assertThat(sql.split("CAST\\(:weekStart AS date\\)", -1)).hasSize(2);
                            // 바인딩 값은 :weekStart 뿐이다 — "::" 형 변환과 글자 안의 시:분:초 는 바인딩 값이 아니다
                            assertThat(sql.replace("::", "").replaceAll("'[^']*'", ""))
                                    .containsOnlyOnce(":");
                            assertThat(sql).doesNotContain("NOT IN").doesNotContain(":excluded");
                        });
    }

    @Test
    @DisplayName("기간 경계 — KST 월요일 00:00 ~ 다음 월요일 00:00 을 UTC 로, 끝은 포함하지 않는다")
    void weekBoundaries() {
        String weekFrom = "(d.week_start::timestamp AT TIME ZONE 'Asia/Seoul') AT TIME ZONE 'UTC'";
        String weekTo =
                "((d.week_start + 7)::timestamp AT TIME ZONE 'Asia/Seoul') AT TIME ZONE 'UTC'";
        assertThat(UserSourceReader.GUILD_WEEKLY_USERS)
                .contains(weekFrom, weekTo)
                // 기준일 끝까지 가입한 유저 전원 — 탈퇴·테스트 계정도 판정 값과 함께 나온다
                .contains("WHERE u.created_at < p.week_to_utc")
                .contains("(u.created_at >= p.week_from_utc) AS signed_up_in_week")
                .contains("COALESCE(u.provider = 'test', FALSE) AS is_test")
                .contains("(u.withdrawn_at IS NOT NULL OR u.status = 'WITHDRAWN') AS is_withdrawn");
        assertThat(GuildSourceReader.GUILD_WEEKLY_GUILDS)
                .contains(weekTo)
                .contains("WHERE g.is_active = TRUE")
                .contains("AND g.created_at < p.week_to_utc")
                .contains("ORDER BY g.id");
        assertThat(GuildSourceReader.GUILD_WEEKLY_MEMBERSHIPS)
                .contains(weekFrom, weekTo)
                // 기준일 끝에 길드원 = 그 전에 들었고, 지금 ACTIVE 이거나 그 뒤에 떠났다
                .contains("COALESCE(gm.joined_at, gm.created_at) < p.week_to_utc")
                .contains("(gm.status = 'ACTIVE' OR gm.left_at >= p.week_to_utc), FALSE)")
                .contains("COALESCE(gm.joined_at, gm.created_at) >= p.week_from_utc")
                // 첫 길드는 다시 가입해도 바뀌지 않는 created_at 으로, 만든 사람은 길드 생성 뒤 1분 안의 행
                .contains("to_char(gm.created_at, 'YYYY-MM-DD\"T\"HH24:MI:SS.US')")
                .contains("(gm.created_at <= g.created_at + INTERVAL '1 minute') AS is_founder");
        // 포인트·출석은 이미 날짜 칸이라 KST 날짜로 바로 견준다(양끝 포함)
        assertThat(GuildSourceReader.GUILD_WEEKLY_POINTS)
                .contains("d.week_start + 6 AS ref_date")
                .contains("dp.point_date >= p.week_start")
                .contains("dp.point_date <= p.ref_date");
        assertThat(GamificationSourceReader.GUILD_WEEKLY_ATTENDANCE)
                .contains("d.week_start + 6 AS ref_date")
                .contains("FILTER (WHERE a.attendance_date >= p.ref_date - 6) AS days_7d")
                .contains("a.attendance_date >= p.ref_date - 29")
                .contains("a.attendance_date <= p.ref_date");
    }

    @Test
    @DisplayName("미션 완료 — 일반·고정 두 갈래의 COMPLETED 를 완료 시각으로(KPI 와 같은 정의), 30일은 기준일-29 부터, 지운 미션도 센다")
    void completionDefinition() {
        String sql = MissionSourceReader.GUILD_WEEKLY_COMPLETIONS;
        assertThat(sql)
                .contains("UNION ALL")
                .contains("WHERE e.status = 'COMPLETED'")
                .contains("WHERE i.status = 'COMPLETED'")
                .contains("AND e.completed_at >= p.d30_from_utc")
                .contains("AND e.completed_at < p.week_to_utc")
                .contains("AND i.completed_at >= p.d30_from_utc")
                .contains("AND i.completed_at < p.week_to_utc")
                // 30일 = 기준일(월요일 + 6) - 29 = 월요일 - 23
                .contains(
                        "((d.week_start - 23)::timestamp AT TIME ZONE 'Asia/Seoul') AT TIME ZONE"
                                + " 'UTC'")
                .contains("FILTER (WHERE c.completed_at >= p.week_from_utc) AS week_completions")
                .contains("COALESCE(e.is_auto_completed, FALSE)")
                .contains("COALESCE(i.is_auto_completed, FALSE)")
                .contains("GROUP BY c.user_id, c.guild_id")
                .doesNotContain("is_deleted");
        // 길드 미션만 길드에 묶는다 — 두 갈래 모두
        assertThat(sql.split("CASE WHEN m\\.type = 'GUILD' THEN m\\.guild_id END", -1)).hasSize(3);
    }
}
