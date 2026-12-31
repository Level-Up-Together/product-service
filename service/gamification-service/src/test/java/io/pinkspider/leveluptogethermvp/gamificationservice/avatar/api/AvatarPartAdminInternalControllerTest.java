package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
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
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.partWithName;
import static org.springframework.restdocs.request.RequestDocumentation.requestParts;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import com.epages.restdocs.apispec.SimpleType;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartImageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse.ContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartLayerRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = AvatarPartAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("AvatarPartAdminInternalController 테스트")
class AvatarPartAdminInternalControllerTest {

    private static final String TAG = "Avatar - Admin Internal";
    private static final String BASE = "/api/internal/avatar/parts";
    private static final String CDN = "https://images.level-up-together.com/avatar/part/";
    private static final String BODY_URL = CDN + "0b6f8c1e-5d2a-4f0e-9a7b-3c1d2e4f5a6b.png";
    private static final String DETAIL_URL = CDN + "7d0a4c52-91be-4c1f-8f3e-2a6b5c4d3e2f.png";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @MockitoBean AvatarPartAdminService avatarPartAdminService;
    @MockitoBean AvatarPartImageService avatarPartImageService;

    /** 몸 아이템 — 피부색을 입히는 몸 그림과 그 위에 얹는 그림을 함께 가진다 */
    private static AvatarPartResponse response(AvatarSaleStatus saleStatus) {
        return new AvatarPartResponse(
                12L,
                AvatarSlot.BODY,
                "기본 몸",
                "Basic body",
                "جسم أساسي",
                "基本の体",
                "基础身体",
                "처음부터 갖고 있는 몸",
                "The body everyone starts with",
                null,
                null,
                null,
                AvatarAcquireType.PURCHASE,
                30,
                5,
                null,
                saleStatus,
                1,
                List.of(
                        new AvatarPartLayerResponse(
                                101L,
                                AvatarGender.MALE,
                                AvatarDirection.FRONT,
                                AvatarLayerPosition.BODY,
                                30,
                                AvatarLayerTint.SKIN,
                                BODY_URL),
                        new AvatarPartLayerResponse(
                                102L,
                                AvatarGender.MALE,
                                AvatarDirection.FRONT,
                                AvatarLayerPosition.BODY_DETAIL,
                                40,
                                null,
                                DETAIL_URL)),
                LocalDateTime.of(2026, 12, 31, 1, 0),
                LocalDateTime.of(2026, 12, 31, 2, 0));
    }

    private static AvatarPartRequest request() {
        return new AvatarPartRequest(
                AvatarSlot.BODY,
                "기본 몸",
                "Basic body",
                "جسم أساسي",
                "基本の体",
                "基础身体",
                "처음부터 갖고 있는 몸",
                "The body everyone starts with",
                null,
                null,
                null,
                AvatarAcquireType.PURCHASE,
                30,
                5,
                null,
                1,
                List.of(
                        new AvatarPartLayerRequest(
                                AvatarGender.MALE,
                                AvatarDirection.FRONT,
                                AvatarLayerPosition.BODY,
                                BODY_URL),
                        new AvatarPartLayerRequest(
                                AvatarGender.MALE,
                                AvatarDirection.FRONT,
                                AvatarLayerPosition.BODY_DETAIL,
                                DETAIL_URL)));
    }

