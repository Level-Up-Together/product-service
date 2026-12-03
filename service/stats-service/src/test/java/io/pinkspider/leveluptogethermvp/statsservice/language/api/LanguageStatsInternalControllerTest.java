package io.pinkspider.leveluptogethermvp.statsservice.language.api;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.get;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.queryParameters;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.statsservice.api.exception.StatsInvalidParamException;
import io.pinkspider.leveluptogethermvp.statsservice.language.application.LanguageStatsService;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse.DailyLanguageUsers;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse.LanguageUsers;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = LanguageStatsInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("LanguageStatsInternalController 테스트 (LUT-900)")
class LanguageStatsInternalControllerTest {

    private static final LocalDate FROM = LocalDate.of(2026, 11, 4);
    private static final LocalDate TO = LocalDate.of(2026, 12, 3);

    @Autowired private MockMvc mockMvc;

    @MockitoBean private LanguageStatsService languageStatsService;

    @Test
    @DisplayName("GET /api/internal/kpi/languages : 기간 언어별 사용자 수·비율·일평균·일별")
    void languages() throws Exception {
        when(languageStatsService.languages(FROM, TO))
                .thenReturn(
                        new LanguageStatsResponse(
                                FROM,
                                TO,
                                LocalDate.of(2026, 12, 3),
                                120,
                                List.of(
                                        new LanguageUsers("ko", 90, 0.75, 30.5, true),
                                        new LanguageUsers("es", 3, 0.025, 0.4, false)),
                                List.of(
                                        new DailyLanguageUsers(TO, "ko", 31),
                                        new DailyLanguageUsers(TO, "es", 2))));

        mockMvc.perform(
                        get("/api/internal/kpi/languages")
                                .param("from", "2026-11-04")
                                .param("to", "2026-12-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.from").value("2026-11-04"))
                .andExpect(jsonPath("$.value.data_since").value("2026-12-03"))
                .andExpect(jsonPath("$.value.total_users").value(120))
                .andExpect(jsonPath("$.value.languages[0].language").value("ko"))
                .andExpect(jsonPath("$.value.languages[0].share").value(0.75))
                .andExpect(jsonPath("$.value.languages[0].avg_dau").value(30.5))
                .andExpect(jsonPath("$.value.languages[0].ui_language").value(true))
                .andExpect(jsonPath("$.value.languages[1].ui_language").value(false))
                .andExpect(jsonPath("$.value.daily[0].users").value(31))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-kpi-languages",
                                ResourceSnippetParameters.builder()
                                        .tag("KPI - Admin Internal")
                                        .description(
                                                "언어별 사용자 수 (LUT-900) — 4개 밖 언어 수요 측정. 언어 = 유효한"
                                                    + " X-Content-Language 의 정규화 값(es·pt·zh-TW …),"
                                                    + " 없으면 화면 언어(Accept-Language → ko·en·ja·ar)."
                                                    + " 인증된 요청만, 제외 유저 빠짐. 한 유저가 두 언어로 기록되면 양쪽에 세므로"
                                                    + " share 합이 1 을 넘을 수 있다. KST 날짜 양끝 포함, 최대"
                                                    + " 400일(넘으면 400 100101), from>to 는 바꿔서 처리. 형식"
                                                    + " 오류 400 100101 · 누락 100102"),
                                queryParameters(
                                        parameterWithName("from")
                                                .description("시작일 (ISO yyyy-MM-dd, KST 날짜)"),
                                        parameterWithName("to")
                                                .description("종료일 (ISO, 양끝 포함, from 부터 400일 이내)")),
                                responseFields(
                                        fieldWithPath("code").description("응답 코드"),
                                        fieldWithPath("message").description("응답 메시지"),
                                        fieldWithPath("value.from").description("시작일 (바꿔 받은 뒤)"),
                                        fieldWithPath("value.to").description("종료일"),
                                        fieldWithPath("value.data_since")
                                                .type(JsonFieldType.STRING)
                                                .optional()
                                                .description(
                                                        "언어 기록 첫 날짜 — 그 전 날짜는 0 으로 나온다. 기록이"
                                                                + " 없으면 null"),
                                        fieldWithPath("value.total_users")
                                                .description("기간 안 서로 다른 유저 수"),
                                        fieldWithPath("value.languages[]")
                                                .description("언어별 — users 내림차순(같으면 언어 코드 순)"),
                                        fieldWithPath("value.languages[].language")
                                                .description("언어 코드 (예 ko·en·es·zh-TW)"),
                                        fieldWithPath("value.languages[].users")
                                                .description(
                                                        "기간 안 그 언어로 기록된 서로 다른 유저 수 (두 언어"
                                                                + " 유저는 양쪽에 셈)"),
                                        fieldWithPath("value.languages[].share")
                                                .description(
                                                        "users ÷ total_users (0~1, 소수 넷째 자리 반올림)"
                                                                + " — 합이 1 을 넘을 수 있다"),
                                        fieldWithPath("value.languages[].avg_dau")
                                                .description(
                                                        "기간 일평균 그 언어 유저 수 (일별 합 ÷ 기간 일수,"
                                                                + " 소수 둘째 자리 반올림)"),
                                        fieldWithPath("value.languages[].ui_language")
                                                .description("화면 언어 4개(ko·en·ja·ar) 중 하나인가"),
                                        fieldWithPath("value.daily[]")
                                                .description(
                                                        "날짜 × 언어 — 기간의 모든 날짜 × languages 의 모든"
                                                                + " 언어(0 포함), 날짜 오름차순·언어는 languages"
                                                                + " 순서"),
                                        fieldWithPath("value.daily[].date").description("날짜 (KST)"),
                                        fieldWithPath("value.daily[].language")
                                                .description("언어 코드"),
                                        fieldWithPath("value.daily[].users")
                                                .description("그날 그 언어 유저 수"))));
    }

    @Test
    @DisplayName("기록이 없으면 data_since 는 null 로 내려간다")
    void nullDataSince() throws Exception {
        when(languageStatsService.languages(FROM, TO))
                .thenReturn(new LanguageStatsResponse(FROM, TO, null, 0, List.of(), List.of()));

        mockMvc.perform(
                        get("/api/internal/kpi/languages")
                                .param("from", "2026-11-04")
                                .param("to", "2026-12-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value", hasKey("data_since")))
                .andExpect(jsonPath("$.value.data_since").value(nullValue()))
                .andExpect(jsonPath("$.value.languages").isEmpty());
    }

    @Test
    @DisplayName("날짜 형식 오류·400일 초과는 400 100101, 누락은 400 100102")
    void badRequests() throws Exception {
        mockMvc.perform(
                        get("/api/internal/kpi/languages")
                                .param("from", "20261104")
                                .param("to", "2026-12-03"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("100101"));

        LocalDate farFrom = LocalDate.of(2025, 1, 1);
        when(languageStatsService.languages(farFrom, TO))
                .thenThrow(new StatsInvalidParamException("to", "from 부터 400일 이내"));
        mockMvc.perform(
                        get("/api/internal/kpi/languages")
                                .param("from", "2025-01-01")
                                .param("to", "2026-12-03"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("100101"));

        mockMvc.perform(get("/api/internal/kpi/languages").param("from", "2026-11-04"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("100102"));
    }
}
