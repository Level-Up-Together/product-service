package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessRequest;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.preprocessResponse;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCanvasResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarRenderLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarRenderResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSkinColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRef;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearableLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearablePartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.MyAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.PublicAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.UserAvatarSaveRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = UserAvatarController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@ActiveProfiles("test")
@DisplayName("UserAvatarController 테스트")
class UserAvatarControllerTest {

    private static final String TAG = "Avatar";
    private static final String USER_ID = "user-1";
    private static final String CDN = "https://images.level-up-together.com/avatar/part/";
    private static final String BODY_URL = CDN + "0b6f8c1e-5d2a-4f0e-9a7b-3c1d2e4f5a6b.png";
    private static final String TOP_URL = CDN + "7d0a4c52-91be-4c1f-8f3e-2a6b5c4d3e2f.png";
    private static final String BOTTOM_URL = CDN + "1c2d3e4f-5a6b-4c7d-8e9f-0a1b2c3d4e5f.png";

    private static final String SAVE_BODY =
            """
            {"gender": "FEMALE", "skin_color_id": 3,
             "slots": [{"slot": "TOP", "part_id": 12}, {"slot": "BOTTOM", "part_id": 14}]}
            """;

    @Autowired MockMvc mockMvc;
    @MockitoBean UserAvatarService userAvatarService;

    private static AvatarRenderResponse render() {
        List<AvatarRenderLayerResponse> front =
                List.of(
                        new AvatarRenderLayerResponse(
                                2L,
                                AvatarSlot.BODY,
                                AvatarLayerPosition.BODY,
                                30,
                                BODY_URL,
                                AvatarLayerTint.SKIN),
                        new AvatarRenderLayerResponse(
                                14L,
                                AvatarSlot.BOTTOM,
                                AvatarLayerPosition.BOTTOM,
                                70,
                                BOTTOM_URL,
                                null),
                        new AvatarRenderLayerResponse(
                                12L,
                                AvatarSlot.TOP,
                                AvatarLayerPosition.TOP,
                                90,
                                TOP_URL,
                                null,
                                new AvatarContentBounds(120, 96, 270, 190)));
        return new AvatarRenderResponse(front, front);
    }

    private static MyAvatarResponse mine() {
        Map<AvatarGender, List<AvatarSlotRef>> defaults = new EnumMap<>(AvatarGender.class);
        defaults.put(
                AvatarGender.MALE,
                List.of(
                        new AvatarSlotRef(AvatarSlot.BODY, 1L),
                        new AvatarSlotRef(AvatarSlot.TOP, 12L),
                        new AvatarSlotRef(AvatarSlot.BOTTOM, 14L)));
        defaults.put(
                AvatarGender.FEMALE,
                List.of(
                        new AvatarSlotRef(AvatarSlot.BODY, 2L),
                        new AvatarSlotRef(AvatarSlot.TOP, 12L),
                        new AvatarSlotRef(AvatarSlot.BOTTOM, 14L)));
        Map<AvatarPaletteType, List<AvatarSkinColorResponse>> palettes =
                new EnumMap<>(AvatarPaletteType.class);
        palettes.put(
                AvatarPaletteType.SKIN,
                List.of(
                        new AvatarSkinColorResponse(1L, "#f6d7c3"),
                        new AvatarSkinColorResponse(3L, "#e8b796")));
        return new MyAvatarResponse(
                true,
                true,
                AvatarGender.FEMALE,
                new AvatarSkinColorResponse(3L, "#e8b796"),
                4,
                List.of(
                        new AvatarSlotRef(AvatarSlot.TOP, 12L),
                        new AvatarSlotRef(AvatarSlot.BOTTOM, 14L)),
                render(),
                new AvatarCanvasResponse(391, 300),
                List.of(
                        new AvatarWearablePartResponse(
                                12L,
                                AvatarSlot.TOP,
                                "흰 티",
                                AvatarAcquireType.DEFAULT,
                                AvatarSaleStatus.ON_SALE,
                                0,
                                List.of(
                                        new AvatarWearableLayerResponse(
                                                AvatarGender.FEMALE,
                                                AvatarDirection.FRONT,
                                                AvatarLayerPosition.TOP,
                                                90,
                                                TOP_URL,
                                                null,
                                                new AvatarContentBounds(120, 96, 270, 190))))),
                defaults,
                palettes);
    }