    private static FieldDescriptor[] partFields(String prefix) {
        return new FieldDescriptor[] {
            fieldWithPath(prefix + "id").type(JsonFieldType.NUMBER).description("아바타 아이템 ID"),
            fieldWithPath(prefix + "slot")
                    .type(JsonFieldType.STRING)
                    .description("부위 — BODY(몸)·HAIR(머리카락)·TOP(상의)·BOTTOM(하의)·SHOES(신발)·HAT(모자)"),
            fieldWithPath(prefix + "name").type(JsonFieldType.STRING).description("이름(ko, 대표 값)"),
            fieldWithPath(prefix + "name_en")
                    .type(JsonFieldType.STRING)
                    .description("이름(en) — 판매 중이 되려면 필수")
                    .optional(),
            fieldWithPath(prefix + "name_ar")
                    .type(JsonFieldType.STRING)
                    .description("이름(ar)")
                    .optional(),
            fieldWithPath(prefix + "name_ja")
                    .type(JsonFieldType.STRING)
                    .description("이름(ja)")
                    .optional(),
            fieldWithPath(prefix + "name_zh")
                    .type(JsonFieldType.STRING)
                    .description("이름(zh, 간체)")
                    .optional(),
            fieldWithPath(prefix + "description")
                    .type(JsonFieldType.STRING)
                    .description("설명(ko)")
                    .optional(),
            fieldWithPath(prefix + "description_en")
                    .type(JsonFieldType.STRING)
                    .description("설명(en)")
                    .optional(),
            fieldWithPath(prefix + "description_ar")
                    .type(JsonFieldType.STRING)
                    .description("설명(ar)")
                    .optional(),
            fieldWithPath(prefix + "description_ja")
                    .type(JsonFieldType.STRING)
                    .description("설명(ja)")
                    .optional(),
            fieldWithPath(prefix + "description_zh")
                    .type(JsonFieldType.STRING)
                    .description("설명(zh, 간체)")
                    .optional(),
            fieldWithPath(prefix + "acquire_type")
                    .type(JsonFieldType.STRING)
                    .description("얻는 방법 — DEFAULT(기본 제공)·LEVEL(레벨 획득)·PURCHASE(다이아 구매)"),
            fieldWithPath(prefix + "price")
                    .type(JsonFieldType.NUMBER)
                    .description("다이아 가격 — PURCHASE 일 때만, 그 밖에는 null")
                    .optional(),
            fieldWithPath(prefix + "required_level")
                    .type(JsonFieldType.NUMBER)
                    .description("이 레벨부터 살 수 있다 — PURCHASE 일 때만, null = 제한 없음")
                    .optional(),
            fieldWithPath(prefix + "acquire_level")
                    .type(JsonFieldType.NUMBER)
                    .description("이 레벨이 되면 받는다 — LEVEL 일 때만, 그 밖에는 null")
                    .optional(),
            fieldWithPath(prefix + "sale_status")
                    .type(JsonFieldType.STRING)
                    .description("판매 상태 — DRAFT(준비 중)·ON_SALE(판매 중)·ENDED(판매 끝)"),
            fieldWithPath(prefix + "sort_order")
                    .type(JsonFieldType.NUMBER)
                    .description("정렬 순서(부위 안에서, 작은 값 먼저)"),
            fieldWithPath(prefix + "layers")
                    .type(JsonFieldType.ARRAY)
                    .description("그림 목록 — 겹치는 순서(z_order) → 방향 → 성별 순"),
            fieldWithPath(prefix + "layers[].id").type(JsonFieldType.NUMBER).description("그림 ID"),
            fieldWithPath(prefix + "layers[].gender")
                    .type(JsonFieldType.STRING)
                    .description("성별 — MALE·FEMALE·UNISEX(공용)"),
            fieldWithPath(prefix + "layers[].direction")
                    .type(JsonFieldType.STRING)
                    .description("방향 — FRONT(정면)·SIDE(옆모습)"),
            fieldWithPath(prefix + "layers[].layer_position")
                    .type(JsonFieldType.STRING)
                    .description(
                            "겹치는 자리 — 몸은 BODY(몸)·BODY_DETAIL(몸 위에 얹는 얼굴 생김새·속옷), 머리카락은"
                                + " HAIR_BACK·HAIR_FRONT, 신발은 SHOES·SHOES_OVER, 그 밖은 부위와 같은 이름"),
            fieldWithPath(prefix + "layers[].z_order")
                    .type(JsonFieldType.NUMBER)
                    .description("겹치는 순서 숫자(작을수록 뒤) — 화면은 이 값으로 정렬해 그린다"),
            fieldWithPath(prefix + "layers[].tint")
                    .type(JsonFieldType.STRING)
                    .description("입히는 색 — 피부색을 입히는 자리(BODY)면 SKIN, 아니면 null. 키는 늘 있다(자리에서 서버가 정한다)")
                    .optional(),
            fieldWithPath(prefix + "layers[].image_url")
                    .type(JsonFieldType.STRING)
                    .description("그림 주소(캔버스 전체 크기의 투명 배경 PNG)"),
            fieldWithPath(prefix + "layers[].content_bounds")
                    .type(JsonFieldType.OBJECT)
                    .description(
                            "그 그림에서 보이는 픽셀이 있는 범위(캔버스 좌표, 양끝 포함) — 목록 칸에 그 부위만 잘라 크게 보여 주는 데 쓴다. 재지"
                                    + " 못한 그림은 null(캔버스 전체로 본다). 키는 늘 있다")
                    .optional(),
            fieldWithPath(prefix + "layers[].content_bounds.left")
                    .type(JsonFieldType.NUMBER)
                    .description("보이는 범위의 왼쪽 끝")
                    .optional(),
            fieldWithPath(prefix + "layers[].content_bounds.top")
                    .type(JsonFieldType.NUMBER)
                    .description("보이는 범위의 위쪽 끝")
                    .optional(),
            fieldWithPath(prefix + "layers[].content_bounds.right")
                    .type(JsonFieldType.NUMBER)
                    .description("보이는 범위의 오른쪽 끝(포함)")
                    .optional(),
            fieldWithPath(prefix + "layers[].content_bounds.bottom")
                    .type(JsonFieldType.NUMBER)
                    .description("보이는 범위의 아래쪽 끝(포함)")
                    .optional(),
            fieldWithPath(prefix + "created_at")
                    .type(JsonFieldType.STRING)
                    .description("생성 일시(UTC)"),
            fieldWithPath(prefix + "modified_at")
                    .type(JsonFieldType.STRING)
                    .description("수정 일시(UTC)")
                    .optional()
        };
    }

