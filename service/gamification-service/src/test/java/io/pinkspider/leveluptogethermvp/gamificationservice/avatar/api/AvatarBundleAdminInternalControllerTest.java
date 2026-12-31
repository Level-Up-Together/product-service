package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.hamcrest.Matchers.hasKey;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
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
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarBundleAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = AvatarBundleAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("AvatarBundleAdminInternalController 테스트")
class AvatarBundleAdminInternalControllerTest {

    private static final String TAG = "Avatar - Admin Internal";
    private static final String BASE = "/api/internal/avatar/bundles";

    private static final String BODY =
            """
            {"name": "봄 나들이 한 벌", "name_en": "Spring outfit", "description": "봄에 입는 한 벌",
             "price": 80, "sort_order": 1, "part_ids": [31, 44]}
            """;

    @Autowired MockMvc mockMvc;
    @MockitoBean AvatarBundleAdminService service;

    private static AvatarBundleResponse bundle(AvatarSaleStatus saleStatus) {
        return new AvatarBundleResponse(
                4L,
                "봄 나들이 한 벌",
                "Spring outfit",
                null,
                null,
                null,
                "봄에 입는 한 벌",
                null,
                null,
                null,
                null,
                80,
                1,
                saleStatus,
                List.of(31L, 44L),
                List.of(
                        new AvatarBundleResponse.BundlePart(
                                31L,
                                AvatarSlot.TOP,
                                "초록 후드",
                                "Green hoodie",
                                AvatarAcquireType.PURCHASE,
                                30,
                                5,
                                AvatarSaleStatus.ON_SALE),
                        new AvatarBundleResponse.BundlePart(
                                44L,
                                AvatarSlot.SHOES,
                                "흰 운동화",
                                null,
                                AvatarAcquireType.PURCHASE,
                                60,
                                null,
                                AvatarSaleStatus.DRAFT)),
                90,
                LocalDateTime.of(2026, 12, 31, 3, 0),
                LocalDateTime.of(2026, 12, 31, 4, 30));
    }

    private static List<FieldDescriptor> bundleFields(String prefix) {
        List<FieldDescriptor> fields = new ArrayList<>();
        fields.add(fieldWithPath(prefix + "id").type(JsonFieldType.NUMBER).description("묶음 ID"));
        fields.add(
                fieldWithPath(prefix + "name")
                        .type(JsonFieldType.STRING)
                        .description("이름(한국어 — 대표 값)"));
        for (String lang : List.of("en", "ar", "ja", "zh")) {
            fields.add(
                    fieldWithPath(prefix + "name_" + lang)
                            .type(JsonFieldType.STRING)
                            .description("이름(" + lang + ") — 없으면 null")
                            .optional());
        }
        fields.add(
                fieldWithPath(prefix + "description")
                        .type(JsonFieldType.STRING)
                        .description("설명(한국어) — 없으면 null")
                        .optional());
        for (String lang : List.of("en", "ar", "ja", "zh")) {
            fields.add(
                    fieldWithPath(prefix + "description_" + lang)
                            .type(JsonFieldType.STRING)
                            .description("설명(" + lang + ") — 없으면 null")
                            .optional());
        }
        fields.add(
                fieldWithPath(prefix + "price")
                        .type(JsonFieldType.NUMBER)
                        .description("묶음 가격(다이아)"));
        fields.add(
                fieldWithPath(prefix + "sort_order")
                        .type(JsonFieldType.NUMBER)
                        .description("정렬 순서"));
        fields.add(
                fieldWithPath(prefix + "sale_status")
                        .type(JsonFieldType.STRING)
                        .description("판매 상태 — DRAFT(준비 중)·ON_SALE(판매 중)·ENDED(판매 끝)"));
        fields.add(
                fieldWithPath(prefix + "part_ids")
                        .type(JsonFieldType.ARRAY)
                        .description("든 부위의 ID(부위 → 정렬 순서 → ID 순)"));
        fields.add(
                fieldWithPath(prefix + "parts")
                        .type(JsonFieldType.ARRAY)
                        .description("든 부위의 지금 값 — part_ids 와 같은 순서"));
        fields.add(
                fieldWithPath(prefix + "parts[].part_id")
                        .type(JsonFieldType.NUMBER)
                        .description("부위 ID"));
        fields.add(
                fieldWithPath(prefix + "parts[].slot")
                        .type(JsonFieldType.STRING)
                        .description("슬롯"));
        fields.add(
                fieldWithPath(prefix + "parts[].name")
                        .type(JsonFieldType.STRING)
                        .description("부위 이름(한국어)"));
        fields.add(
                fieldWithPath(prefix + "parts[].name_en")
                        .type(JsonFieldType.STRING)
                        .description("부위 이름(en) — 없으면 null")
                        .optional());
        fields.add(
                fieldWithPath(prefix + "parts[].acquire_type")
                        .type(JsonFieldType.STRING)
                        .description("얻는 방법(묶음에는 PURCHASE 만 담는다)"));
        fields.add(
                fieldWithPath(prefix + "parts[].price")
                        .type(JsonFieldType.NUMBER)
                        .description("그 부위의 낱개 가격")
                        .optional());
        fields.add(
                fieldWithPath(prefix + "parts[].required_level")
                        .type(JsonFieldType.NUMBER)
                        .description("살 수 있는 레벨(null = 제한 없음)")
                        .optional());
        fields.add(
                fieldWithPath(prefix + "parts[].sale_status")
                        .type(JsonFieldType.STRING)
                        .description("그 부위의 판매 상태"));
        fields.add(
                fieldWithPath(prefix + "parts_price_total")
                        .type(JsonFieldType.NUMBER)
                        .description("든 부위의 낱개 가격 합 — 묶음 가격과 견줘 보라고 준다"));
        fields.add(
                fieldWithPath(prefix + "created_at")
                        .type(JsonFieldType.STRING)
                        .description("등록 시각(UTC)"));
        fields.add(
                fieldWithPath(prefix + "modified_at")
                        .type(JsonFieldType.STRING)
                        .description("수정 시각(UTC)")
                        .optional());
        return fields;
    }

