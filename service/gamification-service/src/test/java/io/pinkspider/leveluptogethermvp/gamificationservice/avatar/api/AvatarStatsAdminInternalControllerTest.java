package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarStatsService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse.PartStat;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse.Daily;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse.Totals;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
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
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = AvatarStatsAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("AvatarStatsAdminInternalController 테스트")
class AvatarStatsAdminInternalControllerTest {

    private static final String TAG = "Avatar - Admin Internal";
    private static final String BASE = "/api/internal/avatar/stats";
    private static final LocalDate DEC_1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate DEC_2 = LocalDate.of(2026, 12, 2);

    @Autowired MockMvc mockMvc;
    @MockitoBean AvatarStatsService service;

    @Test
    @DisplayName("GET /api/internal/avatar/stats/summary : 요약")
    void summary() throws Exception {
        when(service.summary(DEC_1, DEC_2))
                .thenReturn(
                        new AvatarStatsSummaryResponse(
                                DEC_1,
                                DEC_2,
                                new Totals(12, 9, 3, 340, 200, 140, 7, 55, 31, 40, 120),
                                List.of(
                                        new Daily(DEC_1, 0, 0, 0, 0, 0, 0, 0),
                                        new Daily(DEC_2, 12, 340, 200, 140, 7, 55, 40)),
                                List.of(
                                        "날짜는 한국 시간(KST) 기준입니다. 통계 제외 유저 20명은 모든 수에서 뺐습니다.",
                                        "핑크 합계는 테스트 결제로 산 핑크 60개를 뺀 값입니다. …",
                                        "보유 유저 수·지금 착용한 유저 수·아바타를 만든 유저 수(전체)는 조회하는"
                                                + " 순간의 값이며 기간과 상관없습니다.")));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE + "/summary")
                                .queryParam("from", "2026-12-01")
                                .queryParam("to", "2026-12-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(5))
                .andExpect(jsonPath("$.value.from").value("2026-12-01"))
                .andExpect(jsonPath("$.value.to").value("2026-12-02"))
                .andExpect(jsonPath("$.value.totals.length()").value(11))
                .andExpect(jsonPath("$.value.totals.purchase_count").value(12))
                .andExpect(jsonPath("$.value.totals.part_purchase_count").value(9))
                .andExpect(jsonPath("$.value.totals.bundle_purchase_count").value(3))
                .andExpect(jsonPath("$.value.totals.diamonds_spent").value(340))
                .andExpect(jsonPath("$.value.totals.blue_spent").value(200))
                .andExpect(jsonPath("$.value.totals.pink_spent").value(140))
                .andExpect(jsonPath("$.value.totals.buyer_count").value(7))
                .andExpect(jsonPath("$.value.totals.level_grant_count").value(55))
                .andExpect(jsonPath("$.value.totals.level_grant_user_count").value(31))
                .andExpect(jsonPath("$.value.totals.avatar_created_user_count").value(40))
                .andExpect(jsonPath("$.value.totals.avatar_user_total").value(120))
                .andExpect(jsonPath("$.value.daily.length()").value(2))
                .andExpect(jsonPath("$.value.daily[0].length()").value(8))
                .andExpect(jsonPath("$.value.daily[0].date").value("2026-12-01"))
                .andExpect(jsonPath("$.value.daily[0].purchase_count").value(0))
                .andExpect(jsonPath("$.value.daily[1].buyer_count").value(7))
                .andExpect(jsonPath("$.value.notes.length()").value(3))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타통계-01. 요약",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 통계 요약 — 기간 합계와 날짜별 줄. 요청 때 집계한다(스냅샷"
                                                            + " 없음). 날짜 경계는 한국 시간이고 통계 제외 유저(KPI 와"
                                                            + " 같은 목록)는 모든 수에서 뺀다. 핑크는 테스트 결제로 산"
                                                            + " 핑크를 뺀 값이다. 기간은 꼭 있어야 하고 최대 400일: 없음"
                                                            + " 400 121181 · 한쪽만 400 121180 · 400일"
                                                            + " 초과 400 121182 · 날짜 형식 400 121102."
                                                            + " from > to 는 바꿔 받는다")
                                                .queryParameters(
                                                        parameterWithName("from")
                                                                .description(
                                                                        "시작 날짜(한국 시간, YYYY-MM-DD,"
                                                                                + " 포함)"),
                                                        parameterWithName("to")
                                                                .description(
                                                                        "끝 날짜(한국 시간, YYYY-MM-DD,"
                                                                                + " 포함)"))
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"),
                                                        fieldWithPath("value.from")
                                                                .type(JsonFieldType.STRING)
                                                                .description("시작 날짜"),
                                                        fieldWithPath("value.to")
                                                                .type(JsonFieldType.STRING)
                                                                .description("끝 날짜"),
                                                        fieldWithPath("value.totals.purchase_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("구매 건수(낱개 + 묶음)"),
                                                        fieldWithPath(
                                                                        "value.totals.part_purchase_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("낱개 구매 건수"),
                                                        fieldWithPath(
                                                                        "value.totals.bundle_purchase_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("묶음 구매 건수"),
                                                        fieldWithPath("value.totals.diamonds_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "쓴 다이아 = blue_spent +"
                                                                                + " pink_spent"),
                                                        fieldWithPath("value.totals.blue_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("쓴 블루 다이아"),
                                                        fieldWithPath("value.totals.pink_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "쓴 핑크 다이아 — 테스트 결제로 산"
                                                                                + " 핑크는 뺀 값"),
                                                        fieldWithPath("value.totals.buyer_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("기간 안에 하나라도 산 유저 수"),
                                                        fieldWithPath(
                                                                        "value.totals.level_grant_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("레벨 보상으로 지급된 부위 수"),
                                                        fieldWithPath(
                                                                        "value.totals.level_grant_user_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("레벨 보상을 받은 유저 수"),
                                                        fieldWithPath(
                                                                        "value.totals.avatar_created_user_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "기간 안에 아바타를 처음 만든"
                                                                                + " 유저 수"),
                                                        fieldWithPath(
                                                                        "value.totals.avatar_user_total")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "지금까지 아바타를 만든 유저"
                                                                                + " 전체(조회 시점)"),
                                                        fieldWithPath("value.daily")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description(
                                                                        "날짜별 줄 — 기간의 모든 날짜(0"
                                                                                + " 포함, 오름차순)"),
                                                        fieldWithPath("value.daily[].date")
                                                                .type(JsonFieldType.STRING)
                                                                .description("날짜(한국 시간)"),
                                                        fieldWithPath(
                                                                        "value.daily[].purchase_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("그날 구매 건수"),
                                                        fieldWithPath(
                                                                        "value.daily[].diamonds_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("그날 쓴 다이아"),
                                                        fieldWithPath("value.daily[].blue_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("그날 쓴 블루"),
                                                        fieldWithPath("value.daily[].pink_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "그날 쓴 핑크(테스트 결제 핑크"
                                                                                + " 제외)"),
                                                        fieldWithPath("value.daily[].buyer_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "그날 산 유저 수 — 날짜끼리"
                                                                                + " 더하면 합계보다 클"
                                                                                + " 수 있다"),
                                                        fieldWithPath(
                                                                        "value.daily[].level_grant_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "그날 레벨 보상으로 지급된" + " 부위 수"),
                                                        fieldWithPath(
                                                                        "value.daily[].avatar_created_user_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("그날 아바타를 처음 만든 유저 수"),
                                                        fieldWithPath("value.notes")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description(
                                                                        "수를 읽는 법(요청 언어의 문장)"
                                                                                + " — 날짜 기준·제외"
                                                                                + " 유저 수, 테스트"
                                                                                + " 결제 핑크를 뺀"
                                                                                + " 방법과 양, 조회"
                                                                                + " 시점의 값"))
                                                .build())));
    }

    @Test
    @DisplayName("GET /api/internal/avatar/stats/parts : 아이템별")
    void parts() throws Exception {
        when(service.parts(DEC_1, DEC_2, AvatarSlot.TOP))
                .thenReturn(
                        new AvatarPartStatsResponse(
                                DEC_1,
                                DEC_2,
                                List.of(
                                        new PartStat(
                                                12L,
                                                AvatarSlot.TOP,
                                                "기본 상의",
                                                AvatarAcquireType.DEFAULT,
                                                AvatarSaleStatus.ON_SALE,
                                                null,
                                                0,
                                                0,
                                                null,
                                                70,
                                                null),
                                        new PartStat(
                                                31L,
                                                AvatarSlot.TOP,
                                                "초록 후드",
                                                AvatarAcquireType.PURCHASE,
                                                AvatarSaleStatus.ON_SALE,
                                                30,
                                                5,
                                                0,
                                                9L,
                                                4,
                                                0.4444)),
                                List.of("날짜는 한국 시간(KST) 기준입니다. …", "보유 유저 수·… 조회하는 순간의 값 …")));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE + "/parts")
                                .queryParam("from", "2026-12-01")
                                .queryParam("to", "2026-12-02")
                                .queryParam("slot", "TOP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(4))
                .andExpect(jsonPath("$.value.parts[0].length()").value(11))
                // 기본 제공 부위 — 가진 유저 수·착용률·가격은 null 이고 키는 있다
                .andExpect(jsonPath("$.value.parts[0]", hasKey("owner_count")))
                .andExpect(jsonPath("$.value.parts[0].owner_count").value(nullValue()))
                .andExpect(jsonPath("$.value.parts[0].wear_rate").value(nullValue()))
                .andExpect(jsonPath("$.value.parts[0].price").value(nullValue()))
                .andExpect(jsonPath("$.value.parts[0].wearing_count").value(70))
                .andExpect(jsonPath("$.value.parts[1].part_id").value(31))
                .andExpect(jsonPath("$.value.parts[1].slot").value("TOP"))
                .andExpect(jsonPath("$.value.parts[1].name").value("초록 후드"))
                .andExpect(jsonPath("$.value.parts[1].acquire_type").value("PURCHASE"))
                .andExpect(jsonPath("$.value.parts[1].sale_status").value("ON_SALE"))
                .andExpect(jsonPath("$.value.parts[1].price").value(30))
                .andExpect(jsonPath("$.value.parts[1].purchase_count").value(5))
                .andExpect(jsonPath("$.value.parts[1].level_grant_count").value(0))
                .andExpect(jsonPath("$.value.parts[1].owner_count").value(9))
                .andExpect(jsonPath("$.value.parts[1].wearing_count").value(4))
                .andExpect(jsonPath("$.value.parts[1].wear_rate").value(0.4444))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타통계-02. 아이템별",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아이템별 아바타 통계 — 준비 중을 뺀 모든 부위(판매"
                                                                + " 중·판매 끝). 순서는 부위 → 정렬 순서"
                                                                + " → ID. 판매 수·레벨 보상 수는 기간"
                                                                + " 안의 값(기간을 둘 다 비우면 전체 기간"
                                                                + " — from·to 는 null 로 응답), 가진 유저"
                                                                + " 수·입은 유저 수는 조회하는 순간의"
                                                                + " 값이다. 통계 제외 유저는 뺀다."
                                                                + " 기간을 한쪽만 주면 400 121180, 날짜"
                                                                + " 형식·모르는 부위 400 121102")
                                                .queryParameters(
                                                        parameterWithName("from")
                                                                .description(
                                                                        "시작 날짜(한국 시간,"
                                                                                + " YYYY-MM-DD)")
                                                                .optional(),
                                                        parameterWithName("to")
                                                                .description(
                                                                        "끝 날짜(한국 시간, YYYY-MM-DD)")
                                                                .optional(),
                                                        parameterWithName("slot")
                                                                .description(
                                                                        "그 부위만(BODY·HAIR·TOP·"
                                                                            + "BOTTOM·SHOES·HAT)")
                                                                .optional())
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"),
                                                        fieldWithPath("value.from")
                                                                .type(JsonFieldType.STRING)
                                                                .description("시작 날짜(전체 기간이면 null)")
                                                                .optional(),
                                                        fieldWithPath("value.to")
                                                                .type(JsonFieldType.STRING)
                                                                .description("끝 날짜(전체 기간이면 null)")
                                                                .optional(),
                                                        fieldWithPath("value.parts")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description("부위마다 한 줄"),
                                                        fieldWithPath("value.parts[].part_id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("부위 ID"),
                                                        fieldWithPath("value.parts[].slot")
                                                                .type(JsonFieldType.STRING)
                                                                .description("슬롯"),
                                                        fieldWithPath("value.parts[].name")
                                                                .type(JsonFieldType.STRING)
                                                                .description("이름(한국어)"),
                                                        fieldWithPath("value.parts[].acquire_type")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "얻는 방법(DEFAULT·LEVEL·"
                                                                                + "PURCHASE)"),
                                                        fieldWithPath("value.parts[].sale_status")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "판매 상태(ON_SALE·ENDED)"),
                                                        fieldWithPath("value.parts[].price")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "낱개 가격(다이아 구매 부위만,"
                                                                                + " 그 밖은 null)")
                                                                .optional(),
                                                        fieldWithPath(
                                                                        "value.parts[].purchase_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "기간 안에 구매로 지급된 수(낱개"
                                                                                + " + 묶음으로 받은 것)"),
                                                        fieldWithPath(
                                                                        "value.parts[].level_grant_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "기간 안에 레벨 보상으로 지급된" + " 수"),
                                                        fieldWithPath("value.parts[].owner_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "지금 그 부위를 가진 유저 수 —"
                                                                                + " 기본 제공 부위는"
                                                                                + " null")
                                                                .optional(),
                                                        fieldWithPath("value.parts[].wearing_count")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "지금 저장된 아바타에서 그"
                                                                                + " 부위를 입은 유저 수"),
                                                        fieldWithPath("value.parts[].wear_rate")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "wearing_count ÷"
                                                                                + " owner_count(소수"
                                                                                + " 넷째 자리) —"
                                                                                + " owner_count 가 0"
                                                                                + " 이거나 null 이면"
                                                                                + " null")
                                                                .optional(),
                                                        fieldWithPath("value.notes")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description("수를 읽는 법(요청 언어의 문장)"))
                                                .build())));
    }

