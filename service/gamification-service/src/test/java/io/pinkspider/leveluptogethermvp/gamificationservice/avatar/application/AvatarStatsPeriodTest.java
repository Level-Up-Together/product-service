package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.KpiDates;
import io.pinkspider.leveluptogethermvp.statsservice.missionstats.domain.policy.MissionStatsPeriod;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AvatarStatsPeriod — 아바타 통계의 기간(한국 시간 날짜 → UTC 구간)")
class AvatarStatsPeriodTest {

    private static final LocalDate DEC_1 = LocalDate.of(2026, 12, 1);

    private static AvatarException rejected(AvatarError error, ThrowingCallable call) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            assertThat(e.getStatus().value()).isEqualTo(400);
                            caught[0] = e;
                        });
        return caught[0];
    }

    @Test
    @DisplayName("한국 시간 하루는 UTC 로 전날 15:00 부터 그날 15:00 전까지다")
    void kstDayIsUtcRange() {
        assertThat(AvatarStatsPeriod.utcStartOf(DEC_1))
                .isEqualTo(LocalDateTime.of(2026, 11, 30, 15, 0));
        assertThat(AvatarStatsPeriod.utcEndOf(DEC_1))
                .isEqualTo(LocalDateTime.of(2026, 12, 1, 15, 0));
    }

    @Test
    @DisplayName("한국 시간 자정 앞뒤 1초 — 23:59:59 는 전날, 00:00:00 은 그날이다")
    void midnightBoundary() {
        LocalDateTime midnightUtc = LocalDateTime.of(2026, 11, 30, 15, 0);

        assertThat(AvatarStatsPeriod.kstDateOf(midnightUtc.minusSeconds(1)))
                .isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(AvatarStatsPeriod.kstDateOf(midnightUtc)).isEqualTo(DEC_1);
        assertThat(AvatarStatsPeriod.kstDateOf(midnightUtc.plusSeconds(1))).isEqualTo(DEC_1);
        // 그날의 마지막 1초와 다음 날의 첫 순간
        LocalDateTime nextMidnightUtc = LocalDateTime.of(2026, 12, 1, 15, 0);
        assertThat(AvatarStatsPeriod.kstDateOf(nextMidnightUtc.minusSeconds(1))).isEqualTo(DEC_1);
        assertThat(AvatarStatsPeriod.kstDateOf(nextMidnightUtc))
                .isEqualTo(LocalDate.of(2026, 12, 2));
    }

    @Test
    @DisplayName("KPI 의 날짜 경계(KpiDates)와 같은 규칙이다 — 한쪽을 바꾸면 이 테스트가 깨진다")
    void sameBoundaryAsKpiDates() {
        assertThat(AvatarStatsPeriod.KST).isEqualTo(KpiDates.KST);
        for (LocalDate date :
                new LocalDate[] {
                    LocalDate.of(2026, 1, 1),
                    LocalDate.of(2026, 3, 29),
                    LocalDate.of(2026, 12, 31),
                    LocalDate.of(2027, 1, 1),
                    LocalDate.of(2028, 2, 29)
                }) {
            assertThat(AvatarStatsPeriod.utcStartOf(date)).isEqualTo(KpiDates.utcStart(date));
            assertThat(AvatarStatsPeriod.utcEndOf(date)).isEqualTo(KpiDates.utcEnd(date));
        }
        // 최대 일수도 KPI 화면의 조회(미션 통계)와 같다
        assertThat(AvatarStatsPeriod.MAX_DAYS).isEqualTo(MissionStatsPeriod.MAX_DAYS);
    }

    @Test
    @DisplayName("기간 — 양끝을 포함한다: 구간의 끝은 끝 날짜 다음 날의 시작(미포함)")
    void optionalRange() {
        AvatarStatsPeriod period = AvatarStatsPeriod.optional(DEC_1, LocalDate.of(2026, 12, 3));

        assertThat(period.isAll()).isFalse();
        assertThat(period.from()).isEqualTo(DEC_1);
        assertThat(period.to()).isEqualTo(LocalDate.of(2026, 12, 3));
        assertThat(period.utcStart()).isEqualTo(LocalDateTime.of(2026, 11, 30, 15, 0));
        assertThat(period.utcEnd()).isEqualTo(LocalDateTime.of(2026, 12, 3, 15, 0));
        assertThat(period.dates())
                .containsExactly(DEC_1, LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 3));
        // 하루짜리 기간
        assertThat(AvatarStatsPeriod.optional(DEC_1, DEC_1).dates()).containsExactly(DEC_1);
    }

    @Test
    @DisplayName("기간 — 뒤바뀌었으면 바꿔 받는다")
    void swapped() {
        AvatarStatsPeriod period = AvatarStatsPeriod.optional(LocalDate.of(2026, 12, 3), DEC_1);

        assertThat(period.from()).isEqualTo(DEC_1);
        assertThat(period.to()).isEqualTo(LocalDate.of(2026, 12, 3));
        assertThat(AvatarStatsPeriod.required(LocalDate.of(2026, 12, 3), DEC_1).from())
                .isEqualTo(DEC_1);
    }

    @Test
    @DisplayName("기간 — 둘 다 비우면 전체 기간(날짜 없음, 넓은 구간)")
    void all() {
        AvatarStatsPeriod period = AvatarStatsPeriod.optional(null, null);

        assertThat(period).isSameAs(AvatarStatsPeriod.all());
        assertThat(period.isAll()).isTrue();
        assertThat(period.from()).isNull();
        assertThat(period.to()).isNull();
        assertThat(period.utcStart()).isEqualTo(AvatarStatsPeriod.ALL_START);
        assertThat(period.utcEnd()).isEqualTo(AvatarStatsPeriod.ALL_END);
        assertThat(period.dates()).isEmpty();
    }

    @Test
    @DisplayName("기간 — 한쪽만 주면 400 121180, value.field 에 빠진 쪽")
    void oneSideOnly() {
        assertThat(
                        rejected(
                                        AvatarError.STATS_PERIOD_INCOMPLETE,
                                        () -> AvatarStatsPeriod.optional(DEC_1, null))
                                .getDetail())
                .isEqualTo(Map.of("field", "to"));
        AvatarException e =
                rejected(
                        AvatarError.STATS_PERIOD_INCOMPLETE,
                        () -> AvatarStatsPeriod.optional(null, DEC_1));
        assertThat(e.getDetail()).isEqualTo(Map.of("field", "from"));
        assertThat(e.getMessageArgs()).containsExactly("from");
        // 기간이 꼭 있어야 하는 조회도 같다 — 어느 쪽이 빠졌든
        rejected(
                AvatarError.STATS_PERIOD_INCOMPLETE, () -> AvatarStatsPeriod.required(DEC_1, null));
        assertThat(
                        rejected(
                                        AvatarError.STATS_PERIOD_INCOMPLETE,
                                        () -> AvatarStatsPeriod.required(null, DEC_1))
                                .getDetail())
                .isEqualTo(Map.of("field", "from"));
    }

    @Test
    @DisplayName("요약 — 기간이 없으면 400 121181")
    void requiredWithoutPeriod() {
        assertThat(
                        rejected(
                                        AvatarError.STATS_PERIOD_REQUIRED,
                                        () -> AvatarStatsPeriod.required(null, null))
                                .getDetail())
                .isEqualTo(Map.of("field", "from"));
    }

    @Test
    @DisplayName("요약 — 400일까지는 되고 401일이면 400 121182 (value.max_days · days)")
    void requiredMaxDays() {
        // 양끝 포함 400일
        assertThat(AvatarStatsPeriod.required(DEC_1, DEC_1.plusDays(399)).dates()).hasSize(400);

        AvatarException e =
                rejected(
                        AvatarError.STATS_PERIOD_TOO_LONG,
                        () -> AvatarStatsPeriod.required(DEC_1, DEC_1.plusDays(400)));
        assertThat(e.getDetail()).isEqualTo(Map.of("max_days", 400, "days", 401L));
        // 문구 인자는 글자로 넘긴다
        assertThat(e.getMessageArgs()).containsExactly("400");
        // 뒤바뀐 기간도 바꾼 뒤에 센다
        rejected(
                AvatarError.STATS_PERIOD_TOO_LONG,
                () -> AvatarStatsPeriod.required(DEC_1.plusDays(400), DEC_1));
        // 기간이 없어도 되는 조회에는 상한이 없다
        assertThat(AvatarStatsPeriod.optional(DEC_1, DEC_1.plusDays(1000)).dates()).hasSize(1001);
    }
}
