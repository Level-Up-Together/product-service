package io.pinkspider.leveluptogethermvp.statsservice.kpi.infrastructure.source;

import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.ExcludedUsers;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.AttendanceDay;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyAttendance;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.RevenueAggregate;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.SubscriptionDailyCounts;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * LUT-601: gamification_db 읽기 전용 집계 — 출석(attendance_record),
 * 구독(user_subscription·subscription_payment_history), 다이아 결제(diamond_bundle_purchase).
 *
 * <p>매출은 <b>금액 출처가 있는 행만</b> 합산한다(`price_source IS NOT NULL`, LUT-600). 금액 미상(Android 테스터 등)은 제외.
 * 환불은 음수.
 *
 * <p>LUT-666: 스토어 테스트 결제(`test_purchase = TRUE` — iOS Sandbox·TestFlight, Google 라이선스 테스터)는 구독
 * 건수·활성 구독·매출·결제 유저 <b>모든</b> 지표에서 제외한다. 운영에 기록된 결제가 전부 테스터 결제였던 사고(2026-10-29)의 재발 방지.
 *
 * <p>LUT-678: 제외 유저({@link ExcludedUsers}, config 목록)는 일별 집계 SQL 전부({@code user_id NOT IN
 * (:excluded)}) 에서 뺀다 — 출석·구독 건수·활성 구독·만료·매출·결제 유저. 코호트 매출 쿼리({@code COHORT_*})는 모수({@code user_id
 * IN (:ids)}) 가 이미 걸러져 들어오므로 따로 안 건다. 새 일별 쿼리를 추가하면 {@code EXCLUDE_USERS} 를 붙이고 {@code
 * GamificationSourceReaderTest} 목록에 넣을 것.
 */
public class GamificationSourceReader {

    /** LUT-678: 제외 유저(팀원·운영자·QA) — 빈 목록이면 센티널이 바인딩된다 */
    static final String EXCLUDE_USERS = " AND user_id NOT IN (:excluded)";

    static final String COUNT_ATTENDANCE_USERS =
            "SELECT COUNT(DISTINCT user_id) FROM attendance_record WHERE attendance_date = :date"
                    + EXCLUDE_USERS;
    static final String FIND_ATTENDANCE =
            "SELECT user_id, attendance_date FROM attendance_record"
                    + " WHERE attendance_date >= :from AND attendance_date <= :to"
                    + EXCLUDE_USERS;

    static final String COUNT_PAYMENT_EVENTS =
            "SELECT event_type, trial, COUNT(*) AS cnt FROM subscription_payment_history WHERE"
                    + " occurred_at >= :from AND occurred_at < :to AND test_purchase = FALSE"
                    + EXCLUDE_USERS
                    + " GROUP BY event_type, trial";
    static final String COUNT_TRIAL_CONVERSIONS =
            "SELECT COUNT(*) FROM subscription_payment_history r WHERE r.event_type = 'RENEWAL' AND"
                + " r.trial = FALSE AND r.test_purchase = FALSE AND r.occurred_at >= :from AND"
                + " r.occurred_at < :to AND EXISTS (SELECT 1 FROM subscription_payment_history p  "
                + " WHERE p.user_id = r.user_id AND p.event_type = 'PURCHASE' AND p.trial = TRUE"
                + " AND p.test_purchase = FALSE AND p.occurred_at < r.occurred_at) AND NOT EXISTS"
                + " (SELECT 1 FROM subscription_payment_history x   WHERE x.user_id = r.user_id AND"
                + " x.event_type = 'RENEWAL' AND x.trial = FALSE   AND x.test_purchase = FALSE AND"
                + " x.occurred_at < r.occurred_at) AND r.user_id NOT IN (:excluded)";
    static final String COUNT_ACTIVE_SUBSCRIPTIONS =
            "SELECT COUNT(*) FROM user_subscription WHERE test_purchase = FALSE AND (expires_at >"
                    + " :asOf OR (grace_period_expires_at IS NOT NULL AND grace_period_expires_at >"
                    + " :asOf))"
                    + EXCLUDE_USERS;
    static final String COUNT_EXPIRED_NOT_RENEWED =
            "SELECT COUNT(*) FROM user_subscription WHERE expires_at >= :from AND expires_at < :to"
                    + " AND (grace_period_expires_at IS NULL OR grace_period_expires_at < :to)"
                    + " AND test_purchase = FALSE"
                    + EXCLUDE_USERS;

