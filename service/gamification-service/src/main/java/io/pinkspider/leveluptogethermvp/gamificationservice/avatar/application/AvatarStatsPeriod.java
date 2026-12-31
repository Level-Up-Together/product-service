package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 아바타 통계·구매 이력의 기간 — 날짜 경계는 <b>한국 시간(KST)</b>이고, 표의 시각은 UTC 로 저장돼 있어 KST 날짜를 UTC 구간으로 바꿔 조회한다. 예)
 * 2026-12-01(KST) = [2026-11-30T15:00, 2026-12-01T15:00) UTC.
 *
 * <p><b>KPI 의 {@code KpiDates}(statsservice)와 같은 규칙이다</b> — 다른 서비스의 클래스를 가져다 쓰지 않으려고 같은 계산을 여기에 뒀다.
 * 두 곳의 결과가 같은지는 {@code AvatarStatsPeriodTest} 가 견준다. 한쪽 규칙을 바꾸면 다른 쪽도 함께 바꾼다.
 *
 * @param from 시작 날짜(KST, 포함) — 전체 기간이면 null
 * @param to 끝 날짜(KST, 포함) — 전체 기간이면 null
 * @param utcStart 조회 구간의 시작(UTC, 포함)
 * @param utcEnd 조회 구간의 끝(UTC, 미포함)
 */
public record AvatarStatsPeriod(
        LocalDate from, LocalDate to, LocalDateTime utcStart, LocalDateTime utcEnd) {

    public static final ZoneId KST = ZoneId.of("Asia/Seoul");

    /** 날짜별 줄을 내는 조회(요약)의 최대 일수 — KPI 화면의 조회들과 같다 */
    public static final int MAX_DAYS = 400;

    /** 전체 기간일 때 쓰는 넓은 구간 — 쿼리에 "기간이 없으면" 분기를 두지 않는다 */
    static final LocalDateTime ALL_START = LocalDateTime.of(2000, 1, 1, 0, 0);

    static final LocalDateTime ALL_END = LocalDateTime.of(9999, 1, 1, 0, 0);

    private static final AvatarStatsPeriod ALL =
            new AvatarStatsPeriod(null, null, ALL_START, ALL_END);

    /** KST 날짜의 시작 순간(UTC) */
    public static LocalDateTime utcStartOf(LocalDate kstDate) {
        return kstDate.atStartOfDay(KST).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    /** KST 날짜의 끝(다음 날의 시작, 미포함) */
    public static LocalDateTime utcEndOf(LocalDate kstDate) {
        return utcStartOf(kstDate.plusDays(1));
    }

    /** UTC 로 저장된 시각이 든 KST 날짜 */
    public static LocalDate kstDateOf(LocalDateTime utc) {
        return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(KST).toLocalDate();
    }

    /** 전체 기간 */
    public static AvatarStatsPeriod all() {
        return ALL;
    }

    /** 기간이 없어도 되는 조회(아이템별 통계·구매 이력) — 둘 다 비우면 전체 기간, 하나만 주면 400 {@code 121180}, 뒤바뀌었으면 바꿔 받는다. */
    public static AvatarStatsPeriod optional(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return ALL;
        }
        if (from == null || to == null) {
            String missing = from == null ? "from" : "to";
            throw AvatarException.of(
                    AvatarError.STATS_PERIOD_INCOMPLETE, new Object[] {missing}, "field", missing);
        }
        LocalDate start = from.isAfter(to) ? to : from;
        LocalDate end = from.isAfter(to) ? from : to;
        return new AvatarStatsPeriod(start, end, utcStartOf(start), utcEndOf(end));
    }

    /**
     * 기간이 꼭 있어야 하는 조회(요약 — 날짜별 줄을 낸다) — 없으면 400 {@code 121181}, 하나만 주면 400 {@code 121180}, {@value
     * #MAX_DAYS}일을 넘으면 400 {@code 121182}.
     */
    public static AvatarStatsPeriod required(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            throw AvatarException.of(
                    AvatarError.STATS_PERIOD_REQUIRED, new Object[] {"from"}, "field", "from");
        }
        AvatarStatsPeriod period = optional(from, to);
        long days = ChronoUnit.DAYS.between(period.from(), period.to()) + 1;
        if (days > MAX_DAYS) {
            throw AvatarException.of(
                    AvatarError.STATS_PERIOD_TOO_LONG,
                    new Object[] {String.valueOf(MAX_DAYS)},
                    "max_days",
                    MAX_DAYS,
                    "days",
                    days);
        }
        return period;
    }

    /** 전체 기간인가(날짜가 없다) */
    public boolean isAll() {
        return from == null;
    }

    /** 기간의 날짜 전부(오름차순) — 전체 기간이면 빈 목록 */
    public List<LocalDate> dates() {
        return isAll() ? List.of() : from.datesUntil(to.plusDays(1)).toList();
    }
}
