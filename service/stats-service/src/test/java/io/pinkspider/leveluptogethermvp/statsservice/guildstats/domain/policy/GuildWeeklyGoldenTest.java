package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.ExcludedAccounts;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * LUT-1000: 운영 집계 스크립트({@code merge_guild_weekly.py}, LUT-961)가 같은 원천으로 만든 CSV 와 모든 칸을 견준다.
 *
 * <p>견본은 {@code fixture/statsservice/guildweekly/} — 만드는 방법은 그 폴더의 README. 응답을 JSON 으로 바꾼 뒤 <b>CSV
 * 의 칸 이름과 같은 이름의 필드</b>를 찾아 글자로 견주므로, 필드 이름이 약속(스크립트 CSV 칸 이름)과 달라져도 실패한다.
 */
@DisplayName("길드 주간 성과 — 운영 집계 스크립트의 CSV 와 같은 숫자 (LUT-1000)")
class GuildWeeklyGoldenTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    /** 스크립트 CSV 에는 있고 길드·전체 묶음 밖(응답 맨 위)에 있는 칸 */
    private static final Set<String> TOP_LEVEL = Set.of("week_start", "ref_date");

    private static final ObjectMapper MAPPER =
            new ObjectMapper()
                    .registerModule(new JavaTimeModule())
                    .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final GuildWeeklyStatsResponse response =
            GuildWeeklyCalculator.calculate(
                    GuildWeeklyPeriod.of(GuildWeeklyFixture.WEEK_START, TODAY),
                    GuildWeeklyFixture.source(),
                    GuildWeeklyFixture.excludedIds());

    private final JsonNode json = MAPPER.valueToTree(response);

    @Test
    @DisplayName("길드별 표 — 스크립트 CSV 의 모든 줄·모든 칸과 같다(길드 번호 순)")
    void guildRowsMatchScript() {
        List<Map<String, String>> expected =
                GuildWeeklyFixture.csv("expected/guild_weekly_fixture_2026-12-07_guilds.csv");

        assertThat(json.get("guilds")).hasSize(expected.size());
        assertThat(expected).hasSize(7);
        for (int i = 0; i < expected.size(); i++) {
            JsonNode guild = json.get("guilds").get(i);
            // 응답의 길드 한 줄 = 스크립트 CSV 의 칸 + current_level (week_start·ref_date 는 응답 맨 위)
            assertThat(fieldNames(guild))
                    .containsExactlyInAnyOrderElementsOf(
                            plus(columns(expected.get(i)), "current_level"));
            assertSameCells(expected.get(i), guild, "길드 " + expected.get(i).get("guild_id"));
        }
    }

    @Test
    @DisplayName("전체 한 줄 — 스크립트 CSV 의 모든 칸과 같다")
    void totalRowMatchesScript() {
        List<Map<String, String>> expected =
                GuildWeeklyFixture.csv("expected/guild_weekly_fixture_2026-12-07_total.csv");

        assertThat(expected).hasSize(1);
        assertThat(fieldNames(json.get("total")))
                .containsExactlyInAnyOrderElementsOf(columns(expected.get(0)));
        assertSameCells(expected.get(0), json.get("total"), "전체");
    }

    @Test
    @DisplayName("뺀 계정 수 — 스크립트가 화면에 찍는 세 값(제외 목록 2 · 테스트 계정 3 · 탈퇴 4)과 같다")
    void excludedAccountsMatchScriptOutput() {
        // 스크립트는 이 값을 CSV 가 아니라 화면 첫 줄에 찍는다 — 견본 README 에 그 줄이 있다
        assertThat(response.excludedAccounts()).isEqualTo(new ExcludedAccounts(2, 3, 4));
        // 대상 유저 23명 = 기준일까지 가입한 32명 − 뺀 9명
        assertThat(response.total().eligibleUsers()).isEqualTo(23);
        assertThat(GuildWeeklyFixture.source().users()).hasSize(32);
    }

    @Test
    @DisplayName("견본이 경계를 모두 담고 있다 — 길드원 0명·정지 길드·두 길드에 든 사람·자동 종료")
    void fixtureCoversTheCases() {
        // 길드원 0명인 길드(4·8)는 비율이 null, 정지 길드(2)는 표에 남는다
        assertThat(json.get("guilds").get(3).get("members").asInt()).isZero();
        assertThat(json.get("guilds").get(3).get("active_members_rate").isNull()).isTrue();
        assertThat(json.get("guilds").get(1).get("banned").asBoolean()).isTrue();
        // 길드원이 아닌 사람이 완료한 길드 미션도 그 길드에 센다(길드 4: 길드원 0명, 완료 2건·자동 종료 1건)
        assertThat(json.get("guilds").get(3).get("guild_mission_completions").asInt()).isEqualTo(2);
        assertThat(json.get("guilds").get(3).get("guild_mission_auto_completions").asInt())
                .isEqualTo(1);
        // 두 길드에 든 사람은 전체에서 한 명 — 가입 22건, 길드원 18명
        assertThat(response.total().memberships()).isEqualTo(22);
        assertThat(response.total().guildMembers()).isEqualTo(18);
    }

    private void assertSameCells(Map<String, String> expected, JsonNode actual, String where) {
        expected.forEach(
                (column, text) -> {
                    JsonNode value =
                            TOP_LEVEL.contains(column) ? json.get(column) : actual.get(column);
                    assertThat(value).as("%s — 응답에 %s 가 없다", where, column).isNotNull();
                    assertThat(cell(column, value)).as("%s %s", where, column).isEqualTo(text);
                });
    }

    /** 응답 값을 스크립트 CSV 칸의 글자로 — 비율은 소수 넷째 자리, null 은 빈 칸, 정지 여부는 Y 또는 빈 칸 */
    private static String cell(String column, JsonNode value) {
        if (value.isNull()) {
            return "";
        }
        if (column.endsWith("_rate")) {
            return String.format(Locale.ROOT, "%.4f", value.doubleValue());
        }
        if (value.isBoolean()) {
            return value.booleanValue() ? "Y" : "";
        }
        return value.asText();
    }

    private static List<String> fieldNames(JsonNode node) {
        List<String> names = new ArrayList<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static List<String> columns(Map<String, String> row) {
        return row.keySet().stream().filter(column -> !TOP_LEVEL.contains(column)).toList();
    }

    private static List<String> plus(List<String> names, String extra) {
        List<String> all = new ArrayList<>(names);
        all.add(extra);
        return all;
    }
}