    private static MyAvatarResponse notConfiguredMine() {
        MyAvatarResponse configured = mine();
        return new MyAvatarResponse(
                true,
                false,
                null,
                null,
                0,
                List.of(),
                null,
                configured.canvas(),
                configured.parts(),
                configured.defaults(),
                configured.palettes());
    }

    private static List<FieldDescriptor> renderLayerFields(String prefix, String direction) {
        return List.of(
                fieldWithPath(prefix)
                        .type(JsonFieldType.ARRAY)
                        .description(
                                direction
                                        + " 모습을 그릴 그림 — z_order 가 작은 것부터 그린다(뒤 → 앞, 같으면"
                                        + " part_id 가 작은 것부터)"),
                fieldWithPath(prefix + "[].part_id")
                        .type(JsonFieldType.NUMBER)
                        .description("부위 ID"),
                fieldWithPath(prefix + "[].slot")
                        .type(JsonFieldType.STRING)
                        .description("슬롯 — BODY·HAIR·TOP·BOTTOM·SHOES·HAT"),
                fieldWithPath(prefix + "[].layer_position")
                        .type(JsonFieldType.STRING)
                        .description("겹치는 자리"),
                fieldWithPath(prefix + "[].z_order")
                        .type(JsonFieldType.NUMBER)
                        .description("겹치는 순서(작을수록 뒤)"),
                fieldWithPath(prefix + "[].image_url")
                        .type(JsonFieldType.STRING)
                        .description(
                                "그림 주소(캔버스 전체 크기의 투명 배경 PNG — 그대로 포갠다). 주소는 바뀌지 않는다(같은 주소 ="
                                        + " 같은 그림)"),
                fieldWithPath(prefix + "[].tint")
                        .type(JsonFieldType.STRING)
                        .description(
                                "SKIN 이면 유저의 피부색을 곱하기(multiply)로 입히는 그림, 아니면 null — 키는 늘"
                                        + " 있다. 피부색이 없으면(skin_color null) 입히지 않는다")
                        .optional(),
                fieldWithPath(prefix + "[].content_bounds")
                        .type(JsonFieldType.OBJECT)
                        .description(
                                "그 그림에서 보이는 픽셀이 있는 범위(캔버스 좌표, 양끝 포함) — 재지 못한 그림은"
                                        + " null(캔버스 전체로 본다). 키는 늘 있다")
                        .optional(),
                fieldWithPath(prefix + "[].content_bounds.left")
                        .type(JsonFieldType.NUMBER)
                        .description("보이는 범위의 왼쪽 끝")
                        .optional(),
                fieldWithPath(prefix + "[].content_bounds.top")
                        .type(JsonFieldType.NUMBER)
                        .description("보이는 범위의 위쪽 끝")
                        .optional(),
                fieldWithPath(prefix + "[].content_bounds.right")
                        .type(JsonFieldType.NUMBER)
                        .description("보이는 범위의 오른쪽 끝(포함)")
                        .optional(),
                fieldWithPath(prefix + "[].content_bounds.bottom")
                        .type(JsonFieldType.NUMBER)
                        .description("보이는 범위의 아래쪽 끝(포함)")
                        .optional());
    }

