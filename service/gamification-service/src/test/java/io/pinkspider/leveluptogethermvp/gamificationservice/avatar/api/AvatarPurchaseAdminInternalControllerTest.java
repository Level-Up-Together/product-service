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
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseHistoryService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryResponse.GrantedPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPurchaseKind;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
        controllers = AvatarPurchaseAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("AvatarPurchaseAdminInternalController 테스트")
class AvatarPurchaseAdminInternalControllerTest {

    private static final String BASE = "/api/internal/avatar/purchases";

    @Autowired MockMvc mockMvc;
    @MockitoBean AvatarPurchaseHistoryService service;

    @Test
    @DisplayName("GET /api/internal/avatar/purchases : 구매 이력")
    void search() throws Exception {
        when(service.search(
                        "u-123",
                        44L,
                        4L,
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31),
                        0,
                        20))
                .thenReturn(
                        new AvatarPurchaseHistoryPageResponse(
                                List.of(
                                        new AvatarPurchaseHistoryResponse(
                                                812L,
                                                "u-123",
                                                "달리는곰",
                                                false,
                                                AvatarPurchaseKind.BUNDLE,
                                                null,
                                                4L,
                                                "봄 나들이 한 벌",
                                                50,
                                                10,
                                                40,
                                                List.of(
                                                        new GrantedPart(
                                                                44L, AvatarSlot.SHOES, "흰 운동화")),
                                                LocalDateTime.of(2026, 12, 30, 4, 12, 33))),
                                0,
                                20,
                                1,
                                1,
                                true,
                                true));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE)
                                .queryParam("user_id", "u-123")
                                .queryParam("part_id", "44")
                                .queryParam("bundle_id", "4")
                                .queryParam("from", "2026-12-01")
                                .queryParam("to", "2026-12-31")
                                .queryParam("page", "0")
                                .queryParam("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(7))
                .andExpect(jsonPath("$.value.content[0].length()").value(13))
                .andExpect(jsonPath("$.value.content[0].id").value(812))
                .andExpect(jsonPath("$.value.content[0].user_id").value("u-123"))
                .andExpect(jsonPath("$.value.content[0].nickname").value("달리는곰"))
                .andExpect(jsonPath("$.value.content[0].excluded").value(false))
                .andExpect(jsonPath("$.value.content[0].kind").value("BUNDLE"))
                .andExpect(jsonPath("$.value.content[0]", hasKey("part_id")))
                .andExpect(jsonPath("$.value.content[0].part_id").value(nullValue()))
                .andExpect(jsonPath("$.value.content[0].bundle_id").value(4))
                .andExpect(jsonPath("$.value.content[0].item_name").value("봄 나들이 한 벌"))
                .andExpect(jsonPath("$.value.content[0].price").value(50))
                .andExpect(jsonPath("$.value.content[0].blue_spent").value(10))
                .andExpect(jsonPath("$.value.content[0].pink_spent").value(40))
                .andExpect(jsonPath("$.value.content[0].granted_parts[0].length()").value(3))
                .andExpect(jsonPath("$.value.content[0].granted_parts[0].part_id").value(44))
                .andExpect(jsonPath("$.value.content[0].granted_parts[0].slot").value("SHOES"))
                .andExpect(jsonPath("$.value.content[0].granted_parts[0].name").value("흰 운동화"))
                .andExpect(jsonPath("$.value.content[0].created_at").value("2026-12-30T04:12:33Z"))
                .andExpect(jsonPath("$.value.total_elements").value(1))
                .andExpect(jsonPath("$.value.first").value(true))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타구매이력-01. 구매 이력",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag("Avatar - Admin Internal")
                                                .description(
                                                        "아바타 구매 이력 — 최신 먼저. 거르기는 모두"
                                                                + " 선택이다. part_id 는 그 부위가 지급된"
                                                                + " 구매(낱개로 산 구매 + 그 부위를 받은"
                                                                + " 묶음 구매). 통계 제외 유저의 구매도"
                                                                + " 그대로 나오고 excluded 로 표시한다."
                                                                + " 날짜는 한국 시간, 양끝 포함 — 한쪽만"
                                                                + " 주면 400 121180. 숫자·날짜 형식 오류"
                                                                + " 400 121102")
                                                .queryParameters(
                                                        parameterWithName("user_id")
                                                                .description("그 유저의 구매만")
                                                                .optional(),
                                                        parameterWithName("part_id")
                                                                .description(
                                                                        "그 부위가 지급된 구매(낱개 +"
                                                                                + " 묶음)")
                                                                .optional(),
                                                        parameterWithName("bundle_id")
                                                                .description("그 묶음을 산 구매")
                                                                .optional(),
                                                        parameterWithName("from")
                                                                .description(
                                                                        "시작 날짜(한국 시간,"
                                                                                + " YYYY-MM-DD)")
                                                                .optional(),
                                                        parameterWithName("to")
                                                                .description(
                                                                        "끝 날짜(한국 시간, YYYY-MM-DD)")
                                                                .optional(),
                                                        parameterWithName("page")
                                                                .description("쪽 번호(0부터, 기본 0)")
                                                                .optional(),
                                                        parameterWithName("size")
                                                                .description("쪽 크기(기본 20, 최대 100)")
                                                                .optional())
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"),
                                                        fieldWithPath("value.content")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description("구매 한 건이 한 줄"),
                                                        fieldWithPath("value.content[].id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("구매 기록 ID"),
                                                        fieldWithPath("value.content[].user_id")
                                                                .type(JsonFieldType.STRING)
                                                                .description("산 유저"),
                                                        fieldWithPath("value.content[].nickname")
                                                                .type(JsonFieldType.STRING)
                                                                .description("닉네임 — 못 읽으면 null")
                                                                .optional(),
                                                        fieldWithPath("value.content[].excluded")
                                                                .type(JsonFieldType.BOOLEAN)
                                                                .description("통계 제외 유저인가"),
                                                        fieldWithPath("value.content[].kind")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "PART(낱개) | BUNDLE(묶음)"),
                                                        fieldWithPath("value.content[].part_id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("낱개로 산 부위(묶음이면 null)")
                                                                .optional(),
                                                        fieldWithPath("value.content[].bundle_id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("산 묶음(낱개면 null)")
                                                                .optional(),
                                                        fieldWithPath("value.content[].item_name")
                                                                .type(JsonFieldType.STRING)
                                                                .description("산 것(부위·묶음)의 한국어 이름")
                                                                .optional(),
                                                        fieldWithPath("value.content[].price")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("낸 다이아"),
                                                        fieldWithPath("value.content[].blue_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("블루에서 나간 양"),
                                                        fieldWithPath("value.content[].pink_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "핑크에서 나간 양(기록 그대로 —"
                                                                                + " 테스트 결제 핑크를"
                                                                                + " 빼지 않는다)"),
                                                        fieldWithPath(
                                                                        "value.content[].granted_parts")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description(
                                                                        "그 구매로 받은 부위(낱개면 한"
                                                                                + " 개)"),
                                                        fieldWithPath(
                                                                        "value.content[].granted_parts[].part_id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("부위 ID"),
                                                        fieldWithPath(
                                                                        "value.content[].granted_parts[].slot")
                                                                .type(JsonFieldType.STRING)
                                                                .description("슬롯")
                                                                .optional(),
                                                        fieldWithPath(
                                                                        "value.content[].granted_parts[].name")
                                                                .type(JsonFieldType.STRING)
                                                                .description("부위 이름(한국어)")
                                                                .optional(),
                                                        fieldWithPath("value.content[].created_at")
                                                                .type(JsonFieldType.STRING)
                                                                .description("결제 시각(UTC)"),
                                                        fieldWithPath("value.page")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("쪽 번호(0부터)"),
                                                        fieldWithPath("value.size")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("쪽 크기"),
                                                        fieldWithPath("value.total_elements")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("전체 건수"),
                                                        fieldWithPath("value.total_pages")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("전체 쪽 수"),
                                                        fieldWithPath("value.first")
                                                                .type(JsonFieldType.BOOLEAN)
                                                                .description("첫 쪽인가"),
                                                        fieldWithPath("value.last")
                                                                .type(JsonFieldType.BOOLEAN)
                                                                .description("마지막 쪽인가"))
                                                .build())));
    }

    @Test
    @DisplayName("거르기 없이 부르면 전체 — 쪽 번호 0, 쪽 크기 20 이 기본이다")
    void defaults() throws Exception {
        when(service.search(null, null, null, null, null, 0, 20))
                .thenReturn(
                        new AvatarPurchaseHistoryPageResponse(List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(RestDocumentationRequestBuilders.get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.content").isEmpty())
                .andExpect(jsonPath("$.value.size").value(20));
        verify(service).search(null, null, null, null, null, 0, 20);
    }

    @Test
    @DisplayName("형식 오류는 400 121102(value.field) — 숫자가 아닌 ID·쪽, 날짜 형식")
    void invalidFormat() throws Exception {
        for (String[] query :
                new String[][] {
                    {"part_id", "abc"},
                    {"bundle_id", "x"},
                    {"page", "first"},
                    {"size", "many"},
                    {"from", "2026/12/01"}
                }) {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.get(BASE)
                                    .queryParam(query[0], query[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value(query[0]));
        }
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("기간을 한쪽만 주면 400 121180 — value.field 에 빠진 쪽")
    void incompletePeriod() throws Exception {
        when(service.search(null, null, null, LocalDate.of(2026, 12, 1), null, 0, 20))
                .thenThrow(
                        AvatarException.of(
                                AvatarError.STATS_PERIOD_INCOMPLETE,
                                new Object[] {"to"},
                                "field",
                                "to"));

        mockMvc.perform(RestDocumentationRequestBuilders.get(BASE).queryParam("from", "2026-12-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121180"))
                .andExpect(jsonPath("$.value.field").value("to"));
    }
}
