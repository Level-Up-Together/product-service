package io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source;

import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyGuild;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyMembership;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyPoints;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.UserEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * LUT-779: guild_db 읽기 전용 — 길드 가입 시각(첫날 상호작용). 다른 서비스 코드는 import 하지 않는다(LUT-601 원칙).
 *
 * <p>LUT-1000 길드 주간 성과: 활성 길드·길드 가입 행·그 주 활동 포인트를 읽는다. 세 쿼리는 운영 집계 스크립트(SQL 레포 {@code
 * guild_weekly_report/02~04_guild_db_*.sql})를 그대로 옮긴 것이다 — 바뀐 곳은 psql 변수 대신 바인딩 값({@code
 * :weekStart}, 기준 주의 월요일)뿐이다. 고칠 때는 그 파일과 함께 고칠 것(같은 DB·같은 주면 같은 숫자여야 한다). 뺄 계정(제외 목록·테스트 계정·탈퇴)은
 * SQL 이 아니라 합치는 쪽({@code GuildWeeklyCalculator})이 뺀다.
 */
public class GuildSourceReader {

    static final String FIND_JOINS =
            "SELECT user_id, joined_at AS at FROM guild_member"
                    + " WHERE user_id IN (:ids) AND joined_at >= :from AND joined_at < :to";

    /**
     * LUT-1000: 길드 주간 성과 2/6 — 활성 길드({@code is_active = TRUE}) 중 기준일 끝(KST)까지 만들어진 길드, 길드 번호 순. 해체된
     * 길드는 해체 시각이 없어 지난 주를 다시 조회해도 나오지 않는다.
     */
    static final String GUILD_WEEKLY_GUILDS =
            """
            WITH params AS (
                SELECT ((d.week_start + 7)::timestamp AT TIME ZONE 'Asia/Seoul') AT TIME ZONE 'UTC'
                           AS week_to_utc
                  FROM (SELECT CAST(:weekStart AS date) AS week_start) d
            )
            SELECT g.id AS guild_id,
                   g.name AS guild_name,
                   g.is_banned,
                   g.current_level,
                   g.total_point,
                   ((g.created_at AT TIME ZONE 'UTC') AT TIME ZONE 'Asia/Seoul')::date
                       AS created_date_kst
              FROM guild g
             CROSS JOIN params p
             WHERE g.is_active = TRUE
               AND g.created_at < p.week_to_utc
             ORDER BY g.id
            """;

    /**
     * LUT-1000: 길드 주간 성과 3/6 — {@code guild_member} 한 행당 한 줄(모든 길드·모든 상태). {@code guild_member} 는
     * (길드, 유저)당 한 행이고 다시 가입하면 {@code joined_at} 이 새 시각으로 바뀐다 — 그래서 다시 가입한 사람은 그 주의 새 길드원으로 세어진다.
     * {@code created_at} 은 바뀌지 않아 "첫 길드"는 이 값으로 찾는다.
     */
    static final String GUILD_WEEKLY_MEMBERSHIPS =
            """
            WITH params AS (
                SELECT (d.week_start::timestamp AT TIME ZONE 'Asia/Seoul') AT TIME ZONE 'UTC'
                           AS week_from_utc,
                       ((d.week_start + 7)::timestamp AT TIME ZONE 'Asia/Seoul') AT TIME ZONE 'UTC'
                           AS week_to_utc
                  FROM (SELECT CAST(:weekStart AS date) AS week_start) d
            )
            SELECT gm.guild_id,
                   gm.user_id,
                   gm.status,
                   COALESCE(COALESCE(gm.joined_at, gm.created_at) < p.week_to_utc
                            AND (gm.status = 'ACTIVE' OR gm.left_at >= p.week_to_utc), FALSE)
                       AS member_at_ref,
                   (COALESCE(gm.joined_at, gm.created_at) >= p.week_from_utc
                    AND COALESCE(gm.joined_at, gm.created_at) < p.week_to_utc) AS joined_in_week,
                   to_char(gm.created_at, 'YYYY-MM-DD"T"HH24:MI:SS.US') AS first_joined_at_utc,
                   (gm.created_at <= g.created_at + INTERVAL '1 minute') AS is_founder
              FROM guild_member gm
              JOIN guild g ON g.id = gm.guild_id
             CROSS JOIN params p
             ORDER BY gm.guild_id, gm.id
            """;