    private static List<FieldDescriptor> avatarStateFields() {
        List<FieldDescriptor> fields = new ArrayList<>();
        fields.add(
                fieldWithPath("value.configured")
                        .type(JsonFieldType.BOOLEAN)
                        .description(
                                "성별을 고르고 저장한 적이 있는가. false 면 gender·skin_color·render 는 null,"
                                        + " version 은 0"));
        fields.add(
                fieldWithPath("value.gender")
                        .type(JsonFieldType.STRING)
                        .description("성별 — MALE·FEMALE")
                        .optional());
        fields.add(
                fieldWithPath("value.skin_color")
                        .type(JsonFieldType.OBJECT)
                        .description(
                                "입힐 피부색 — 고른 색. 만든 아바타가 색을 고르지 않았으면 색 목록의 첫 색으로"
                                        + " 채워서 준다(저장된 값은 그대로). 색 목록이 비었거나 아바타를"
                                        + " 만들지 않았으면 null")
                        .optional());
        fields.add(
                fieldWithPath("value.skin_color.id")
                        .type(JsonFieldType.NUMBER)
                        .description("색 ID")
                        .optional());
        fields.add(
                fieldWithPath("value.skin_color.color")
                        .type(JsonFieldType.STRING)
                        .description("색 (#rrggbb)")
                        .optional());
        fields.add(
                fieldWithPath("value.version")
                        .type(JsonFieldType.NUMBER)
                        .description("저장할 때마다 1 오른다(만들기 전에는 0)"));
        fields.add(
                fieldWithPath("value.render")
                        .type(JsonFieldType.OBJECT)
                        .description(
                                "저장한 모습을 그릴 그림 목록(방향별). 고르지 않은 몸·머리카락은 그 성별의 기본 제공"
                                        + " 부위로 채워서 준다(판매 중 먼저, 없으면 판매 끝난 것)")
                        .optional());
        fields.addAll(renderLayerFields("value.render.front", "정면"));
        fields.addAll(renderLayerFields("value.render.side", "옆(왼쪽을 보는)"));
        fields.add(
                fieldWithPath("value.canvas.width")
                        .type(JsonFieldType.NUMBER)
                        .description("캔버스 가로(픽셀)"));
        fields.add(
                fieldWithPath("value.canvas.height")
                        .type(JsonFieldType.NUMBER)
                        .description("캔버스 세로(픽셀)"));
        return fields;
    }

