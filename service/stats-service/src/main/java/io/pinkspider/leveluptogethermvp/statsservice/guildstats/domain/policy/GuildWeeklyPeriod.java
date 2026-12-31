package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.policy;

import io.pinkspider.leveluptogethermvp.statsservice.api.exception.StatsInvalidParamException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import org.springframework.lang.Nullable;

/**
 * LUT-1000: 길드 주간 성과의 기준 주 — KST 월요일({@code weekStart}) ~ 일요일({@code refDate}, 기준일).
 *
 * <p>요청의 날짜는 그 날짜가 든 주의 월요일로 맞춘다. 없으면 지난주(오늘(KST)이 든 주의 바로 앞 주). 아직 시작하지 않은 주는 400 {@code 100101} —
 * 운영 집계 스크립트와 같은 규칙이다.
 *
 * @param weekComplete 끝난 주인가 — 오늘(KST) > 기준일. 끝나지 않은 주는 값이 계속 바뀐다
 * @param attributionFinal 데려온 가입이 굳었는가 — 오늘(KST) > 기준일 + 7일(그 주 마지막 가입자의 "가입 뒤 7일"이 지났다)
 * @param attributionFinalDate 데려온 가입이 더 늘지 않는 첫 날 = 기준일 + 8일
 */
public record GuildWeeklyPeriod(
        LocalDate weekStart,
        LocalDate refDate,
        boolean weekComplete,
        boolean attributionFinal,
        LocalDate attributionFinalDate) {

    static final int DAYS_IN_WEEK = 7;

    /**
     * @param week 기준 주 안의 아무 날짜(KST), null 이면 지난주
     * @param today 오늘(KST)
     */
    public static GuildWeeklyPeriod of(@Nullable LocalDate week, LocalDate today) {
        LocalDate day = week == null ? today.minusDays(DAYS_IN_WEEK) : week;
        LocalDate weekStart = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        if (weekStart.isAfter(today)) {
            throw new StatsInvalidParamException("week", "오늘(KST)까지 시작한 주의 날짜");
        }
        LocalDate refDate = weekStart.plusDays(DAYS_IN_WEEK - 1);
        LocalDate finalDate = refDate.plusDays(GuildWeeklyCalculator.ATTRIBUTION_DAYS + 1);
        return new GuildWeeklyPeriod(
                weekStart, refDate, today.isAfter(refDate), !today.isBefore(finalDate), finalDate);
    }
}
