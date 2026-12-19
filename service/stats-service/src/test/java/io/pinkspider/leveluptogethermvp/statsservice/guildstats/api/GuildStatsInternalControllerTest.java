package io.pinkspider.leveluptogethermvp.statsservice.guildstats.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import com.epages.restdocs.apispec.SimpleType;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.statsservice.api.exception.StatsInvalidParamException;
import io.pinkspider.leveluptogethermvp.statsservice.api.exception.StatsRequestExceptionHandler;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.application.GuildWeeklyStatsService;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.ExcludedAccounts;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.Guild;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.Total;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.KpiDates;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = GuildStatsInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import({ControllerTestConfig.class, StatsRequestExceptionHandler.class})
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("GuildStatsInternalController 테스트 (LUT-1000)")
class GuildStatsInternalControllerTest {

    private static final String TAG = "Guild Stats - Admin Internal";
    private static final String URL = "/api/internal/guild-stats/weekly";
    private static final LocalDate WEEK_START = LocalDate.of(2026, 12, 7);

    @Autowired private MockMvc mockMvc;

    @MockitoBean private GuildWeeklyStatsService weeklyService;

    /** 운영 집계 스크립트 견본과 같은 숫자 — 길드 둘(값이 있는 길드 · 길드원 0명이라 비율이 null 인 정지 길드) */
    private static GuildWeeklyStatsResponse response() {
        return new GuildWeeklyStatsResponse(
                WEEK_START,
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
                                4, "빈 길드", true, 1, 0, 0, 0, null, 0, null, 0, null, 0, 0, null, 2,
                                12, 2, 2, 1, 2, 2, 1, 0)));
    }

    @Test
    @DisplayName("GET /api/internal/guild-stats/weekly : 길드별 표와 전체 한 줄")
    void weekly() throws Exception {
        when(weeklyService.weekly(eq(LocalDate.of(2026, 12, 10)), any(LocalDate.class)))
                .thenReturn(response());

        mockMvc.perform(RestDocumentationRequestBuilders.get(URL).param("week", "2026-12-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.week_start").value("2026-12-07"))
                .andExpect(jsonPath("$.value.ref_date").value("2026-12-13"))
                .andExpect(jsonPath("$.value.week_complete").value(true))
                .andExpect(jsonPath("$.value.attribution_final").value(false))
                .andExpect(jsonPath("$.value.attribution_final_date").value("2026-12-21"))
                .andExpect(jsonPath("$.value.excluded_accounts.excluded_list").value(2))
                .andExpect(jsonPath("$.value.total.guild_join_rate").value(0.7826))
                .andExpect(jsonPath("$.value.total.attended_7d").value(8))
                .andExpect(jsonPath("$.value.total.old_members_back_30d_rate").value(0.7143))
                .andExpect(jsonPath("$.value.total.guild_mission_guilds_30d").value(5))
                .andExpect(jsonPath("$.value.guilds[0].guild_id").value(1))
                .andExpect(jsonPath("$.value.guilds[0].guild_name").value("새벽 러닝 크루"))
                .andExpect(jsonPath("$.value.guilds[0].current_level").value(3))
                .andExpect(jsonPath("$.value.guilds[0].attended_30d_rate").value(0.7143))
                .andExpect(
                        jsonPath("$.value.guilds[0].guild_mission_auto_completions_30d").value(2))
                .andExpect(jsonPath("$.value.guilds[1].banned").value(true))
                // 길드원 0명 — 비율은 필드가 있고 값이 null
                .andExpect(jsonPath("$.value.guilds[1].active_members_rate").value((Object) null))
                .andExpect(jsonPath("$.value.guilds[1].guild_mission_completions").value(2))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "길드통계-내부API-01. 주간 성과",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "길드 주간 성과 — 어드민 길드 주간 성과 화면. 길드별 새"
                                                                + " 길드원·활동 길드원·재방문·길드 미션 완료·데려온"
                                                                + " 가입을 KST 한 주(월~일)로 센다. 스냅샷 없이"
                                                                + " 요청 때 계산하고, 운영 집계 스크립트(SQL 레포"
                                                                + " guild_weekly_report)와 같은 정의·같은"
                                                                + " 숫자다. 제외 목록·테스트 계정·탈퇴한 사람은 모든"
                                                                + " 값에서 뺀다. 아직 시작하지 않은 주·날짜 형식"
                                                                + " 오류는 400 100101")
                                                .queryParameters(
                                                        parameterWithName("week")
                                                                .type(SimpleType.STRING)
                                                                .description(
                                                                        "기준 주 안의 아무 날짜(KST)"
                                                                            + " yyyy-MM-dd — 그 날짜가"
                                                                            + " 든 주의 월요일로 맞춘다. 없으면"
                                                                            + " 지난주(오늘이 든 주의 앞 주)")
                                                                .optional())
                                                .responseFields(weeklyFields())
                                                .build())));
    }

    @Test
    @DisplayName("week 가 없으면 지난주 — 서비스에 null 과 오늘(KST)을 넘긴다")
    void weeklyWithoutWeek() throws Exception {
        when(weeklyService.weekly(isNull(), any(LocalDate.class))).thenReturn(response());

        mockMvc.perform(RestDocumentationRequestBuilders.get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.week_start").value("2026-12-07"))
                .andExpect(jsonPath("$.value.guilds.length()").value(2));

        ArgumentCaptor<LocalDate> today = ArgumentCaptor.forClass(LocalDate.class);
        verify(weeklyService).weekly(isNull(), today.capture());
        // 오늘은 KST 날짜 — 자정을 넘는 순간에 돌아도 하루 넘게 어긋나지 않는다
        assertThat(today.getValue()).isBetween(KpiDates.today().minusDays(1), KpiDates.today());
    }

    @Test
    @DisplayName("날짜 형식 오류·아직 시작하지 않은 주는 400 100101")
    void badRequests() throws Exception {
        mockMvc.perform(RestDocumentationRequestBuilders.get(URL).param("week", "2026/12/10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("100101"));

        mockMvc.perform(RestDocumentationRequestBuilders.get(URL).param("week", "last-week"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("100101"));

        when(weeklyService.weekly(eq(LocalDate.of(2099, 1, 5)), any(LocalDate.class)))
                .thenThrow(new StatsInvalidParamException("week", "오늘(KST)까지 시작한 주의 날짜"));
        mockMvc.perform(RestDocumentationRequestBuilders.get(URL).param("week", "2099-01-05"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("100101"));
    }

    private static FieldDescriptor number(String path, String description) {
        return fieldWithPath(path).type(JsonFieldType.NUMBER).description(description);
    }

    /** 비율 — 0~1, 소수 넷째 자리. 분모가 0 이면 null */
    private static FieldDescriptor rate(String path, String description) {
        return fieldWithPath(path)
                .type(JsonFieldType.NUMBER)
                .description(description + " (0~1, 소수 넷째 자리. 분모가 0 이면 null)")
                .optional();
    }

    private static FieldDescriptor[] weeklyFields() {
        List<FieldDescriptor> fields =
                new ArrayList<>(
                        List.of(
                                fieldWithPath("code")
                                        .type(JsonFieldType.STRING)
                                        .description("응답 코드"),
                                fieldWithPath("message")
                                        .type(JsonFieldType.STRING)
                                        .description("응답 메시지"),
                                fieldWithPath("value.week_start")
                                        .type(JsonFieldType.STRING)
                                        .description("기준 주의 월요일(KST)"),
                                fieldWithPath("value.ref_date")
                                        .type(JsonFieldType.STRING)
                                        .description("기준일 = 그 주 일요일(KST)"),
                                fieldWithPath("value.week_complete")
                                        .type(JsonFieldType.BOOLEAN)
                                        .description("끝난 주인가 — 오늘(KST) > 기준일. false 면 값이 계속 바뀐다"),
                                fieldWithPath("value.attribution_final")
                                        .type(JsonFieldType.BOOLEAN)
                                        .description(
                                                "데려온 가입이 굳었는가 — 오늘(KST) > 기준일 + 7일. false 면"
                                                        + " 다시 조회할 때 늘 수 있다"),
                                fieldWithPath("value.attribution_final_date")
                                        .type(JsonFieldType.STRING)
                                        .description("데려온 가입이 더 늘지 않는 첫 날 = 기준일 + 8일"),
                                number(
                                        "value.excluded_accounts.excluded_list",
                                        "기준일까지 가입한 유저 중 제외"
                                            + " 목록(app.stats.activity.excluded-user-ids)으로 뺀 계정 수"),
                                number(
                                        "value.excluded_accounts.test",
                                        "테스트 계정(provider=test)으로 뺀 계정 수 — 제외 목록에도 있으면"
                                                + " 제외 목록으로 센다"),
                                number(
                                        "value.excluded_accounts.withdrawn",
                                        "탈퇴한 사람(조회 시점 기준)으로 뺀 계정 수 — 앞의 두 까닭에 걸리면" + " 그쪽으로 센다")));
        fields.addAll(totalFields());
        fields.addAll(guildFields());
        return fields.toArray(FieldDescriptor[]::new);
    }

    /** 전체 한 줄 — 사람은 중복 없이 센다(두 길드에 든 사람은 한 명) */
    private static List<FieldDescriptor> totalFields() {
        String p = "value.total.";
        return List.of(
                number(p + "active_guilds", "활성 길드 수(= guilds 길이)"),
                number(p + "guilds_with_members", "그중 길드원이 있는 길드 수"),
                number(p + "eligible_users", "대상 유저 — 기준일까지 가입한 유저에서 뺄 계정을 뺀 수"),
                number(p + "guild_members", "길드원 수(사람 — 두 길드에 든 사람은 한 명)"),
                number(p + "memberships", "길드 가입 건수(길드별 길드원 수의 합)"),
                rate(p + "guild_join_rate", "길드 가입 비율 = guild_members ÷ eligible_users"),
                number(p + "weekly_active_guild_members", "길드에 들어 있고 그 주에 미션을 1번 이상 완료한 사람 수"),
                rate(p + "weekly_active_guild_members_rate", "÷ guild_members"),
                number(p + "new_members", "어느 길드든 그 주에 든 길드원 수"),
                number(p + "attended_7d", "기준일까지 7일 안에 출석한 길드원 수"),
                rate(p + "attended_7d_rate", "÷ guild_members"),
                number(p + "attended_30d", "기준일까지 30일 안에 출석한 길드원 수"),
                rate(p + "attended_30d_rate", "÷ guild_members"),
                number(p + "old_members", "가입한 지 31일이 넘은 길드원 수"),
                number(p + "old_members_back_30d", "그중 기준일까지 30일 안에 출석한 사람 수"),
                rate(p + "old_members_back_30d_rate", "÷ old_members"),
                number(p + "week_points", "길드별 주간 포인트의 합"),
                number(p + "guild_mission_completions", "그 주 길드 미션 완료 수(표에 있는 길드만)"),
                number(p + "guild_mission_users", "그 주 길드 미션을 완료한 사람 수(중복 없이)"),
                number(p + "guild_mission_guilds", "그 주 길드 미션 완료가 있는 길드 수"),
                number(p + "guild_mission_completions_30d", "기준일까지 30일의 길드 미션 완료 수"),
                number(p + "guild_mission_users_30d", "기준일까지 30일에 길드 미션을 완료한 사람 수"),
                number(p + "guild_mission_guilds_30d", "기준일까지 30일에 길드 미션 완료가 있는 길드 수"),
                number(p + "week_signups", "그 주에 가입한 사람 수(뺄 계정 제외)"),
                number(p + "attributed_signups", "데려온 가입의 합(길드별 값의 합)"));
    }

    /** 길드 한 줄 — 활성 길드, 길드 번호 순 */
    private static List<FieldDescriptor> guildFields() {
        String p = "value.guilds[].";
        return List.of(
                number(p + "guild_id", "길드 ID"),
                fieldWithPath(p + "guild_name")
                        .type(JsonFieldType.STRING)
                        .description("길드 이름 — 저장된 값 그대로(CSV 로 내보낼 때는 화면이 다듬는다)"),
                fieldWithPath(p + "banned")
                        .type(JsonFieldType.BOOLEAN)
                        .description("신고로 정지된 길드인가(표에는 남는다)"),
                number(p + "current_level", "길드 레벨(조회 시점)"),
                number(p + "members", "길드원 — 기준일 끝에 그 길드에 든 사람 수"),
                number(p + "new_members", "그중 그 주에 든 사람 수(다시 가입한 사람 포함)"),
                number(p + "active_members", "그중 그 주에 미션(개인 미션 포함)을 1번 이상 완료한 사람 수"),
                rate(p + "active_members_rate", "÷ members"),
                number(p + "attended_7d", "그중 기준일까지 7일 안에 출석한 사람 수"),
                rate(p + "attended_7d_rate", "÷ members"),
                number(p + "attended_30d", "그중 기준일까지 30일 안에 출석한 사람 수"),
                rate(p + "attended_30d_rate", "÷ members"),
                number(p + "old_members", "그중 가입한 지 31일이 넘은 사람 수"),
                number(p + "old_members_back_30d", "그중 기준일까지 30일 안에 출석한 사람 수"),
                rate(p + "old_members_back_30d_rate", "÷ old_members"),
                number(p + "week_points", "그 주에 쌓인 활동 포인트 합(뺄 계정 제외)"),
                number(p + "total_point", "누적 활동 포인트 — 조회 시점 값(뺄 계정이 쌓은 몫도 들어 있다)"),
                number(
                        p + "guild_mission_completions",
                        "그 주에 이 길드의 길드 미션을 완료한 수 — 자동 종료 포함, 지금은 길드를 떠난 사람의 완료 포함"),
                number(p + "guild_mission_users", "그 주에 이 길드의 길드 미션을 완료한 사람 수"),
                number(p + "guild_mission_auto_completions", "그중 4시간 자동 종료로 완료된 수"),
                number(p + "guild_mission_completions_30d", "기준일까지 30일의 길드 미션 완료 수"),
                number(p + "guild_mission_users_30d", "기준일까지 30일에 길드 미션을 완료한 사람 수"),
                number(p + "guild_mission_auto_completions_30d", "그중 자동 종료"),
                number(
                        p + "attributed_signups",
                        "데려온 가입 — 그 주 가입자 중, 가입 뒤 7일 안에 든 첫 길드가 이 길드인 사람 수(길드를 만든" + " 사람 제외)"));
    }
}