    private static FieldDescriptor[] withEnvelope(FieldDescriptor[] fields) {
        List<FieldDescriptor> all = new ArrayList<>();
        all.add(fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"));
        all.add(fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"));
        all.addAll(List.of(fields));
        return all.toArray(FieldDescriptor[]::new);
    }

    private static FieldDescriptor[] singleResponseFields() {
        return withEnvelope(partFields("value."));
    }

    private static FieldDescriptor[] requestFields() {
        return new FieldDescriptor[] {
            fieldWithPath("slot")
                    .type(JsonFieldType.STRING)
                    .description(
                            "부위 — BODY·HAIR·TOP·BOTTOM·SHOES·HAT 만 등록할 수 있다(그 밖은 400 121103)."
                                    + " 수정에서는 지금 값과 같아야 한다(다르면 400 121104)"),
            fieldWithPath("name").type(JsonFieldType.STRING).description("이름(ko, 필수, 50자)"),
            fieldWithPath("name_en")
                    .type(JsonFieldType.STRING)
                    .description("이름(en, 50자)")
                    .optional(),
            fieldWithPath("name_ar")
                    .type(JsonFieldType.STRING)
                    .description("이름(ar, 50자)")
                    .optional(),
            fieldWithPath("name_ja")
                    .type(JsonFieldType.STRING)
                    .description("이름(ja, 50자)")
                    .optional(),
            fieldWithPath("name_zh")
                    .type(JsonFieldType.STRING)
                    .description("이름(zh 간체, 50자)")
                    .optional(),
            fieldWithPath("description")
                    .type(JsonFieldType.STRING)
                    .description("설명(ko, 2000자)")
                    .optional(),
            fieldWithPath("description_en")
                    .type(JsonFieldType.STRING)
                    .description("설명(en, 2000자)")
                    .optional(),
            fieldWithPath("description_ar")
                    .type(JsonFieldType.STRING)
                    .description("설명(ar, 2000자)")
                    .optional(),
            fieldWithPath("description_ja")
                    .type(JsonFieldType.STRING)
                    .description("설명(ja, 2000자)")
                    .optional(),
            fieldWithPath("description_zh")
                    .type(JsonFieldType.STRING)
                    .description("설명(zh 간체, 2000자)")
                    .optional(),
            fieldWithPath("acquire_type")
                    .type(JsonFieldType.STRING)
                    .description("얻는 방법 — DEFAULT·LEVEL·PURCHASE"),
            fieldWithPath("price")
                    .type(JsonFieldType.NUMBER)
                    .description("다이아 가격(0 이상) — PURCHASE 일 때만 저장한다(그 밖에는 보내도 버린다)")
                    .optional(),
            fieldWithPath("required_level")
                    .type(JsonFieldType.NUMBER)
                    .description("이 레벨부터 살 수 있다(1 이상) — PURCHASE 일 때만 저장한다")
                    .optional(),
            fieldWithPath("acquire_level")
                    .type(JsonFieldType.NUMBER)
                    .description("이 레벨이 되면 받는다(1 이상) — LEVEL 일 때만 저장한다")
                    .optional(),
            fieldWithPath("sort_order")
                    .type(JsonFieldType.NUMBER)
                    .description("정렬 순서(0 이상). 비우면 등록 = 0, 수정 = 그대로")
                    .optional(),
            fieldWithPath("layers")
                    .type(JsonFieldType.ARRAY)
                    .description("그림 목록(필수 — 없으면 빈 배열, 최대 24장). 수정은 보낸 목록으로 통째로 바꾼다"),
            fieldWithPath("layers[].gender")
                    .type(JsonFieldType.STRING)
                    .description(
                            "성별 — MALE·FEMALE·UNISEX. 같은 방향·자리에 UNISEX 와 MALE/FEMALE 을 함께 둘 수"
                                    + " 없다(400 121110)"),
            fieldWithPath("layers[].direction")
                    .type(JsonFieldType.STRING)
                    .description("방향 — FRONT·SIDE"),
            fieldWithPath("layers[].layer_position")
                    .type(JsonFieldType.STRING)
                    .description(
                            "겹치는 자리 — 부위가 허용하는 자리만(400 121109): BODY→BODY·BODY_DETAIL,"
                                    + " HAIR→HAIR_BACK·HAIR_FRONT, TOP→TOP, BOTTOM→BOTTOM,"
                                    + " SHOES→SHOES·SHOES_OVER, HAT→HAT. 같은 (성별, 방향, 자리)는 한 장(400"
                                    + " 121108)"),
            fieldWithPath("layers[].image_url")
                    .type(JsonFieldType.STRING)
                    .description("그림 주소 — 그림 올리기 API(POST /images)가 준 주소만(아니면 400 121107)")
        };
    }

    @Test
    @DisplayName("GET /api/internal/avatar/parts : 목록")
    void search() throws Exception {
        when(avatarPartAdminService.search(AvatarSlot.BODY, AvatarSaleStatus.ON_SALE, "몸", 0, 20))
                .thenReturn(
                        new AvatarPartPageResponse(
                                List.of(response(AvatarSaleStatus.ON_SALE)),
                                0,
                                20,
                                1,
                                1,
                                true,
                                true));

        List<FieldDescriptor> fields = new ArrayList<>();
        fields.add(fieldWithPath("value.content").type(JsonFieldType.ARRAY).description("아이템 목록"));
        fields.addAll(List.of(partFields("value.content[].")));
        fields.add(
                fieldWithPath("value.page").type(JsonFieldType.NUMBER).description("페이지 번호(0부터)"));
        fields.add(fieldWithPath("value.size").type(JsonFieldType.NUMBER).description("페이지 크기"));
        fields.add(
                fieldWithPath("value.total_elements")
                        .type(JsonFieldType.NUMBER)
                        .description("전체 건수"));
        fields.add(
                fieldWithPath("value.total_pages")
                        .type(JsonFieldType.NUMBER)
                        .description("전체 페이지 수"));
        fields.add(fieldWithPath("value.first").type(JsonFieldType.BOOLEAN).description("첫 페이지인가"));
        fields.add(
                fieldWithPath("value.last").type(JsonFieldType.BOOLEAN).description("마지막 페이지인가"));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(BASE)
                                .queryParam("slot", "BODY")
                                .queryParam("sale_status", "ON_SALE")
                                .queryParam("keyword", "몸")
                                .queryParam("page", "0")
                                .queryParam("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.content[0].id").value(12))
                .andExpect(jsonPath("$.value.content[0].layers[0].z_order").value(30))
                .andExpect(jsonPath("$.value.content[0].layers[0].tint").value("SKIN"))
                .andExpect(jsonPath("$.value.total_elements").value(1))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타아이템-01. 목록",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 아이템(부위) 목록 — 부위·판매 상태로 거르고 이름(5개 언어,"
                                                            + " 대소문자 무시)으로 찾는다. 정렬은"
                                                            + " 부위(BODY·HAIR·TOP·BOTTOM·SHOES·HAT"
                                                            + " 순) → sort_order → id 로 고정. 줄마다 그림을"
                                                            + " 함께 싣고 캐시에 담지 않는다. 값 형식 오류 400"
                                                            + " 121102 — Admin Backend 전용")
                                                .queryParameters(
                                                        parameterWithName("slot")
                                                                .type(SimpleType.STRING)
                                                                .description("부위, 비우면 전체")
                                                                .optional(),
                                                        parameterWithName("sale_status")
                                                                .type(SimpleType.STRING)
                                                                .description(
                                                                        "판매 상태 DRAFT / ON_SALE /"
                                                                                + " ENDED, 비우면 전체")
                                                                .optional(),
                                                        parameterWithName("keyword")
                                                                .type(SimpleType.STRING)
                                                                .description(
                                                                        "이름 검색어(5개 언어 이름의 부분 일치)")
                                                                .optional(),
                                                        parameterWithName("page")
                                                                .type(SimpleType.INTEGER)
                                                                .description("페이지 번호(0부터, 기본 0)")
                                                                .optional(),
                                                        parameterWithName("size")
                                                                .type(SimpleType.INTEGER)
                                                                .description(
                                                                        "페이지 크기(기본 20, 최대 100)")
                                                                .optional())
                                                .responseFields(
                                                        withEnvelope(
                                                                fields.toArray(
                                                                        FieldDescriptor[]::new)))
                                                .build())));
    }

    @Test
    @DisplayName("GET /api/internal/avatar/parts : 값을 비우면 거르지 않고 기본 페이지로 조회한다")
    void searchDefaults() throws Exception {
        when(avatarPartAdminService.search(null, null, null, 0, 20))
                .thenReturn(new AvatarPartPageResponse(List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(RestDocumentationRequestBuilders.get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.content").isEmpty());
    }

    @Test
    @DisplayName("POST /api/internal/avatar/parts : 등록")
    void create() throws Exception {
        when(avatarPartAdminService.create(any())).thenReturn(response(AvatarSaleStatus.DRAFT));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(BASE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.id").value(12))
                .andExpect(jsonPath("$.value.sale_status").value("DRAFT"))
                // 색을 입히지 않는 자리도 tint 키는 있다(null)
                .andExpect(
                        jsonPath("$.value.layers[1].tint").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.value.layers[1]", org.hamcrest.Matchers.hasKey("tint")))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타아이템-02. 등록",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 아이템 등록 — 판매 상태는 늘 준비 중(DRAFT)으로 시작한다."
                                                            + " 준비 중에는 그림·영어 이름·가격이 없어도 된다(판매 중으로"
                                                            + " 바꿀 때 본다). 거절: 요청 형식 400 121102 ·"
                                                            + " 열리지 않은 부위 400 121103 · 숫자 범위 400"
                                                            + " 121105 · 그림 규칙 400 121107~121110")
                                                .requestFields(requestFields())
                                                .responseFields(singleResponseFields())
                                                .build())));
        verify(avatarPartAdminService).create(eq(request()));
    }

    @Test
    @DisplayName("GET /api/internal/avatar/parts/{id} : 상세")
    void get() throws Exception {
        when(avatarPartAdminService.get(12L)).thenReturn(response(AvatarSaleStatus.ON_SALE));

        mockMvc.perform(RestDocumentationRequestBuilders.get(BASE + "/{id}", 12))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.slot").value("BODY"))
                .andExpect(jsonPath("$.value.layers[1].layer_position").value("BODY_DETAIL"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타아이템-03. 상세",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description("아바타 아이템 상세 — 없으면 404 121101")
                                                .pathParameters(
                                                        parameterWithName("id")
                                                                .description("아바타 아이템 ID"))
                                                .responseFields(singleResponseFields())
                                                .build())));
    }

    @Test
    @DisplayName("PUT /api/internal/avatar/parts/{id} : 수정")
    void update() throws Exception {
        when(avatarPartAdminService.update(eq(12L), any()))
                .thenReturn(response(AvatarSaleStatus.ON_SALE));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put(BASE + "/{id}", 12)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.sale_status").value("ON_SALE"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타아이템-04. 수정",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 아이템 수정 — 그림 목록은 보낸 것으로 통째로 바꾸고, 어느"
                                                            + " 아이템도 쓰지 않게 된 그림 파일은 저장 뒤에 지운다. 판매"
                                                            + " 상태는 바꾸지 않는다. 거절: 없음 404 121101 · 부위"
                                                            + " 변경 400 121104 · 판매한 적 있는 무료 아이템을"
                                                            + " 다이아 구매로 400 121106 · 판매 중인데 판매 조건이"
                                                            + " 깨짐 400 121112(value.missing) · 그 밖은"
                                                            + " 등록과 같다")
                                                .pathParameters(
                                                        parameterWithName("id")
                                                                .description("아바타 아이템 ID"))
                                                .requestFields(requestFields())
                                                .responseFields(singleResponseFields())
                                                .build())));
        verify(avatarPartAdminService).update(12L, request());
    }

    @Test
    @DisplayName("DELETE /api/internal/avatar/parts/{id} : 삭제")
    void delete() throws Exception {
        mockMvc.perform(RestDocumentationRequestBuilders.delete(BASE + "/{id}", 12))
                .andExpect(status().isOk())
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타아이템-05. 삭제",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 아이템 삭제 — 준비 중(DRAFT)인 아이템만. 판매 중·판매 끝은"
                                                            + " 409 121113(판매 끝으로 바꿔 둔다), 없음 404"
                                                            + " 121101. 그 아이템만 쓰던 그림 파일은 저장 뒤에 지운다")
                                                .pathParameters(
                                                        parameterWithName("id")
                                                                .description("아바타 아이템 ID"))
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"),
                                                        fieldWithPath("value")
                                                                .type(JsonFieldType.NULL)
                                                                .description("없음")
                                                                .optional())
                                                .build())));
        verify(avatarPartAdminService).delete(12L);
    }

    @Test
    @DisplayName("PUT /api/internal/avatar/parts/{id}/status : 판매 상태 변경")
    void changeStatus() throws Exception {
        when(avatarPartAdminService.changeStatus(
                        12L, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE)))
                .thenReturn(response(AvatarSaleStatus.ON_SALE));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put(BASE + "/{id}/status", 12)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"sale_status\":\"ON_SALE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.sale_status").value("ON_SALE"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타아이템-06. 판매 상태 변경",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "판매 상태 변경 — DRAFT → ON_SALE, ON_SALE ↔"
                                                            + " ENDED 만 된다(그 밖은 400 121111, 준비 중으로는"
                                                            + " 되돌릴 수 없다). 같은 상태로의 요청은 그대로 성공."
                                                            + " ON_SALE 로 바꿀 때 모자란 항목이 있으면 400"
                                                            + " 121112 이고 value.missing 에 항목 이름"
                                                            + "(NAME_KO·NAME_EN·LAYER_MALE_FRONT·"
                                                            + "LAYER_MALE_SIDE·LAYER_FEMALE_FRONT·"
                                                            + "LAYER_FEMALE_SIDE·PRICE·ACQUIRE_LEVEL)을"
                                                            + " 싣는다. 없음 404 121101")
                                                .pathParameters(
                                                        parameterWithName("id")
                                                                .description("아바타 아이템 ID"))
                                                .requestFields(
                                                        fieldWithPath("sale_status")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "바꿀 판매 상태 —"
                                                                            + " DRAFT·ON_SALE·ENDED"))
                                                .responseFields(singleResponseFields())
                                                .build())));
    }

    @Test
    @DisplayName("POST /api/internal/avatar/parts/images : 그림 올리기")
    void uploadImage() throws Exception {
        when(avatarPartImageService.upload(any()))
                .thenReturn(
                        new AvatarPartImageUploadResponse(
                                BODY_URL, 391, 300, 18_342L, new ContentBounds(132, 38, 259, 294)));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.multipart(BASE + "/images")
                                .file(
                                        new MockMultipartFile(
                                                "file",
                                                "body-male-front.png",
                                                "image/png",
                                                new byte[] {1, 2, 3}))
                                .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.url").value(BODY_URL))
                .andExpect(jsonPath("$.value.width").value(391))
                .andExpect(jsonPath("$.value.size_bytes").value(18342))
                .andExpect(jsonPath("$.value.content_bounds.bottom").value(294))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "내부API-아바타아이템-07. 그림 올리기",
                                ResourceSnippetParameters.builder()
                                        .tag(TAG)
                                        .description(
                                                "아바타 아이템 그림 올리기 — 캔버스 전체 크기(기본 391x300)의 투명 배경"
                                                        + " PNG 한 장. 응답의 url 을 등록·수정의"
                                                        + " layers[].image_url 에 넣는다. 거절: 파일 없음"
                                                        + " 400 121120 · PNG 아님(파일 헤더로 판정) 400"
                                                        + " 121121 · 용량 초과(기본 2MB) 400 121122 ·"
                                                        + " 캔버스 크기 다름 400 121123(value 에 기대·실제"
                                                        + " 크기) · 알파 채널 없음 400 121124 · 네 모서리가"
                                                        + " 투명하지 않음 400 121125 · 보이는 픽셀 없음 400"
                                                        + " 121126 · 저장 실패 500 121127"),
                                requestParts(
                                        partWithName("file")
                                                .description("그림 파일 (투명 배경 PNG, 캔버스 전체 크기)")),
                                responseFields(
                                        fieldWithPath("code")
                                                .type(JsonFieldType.STRING)
                                                .description("응답 코드"),
                                        fieldWithPath("message")
                                                .type(JsonFieldType.STRING)
                                                .description("응답 메시지"),
                                        fieldWithPath("value.url")
                                                .type(JsonFieldType.STRING)
                                                .description(
                                                        "그림 주소 — 등록·수정의 layers[].image_url 에 그대로"),
                                        fieldWithPath("value.width")
                                                .type(JsonFieldType.NUMBER)
                                                .description("가로 픽셀(= 캔버스 가로)"),
                                        fieldWithPath("value.height")
                                                .type(JsonFieldType.NUMBER)
                                                .description("세로 픽셀(= 캔버스 세로)"),
                                        fieldWithPath("value.size_bytes")
                                                .type(JsonFieldType.NUMBER)
                                                .description("파일 크기(바이트)"),
                                        fieldWithPath("value.content_bounds.left")
                                                .type(JsonFieldType.NUMBER)
                                                .description("보이는 픽셀(알파 > 0)의 가장 왼쪽 x (포함)"),
                                        fieldWithPath("value.content_bounds.top")
                                                .type(JsonFieldType.NUMBER)
                                                .description("보이는 픽셀의 가장 위 y (포함)"),
                                        fieldWithPath("value.content_bounds.right")
                                                .type(JsonFieldType.NUMBER)
                                                .description("보이는 픽셀의 가장 오른쪽 x (포함)"),
                                        fieldWithPath("value.content_bounds.bottom")
                                                .type(JsonFieldType.NUMBER)
                                                .description("보이는 픽셀의 가장 아래 y (포함) — 발끝 위치"))));
    }

    @Nested
    @DisplayName("거절은 4xx 와 1211xx 코드로 나간다")
    class Rejections {

        @Test
        @DisplayName("없는 아이템 404 121101")
        void notFound() throws Exception {
            when(avatarPartAdminService.get(99L))
                    .thenThrow(AvatarException.of(AvatarError.PART_NOT_FOUND));

            mockMvc.perform(RestDocumentationRequestBuilders.get(BASE + "/{id}", 99))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("121101"))
                    .andExpect(jsonPath("$.message").value("error.avatar.part.not_found"));
        }

        @Test
        @DisplayName("판매 조건이 모자라면 400 121112 — value.missing 에 모자란 항목")
        void notReady() throws Exception {
            when(avatarPartAdminService.changeStatus(eq(12L), any()))
                    .thenThrow(
                            AvatarException.of(
                                    AvatarError.NOT_READY_FOR_SALE,
                                    new Object[] {"NAME_EN, PRICE"},
                                    "missing",
                                    List.of("NAME_EN", "PRICE")));

            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE + "/{id}/status", 12)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"sale_status\":\"ON_SALE\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121112"))
                    .andExpect(jsonPath("$.value.missing[0]").value("NAME_EN"))
                    .andExpect(jsonPath("$.value.missing[1]").value("PRICE"));
        }

        @Test
        @DisplayName("판매한 적이 있는 아이템 삭제는 409 121113")
        void deleteConflict() throws Exception {
            doThrow(AvatarException.of(AvatarError.DELETE_NOT_DRAFT, null, "sale_status", "ENDED"))
                    .when(avatarPartAdminService)
                    .delete(12L);

            mockMvc.perform(RestDocumentationRequestBuilders.delete(BASE + "/{id}", 12))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("121113"))
                    .andExpect(jsonPath("$.value.sale_status").value("ENDED"));
        }

        @Test
        @DisplayName("캔버스 크기가 다른 그림은 400 121123 — value 에 기대 크기와 실제 크기")
        void canvasMismatch() throws Exception {
            when(avatarPartImageService.upload(any()))
                    .thenThrow(
                            AvatarException.of(
                                    AvatarError.IMAGE_CANVAS_MISMATCH,
                                    new Object[] {"391", "300", "512", "512"},
                                    "expected_width",
                                    391,
                                    "expected_height",
                                    300,
                                    "actual_width",
                                    512,
                                    "actual_height",
                                    512));

            mockMvc.perform(
                            RestDocumentationRequestBuilders.multipart(BASE + "/images")
                                    .file(
                                            new MockMultipartFile(
                                                    "file", "a.png", "image/png", new byte[] {1})))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121123"))
                    .andExpect(jsonPath("$.value.expected_width").value(391))
                    .andExpect(jsonPath("$.value.actual_height").value(512));
        }

        @Test
        @DisplayName("그림 저장 실패는 500 121127")
        void saveFailed() throws Exception {
            when(avatarPartImageService.upload(any()))
                    .thenThrow(AvatarException.of(AvatarError.IMAGE_SAVE_FAILED));

            mockMvc.perform(
                            RestDocumentationRequestBuilders.multipart(BASE + "/images")
                                    .file(
                                            new MockMultipartFile(
                                                    "file", "a.png", "image/png", new byte[] {1})))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("121127"));
        }

        @Test
        @DisplayName("file 파트가 없으면 400 121120")
        void missingFile() throws Exception {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.multipart(BASE + "/images")
                                    .contentType(MediaType.MULTIPART_FORM_DATA))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121120"));
            verifyNoInteractions(avatarPartImageService);
        }

        @Test
        @DisplayName("요청 검증 오류는 400 121102 — value.field 에 요청의 필드 이름")
        void invalidBody() throws Exception {
            // 이름이 비었다
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"slot\":\"HAT\",\"name\":\" \","
                                                + "\"acquire_type\":\"DEFAULT\",\"layers\":[]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("name"));
            // 그림 목록을 보내지 않았다
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE + "/{id}", 12)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"slot\":\"HAT\",\"name\":\"모자\","
                                                    + "\"acquire_type\":\"DEFAULT\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("layers"));
            // 그림의 주소가 비었다 — 자바 이름(imageUrl)이 아니라 요청의 이름으로 알려 준다
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"slot\":\"HAT\",\"name\":\"모자\","
                                                + "\"acquire_type\":\"DEFAULT\",\"layers\":[{"
                                                + "\"gender\":\"MALE\",\"direction\":\"FRONT\","
                                                + "\"layer_position\":\"HAT\",\"image_url\":\"\"}]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("layers[0].image_url"));
            // 판매 상태가 비었다
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put(BASE + "/{id}/status", 12)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("sale_status"));
            verifyNoInteractions(avatarPartAdminService);
        }

        @Test
        @DisplayName("본문 형식 오류(모르는 enum 값·JSON 아님)는 400 121102")
        void unreadableBody() throws Exception {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"slot\":\"WING\",\"name\":\"날개\","
                                                + "\"acquire_type\":\"DEFAULT\",\"layers\":[]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("slot"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"slot\":\"HAT\",\"name\":\"모자\","
                                                    + "\"acquire_type\":\"DEFAULT\",\"layers\":[{"
                                                    + "\"gender\":\"BOTH\"}]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.value.field").value("layers[0].gender"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post(BASE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("not json"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value(org.hamcrest.Matchers.nullValue()));
            verifyNoInteractions(avatarPartAdminService);
        }

        @Test
        @DisplayName("쿼리·경로 값의 형식 오류는 400 121102 — 플랫폼 기본은 500 이다")
        void typeMismatch() throws Exception {
            mockMvc.perform(RestDocumentationRequestBuilders.get(BASE).queryParam("slot", "WING"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("slot"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.get(BASE)
                                    .queryParam("sale_status", "SOLD"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.value.field").value("sale_status"));
            mockMvc.perform(RestDocumentationRequestBuilders.get(BASE).queryParam("page", "x"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.value.field").value("page"));
            mockMvc.perform(RestDocumentationRequestBuilders.get(BASE + "/{id}", "abc"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("id"));
            verifyNoInteractions(avatarPartAdminService);
        }
    }
}