    @Test
    @DisplayName("아이템별 — 기간·부위 없이 부르면 전체 기간(from·to 는 null 로, 키는 그대로)")
    void partsWithoutPeriod() throws Exception {
        when(service.parts(null, null, null))
                .thenReturn(new AvatarPartStatsResponse(null, null, List.of(), List.of()));

        mockMvc.perform(RestDocumentationRequestBuilders.get(BASE + "/parts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(4))
                .andExpect(jsonPath("$.value", hasKey("from")))
                .andExpect(jsonPath("$.value.from").value(nullValue()))
                .andExpect(jsonPath("$.value.to").value(nullValue()))
                .andExpect(jsonPath("$.value.parts").isEmpty());
        // 빈 값으로 보낸 날짜도 없는 것으로 본다
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE + "/parts")
                                .queryParam("from", "")
                                .queryParam("to", ""))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("형식 오류는 400 121102(value.field) — 날짜 형식·모르는 부위. 서비스는 부르지 않는다")
    void invalidFormat() throws Exception {
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE + "/summary")
                                .queryParam("from", "2026-13-01")
                                .queryParam("to", "2026-12-02"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.value.field").value("from"));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE + "/summary")
                                .queryParam("from", "2026-12-01")
                                .queryParam("to", "12/02"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.value.field").value("to"));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE + "/parts")
                                .queryParam("slot", "WING"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.value.field").value("slot"));
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("기간 오류는 400 과 value 로 나간다 — 기간 없음 121181, 한쪽만 121180, 400일 초과 121182")
    void periodRejections() throws Exception {
        when(service.summary(null, null))
                .thenThrow(
                        AvatarException.of(
                                AvatarError.STATS_PERIOD_REQUIRED,
                                new Object[] {"from"},
                                "field",
                                "from"));
        when(service.summary(DEC_1, null))
                .thenThrow(
                        AvatarException.of(
                                AvatarError.STATS_PERIOD_INCOMPLETE,
                                new Object[] {"to"},
                                "field",
                                "to"));
        when(service.summary(DEC_1, LocalDate.of(2028, 1, 5)))
                .thenThrow(
                        AvatarException.of(
                                AvatarError.STATS_PERIOD_TOO_LONG,
                                new Object[] {"400"},
                                "max_days",
                                400,
                                "days",
                                401L));

        mockMvc.perform(RestDocumentationRequestBuilders.get(BASE + "/summary"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121181"))
                .andExpect(jsonPath("$.value.field").value("from"));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE + "/summary")
                                .queryParam("from", "2026-12-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121180"))
                .andExpect(jsonPath("$.value.field").value("to"));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE + "/summary")
                                .queryParam("from", "2026-12-01")
                                .queryParam("to", "2028-01-05"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121182"))
                .andExpect(jsonPath("$.value.max_days").value(400))
                .andExpect(jsonPath("$.value.days").value(401));
        verify(service).summary(null, null);
    }
}
