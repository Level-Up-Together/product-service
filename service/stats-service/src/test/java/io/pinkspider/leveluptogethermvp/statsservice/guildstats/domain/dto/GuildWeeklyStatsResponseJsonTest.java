package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.ExcludedAccounts;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.Guild;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.Total;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * LUT-1000: 응답 필드 이름은 admin-service·어드민 화면과 맞춘 약속이다 — 이름이 바뀌면 여기서 실패한다. 숫자가 든 이름({@code
 * attended_7d} 등)은 snake_case 변환이 밑줄을 넣지 않아 {@code @JsonProperty} 로 직접 준다.
 */
@DisplayName("길드 주간 성과 응답의 JSON 필드 이름 (LUT-1000)")
class GuildWeeklyStatsResponseJsonTest {

    private static final ObjectMapper MAPPER =
            new ObjectMapper()
                    .registerModule(new JavaTimeModule())
                    .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private static final GuildWeeklyStatsResponse RESPONSE =
            new GuildWeeklyStatsResponse(
                    LocalDate.of(2026, 12, 7),
                    LocalDate.of(2026, 12, 13),
                    true,
                    false,
                    LocalDate.of(2026, 12, 21),
                    new ExcludedAccounts(2, 3, 4),
                    new Total(
                            7, 5, 23, 18, 22, 0.7826, 8, 0.4444, 11, 8, 0.4444, 12, 0.6667, 7, 5,
                            0.7143, 15, 8, 5, 4, 11, 6, 5, 11, 5),
                    List.of(
                            new Guild(
                                    1,
                                    "새벽 러닝 크루",
                                    false,
                                    3,
                                    7,
                                    4,
                                    4,
                                    0.5714,
                                    3,
                                    0.4286,
                                    5,
                                    0.7143,
                                    5,
                                    4,
                                    0.8,
                                    11,
                                    420,
                                    3,
                                    2,
                                    1,
                                    5,
                                    2,
                                    2,
                                    1),
                            new Guild(
                                    4, "빈 길드", true, 1, 0, 0, 0, null, 0, null, 0, null, 0, 0, null,
                                    2, 12, 2, 2, 1, 2, 2, 1, 0)));

    private final JsonNode json = MAPPER.valueToTree(RESPONSE);

    @Test
    @DisplayName("맨 위 — 기준 주·끝난 주 여부·데려온 가입이 굳는 날·뺀 계정 수")
    void topLevelFields() {
        assertThat(names(json))
                .containsExactly(
                        "week_start",
                        "ref_date",
                        "week_complete",
                        "attribution_final",
                        "attribution_final_date",
                        "excluded_accounts",
                        "total",
                        "guilds");
        assertThat(json.get("week_start").asText()).isEqualTo("2026-12-07");
        assertThat(json.get("ref_date").asText()).isEqualTo("2026-12-13");
        assertThat(json.get("week_complete").asBoolean()).isTrue();
        assertThat(json.get("attribution_final").asBoolean()).isFalse();
        assertThat(json.get("attribution_final_date").asText()).isEqualTo("2026-12-21");
        assertThat(names(json.get("excluded_accounts")))
                .containsExactly("excluded_list", "test", "withdrawn");
    }

    @Test
    @DisplayName("전체 한 줄 — 스크립트 전체 CSV 의 칸 이름 그대로")
    void totalFields() {
        assertThat(names(json.get("total")))
                .containsExactly(
                        "active_guilds",
                        "guilds_with_members",
                        "eligible_users",
                        "guild_members",
                        "memberships",
                        "guild_join_rate",
                        "weekly_active_guild_members",
                        "weekly_active_guild_members_rate",
                        "new_members",
                        "attended_7d",
                        "attended_7d_rate",
                        "attended_30d",
                        "attended_30d_rate",
                        "old_members",
                        "old_members_back_30d",
                        "old_members_back_30d_rate",
                        "week_points",
                        "guild_mission_completions",
                        "guild_mission_users",
                        "guild_mission_guilds",
                        "guild_mission_completions_30d",
                        "guild_mission_users_30d",
                        "guild_mission_guilds_30d",
                        "week_signups",
                        "attributed_signups");
        assertThat(json.get("total").get("guild_join_rate").asDouble()).isEqualTo(0.7826);
        assertThat(json.get("total").get("old_members_back_30d").asInt()).isEqualTo(5);
        assertThat(json.get("total").get("guild_mission_guilds_30d").asInt()).isEqualTo(5);
    }

    @Test
    @DisplayName("길드 한 줄 — 스크립트 길드 CSV 의 칸 이름 + current_level, 분모가 0 인 비율은 null 로 나간다")
    void guildFields() {
        JsonNode guild = json.get("guilds").get(0);
        assertThat(names(guild))
                .containsExactly(
                        "guild_id",
                        "guild_name",
                        "banned",
                        "current_level",
                        "members",
                        "new_members",
                        "active_members",
                        "active_members_rate",
                        "attended_7d",
                        "attended_7d_rate",
                        "attended_30d",
                        "attended_30d_rate",
                        "old_members",
                        "old_members_back_30d",
                        "old_members_back_30d_rate",
                        "week_points",
                        "total_point",
                        "guild_mission_completions",
                        "guild_mission_users",
                        "guild_mission_auto_completions",
                        "guild_mission_completions_30d",
                        "guild_mission_users_30d",
                        "guild_mission_auto_completions_30d",
                        "attributed_signups");
        assertThat(guild.get("guild_id").isNumber()).isTrue();
        assertThat(guild.get("banned").isBoolean()).isTrue();
        assertThat(guild.get("attended_7d_rate").asDouble()).isEqualTo(0.4286);
        assertThat(guild.get("guild_mission_auto_completions_30d").asInt()).isEqualTo(2);

        JsonNode empty = json.get("guilds").get(1);
        assertThat(empty.get("banned").asBoolean()).isTrue();
        for (String rate :
                List.of(
                        "active_members_rate",
                        "attended_7d_rate",
                        "attended_30d_rate",
                        "old_members_back_30d_rate")) {
            assertThat(empty.has(rate)).as(rate).isTrue();
            assertThat(empty.get(rate).isNull()).as(rate).isTrue();
        }
    }

    private static List<String> names(JsonNode node) {
        List<String> names = new ArrayList<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