    static final String REVENUE_FILTER =
            " AND price_amount IS NOT NULL AND price_currency IS NOT NULL AND price_source IS NOT"
                    + " NULL AND test_purchase = FALSE";
    static final String SUBSCRIPTION_REVENUE_BY_CURRENCY =
            "SELECT price_currency AS currency, SUM(CASE WHEN event_type = 'REFUND' THEN"
                + " -price_amount ELSE price_amount END) AS amount FROM"
                + " subscription_payment_history WHERE occurred_at >= :from AND occurred_at < :to"
                    + REVENUE_FILTER
                    + EXCLUDE_USERS
                    + " GROUP BY price_currency";
    static final String SUBSCRIPTION_PAYING_USERS =
            "SELECT DISTINCT user_id FROM subscription_payment_history"
                    + " WHERE occurred_at >= :from AND occurred_at < :to AND event_type <> 'REFUND'"
                    + " AND price_amount > 0"
                    + REVENUE_FILTER
                    + EXCLUDE_USERS;
    static final String DIAMOND_REVENUE_BY_CURRENCY =
            "SELECT price_currency AS currency, SUM(price_amount) AS amount FROM"
                    + " diamond_bundle_purchase WHERE created_at >= :from AND created_at < :to AND"
                    + " status = 'PAID' AND price_amount IS NOT NULL AND price_currency IS NOT NULL"
                    + " AND test_purchase = FALSE"
                    + EXCLUDE_USERS
                    + " GROUP BY price_currency";
    static final String DIAMOND_PAYING_USERS =
            "SELECT DISTINCT user_id FROM diamond_bundle_purchase WHERE created_at >= :from AND"
                + " created_at < :to AND status = 'PAID' AND price_amount > 0 AND price_currency IS"
                + " NOT NULL AND test_purchase = FALSE"
                    + EXCLUDE_USERS;

    static final String COHORT_SUBSCRIPTION_KRW =
            "SELECT COALESCE(SUM(CASE WHEN event_type = 'REFUND' THEN -price_amount ELSE"
                + " price_amount END), 0) FROM subscription_payment_history WHERE user_id IN (:ids)"
                + " AND occurred_at < :cutoff AND price_currency = 'KRW'"
                    + REVENUE_FILTER;
    static final String COHORT_SUBSCRIPTION_PAYING =
            "SELECT DISTINCT user_id FROM subscription_payment_history WHERE user_id IN (:ids)"
                    + " AND occurred_at < :cutoff AND event_type <> 'REFUND' AND price_amount > 0"
                    + REVENUE_FILTER;
    static final String COHORT_DIAMOND_KRW =
            "SELECT COALESCE(SUM(price_amount), 0) FROM diamond_bundle_purchase WHERE user_id IN"
                + " (:ids) AND created_at < :cutoff AND status = 'PAID' AND price_currency = 'KRW'"
                + " AND price_amount IS NOT NULL AND test_purchase = FALSE";
    static final String COHORT_DIAMOND_PAYING =
            "SELECT DISTINCT user_id FROM diamond_bundle_purchase WHERE user_id IN (:ids)"
                    + " AND created_at < :cutoff AND status = 'PAID' AND price_amount > 0"
                    + " AND price_currency IS NOT NULL AND test_purchase = FALSE";

    /** LUT-790: 미션 통계 유저 목록의 레벨 — 이미 거른 ID 목록을 푸는 조회라 제외 조건을 걸지 않는다 */
    static final String FIND_LEVELS =
            "SELECT user_id, current_level FROM user_experience WHERE user_id IN (:ids)";