    private static FieldDescriptor[] myFields() {
        List<FieldDescriptor> fields = new ArrayList<>();
        fields.add(fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"));
        fields.add(fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"));
        fields.add(
                fieldWithPath("value.available")
                        .type(JsonFieldType.BOOLEAN)
                        .description(
                                "새로 만들 수 있는가 — 남·녀 각각 몸·상의·하의의 기본 제공 부위(판매 중, 그 성별 그림"
                                        + " 있음)가 있다. false 면 화면은 아바타 입구를 보여 주지 않는다. 이미"
                                        + " 만든 아바타의 표시·저장과는 상관없다"));
        fields.addAll(avatarStateFields());
        fields.add(
                fieldWithPath("value.slots")
                        .type(JsonFieldType.ARRAY)
                        .description("저장한 구성 그대로(슬롯 순서) — 채운 몸·머리카락은 여기 없다"));
        fields.add(
                fieldWithPath("value.slots[].slot").type(JsonFieldType.STRING).description("슬롯"));
        fields.add(
                fieldWithPath("value.slots[].part_id")
                        .type(JsonFieldType.NUMBER)
                        .description("입은 부위 ID"));
        fields.add(
                fieldWithPath("value.parts")
                        .type(JsonFieldType.ARRAY)
                        .description(
                                "내가 입을 수 있는 부위 전부 = 기본 제공 부위(판매 중·판매 끝) + 내가 가진 부위. 부위 →"
                                        + " sort_order → id 순"));
        fields.add(
                fieldWithPath("value.parts[].id").type(JsonFieldType.NUMBER).description("부위 ID"));
        fields.add(
                fieldWithPath("value.parts[].slot").type(JsonFieldType.STRING).description("슬롯"));
        fields.add(
                fieldWithPath("value.parts[].name")
                        .type(JsonFieldType.STRING)
                        .description("이름 — Accept-Language 의 이름(없으면 한국어)"));
        fields.add(
                fieldWithPath("value.parts[].acquire_type")
                        .type(JsonFieldType.STRING)
                        .description("얻는 방법 — DEFAULT(기본 제공)·LEVEL(레벨 획득)·PURCHASE(다이아 구매)"));
        fields.add(
                fieldWithPath("value.parts[].sale_status")
                        .type(JsonFieldType.STRING)
                        .description("판매 상태 — ON_SALE·ENDED (준비 중은 오지 않는다)"));
        fields.add(
                fieldWithPath("value.parts[].sort_order")
                        .type(JsonFieldType.NUMBER)
                        .description("정렬 순서"));
        fields.add(
                fieldWithPath("value.parts[].layers")
                        .type(JsonFieldType.ARRAY)
                        .description("그 부위의 그림 — 화면이 입어 보는 모습을 직접 포갤 때 쓴다"));
        fields.add(
                fieldWithPath("value.parts[].layers[].gender")
                        .type(JsonFieldType.STRING)
                        .description("MALE·FEMALE·UNISEX(공용)"));
        fields.add(
                fieldWithPath("value.parts[].layers[].direction")
                        .type(JsonFieldType.STRING)
                        .description("FRONT(정면)·SIDE(왼쪽을 보는 옆모습)"));
        fields.add(
                fieldWithPath("value.parts[].layers[].layer_position")
                        .type(JsonFieldType.STRING)
                        .description("겹치는 자리"));
        fields.add(
                fieldWithPath("value.parts[].layers[].z_order")
                        .type(JsonFieldType.NUMBER)
                        .description("겹치는 순서"));
        fields.add(
                fieldWithPath("value.parts[].layers[].image_url")
                        .type(JsonFieldType.STRING)
                        .description("그림 주소"));
        fields.add(
                fieldWithPath("value.parts[].layers[].tint")
                        .type(JsonFieldType.STRING)
                        .description("SKIN 또는 null (키는 늘 있다)")
                        .optional());
        fields.add(
                fieldWithPath("value.parts[].layers[].content_bounds")
                        .type(JsonFieldType.OBJECT)
                        .description("그 그림에서 보이는 픽셀의 범위 또는 null (키는 늘 있다)")
                        .optional());
        for (String side : List.of("left", "top", "right", "bottom")) {
            fields.add(
                    fieldWithPath("value.parts[].layers[].content_bounds." + side)
                            .type(JsonFieldType.NUMBER)
                            .description("보이는 범위의 " + side + " 끝(캔버스 좌표, 양끝 포함)")
                            .optional());
        }
        for (String gender : List.of("MALE", "FEMALE")) {
            fields.add(
                    fieldWithPath("value.defaults." + gender)
                            .type(JsonFieldType.ARRAY)
                            .description(
                                    gender
                                            + " 의 기본 구성 — 슬롯마다 기본 제공 + 판매 중 부위 중 sort_order 가"
                                            + " 가장 작은 것(그 성별 그림이 있는 것만). 기본 부위가 없는 슬롯은"
                                            + " 빠진다"));
            fields.add(
                    fieldWithPath("value.defaults." + gender + "[].slot")
                            .type(JsonFieldType.STRING)
                            .description("슬롯"));
            fields.add(
                    fieldWithPath("value.defaults." + gender + "[].part_id")
                            .type(JsonFieldType.NUMBER)
                            .description("부위 ID"));
        }
        fields.add(
                fieldWithPath("value.palettes.SKIN")
                        .type(JsonFieldType.ARRAY)
                        .description("고를 수 있는 피부색(순서대로) — 비어 있을 수 있다"));
        fields.add(
                fieldWithPath("value.palettes.SKIN[].id")
                        .type(JsonFieldType.NUMBER)
                        .description("색 ID — 저장 요청의 skin_color_id"));
        fields.add(
                fieldWithPath("value.palettes.SKIN[].color")
                        .type(JsonFieldType.STRING)
                        .description("색 (#rrggbb)"));
        return fields.toArray(FieldDescriptor[]::new);
    }

    @Test
    @DisplayName("GET /api/v1/avatar/me : 내 아바타")
    void getMine() throws Exception {
        when(userAvatarService.getMine(USER_ID, "ko")).thenReturn(mine());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/avatar/me")
                                .with(user(USER_ID))
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.available").value(true))
                .andExpect(jsonPath("$.value.configured").value(true))
                .andExpect(jsonPath("$.value.gender").value("FEMALE"))
                .andExpect(jsonPath("$.value.skin_color.color").value("#e8b796"))
                .andExpect(jsonPath("$.value.version").value(4))
                .andExpect(jsonPath("$.value.slots[0].part_id").value(12))
                .andExpect(jsonPath("$.value.render.front[0].tint").value("SKIN"))
                .andExpect(jsonPath("$.value.render.front[2].z_order").value(90))
                // 보이는 범위 — 재 둔 그림은 값, 재지 못한 그림은 null 인데 키는 늘 있다
                .andExpect(jsonPath("$.value.render.front[2].content_bounds.left").value(120))
                .andExpect(jsonPath("$.value.render.front[2].content_bounds.bottom").value(190))
                .andExpect(
                        jsonPath(
                                "$.value.render.front[0]",
                                org.hamcrest.Matchers.hasKey("content_bounds")))
                .andExpect(
                        jsonPath("$.value.render.front[0].content_bounds")
                                .value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.value.parts[0].layers[0].content_bounds.top").value(96))
                .andExpect(jsonPath("$.value.canvas.width").value(391))
                .andExpect(jsonPath("$.value.parts[0].name").value("흰 티"))
                .andExpect(jsonPath("$.value.defaults.MALE[0].part_id").value(1))
                .andExpect(jsonPath("$.value.palettes.SKIN[1].id").value(3))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "아바타-01. 내 아바타 조회",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "내 아바타(로그인 필요) — 저장한 구성과 그릴 그림, 그리고 꾸미기 화면이"
                                                            + " 쓰는 것(입을 수 있는 부위·성별별 기본 구성·고를 수 있는"
                                                            + " 색). 키는 늘 모두 싣는다(값이 null·빈 배열이어도)."
                                                            + " 만들기 전이면 configured false ·"
                                                            + " gender·skin_color·render null ·"
                                                            + " version 0 · slots []")
                                                .responseFields(myFields())
                                                .build())));
    }

    @Test
    @DisplayName(
            "GET /api/v1/avatar/me : 만들기 전 — 키는 모두 있고 gender·skin_color·render 는 null, slots 는 빈"
                    + " 배열")
    void getMineNotConfigured() throws Exception {
        when(userAvatarService.getMine(USER_ID, null)).thenReturn(notConfiguredMine());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/avatar/me")
                                .with(user(USER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(11))
                .andExpect(jsonPath("$.value.available").value(true))
                .andExpect(jsonPath("$.value.configured").value(false))
                .andExpect(jsonPath("$.value", org.hamcrest.Matchers.hasKey("gender")))
                .andExpect(jsonPath("$.value.gender").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.value", org.hamcrest.Matchers.hasKey("skin_color")))
                .andExpect(jsonPath("$.value.skin_color").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.value.version").value(0))
                .andExpect(jsonPath("$.value.slots").isEmpty())
                .andExpect(jsonPath("$.value", org.hamcrest.Matchers.hasKey("render")))
                .andExpect(jsonPath("$.value.render").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.value.parts.length()").value(1))
                .andExpect(jsonPath("$.value.defaults.FEMALE.length()").value(3))
                .andExpect(jsonPath("$.value.palettes.SKIN.length()").value(2));
    }

    @Test
    @DisplayName("PUT /api/v1/avatar/me : 내 아바타 저장")
    void save() throws Exception {
        when(userAvatarService.save(eq(USER_ID), any(), eq("ko"))).thenReturn(mine());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.put("/api/v1/avatar/me")
                                .with(user(USER_ID))
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(SAVE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.version").value(4))
                .andExpect(jsonPath("$.value.slots.length()").value(2))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "아바타-02. 내 아바타 저장",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "내 아바타 저장(로그인 필요) — 통째로 저장한다(부분 저장 없음, 보낸"
                                                            + " 것이 전부 — 예전에 입은 부위는 지워진다). 성공하면"
                                                            + " version 이 1 오르고 응답은 조회와 같은 모양(저장 뒤"
                                                            + " 상태). 판매가 끝났어도 가진 부위·기본 제공 부위는 입을 수"
                                                            + " 있다. 기본 구성이 준비됐는지(available)는 보지"
                                                            + " 않는다. 하나라도 걸리면 전체를 거절한다(아무것도 바꾸지"
                                                            + " 않는다): 요청 형식 400 121102 · 성별 없음·모르는"
                                                            + " 값 400 121141 · 색 목록에 없는 색 400"
                                                            + " 121142 · 같은 슬롯 두 번 400 121143 · 아직"
                                                            + " 쓰지 않는 슬롯 400 121144 · TOP·BOTTOM 비움"
                                                            + " 400 121145 · 없는 부위·준비 중 부위 404"
                                                            + " 121146 · 부위가 그 슬롯용이 아님 400 121147 ·"
                                                            + " 가지지 않은 부위 403 121148 · 그 성별의"
                                                            + " 그림(정면·옆모습)이 없는 부위 400 121149")
                                                .requestFields(
                                                        fieldWithPath("gender")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "성별 — MALE·FEMALE (필수)"),
                                                        fieldWithPath("skin_color_id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description(
                                                                        "피부색 — palettes.SKIN 의 id"
                                                                            + " 또는 null(고르지 않음)")
                                                                .optional(),
                                                        fieldWithPath("slots")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description(
                                                                        "입을 부위(필수). TOP·BOTTOM 은 꼭"
                                                                            + " 있어야 한다. BODY·HAIR 는"
                                                                            + " 보내지 않아도 된다(그릴 때 기본"
                                                                            + " 제공 부위로 채운다)."
                                                                            + " SHOES·HAT 은 선택"),
                                                        fieldWithPath("slots[].slot")
                                                                .type(JsonFieldType.STRING)
                                                                .description(
                                                                        "슬롯 — BODY·HAIR·TOP·BOTTOM·SHOES·HAT"),
                                                        fieldWithPath("slots[].part_id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("입을 부위 ID"))
                                                .responseFields(myFields())
                                                .build())));
        verify(userAvatarService)
                .save(
                        USER_ID,
                        new UserAvatarSaveRequest(
                                "FEMALE",
                                3L,
                                List.of(
                                        new AvatarSlotRequest(AvatarSlot.TOP, 12L),
                                        new AvatarSlotRequest(AvatarSlot.BOTTOM, 14L))),
                        "ko");
    }

    @Test
    @DisplayName("GET /api/v1/avatars/{userId} : 남의 아바타")
    void getPublic() throws Exception {
        when(userAvatarService.getPublic(isNull(), eq("user-2")))
                .thenReturn(
                        new PublicAvatarResponse(
                                true,
                                AvatarGender.FEMALE,
                                new AvatarSkinColorResponse(3L, "#e8b796"),
                                4,
                                render(),
                                new AvatarCanvasResponse(391, 300)));

        List<FieldDescriptor> fields = new ArrayList<>();
        fields.add(fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"));
        fields.add(fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"));
        fields.addAll(avatarStateFields());

        // 비로그인으로 부른다 — 요청한 사람은 null
        mockMvc.perform(RestDocumentationRequestBuilders.get("/api/v1/avatars/{userId}", "user-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(6))
                .andExpect(jsonPath("$.value.configured").value(true))
                .andExpect(jsonPath("$.value.gender").value("FEMALE"))
                .andExpect(jsonPath("$.value.skin_color.id").value(3))
                .andExpect(jsonPath("$.value.version").value(4))
                .andExpect(jsonPath("$.value.render.front.length()").value(3))
                .andExpect(jsonPath("$.value.render.side[0].layer_position").value("BODY"))
                .andExpect(jsonPath("$.value.canvas.height").value(300))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "아바타-03. 남의 아바타 조회",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "남의 아바타(비로그인 허용) — 그릴 것만 준다(가진 부위·색 목록 없음)."
                                                            + " 아바타가 없는 경우는 모두 200 + configured"
                                                            + " false · gender·skin_color·render"
                                                            + " null · version 0: 아바타를 만들지 않은 유저 ·"
                                                            + " 없는 유저 · 로그인한 내가 차단한 유저. 저장된 아바타가"
                                                            + " 있으면 기본 구성이 준비됐는지와 상관없이 그려 준다")
                                                .pathParameters(
                                                        parameterWithName("userId")
                                                                .description("아바타를 볼 유저 ID"))
                                                .responseFields(
                                                        fields.toArray(FieldDescriptor[]::new))
                                                .build())));
    }

    @Test
    @DisplayName("GET /api/v1/avatars/{userId} : 로그인했으면 요청한 사람을 넘긴다 · 아바타가 없으면 키는 모두 있고 값만 비어 있다")
    void getPublicNotConfigured() throws Exception {
        when(userAvatarService.getPublic(USER_ID, "user-2"))
                .thenReturn(PublicAvatarResponse.notConfigured(new AvatarCanvasResponse(391, 300)));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/avatars/{userId}", "user-2")
                                .with(user(USER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(6))
                .andExpect(jsonPath("$.value.configured").value(false))
                .andExpect(jsonPath("$.value", org.hamcrest.Matchers.hasKey("gender")))
                .andExpect(jsonPath("$.value.gender").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.value", org.hamcrest.Matchers.hasKey("skin_color")))
                .andExpect(jsonPath("$.value.version").value(0))
                .andExpect(jsonPath("$.value", org.hamcrest.Matchers.hasKey("render")))
                .andExpect(jsonPath("$.value.render").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.value.canvas.width").value(391));
        verify(userAvatarService).getPublic(USER_ID, "user-2");
    }

    @Nested
    @DisplayName("저장 거절은 4xx 와 12114x 코드로 나간다")
    class Rejections {

        private void rejectedWith(AvatarException exception, int status, String code)
                throws Exception {
            when(userAvatarService.save(eq(USER_ID), any(), any())).thenThrow(exception);

            mockMvc.perform(
                            RestDocumentationRequestBuilders.put("/api/v1/avatar/me")
                                    .with(user(USER_ID))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(SAVE_BODY))
                    .andExpect(status().is(status))
                    .andExpect(jsonPath("$.code").value(code))
                    .andExpect(jsonPath("$.message").value(exception.getError().messageKey()));
        }

        @Test
        @DisplayName("가지지 않은 부위 403 121148 — value 에 걸린 슬롯과 부위")
        void notOwned() throws Exception {
            rejectedWith(
                    AvatarException.of(
                            AvatarError.ME_PART_NOT_OWNED, null, "slot", "SHOES", "part_id", 17L),
                    403,
                    "121148");
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put("/api/v1/avatar/me")
                                    .with(user(USER_ID))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(SAVE_BODY))
                    .andExpect(jsonPath("$.value.slot").value("SHOES"))
                    .andExpect(jsonPath("$.value.part_id").value(17));
        }

        @Test
        @DisplayName("없는 부위 404 121146 · 성별 400 121141 · 상의·하의 비움 400 121145")
        void others() throws Exception {
            rejectedWith(
                    AvatarException.of(
                            AvatarError.ME_PART_NOT_FOUND, null, "slot", "TOP", "part_id", 999L),
                    404,
                    "121146");
            rejectedWith(
                    AvatarException.of(AvatarError.ME_GENDER_INVALID, null, "gender", null),
                    400,
                    "121141");
            rejectedWith(
                    AvatarException.of(
                            AvatarError.ME_REQUIRED_SLOT_MISSING,
                            null,
                            "missing_slots",
                            List.of("BOTTOM")),
                    400,
                    "121145");
        }

        @Test
        @DisplayName("요청 형식 오류는 400 121102 — slots 없음, 모르는 슬롯, part_id 없음")
        void invalidRequest() throws Exception {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put("/api/v1/avatar/me")
                                    .with(user(USER_ID))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"gender\":\"MALE\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("slots"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put("/api/v1/avatar/me")
                                    .with(user(USER_ID))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"gender\":\"MALE\",\"slots\":[{\"slot\":\"WING\","
                                                    + "\"part_id\":1}]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("slots[0].slot"));
            mockMvc.perform(
                            RestDocumentationRequestBuilders.put("/api/v1/avatar/me")
                                    .with(user(USER_ID))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            "{\"gender\":\"MALE\",\"slots\":[{\"slot\":\"TOP\"}]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"))
                    .andExpect(jsonPath("$.value.field").value("slots[0].part_id"));
            verifyNoInteractions(userAvatarService);
        }
    }
}
