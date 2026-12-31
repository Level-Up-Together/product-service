package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.statsservice.api.exception.StatsInvalidParamException;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("길드 주간 성과의 기준 주·비율 규칙 (LUT-1000)")
class GuildWeeklyPolicyTest {

    /** 2026-12-19 는 토요일 — 이 날이 든 주는 12-14(월) ~ 12-20(일) */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);
    private static final LocalDate SUNDAY = LocalDate.of(2026, 12, 13);

    @ParameterizedTest(name = "week={0} → {1} ~ {2}")
    @CsvSource({
        "2026-12-07, 2026-12-07, 2026-12-13", // 월요일 그대로
        "2026-12-10, 2026-12-07, 2026-12-13", // 주 가운데
        "2026-12-13, 2026-12-07, 2026-12-13", // 일요일은 그 주의 끝
        "2026-12-14, 2026-12-14, 2026-12-20", // 다음 날은 다음 주
        "2027-01-01, 2026-12-28, 2027-01-03" // 해를 넘는 주
    })
    @DisplayName("요청 날짜는 그 날짜가 든 주의 월요일로 맞춘다 — 기준일은 그 주 일요일")
    void snapsToMonday(LocalDate week, LocalDate expectedStart, LocalDate expectedRef) {
        GuildWeeklyPeriod period = GuildWeeklyPeriod.of(week, LocalDate.of(2027, 1, 10));

        assertThat(period.weekStart()).isEqualTo(expectedStart);
        assertThat(period.refDate()).isEqualTo(expectedRef);
    }

    @Test
    @DisplayName("날짜가 없으면 지난주 — 오늘이 든 주의 바로 앞 주(오늘이 월요일·일요일이어도)")
    void defaultsToLastFinishedWeek() {
        assertThat(GuildWeeklyPeriod.of(null, TODAY).weekStart()).isEqualTo(MONDAY);
        // 오늘이 월요일(12-14) → 지난주는 12-07 주
        assertThat(GuildWeeklyPeriod.of(null, LocalDate.of(2026, 12, 14)).weekStart())
                .isEqualTo(MONDAY);
        // 오늘이 일요일(12-20) → 오늘이 든 주(12-14 ~ 12-20)의 앞 주
        assertThat(GuildWeeklyPeriod.of(null, LocalDate.of(2026, 12, 20)).weekStart())
                .isEqualTo(MONDAY);
        GuildWeeklyPeriod period = GuildWeeklyPeriod.of(null, TODAY);
        assertThat(period.refDate()).isEqualTo(SUNDAY);
        assertThat(period.weekComplete()).isTrue();
    }

    @Test
    @DisplayName("아직 시작하지 않은 주는 400 100101 — 월요일이 오늘 뒤인 주")
    void futureWeekIsRejected() {
        // 12-21(월)이 든 주는 오늘(12-19) 뒤에 시작한다
        assertThatThrownBy(() -> GuildWeeklyPeriod.of(LocalDate.of(2026, 12, 21), TODAY))
                .isInstanceOf(StatsInvalidParamException.class)
                .hasFieldOrPropertyWithValue("name", "week");
        assertThatThrownBy(() -> GuildWeeklyPeriod.of(LocalDate.of(2026, 12, 27), TODAY))
                .isInstanceOf(StatsInvalidParamException.class);
        // 오늘이 든 주(끝나지 않은 주)는 받는다 — 날짜가 오늘 뒤(12-20 일)여도 그 주의 월요일(12-14)이 오늘 이전이다
        assertThat(GuildWeeklyPeriod.of(LocalDate.of(2026, 12, 20), TODAY))
                .extracting(GuildWeeklyPeriod::weekStart, GuildWeeklyPeriod::weekComplete)
                .containsExactly(LocalDate.of(2026, 12, 14), false);
        // 오늘이 월요일이면 오늘 시작한 주는 받는다(월요일 == 오늘)
        assertThat(GuildWeeklyPeriod.of(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 14)))
                .extracting(GuildWeeklyPeriod::weekStart, GuildWeeklyPeriod::weekComplete)
                .containsExactly(LocalDate.of(2026, 12, 14), false);
    }

    @ParameterizedTest(name = "오늘={0} → 끝난 주={1}, 데려온 가입 굳음={2}")
    @CsvSource({
        "2026-12-13, false, false", // 기준일 당일 — 아직 끝나지 않았다
        "2026-12-14, true,  false", // 기준일 다음 날부터 끝난 주
        "2026-12-20, true,  false", // 기준일 + 7일 — 그 주 마지막 가입자의 7일이 아직 안 지났다
        "2026-12-21, true,  true" // 기준일 + 8일부터 굳는다
    })
    @DisplayName("끝난 주 = 오늘 > 기준일, 데려온 가입이 굳는 날 = 기준일 + 8일")
    void completionFlags(LocalDate today, boolean weekComplete, boolean attributionFinal) {
        GuildWeeklyPeriod period = GuildWeeklyPeriod.of(MONDAY, today);

        assertThat(period.weekComplete()).isEqualTo(weekComplete);
        assertThat(period.attributionFinal()).isEqualTo(attributionFinal);
        assertThat(period.attributionFinalDate()).isEqualTo(LocalDate.of(2026, 12, 21));
    }

    @ParameterizedTest(name = "{0} ÷ {1} = {2}")
    @CsvSource({
        "0, 5, 0.0",
        "5, 5, 1.0",
        "1, 3, 0.3333",
        "2, 3, 0.6667",
        "1, 7, 0.1429",
        "17, 22, 0.7727",
        "7, 8, 0.875",
        "1, 16, 0.0625",
        // 넷째 자리 뒤가 정확히 5 인 값 — 스크립트("%.4f")는 짝수 쪽으로 보낸다(올림이면 0.0313·0.1563)
        "1, 32, 0.0312",
        "3, 32, 0.0938",
        "5, 32, 0.1562",
        // 분수로는 가운데지만 double 로는 가운데가 아닌 값 — 스크립트와 같이 double 값을 따른다
        "1, 160, 0.0063",
        "3, 160, 0.0187",
        "9, 160, 0.0563"
    })
    @DisplayName("비율 — 소수 넷째 자리, 운영 집계 스크립트의 \"%.4f\" % (part / whole) 과 같은 숫자")
    void rateMatchesScriptFormatting(long part, long whole, double expected) {
        assertThat(GuildWeeklyRates.rate(part, whole)).isEqualTo(expected);
    }

    @Test
    @DisplayName("비율 — 분모가 0 이면 null(스크립트의 빈 칸)")
    void rateIsNullWithoutDenominator() {
        assertThat(GuildWeeklyRates.rate(0, 0)).isNull();
        assertThat(GuildWeeklyRates.rate(3, 0)).isNull();
    }
}
