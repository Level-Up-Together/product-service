package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import static com.epages.restdocs.apispec.ResourceDocumentation.headerWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.parameterWithName;
import static com.epages.restdocs.apispec.ResourceDocumentation.resource;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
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
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarShopService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCanvasResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogBundleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse.Balance;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSkinColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRef;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearableLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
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
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = AvatarShopController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@ActiveProfiles("test")
@DisplayName("AvatarShopController 테스트")
class AvatarShopControllerTest {

    private static final String TAG = "Avatar";
    private static final String USER_ID = "user-1";
    private static final String KEY = "0f8fad5b-d9cb-469f-a165-70867728950e";
    private static final String CDN = "https://images.level-up-together.com/avatar/part/";

    @Autowired MockMvc mockMvc;
    @MockitoBean AvatarShopService shopService;
    @MockitoBean AvatarPurchaseService purchaseService;

    private static AvatarCatalogResponse catalog() {
        Map<AvatarGender, List<AvatarSlotRef>> defaults = new EnumMap<>(AvatarGender.class);
        defaults.put(AvatarGender.MALE, List.of(new AvatarSlotRef(AvatarSlot.BODY, 1L)));
        defaults.put(AvatarGender.FEMALE, List.of(new AvatarSlotRef(AvatarSlot.BODY, 2L)));
        AvatarCatalogPartResponse hoodie =
                new AvatarCatalogPartResponse(
                        31L,
                        AvatarSlot.TOP,
                        "초록 후드",
                        "풀밭 색 후드",
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE,
                        3,
                        30,
                        5,
                        null,
                        false,
                        true,
                        false,
                        List.of(
                                new AvatarWearableLayerResponse(
                                        AvatarGender.UNISEX,
                                        AvatarDirection.FRONT,
                                        AvatarLayerPosition.TOP,
                                        90,
                                        CDN + "7d0a4c52-91be-4c1f-8f3e-2a6b5c4d3e2f.png",
                                        null,
                                        new AvatarContentBounds(120, 96, 270, 190)),
                                new AvatarWearableLayerResponse(
                                        AvatarGender.UNISEX,
                                        AvatarDirection.SIDE,
                                        AvatarLayerPosition.TOP,
                                        90,
                                        CDN + "1c2d3e4f-5a6b-4c7d-8e9f-0a1b2c3d4e5f.png",
                                        null)));
        AvatarCatalogPartResponse hat =
                new AvatarCatalogPartResponse(
                        44L,
                        AvatarSlot.HAT,
                        "밀짚모자",
                        null,
                        AvatarAcquireType.LEVEL,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        null,
                        null,
                        7,
                        false,
                        false,
                        false,
                        List.of());
        Map<AvatarPaletteType, List<AvatarSkinColorResponse>> palettes =
                new EnumMap<>(AvatarPaletteType.class);
        palettes.put(
                AvatarPaletteType.SKIN,
                List.of(
                        new AvatarSkinColorResponse(1L, "#f6d7c3"),
                        new AvatarSkinColorResponse(3L, "#e8b796")));
        return new AvatarCatalogResponse(
                new AvatarCanvasResponse(391, 300),
                defaults,
                List.of(hoodie, hat),
                List.of(
                        new AvatarCatalogBundleResponse(
                                4L,
                                "봄 나들이 한 벌",
                                null,
                                80,
                                50,
                                List.of(
                                        new AvatarCatalogBundleResponse.BundlePart(31L, 30, true),
                                        new AvatarCatalogBundleResponse.BundlePart(44L, 40, false)),
                                false,
                                false,
                                true)),
                palettes);
    }