    /**
     * LUT-1000: 길드 주간 성과 6/6 — 기준일까지 30일 안에 출석한 유저 한 명당 한 줄(7일·30일 출석 날 수). 운영 집계 스크립트(SQL 레포
     * {@code guild_weekly_report/06_gamification_db_attendance.sql})를 그대로 옮겼다 — 바뀐 곳은 psql 변수 대신
     * 바인딩 값({@code :weekStart}, 기준 주의 월요일)뿐이다. 고칠 때는 그 파일과 함께 고칠 것(같은 DB·같은 주면 같은 숫자여야 한다).
     *
     * <p>{@code attendance_date} 는 유저 시간대의 날짜이고 KPI 출석 지표처럼 그대로 KST 날짜와 비교한다. <b>제외 유저를 SQL 에서 빼지
     * 않는다</b>({@link #EXCLUDE_USERS} 없음) — 출석은 이미 뺄 계정을 뺀 길드원과 겹치는지만 보므로 합치는 쪽({@code
     * GuildWeeklyCalculator})에서 빠진다.
     */
    static final String GUILD_WEEKLY_ATTENDANCE =
            """
            WITH params AS (
                SELECT d.week_start + 6 AS ref_date
                  FROM (SELECT CAST(:weekStart AS date) AS week_start) d
            )
            SELECT a.user_id,
                   COUNT(*) FILTER (WHERE a.attendance_date >= p.ref_date - 6) AS days_7d,
                   COUNT(*) AS days_30d
              FROM attendance_record a
             CROSS JOIN params p
             WHERE a.attendance_date >= p.ref_date - 29
               AND a.attendance_date <= p.ref_date
             GROUP BY a.user_id
             ORDER BY a.user_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public GamificationSourceReader(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int countAttendanceUsers(LocalDate date, ExcludedUsers excluded) {
        return count(
                COUNT_ATTENDANCE_USERS, Map.of("date", date, "excluded", excluded.sqlValues()));
    }

    public List<AttendanceDay> findAttendance(
            LocalDate from, LocalDate to, ExcludedUsers excluded) {
        return jdbc.query(
                FIND_ATTENDANCE,
                Map.of("from", from, "to", to, "excluded", excluded.sqlValues()),
                (rs, i) ->
                        new AttendanceDay(
                                rs.getString("user_id"),
                                rs.getDate("attendance_date").toLocalDate()));
    }

    /**
     * @param fromUtc 그날 시작, @param toUtc 그날 끝(exclusive) — 끝 시각이 "그날 기준 활성 구독" 판정 시점(asOf)
     */
    public SubscriptionDailyCounts countSubscriptionEvents(
            LocalDateTime fromUtc, LocalDateTime toUtc, ExcludedUsers excluded) {
        Map<String, Object> range =
                Map.of("from", fromUtc, "to", toUtc, "excluded", excluded.sqlValues());
        int purchases = 0;
        int trialStarts = 0;
        int refunds = 0;
        for (Map<String, Object> row : jdbc.queryForList(COUNT_PAYMENT_EVENTS, range)) {
            String eventType = String.valueOf(row.get("event_type"));
            boolean trial = Boolean.TRUE.equals(row.get("trial"));
            int cnt = ((Number) row.get("cnt")).intValue();
            if ("PURCHASE".equals(eventType)) {
                purchases += cnt;
                if (trial) {
                    trialStarts += cnt;
                }
            } else if ("REFUND".equals(eventType)) {
                refunds += cnt;
            }
        }
        int conversions = count(COUNT_TRIAL_CONVERSIONS, range);
        int active =
                count(
                        COUNT_ACTIVE_SUBSCRIPTIONS,
                        Map.of("asOf", toUtc, "excluded", excluded.sqlValues()));
        int expired = count(COUNT_EXPIRED_NOT_RENEWED, range);
        return new SubscriptionDailyCounts(
                purchases, trialStarts, conversions, refunds, active, expired);
    }

    /** 구독 + 다이아 묶음 매출 (통화별 합, 결제 유저 집합) */
    public RevenueAggregate aggregateRevenue(
            LocalDateTime fromUtc, LocalDateTime toUtc, ExcludedUsers excluded) {
        Map<String, Object> range =
                Map.of("from", fromUtc, "to", toUtc, "excluded", excluded.sqlValues());
        RevenueAggregate subscription =
                new RevenueAggregate(
                        amountsByCurrency(SUBSCRIPTION_REVENUE_BY_CURRENCY, range),
                        new HashSet<>(
                                jdbc.queryForList(SUBSCRIPTION_PAYING_USERS, range, String.class)));
        RevenueAggregate diamond =
                new RevenueAggregate(
                        amountsByCurrency(DIAMOND_REVENUE_BY_CURRENCY, range),
                        new HashSet<>(
                                jdbc.queryForList(DIAMOND_PAYING_USERS, range, String.class)));
        return subscription.merge(diamond);
    }

    /** 코호트(유저 집합)의 cutoff 이전 누적 KRW 매출 — byCurrency 에는 KRW 하나만 담긴다 */
    public RevenueAggregate aggregateCohortRevenueKrw(
            Collection<String> userIds, LocalDateTime cutoffUtc) {
        if (userIds == null || userIds.isEmpty()) {
            return RevenueAggregate.empty();
        }
        MapSqlParameterSource params =
                new MapSqlParameterSource().addValue("ids", userIds).addValue("cutoff", cutoffUtc);
        BigDecimal subscription = sum(COHORT_SUBSCRIPTION_KRW, params);
        BigDecimal diamond = sum(COHORT_DIAMOND_KRW, params);
        Set<String> paying =
                new HashSet<>(jdbc.queryForList(COHORT_SUBSCRIPTION_PAYING, params, String.class));
        paying.addAll(jdbc.queryForList(COHORT_DIAMOND_PAYING, params, String.class));
        Map<String, BigDecimal> byCurrency = new HashMap<>();
        byCurrency.put("KRW", subscription.add(diamond));
        return new RevenueAggregate(byCurrency, paying);
    }

    /** LUT-790: 유저 ID → 현재 레벨. 경험치 행이 없는 유저는 결과에 없다 */
    public Map<String, Integer> findLevels(Collection<String> userIds) {
        Map<String, Integer> levels = new HashMap<>();
        if (userIds.isEmpty()) {
            return levels;
        }
        jdbc.query(
                FIND_LEVELS,
                Map.of("ids", userIds),
                rs -> {
                    int level = rs.getInt("current_level");
                    if (!rs.wasNull()) {
                        levels.put(rs.getString("user_id"), level);
                    }
                });
        return levels;
    }

    /** LUT-1000: 기준 주(월요일 {@code weekStart}, KST)의 일요일까지 30일 안에 출석한 유저별 7일·30일 출석 날 수 */
    public List<GuildWeeklyAttendance> findGuildWeeklyAttendance(LocalDate weekStart) {
        return jdbc.query(
                GUILD_WEEKLY_ATTENDANCE,
                Map.of("weekStart", weekStart),
                (rs, i) ->
                        new GuildWeeklyAttendance(
                                rs.getString("user_id"),
                                rs.getInt("days_7d"),
                                rs.getInt("days_30d")));
    }

    private Map<String, BigDecimal> amountsByCurrency(String sql, Map<String, Object> params) {
        Map<String, BigDecimal> result = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(sql, params)) {
            Object amount = row.get("amount");
            if (row.get("currency") != null && amount != null) {
                result.merge(
                        String.valueOf(row.get("currency")),
                        new BigDecimal(amount.toString()),
                        BigDecimal::add);
            }
        }
        return result;
    }

    private int count(String sql, Map<String, ?> params) {
        Integer n = jdbc.queryForObject(sql, params, Integer.class);
        return n == null ? 0 : n;
    }

    private BigDecimal sum(String sql, MapSqlParameterSource params) {
        BigDecimal v = jdbc.queryForObject(sql, params, BigDecimal.class);
        return v == null ? BigDecimal.ZERO : v;
    }
}
