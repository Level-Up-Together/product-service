package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 웹이 읽는 JSON 의 모양을 고정한다 — 필드 이름과 "키는 늘 모두 싣는다" 약속. 웹은 이 계약으로 화면을 만들었다: 키가 빠지거나 이름이 바뀌면 오류 없이 화면만
 * 깨진다. null 을 빼도록 설정한 ObjectMapper 로도 키가 남는지 함께 본다.
 */
@DisplayName("유저 아바타 응답 JSON 계약")
class UserAvatarResponseJsonTest {

    private static final List<String> MY_KEYS =
            List.of(
                    "available",
                    "configured",
                    "gender",
                    "skin_color",
                    "version",
                    "slots",
                    "render",
                    "canvas",
                    "parts",
                    "defaults",
                    "palettes");

    private static final List<String> PUBLIC_KEYS =
            List.of("configured", "gender", "skin_color", "version", "render", "canvas");

    private static ObjectMapper mapper(boolean dropNulls) {
        ObjectMapper mapper = new LmObjectMapper();
        if (dropNulls) {
            mapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        }
        return mapper;
    }

    private static JsonNode json(ObjectMapper mapper, Object value) throws Exception {
        return mapper.readTree(mapper.writeValueAsString(value));
    }

    private static MyAvatarResponse notConfiguredMine() {
        Map<AvatarGender, List<AvatarSlotRef>> defaults = new EnumMap<>(AvatarGender.class);
        defaults.put(AvatarGender.MALE, List.of());
        defaults.put(AvatarGender.FEMALE, List.of());
        Map<AvatarPaletteType, List<AvatarSkinColorResponse>> palettes =
                new EnumMap<>(AvatarPaletteType.class);
        palettes.put(AvatarPaletteType.SKIN, List.of());
        return new MyAvatarResponse(
                false,
                false,
                null,
                null,
                0,
                List.of(),
                null,
                new AvatarCanvasResponse(391, 300),
                List.of(),
                defaults,
                palettes);
    }

    private static AvatarRenderResponse render() {
        return new AvatarRenderResponse(
                List.of(
                        new AvatarRenderLayerResponse(
                                1L,
                                AvatarSlot.BODY,
                                AvatarLayerPosition.BODY,
                                30,
                                "https://cdn/avatar/part/body.png",
                                AvatarLayerTint.SKIN,
                                new AvatarContentBounds(120, 40, 270, 294)),
                        new AvatarRenderLayerResponse(
                                12L,
                                AvatarSlot.TOP,
                                AvatarLayerPosition.TOP,
                                90,
                                "https://cdn/avatar/part/top.png",
                                null)),
                List.of());
    }

    @ParameterizedTest(name = "null 을 빼는 ObjectMapper = {0}")
    @ValueSource(booleans = {false, true})
    @DisplayName("내 아바타 — 만들기 전에도 키가 모두 있다: gender·skin_color·render 는 null, slots·parts 는 빈 배열")
    void myAvatarNotConfigured(boolean dropNulls) throws Exception {
        JsonNode body = json(mapper(dropNulls), notConfiguredMine());

        assertThat(body.fieldNames()).toIterable().containsExactlyElementsOf(MY_KEYS);
        assertThat(body.get("available").isBoolean()).isTrue();
        assertThat(body.get("configured").asBoolean()).isFalse();
        assertThat(body.get("gender").isNull()).isTrue();
        assertThat(body.get("skin_color").isNull()).isTrue();
        assertThat(body.get("version").asInt()).isZero();
        assertThat(body.get("slots").isArray()).isTrue();
        assertThat(body.get("slots")).isEmpty();
        assertThat(body.get("render").isNull()).isTrue();
        assertThat(body.get("canvas").fieldNames()).toIterable().containsExactly("width", "height");
        assertThat(body.get("canvas").get("width").asInt()).isEqualTo(391);
        assertThat(body.get("parts").isArray()).isTrue();
        assertThat(body.get("parts")).isEmpty();
        // 성별 키는 늘 둘 다, 색 종류 키는 SKIN
        assertThat(body.get("defaults").fieldNames())
                .toIterable()
                .containsExactly("MALE", "FEMALE");
        assertThat(body.get("defaults").get("MALE").isArray()).isTrue();
        assertThat(body.get("palettes").fieldNames()).toIterable().containsExactly("SKIN");
        assertThat(body.get("palettes").get("SKIN").isArray()).isTrue();
    }