    /**
     * LUT-1000: 길드 주간 성과 4/6 — (길드, 유저)당 그 주(월~일)에 쌓인 활동 포인트 합. {@code point_date} 는 이미 KST 날짜다.
     * 완료한 길드 미션 수행을 취소하면 그날 포인트가 줄어든다(조회 시점 값).
     */
    static final String GUILD_WEEKLY_POINTS =
            """
            WITH params AS (
                SELECT d.week_start, d.week_start + 6 AS ref_date
                  FROM (SELECT CAST(:weekStart AS date) AS week_start) d
            )
            SELECT dp.guild_id,
                   dp.user_id,
                   SUM(dp.points) AS week_points
              FROM guild_member_daily_point dp
             CROSS JOIN params p
             WHERE dp.point_date >= p.week_start
               AND dp.point_date <= p.ref_date
             GROUP BY dp.guild_id, dp.user_id
             ORDER BY dp.guild_id, dp.user_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public GuildSourceReader(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<UserEvent> findJoins(
            Collection<String> userIds, LocalDateTime fromUtc, LocalDateTime toUtc) {
        return jdbc.query(
                FIND_JOINS,
                Map.of("ids", userIds, "from", fromUtc, "to", toUtc),
                (rs, i) ->
                        new UserEvent(
                                rs.getString("user_id"), rs.getObject("at", LocalDateTime.class)));
    }

    /** LUT-1000: 기준 주(월요일 {@code weekStart}, KST)의 끝까지 만들어진 활성 길드 — 길드 번호 순 */
    public List<GuildWeeklyGuild> findGuildWeeklyGuilds(LocalDate weekStart) {
        return jdbc.query(
                GUILD_WEEKLY_GUILDS,
                Map.of("weekStart", weekStart),
                (rs, i) ->
                        new GuildWeeklyGuild(
                                rs.getLong("guild_id"),
                                rs.getString("guild_name"),
                                rs.getBoolean("is_banned"),
                                rs.getInt("current_level"),
                                rs.getLong("total_point")));
    }

    /** LUT-1000: 길드 가입 행 전부 — 기준 주에 대한 판정 값(기준일 끝에 길드원인가·그 주에 들었는가)과 함께 */
    public List<GuildWeeklyMembership> findGuildWeeklyMemberships(LocalDate weekStart) {
        return jdbc.query(
                GUILD_WEEKLY_MEMBERSHIPS,
                Map.of("weekStart", weekStart),
                (rs, i) -> {
                    String firstJoinedAt = rs.getString("first_joined_at_utc");
                    return new GuildWeeklyMembership(
                            rs.getLong("guild_id"),
                            rs.getString("user_id"),
                            rs.getBoolean("member_at_ref"),
                            rs.getBoolean("joined_in_week"),
                            firstJoinedAt == null ? null : LocalDateTime.parse(firstJoinedAt),
                            rs.getBoolean("is_founder"));
                });
    }

    /** LUT-1000: 기준 주(월~일)에 쌓인 (길드, 유저)별 활동 포인트 합 */
    public List<GuildWeeklyPoints> findGuildWeeklyPoints(LocalDate weekStart) {
        return jdbc.query(
                GUILD_WEEKLY_POINTS,
                Map.of("weekStart", weekStart),
                (rs, i) ->
                        new GuildWeeklyPoints(
                                rs.getLong("guild_id"),
                                rs.getString("user_id"),
                                rs.getLong("week_points")));
    }
}