    private static FieldDescriptor[] single() {
        List<FieldDescriptor> fields = new ArrayList<>();
        fields.add(fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"));
        fields.add(fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"));
        fields.addAll(bundleFields("value."));
        return fields.toArray(FieldDescriptor[]::new);
    }

    private static FieldDescriptor[] requestFields() {
        return new FieldDescriptor[] {
            fieldWithPath("name").type(JsonFieldType.STRING).description("이름(한국어) — 필수, 50자"),
            fieldWithPath("name_en")
                    .type(JsonFieldType.STRING)
                    .description("이름(en) — 판매 중이 되려면 필요. name_ar·name_ja·name_zh 도 같은 모양")
                    .optional(),
            fieldWithPath("description")
                    .type(JsonFieldType.STRING)
                    .description("설명(한국어, 2000자). description_en·_ar·_ja·_zh 도 같은 모양")
                    .optional(),
            fieldWithPath("price").type(JsonFieldType.NUMBER).description("묶음 가격(다이아) — 필수, 1 이상"),
            fieldWithPath("sort_order")
                    .type(JsonFieldType.NUMBER)
                    .description("정렬 순서(0 이상) — 비우면 등록 0·수정 그대로")
                    .optional(),
            fieldWithPath("part_ids")
                    .type(JsonFieldType.ARRAY)
                    .description(
                            "든 부위의 ID — 꼭 보낸다(없으면 []). 수정에서는 보낸 목록으로 통째로 바꾼다. 10개까지,"
                                    + " 같은 부위 두 번 안 됨, 다이아 구매(PURCHASE) 부위만, 슬롯마다 하나")
        };
    }

    @Test
    @DisplayName("GET /api/internal/avatar/bundles : 목록")
    void search() throws Exception {
        when(service.search(AvatarSaleStatus.ON_SALE, "봄", 0, 20))
                .thenReturn(
                        new AvatarBundlePageResponse(
                                List.of(bundle(AvatarSaleStatus.ON_SALE)),
                                0,
                                20,
                                1,
                                1,
                                true,
                                true));

        List<FieldDescriptor> fields = new ArrayList<>();
        fields.add(fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"));
        fields.add(fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"));
        fields.add(
                fieldWithPath("value.content")
                        .type(JsonFieldType.ARRAY)
                        .description("묶음 목록 — 정렬 순서 → ID 순"));
        fields.addAll(bundleFields("value.content[]."));
        fields.add(fieldWithPath("value.page").type(JsonFieldType.NUMBER).description("쪽 번호(0부터)"));
        fields.add(fieldWithPath("value.size").type(JsonFieldType.NUMBER).description("쪽 크기"));
        fields.add(
                fieldWithPath("value.total_elements")
                        .type(JsonFieldType.NUMBER)
                        .description("전체 건수"));
        fields.add(
                fieldWithPath("value.total_pages")
                        .type(JsonFieldType.NUMBER)
                        .description("전체 쪽 수"));
        fields.add(fieldWithPath("value.first").type(JsonFieldType.BOOLEAN).description("첫 쪽인가"));
        fields.add(fieldWithPath("value.last").type(JsonFieldType.BOOLEAN).description("마지막 쪽인가"));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE)
                                .queryParam("sale_status", "ON_SALE")
                                .queryParam("keyword", "봄")
                                .queryParam("page", "0")
                                .queryParam("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.content[0].id").value(4))
                .andExpect(jsonPath("$.value.content[0].parts[0].part_id").value(31))
                .andExpect(jsonPath("$.value.content[0].parts_price_total").value(90))
                .andExpect(jsonPath("$.value.total_elements").value(1))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타묶음-01. 목록",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 묶음(한 벌) 목록 — 판매 상태로 거르고"
                                                                + " 이름(5개 언어, 대소문자 무시)으로"
                                                                + " 찾는다. 정렬은 정렬 순서 → ID. 캐시에"
                                                                + " 담지 않는다")
                                                .queryParameters(
                                                        parameterWithName("sale_status")
                                                                .description(
                                                                        "판매 상태(DRAFT·ON_SALE·ENDED)")
                                                                .optional(),
                                                        parameterWithName("keyword")
                                                                .description("이름 검색어")
                                                                .optional(),
                                                        parameterWithName("page")
                                                                .description("쪽 번호(0부터, 기본 0)")
                                                                .optional(),
                                                        parameterWithName("size")
                                                                .description("쪽 크기(기본 20, 최대 100)")
                                                                .optional())
                                                .responseFields(
                                                        fields.toArray(FieldDescriptor[]::new))
                                                .build())));
    }

    @Test
    @DisplayName("POST /api/internal/avatar/bundles : 등록")
    void create() throws Exception {
        when(service.create(any())).thenReturn(bundle(AvatarSaleStatus.DRAFT));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(BASE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.id").value(4))
                .andExpect(jsonPath("$.value.sale_status").value("DRAFT"))
                .andExpect(jsonPath("$.value.part_ids[1]").value(44))
                .andExpect(jsonPath("$.value", hasKey("name_ja")))
                .andExpect(jsonPath("$.value.parts[1]", hasKey("required_level")))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타묶음-02. 등록",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 묶음 등록 — 늘 준비 중(DRAFT)으로 시작한다. 거절: 요청"
                                                            + " 형식 400 121102 · 10개 초과 400 121161 ·"
                                                            + " 같은 부위 두 번 400 121162 · 없는 부위 400"
                                                            + " 121163 · 다이아 구매 부위가 아님 400 121164 ·"
                                                            + " 같은 슬롯의 부위 둘 400 121165"
                                                            + " (value.part_ids)")
                                                .requestFields(requestFields())
                                                .responseFields(single())
                                                .build())));
        verify(service)
                .create(
                        new AvatarBundleRequest(
                                "봄 나들이 한 벌",
                                "Spring outfit",
                                null,
                                null,
                                null,
                                "봄에 입는 한 벌",
                                null,
                                null,
                                null,
                                null,
                                80,
                                1,
                                List.of(31L, 44L)));
    }

    @Test
    @DisplayName("GET /api/internal/avatar/bundles/{id} : 상세")
    void get() throws Exception {
        when(service.get(4L)).thenReturn(bundle(AvatarSaleStatus.ON_SALE));

        mockMvc.perform(RestDocumentationRequestBuilders.get(BASE + "/{id}", 4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.price").value(80))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타묶음-03. 상세",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description("아바타 묶음 상세 — 없으면 404 121160")
                                                .pathParameters(
                                                        parameterWithName("id")
                                                                .description("묶음 ID"))
                                                .responseFields(single())
                                                .build())));
    }

    @Test
    @DisplayName("PUT /api/internal/avatar/bundles/{id} : 수정")
    void update() throws Exception {
        when(service.update(eq(4L), any())).thenReturn(bundle(AvatarSaleStatus.ON_SALE));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put(BASE + "/{id}", 4)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.id").value(4))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타묶음-04. 수정",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 묶음 수정 — 든 부위는 보낸 목록으로 통째로"
                                                                + " 바꾼다. 판매 상태는 바꾸지 않는다. 판매"
                                                                + " 중인 묶음은 고친 뒤에도 판매 조건을 지켜야"
                                                                + " 한다(400 121167, value.missing)")
                                                .pathParameters(
                                                        parameterWithName("id")
                                                                .description("묶음 ID"))
                                                .requestFields(requestFields())
                                                .responseFields(single())
                                                .build())));
    }

    @Test
    @DisplayName("DELETE /api/internal/avatar/bundles/{id} : 삭제")
    void delete() throws Exception {
        mockMvc.perform(RestDocumentationRequestBuilders.delete(BASE + "/{id}", 4))
                .andExpect(status().isOk())
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타묶음-05. 삭제",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 묶음 삭제 — 준비 중인 묶음만. 판매한 적이 있으면"
                                                                + " 409 121168")
                                                .pathParameters(
                                                        parameterWithName("id")
                                                                .description("묶음 ID"))
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"))
                                                .build())));
        verify(service).delete(4L);
    }

    @Test
    @DisplayName("PUT /api/internal/avatar/bundles/{id}/status : 판매 상태 변경")
    void changeStatus() throws Exception {
        when(service.changeStatus(4L, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE)))
                .thenReturn(bundle(AvatarSaleStatus.ON_SALE));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put(BASE + "/{id}/status", 4)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"sale_status\": \"ON_SALE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.sale_status").value("ON_SALE"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타묶음-06. 판매 상태 변경",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "판매 상태 변경 — DRAFT → ON_SALE, ON_SALE ↔"
                                                            + " ENDED 만(그 밖은 400 121166). 같은 상태는"
                                                            + " 그대로 성공. ON_SALE 로 바꿀 때 판매 조건을"
                                                            + " 본다(400 121167 — value.missing:"
                                                            + " NAME_KO·NAME_EN·PRICE·PARTS(든 부위 2개"
                                                            + " 미만)·PARTS_ON_SALE(판매 중이 아닌 부위 —"
                                                            + " value.part_ids))")
                                                .pathParameters(
                                                        parameterWithName("id")
                                                                .description("묶음 ID"))
                                                .requestFields(
                                                        fieldWithPath("sale_status")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "바꿀 판매"
                                                                            + " 상태(DRAFT·ON_SALE·ENDED)"))
                                                .responseFields(single())
                                                .build())));
    }

    @Test
    @DisplayName("거절은 4xx 와 value 로 나간다 — 판매 조건 400 {missing, part_ids}, 판매한 묶음 삭제 409, 없는 묶음 404")
    void rejections() throws Exception {
        when(service.changeStatus(eq(4L), any()))
                .thenThrow(
                        AvatarException.of(
                                AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                                new Object[] {"NAME_EN, PARTS_ON_SALE"},
                                "missing",
                                List.of("NAME_EN", "PARTS_ON_SALE"),
                                "part_ids",
                                List.of(44L)));
        doThrow(
                        AvatarException.of(
                                AvatarError.BUNDLE_DELETE_NOT_DRAFT, null, "sale_status", "ENDED"))
                .when(service)
                .delete(4L);
        when(service.get(99L)).thenThrow(AvatarException.of(AvatarError.BUNDLE_NOT_FOUND));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put(BASE + "/{id}/status", 4)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"sale_status\": \"ON_SALE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121167"))
                .andExpect(jsonPath("$.value.missing[1]").value("PARTS_ON_SALE"))
                .andExpect(jsonPath("$.value.part_ids[0]").value(44));
        mockMvc.perform(RestDocumentationRequestBuilders.delete(BASE + "/{id}", 4))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("121168"))
                .andExpect(jsonPath("$.value.sale_status").value("ENDED"));
        mockMvc.perform(RestDocumentationRequestBuilders.get(BASE + "/{id}", 99))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121160"));
    }

    @Test
    @DisplayName("요청 형식 오류는 400 121102 — 이름·가격·part_ids 없음, 가격 0, 모르는 판매 상태")
    void invalidRequests() throws Exception {
        for (String body :
                List.of(
                        "{\"price\": 80, \"part_ids\": []}",
                        "{\"name\": \"한 벌\", \"part_ids\": []}",
                        "{\"name\": \"한 벌\", \"price\": 80}",
                        "{\"name\": \"한 벌\", \"price\": 0, \"part_ids\": []}",
                        "{\"name\": \"한 벌\", \"price\": 80, \"sort_order\": -1, \"part_ids\": []}",
                        "{\"name\": \"한 벌\", \"price\": 80, \"part_ids\": [31, null]}")) {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"));
        }
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE)
                                .queryParam("sale_status", "SOLD"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
        verifyNoInteractions(service);
    }
}