    @ParameterizedTest(name = "null 을 빼는 ObjectMapper = {0}")
    @ValueSource(booleans = {false, true})
    @DisplayName("내 아바타 — 만든 뒤: 계약의 필드 이름 그대로(snake_case), 그림마다 tint 키가 있다")
    void myAvatarConfigured(boolean dropNulls) throws Exception {
        Map<AvatarGender, List<AvatarSlotRef>> defaults = new EnumMap<>(AvatarGender.class);
        defaults.put(AvatarGender.MALE, List.of(new AvatarSlotRef(AvatarSlot.BODY, 1L)));
        defaults.put(AvatarGender.FEMALE, List.of(new AvatarSlotRef(AvatarSlot.BODY, 2L)));
        Map<AvatarPaletteType, List<AvatarSkinColorResponse>> palettes =
                new EnumMap<>(AvatarPaletteType.class);
        palettes.put(AvatarPaletteType.SKIN, List.of(new AvatarSkinColorResponse(3L, "#e8b796")));
        MyAvatarResponse response =
                new MyAvatarResponse(
                        true,
                        true,
                        AvatarGender.FEMALE,
                        new AvatarSkinColorResponse(3L, "#e8b796"),
                        4,
                        List.of(new AvatarSlotRef(AvatarSlot.TOP, 12L)),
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
                                                        "https://cdn/avatar/part/top.png",
                                                        null)))),
                        defaults,
                        palettes);

        JsonNode body = json(mapper(dropNulls), response);

        assertThat(body.fieldNames()).toIterable().containsExactlyElementsOf(MY_KEYS);
        assertThat(body.get("gender").asText()).isEqualTo("FEMALE");
        assertThat(body.get("skin_color").fieldNames()).toIterable().containsExactly("id", "color");
        assertThat(body.get("slots").get(0).fieldNames())
                .toIterable()
                .containsExactly("slot", "part_id");
        assertThat(body.get("render").fieldNames()).toIterable().containsExactly("front", "side");
        JsonNode bodyLayer = body.get("render").get("front").get(0);
        assertThat(bodyLayer.fieldNames())
                .toIterable()
                .containsExactly(
                        "part_id",
                        "slot",
                        "layer_position",
                        "z_order",
                        "image_url",
                        "tint",
                        "content_bounds");
        // 보이는 범위 — 재 둔 그림은 네 값, 재지 못한 그림은 null 인데 키는 늘 있다
        assertThat(bodyLayer.get("content_bounds").fieldNames())
                .toIterable()
                .containsExactly("left", "top", "right", "bottom");
        assertThat(bodyLayer.get("content_bounds").get("right").asInt()).isEqualTo(270);
        assertThat(body.get("render").get("front").get(1).has("content_bounds")).isTrue();
        assertThat(body.get("render").get("front").get(1).get("content_bounds").isNull()).isTrue();
        assertThat(bodyLayer.get("tint").asText()).isEqualTo("SKIN");
        JsonNode topLayer = body.get("render").get("front").get(1);
        assertThat(topLayer.has("tint")).isTrue();
        assertThat(topLayer.get("tint").isNull()).isTrue();
        assertThat(body.get("render").get("side").isArray()).isTrue();
        JsonNode part = body.get("parts").get(0);
        assertThat(part.fieldNames())
                .toIterable()
                .containsExactly(
                        "id",
                        "slot",
                        "name",
                        "acquire_type",
                        "sale_status",
                        "sort_order",
                        "layers");
        assertThat(part.get("layers").get(0).fieldNames())
                .toIterable()
                .containsExactly(
                        "gender",
                        "direction",
                        "layer_position",
                        "z_order",
                        "image_url",
                        "tint",
                        "content_bounds");
        assertThat(part.get("layers").get(0).get("content_bounds").isNull()).isTrue();
        assertThat(part.get("layers").get(0).get("tint").isNull()).isTrue();
        assertThat(body.get("defaults").get("FEMALE").get(0).fieldNames())
                .toIterable()
                .containsExactly("slot", "part_id");
        assertThat(body.get("palettes").get("SKIN").get(0).fieldNames())
                .toIterable()
                .containsExactly("id", "color");
    }

    @ParameterizedTest(name = "null 을 빼는 ObjectMapper = {0}")
    @ValueSource(booleans = {false, true})
    @DisplayName("남의 아바타 — 아바타가 없는 유저도 키가 모두 있다: configured false · version 0 · 나머지 null")
    void publicAvatarNotConfigured(boolean dropNulls) throws Exception {
        JsonNode body =
                json(
                        mapper(dropNulls),
                        PublicAvatarResponse.notConfigured(new AvatarCanvasResponse(391, 300)));

        assertThat(body.fieldNames()).toIterable().containsExactlyElementsOf(PUBLIC_KEYS);
        assertThat(body.get("configured").asBoolean()).isFalse();
        assertThat(body.get("gender").isNull()).isTrue();
        assertThat(body.get("skin_color").isNull()).isTrue();
        assertThat(body.get("version").asInt()).isZero();
        assertThat(body.get("render").isNull()).isTrue();
        assertThat(body.get("canvas").get("height").asInt()).isEqualTo(300);
    }

    @Test
    @DisplayName("남의 아바타 — 만든 유저: 그릴 것만 있다(가진 부위·색 목록 키가 없다). 피부색을 고르지 않았으면 skin_color 는 null")
    void publicAvatarConfigured() throws Exception {
        JsonNode body =
                json(
                        mapper(true),
                        new PublicAvatarResponse(
                                true,
                                AvatarGender.MALE,
                                null,
                                2,
                                render(),
                                new AvatarCanvasResponse(391, 300)));

        assertThat(body.fieldNames()).toIterable().containsExactlyElementsOf(PUBLIC_KEYS);
        assertThat(body.has("parts")).isFalse();
        assertThat(body.has("palettes")).isFalse();
        assertThat(body.get("skin_color").isNull()).isTrue();
        assertThat(body.get("render").get("front")).hasSize(2);
    }

    @Test
    @DisplayName("저장 요청 — gender · skin_color_id · slots[{slot, part_id}] 로 읽는다")
    void saveRequest() throws Exception {
        UserAvatarSaveRequest request =
                mapper(false)
                        .readValue(
                                """
{"gender": "FEMALE", "skin_color_id": 3,
 "slots": [{"slot": "TOP", "part_id": 12}, {"slot": "BOTTOM", "part_id": 14}]}
""",
                                UserAvatarSaveRequest.class);

        assertThat(request)
                .isEqualTo(
                        new UserAvatarSaveRequest(
                                "FEMALE",
                                3L,
                                List.of(
                                        new AvatarSlotRequest(AvatarSlot.TOP, 12L),
                                        new AvatarSlotRequest(AvatarSlot.BOTTOM, 14L))));
    }
}