    private static FieldDescriptor[] catalogFields() {
        List<FieldDescriptor> fields = new ArrayList<>();
        fields.add(fieldWithPath("code").type(JsonFieldType.STRING).description("응답 코드"));
        fields.add(fieldWithPath("message").type(JsonFieldType.STRING).description("응답 메시지"));
        fields.add(
                fieldWithPath("value.canvas.width")
                        .type(JsonFieldType.NUMBER)
                        .description("캔버스 가로(픽셀)"));
        fields.add(
                fieldWithPath("value.canvas.height")
                        .type(JsonFieldType.NUMBER)
                        .description("캔버스 세로(픽셀)"));
        for (String gender : List.of("MALE", "FEMALE")) {
            fields.add(
                    fieldWithPath("value.defaults." + gender)
                            .type(JsonFieldType.ARRAY)
                            .description(gender + " 의 기본 구성(입혀 보기용) — 슬롯과 상관없이 전체. 키는 늘 있다"));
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
                fieldWithPath("value.parts")
                        .type(JsonFieldType.ARRAY)
                        .description(
                                "판매 중인 부위 전부(기본 제공·레벨 획득·다이아 구매) + 내가 가진 부위(판매가"
                                        + " 끝났어도). 준비 중은 없다. 슬롯 → sort_order → id 순"));
        fields.add(
                fieldWithPath("value.parts[].id").type(JsonFieldType.NUMBER).description("부위 ID"));
        fields.add(
                fieldWithPath("value.parts[].slot").type(JsonFieldType.STRING).description("슬롯"));
        fields.add(
                fieldWithPath("value.parts[].name")
                        .type(JsonFieldType.STRING)
                        .description("이름 — Accept-Language 의 이름(없으면 한국어)"));
        fields.add(
                fieldWithPath("value.parts[].description")
                        .type(JsonFieldType.STRING)
                        .description("설명 — Accept-Language 의 설명(없으면 한국어, 그것도 없으면 null)")
                        .optional());
        fields.add(
                fieldWithPath("value.parts[].acquire_type")
                        .type(JsonFieldType.STRING)
                        .description("얻는 방법 — DEFAULT(기본 제공)·LEVEL(레벨 획득)·PURCHASE(다이아 구매)"));
        fields.add(
                fieldWithPath("value.parts[].sale_status")
                        .type(JsonFieldType.STRING)
                        .description("판매 상태 — ON_SALE·ENDED(가진 부위만)"));
        fields.add(
                fieldWithPath("value.parts[].sort_order")
                        .type(JsonFieldType.NUMBER)
                        .description("정렬 순서"));
        fields.add(
                fieldWithPath("value.parts[].price")
                        .type(JsonFieldType.NUMBER)
                        .description("가격(다이아) — PURCHASE 만, 그 밖은 null")
                        .optional());
        fields.add(
                fieldWithPath("value.parts[].required_level")
                        .type(JsonFieldType.NUMBER)
                        .description("살 수 있는 레벨 — PURCHASE 만(null = 제한 없음)")
                        .optional());
        fields.add(
                fieldWithPath("value.parts[].acquire_level")
                        .type(JsonFieldType.NUMBER)
                        .description("받는 레벨 — LEVEL 만, 그 밖은 null")
                        .optional());
        fields.add(
                fieldWithPath("value.parts[].owned")
                        .type(JsonFieldType.BOOLEAN)
                        .description("가졌는가 — 기본 제공 부위는 늘 true, 비로그인은 기본 제공만 true"));
        fields.add(
                fieldWithPath("value.parts[].locked")
                        .type(JsonFieldType.BOOLEAN)
                        .description("PURCHASE 이고 내 레벨이 required_level 보다 낮다(비로그인은 레벨 1)"));
        fields.add(
                fieldWithPath("value.parts[].purchasable")
                        .type(JsonFieldType.BOOLEAN)
                        .description(
                                "로그인했고·PURCHASE·판매 중·가지지 않음·잠기지 않음. 다이아가 모자란지는 넣지"
                                        + " 않는다(화면이 잔액과 견준다)"));
        fields.add(
                fieldWithPath("value.parts[].layers")
                        .type(JsonFieldType.ARRAY)
                        .description("그 부위의 그림 — 화면이 입혀 본 모습을 직접 포갠다"));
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
                        .description("겹치는 순서(작을수록 뒤)"));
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
                        .description(
                                "그 그림에서 보이는 픽셀이 있는 범위(캔버스 좌표, 양끝 포함) — 목록 칸에 그 부위만"
                                        + " 잘라 크게 보여 주는 데 쓴다. 재지 못한 그림은 null(캔버스 전체로"
                                        + " 본다). 키는 늘 있다")
                        .optional());
        for (String side : List.of("left", "top", "right", "bottom")) {
            fields.add(
                    fieldWithPath("value.parts[].layers[].content_bounds." + side)
                            .type(JsonFieldType.NUMBER)
                            .description("보이는 범위의 " + side + " 끝")
                            .optional());
        }
        fields.add(
                fieldWithPath("value.bundles")
                        .type(JsonFieldType.ARRAY)
                        .description(
                                "판매 중인 묶음(한 벌) 중 든 부위가 모두 판매 중인 것 — slot 과 상관없이 늘"
                                        + " 전체. sort_order → id 순"));
        fields.add(
                fieldWithPath("value.bundles[].id")
                        .type(JsonFieldType.NUMBER)
                        .description("묶음 ID"));
        fields.add(
                fieldWithPath("value.bundles[].name")
                        .type(JsonFieldType.STRING)
                        .description("이름 — Accept-Language 의 이름(없으면 한국어)"));
        fields.add(
                fieldWithPath("value.bundles[].description")
                        .type(JsonFieldType.STRING)
                        .description("설명(없으면 null)")
                        .optional());
        fields.add(
                fieldWithPath("value.bundles[].price")
                        .type(JsonFieldType.NUMBER)
                        .description("묶음 가격(다이아)"));
        fields.add(
                fieldWithPath("value.bundles[].my_price")
                        .type(JsonFieldType.NUMBER)
                        .description(
                                "내가 낼 값 — 묶음 가격에서 이미 가진 부위의 낱개 가격을 뺀 값(0 이상)."
                                        + " 비로그인은 price 와 같다"));
        fields.add(
                fieldWithPath("value.bundles[].parts")
                        .type(JsonFieldType.ARRAY)
                        .description(
                                "묶음에 든 부위 — 그림은 value.parts 에서 part_id 로 찾는다(묶음에 든 부위는"
                                        + " slot 과 상관없이 value.parts 에 실린다)"));
        fields.add(
                fieldWithPath("value.bundles[].parts[].part_id")
                        .type(JsonFieldType.NUMBER)
                        .description("부위 ID"));
        fields.add(
                fieldWithPath("value.bundles[].parts[].price")
                        .type(JsonFieldType.NUMBER)
                        .description("그 부위의 낱개 가격"));
        fields.add(
                fieldWithPath("value.bundles[].parts[].owned")
                        .type(JsonFieldType.BOOLEAN)
                        .description("이미 가졌는가"));
        fields.add(
                fieldWithPath("value.bundles[].owned_all")
                        .type(JsonFieldType.BOOLEAN)
                        .description("든 부위를 모두 가졌다"));
        fields.add(
                fieldWithPath("value.bundles[].locked")
                        .type(JsonFieldType.BOOLEAN)
                        .description("든 부위 중 하나라도 내 레벨이 모자라 잠겼다"));
        fields.add(
                fieldWithPath("value.bundles[].purchasable")
                        .type(JsonFieldType.BOOLEAN)
                        .description("로그인했고·모두 가진 것이 아니고·잠기지 않았다"));
        fields.add(
                fieldWithPath("value.palettes.SKIN")
                        .type(JsonFieldType.ARRAY)
                        .description(
                                "고를 수 있는 피부색(내 아바타 응답과 같은 모양·같은 순서, 비어 있을 수 있다) —"
                                        + " 비로그인·아바타를 만들지 않은 사람의 입혀 보기는 첫 색으로 몸을"
                                        + " 물들인다"));
        fields.add(
                fieldWithPath("value.palettes.SKIN[].id")
                        .type(JsonFieldType.NUMBER)
                        .description("색 ID"));
        fields.add(
                fieldWithPath("value.palettes.SKIN[].color")
                        .type(JsonFieldType.STRING)
                        .description("색 (#rrggbb)"));
        return fields.toArray(FieldDescriptor[]::new);
    }

    @Test
    @DisplayName("GET /api/v1/avatar/catalog : 아바타 상점 목록")
    void getCatalog() throws Exception {
        when(shopService.getCatalog(USER_ID, AvatarSlot.TOP, "ko")).thenReturn(catalog());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/avatar/catalog")
                                .queryParam("slot", "TOP")
                                .with(user(USER_ID))
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(5))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].id").value(1))
                .andExpect(jsonPath("$.value.palettes.SKIN[1].color").value("#e8b796"))
                .andExpect(jsonPath("$.value.canvas.width").value(391))
                .andExpect(jsonPath("$.value.defaults.MALE[0].part_id").value(1))
                .andExpect(jsonPath("$.value.parts[0].length()").value(14))
                .andExpect(jsonPath("$.value.parts[0].id").value(31))
                .andExpect(jsonPath("$.value.parts[0].name").value("초록 후드"))
                .andExpect(jsonPath("$.value.parts[0].price").value(30))
                .andExpect(jsonPath("$.value.parts[0].required_level").value(5))
                .andExpect(jsonPath("$.value.parts[0]", hasKey("acquire_level")))
                .andExpect(jsonPath("$.value.parts[0].acquire_level").value(nullValue()))
                .andExpect(jsonPath("$.value.parts[0].owned").value(false))
                .andExpect(jsonPath("$.value.parts[0].locked").value(true))
                .andExpect(jsonPath("$.value.parts[0].purchasable").value(false))
                .andExpect(jsonPath("$.value.parts[0].layers[0].content_bounds.left").value(120))
                .andExpect(jsonPath("$.value.parts[0].layers[1]", hasKey("content_bounds")))
                .andExpect(jsonPath("$.value.parts[0].layers[1].content_bounds").value(nullValue()))
                // 레벨 획득 부위 — 가격·필요한 레벨 키는 있고 값이 null 이다
                .andExpect(jsonPath("$.value.parts[1]", hasKey("price")))
                .andExpect(jsonPath("$.value.parts[1].price").value(nullValue()))
                .andExpect(jsonPath("$.value.parts[1]", hasKey("required_level")))
                .andExpect(jsonPath("$.value.parts[1]", hasKey("description")))
                .andExpect(jsonPath("$.value.parts[1].acquire_level").value(7))
                .andExpect(jsonPath("$.value.bundles.length()").value(1))
                .andExpect(jsonPath("$.value.bundles[0].length()").value(9))
                .andExpect(jsonPath("$.value.bundles[0].id").value(4))
                .andExpect(jsonPath("$.value.bundles[0].price").value(80))
                .andExpect(jsonPath("$.value.bundles[0].my_price").value(50))
                .andExpect(jsonPath("$.value.bundles[0]", hasKey("description")))
                .andExpect(jsonPath("$.value.bundles[0].parts[0].part_id").value(31))
                .andExpect(jsonPath("$.value.bundles[0].parts[0].owned").value(true))
                .andExpect(jsonPath("$.value.bundles[0].owned_all").value(false))
                .andExpect(jsonPath("$.value.bundles[0].locked").value(false))
                .andExpect(jsonPath("$.value.bundles[0].purchasable").value(true))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "아바타-04. 상점 목록",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 상점 목록(비로그인 허용 — 구경만) — 판매 중인 부위 전부와 내가"
                                                            + " 가진 부위, 입혀 보기용 성별별 기본 구성. 키는 늘 모두"
                                                            + " 싣는다. 잔액은 여기 없다(GET"
                                                            + " /api/v1/diamonds/me). 캐시하지 않는다")
                                                .queryParameters(
                                                        parameterWithName("slot")
                                                                .description(
                                                                        "그 슬롯의 부위만(BODY·HAIR·TOP·"
                                                                            + "BOTTOM·SHOES·HAT)."
                                                                            + " 없으면 전체")
                                                                .optional())
                                                .responseFields(catalogFields())
                                                .build())));
    }

    @Test
    @DisplayName("GET /api/v1/avatar/catalog : 비로그인이면 요청한 사람 없이, slot 이 없으면 전체로 부른다")
    void getCatalogAnonymous() throws Exception {
        when(shopService.getCatalog(isNull(), isNull(), isNull())).thenReturn(catalog());

        mockMvc.perform(RestDocumentationRequestBuilders.get("/api/v1/avatar/catalog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.parts.length()").value(2));

        verify(shopService).getCatalog(null, null, null);
    }

    @Test
    @DisplayName("GET /api/v1/avatar/catalog : 모르는 slot 값은 400 121102")
    void getCatalogUnknownSlot() throws Exception {
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get("/api/v1/avatar/catalog")
                                .queryParam("slot", "WING"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
    }

    @Test
    @DisplayName("POST /api/v1/avatar/parts/{partId}/purchase : 부위 구매")
    void purchase() throws Exception {
        when(purchaseService.purchasePart(USER_ID, 31L, KEY))
                .thenReturn(new AvatarPurchaseResponse(31L, 30, 10, 20, new Balance(0, 15, 15)));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/avatar/parts/{partId}/purchase", 31)
                                .with(user(USER_ID))
                                .header("Idempotency-Key", KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(5))
                .andExpect(jsonPath("$.value.part_id").value(31))
                .andExpect(jsonPath("$.value.paid_price").value(30))
                .andExpect(jsonPath("$.value.blue_spent").value(10))
                .andExpect(jsonPath("$.value.pink_spent").value(20))
                .andExpect(jsonPath("$.value.balance.blue").value(0))
                .andExpect(jsonPath("$.value.balance.pink").value(15))
                .andExpect(jsonPath("$.value.balance.total").value(15))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "아바타-05. 부위 구매",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 부위 구매(로그인 필요, 본문 없음) — 블루 다이아를 먼저 쓰고"
                                                            + " 모자란 만큼 핑크를 쓴다. 산 것은 되돌릴 수 없다. 거절은"
                                                            + " 모두 차감 전이고 value 의 키로 사유를 가른다: 키 형식"
                                                            + " 400 121150 · 같은 키 처리 중 409 121151"
                                                            + " {in_progress} · 없는 부위 404 121152 ·"
                                                            + " 판매 끝 400 121153 · 살 수 없는 종류 400"
                                                            + " 121154 · 이미 보유 409 121155 {owned} ·"
                                                            + " 레벨 부족 403 121156 {required_level,"
                                                            + " level} · 다이아 부족 400 121157"
                                                            + " {shortage, price, balance}")
                                                .pathParameters(
                                                        parameterWithName("partId")
                                                                .description("살 부위 ID"))
                                                .requestHeaders(
                                                        headerWithName("Idempotency-Key")
                                                                .description(
                                                                        "선택. 영숫자·하이픈 8~64자(UUID"
                                                                                + " 권장). 같은 키"
                                                                                + " 재요청은 차감 없이"
                                                                                + " 저장된 결과와 지금"
                                                                                + " 잔액으로 응답한다")
                                                                .optional())
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"),
                                                        fieldWithPath("value.part_id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("산 부위 ID"),
                                                        fieldWithPath("value.paid_price")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("낸 다이아 합계"),
                                                        fieldWithPath("value.blue_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("블루 다이아에서 나간 양"),
                                                        fieldWithPath("value.pink_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("핑크 다이아에서 나간 양"),
                                                        fieldWithPath("value.balance.blue")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("구매 뒤 블루 잔액"),
                                                        fieldWithPath("value.balance.pink")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("구매 뒤 핑크 잔액"),
                                                        fieldWithPath("value.balance.total")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("구매 뒤 합계"))
                                                .build())));
    }

    @Test
    @DisplayName("POST /api/v1/avatar/bundles/{bundleId}/purchase : 묶음 구매")
    void purchaseBundle() throws Exception {
        when(purchaseService.purchaseBundle(USER_ID, 4L, KEY))
                .thenReturn(
                        new AvatarBundlePurchaseResponse(
                                4L, List.of(44L), 50, 10, 40, new Balance(0, 15, 15)));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/avatar/bundles/{bundleId}/purchase", 4)
                                .with(user(USER_ID))
                                .header("Idempotency-Key", KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(6))
                .andExpect(jsonPath("$.value.bundle_id").value(4))
                .andExpect(jsonPath("$.value.granted_part_ids[0]").value(44))
                .andExpect(jsonPath("$.value.paid_price").value(50))
                .andExpect(jsonPath("$.value.blue_spent").value(10))
                .andExpect(jsonPath("$.value.pink_spent").value(40))
                .andExpect(jsonPath("$.value.balance.total").value(15))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "아바타-06. 묶음 구매",
                                preprocessRequest(prettyPrint()),
                                preprocessResponse(prettyPrint()),
                                resource(
                                        ResourceSnippetParameters.builder()
                                                .tag(TAG)
                                                .description(
                                                        "아바타 묶음(한 벌) 구매(로그인 필요, 본문 없음) — 낼 값은 묶음"
                                                            + " 가격에서 이미 가진 부위의 낱개 가격을 뺀 값(0 이상, 그"
                                                            + " 순간 다시 계산)이고 블루 다이아를 먼저 쓴다. 아직 안 가진"
                                                            + " 부위만 받는다. 거절은 모두 차감 전이고 낱개 구매와 같은"
                                                            + " 모양: 키 형식 400 121150 · 같은 키 처리 중 409"
                                                            + " 121151 {in_progress} · 없는 묶음·준비 중"
                                                            + " 404 121170 · 판매 중이 아님(든 부위 중 판매 중이"
                                                            + " 아닌 것 포함) 400 121171 · 모두 가졌다 409"
                                                            + " 121172 {owned} · 든 부위 중 레벨 부족 403"
                                                            + " 121156 {required_level(가장 높은 것),"
                                                            + " level} · 다이아 부족 400 121157"
                                                            + " {shortage, price(내가 낼 값), balance}")
                                                .pathParameters(
                                                        parameterWithName("bundleId")
                                                                .description("살 묶음 ID"))
                                                .requestHeaders(
                                                        headerWithName("Idempotency-Key")
                                                                .description(
                                                                        "선택. 영숫자·하이픈 8~64자. 같은"
                                                                                + " 키 재요청은 차감 없이"
                                                                                + " 저장된 결과와 지금"
                                                                                + " 잔액으로 응답한다")
                                                                .optional())
                                                .responseFields(
                                                        fieldWithPath("code")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 코드"),
                                                        fieldWithPath("message")
                                                                .type(JsonFieldType.STRING)
                                                                .description("응답 메시지"),
                                                        fieldWithPath("value.bundle_id")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("산 묶음 ID"),
                                                        fieldWithPath("value.granted_part_ids")
                                                                .type(JsonFieldType.ARRAY)
                                                                .description(
                                                                        "이번에 새로 받은 부위(이미 가진"
                                                                                + " 것은 빠진다)"),
                                                        fieldWithPath("value.paid_price")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("낸 다이아 합계(0 일 수 있다)"),
                                                        fieldWithPath("value.blue_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("블루 다이아에서 나간 양"),
                                                        fieldWithPath("value.pink_spent")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("핑크 다이아에서 나간 양"),
                                                        fieldWithPath("value.balance.blue")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("구매 뒤 블루 잔액"),
                                                        fieldWithPath("value.balance.pink")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("구매 뒤 핑크 잔액"),
                                                        fieldWithPath("value.balance.total")
                                                                .type(JsonFieldType.NUMBER)
                                                                .description("구매 뒤 합계"))
                                                .build())));
    }

    @Test
    @DisplayName(
            "POST 묶음 구매 : 거절은 4xx 와 value 의 키로 나간다 — 모두 가졌다 409 {owned}, 판매 중 아님 400, 없는 묶음 404")
    void purchaseBundleRejections() throws Exception {
        when(purchaseService.purchaseBundle(eq(USER_ID), eq(4L), any()))
                .thenThrow(
                        AvatarException.of(AvatarError.SHOP_BUNDLE_ALL_OWNED, null, "owned", true))
                .thenThrow(AvatarException.of(AvatarError.SHOP_BUNDLE_NOT_ON_SALE))
                .thenThrow(AvatarException.of(AvatarError.SHOP_BUNDLE_NOT_FOUND));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/avatar/bundles/{bundleId}/purchase", 4)
                                .with(user(USER_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("121172"))
                .andExpect(jsonPath("$.value.owned").value(true));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/avatar/bundles/{bundleId}/purchase", 4)
                                .with(user(USER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121171"));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/avatar/bundles/{bundleId}/purchase", 4)
                                .with(user(USER_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121170"));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/avatar/bundles/{bundleId}/purchase", "abc")
                                .with(user(USER_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
    }

    @Test
    @DisplayName("POST 구매 : Idempotency-Key 헤더가 없으면 키 없이 넘긴다")
    void purchaseWithoutKey() throws Exception {
        when(purchaseService.purchasePart(USER_ID, 31L, null))
                .thenReturn(new AvatarPurchaseResponse(31L, 30, 30, 0, new Balance(5, 0, 5)));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/v1/avatar/parts/{partId}/purchase", 31)
                                .with(user(USER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.pink_spent").value(0));
    }

    @Nested
    @DisplayName("구매 거절은 4xx 와 value 의 키로 나간다")
    class Rejections {

        private org.springframework.test.web.servlet.ResultActions rejected(
                AvatarException exception) throws Exception {
            when(purchaseService.purchasePart(eq(USER_ID), eq(31L), any())).thenThrow(exception);
            return mockMvc.perform(
                            RestDocumentationRequestBuilders.post(
                                            "/api/v1/avatar/parts/{partId}/purchase", 31)
                                    .with(user(USER_ID)))
                    .andExpect(status().is(exception.getStatus().value()))
                    .andExpect(jsonPath("$.code").value(exception.getCode()))
                    .andExpect(jsonPath("$.message").value(exception.getError().messageKey()));
        }

        @Test
        @DisplayName("다이아 부족 400 121157 — shortage·price·balance")
        void insufficient() throws Exception {
            rejected(
                            AvatarException.of(
                                    AvatarError.SHOP_INSUFFICIENT_DIAMONDS,
                                    new Object[] {"12"},
                                    "shortage",
                                    12,
                                    "price",
                                    30,
                                    "balance",
                                    18))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.value.shortage").value(12))
                    .andExpect(jsonPath("$.value.price").value(30))
                    .andExpect(jsonPath("$.value.balance").value(18));
        }

        @Test
        @DisplayName("레벨 부족 403 121156 — required_level·level")
        void levelLocked() throws Exception {
            rejected(
                            AvatarException.of(
                                    AvatarError.SHOP_LEVEL_LOCKED,
                                    new Object[] {"5"},
                                    "required_level",
                                    5,
                                    "level",
                                    3))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.value.required_level").value(5))
                    .andExpect(jsonPath("$.value.level").value(3));
        }

        @Test
        @DisplayName("이미 보유 409 121155 — owned · 같은 키 처리 중 409 121151 — in_progress")
        void conflicts() throws Exception {
            rejected(AvatarException.of(AvatarError.SHOP_ALREADY_OWNED, null, "owned", true))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.value.owned").value(true));
            rejected(AvatarException.of(AvatarError.SHOP_IN_PROGRESS, null, "in_progress", true))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.value.in_progress").value(true));
        }

        @Test
        @DisplayName("없는 부위 404 121152 · 판매 끝 400 121153 · 살 수 없는 종류 400 121154 · 키 형식 400 121150")
        void others() throws Exception {
            rejected(AvatarException.of(AvatarError.SHOP_PART_NOT_FOUND))
                    .andExpect(status().isNotFound());
            rejected(AvatarException.of(AvatarError.SHOP_NOT_ON_SALE))
                    .andExpect(status().isBadRequest());
            rejected(AvatarException.of(AvatarError.SHOP_NOT_PURCHASABLE))
                    .andExpect(status().isBadRequest());
            rejected(AvatarException.of(AvatarError.SHOP_KEY_INVALID))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("부위 ID 가 숫자가 아니면 400 121102")
        void partIdNotNumber() throws Exception {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post(
                                            "/api/v1/avatar/parts/{partId}/purchase", "abc")
                                    .with(user(USER_ID)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("121102"));
        }
    }
}
