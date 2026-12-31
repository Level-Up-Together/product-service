package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse.ContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 응답 JSON 의 모양 — 필드 이름과 "키는 늘 싣는다" 약속을 고정한다(화면이 이 이름으로 읽는다). */
@DisplayName("아바타 아이템 응답 JSON 계약")
class AvatarPartResponseJsonTest {

    private static AvatarPartLayerResponse layer(AvatarLayerPosition position) {
        return new AvatarPartLayerResponse(
                1L,
                AvatarGender.UNISEX,
                AvatarDirection.SIDE,
                position,
                position.zOrder(),
                position.tint(),
                "https://images.level-up-together.com/avatar/part/a.png");
    }

    @Test
    @DisplayName("그림 — snake_case 이름으로 나가고 tint 는 피부색 자리면 SKIN, 아니면 null 인데 키는 늘 있다")
    void layerJson() throws Exception {
        ObjectMapper mapper = new LmObjectMapper();

        JsonNode body = mapper.readTree(mapper.writeValueAsString(layer(AvatarLayerPosition.BODY)));
        assertThat(body.fieldNames())
                .toIterable()
                .containsExactly(
                        "id",
                        "gender",
                        "direction",
                        "layer_position",
                        "z_order",
                        "tint",
                        "image_url",
                        "content_bounds");
        // 보이는 범위를 재지 못한 그림 — 키는 있고 값이 null 이다
        assertThat(body.get("content_bounds").isNull()).isTrue();
        assertThat(body.get("layer_position").asText()).isEqualTo("BODY");
        assertThat(body.get("z_order").asInt()).isEqualTo(30);
        assertThat(body.get("tint").asText()).isEqualTo("SKIN");

        JsonNode detail =
                mapper.readTree(mapper.writeValueAsString(layer(AvatarLayerPosition.BODY_DETAIL)));
        assertThat(detail.has("tint")).isTrue();
        assertThat(detail.get("tint").isNull()).isTrue();
        assertThat(detail.get("z_order").asInt()).isEqualTo(40);
    }

    @Test
    @DisplayName("null 을 빼도록 설정한 ObjectMapper 로도 tint 키는 남는다")
    void tintSurvivesNonNullMapper() throws Exception {
        ObjectMapper nonNull =
                new LmObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL);

        JsonNode hat = nonNull.readTree(nonNull.writeValueAsString(layer(AvatarLayerPosition.HAT)));

        assertThat(hat.has("tint")).isTrue();
        assertThat(hat.get("tint").isNull()).isTrue();
    }

    @Test
    @DisplayName("색 입히기 값은 SKIN 하나다")
    void tintValues() {
        assertThat(AvatarLayerTint.values()).containsExactly(AvatarLayerTint.SKIN);
    }

    @Test
    @DisplayName("그림 올리기 응답 — size_bytes · content_bounds{left, top, right, bottom}")
    void uploadJson() throws Exception {
        ObjectMapper mapper = new LmObjectMapper();

        JsonNode body =
                mapper.readTree(
                        mapper.writeValueAsString(
                                new AvatarPartImageUploadResponse(
                                        "https://images.level-up-together.com/avatar/part/a.png",
                                        391,
                                        300,
                                        1234L,
                                        new ContentBounds(120, 40, 270, 294))));

        assertThat(body.fieldNames())
                .toIterable()
                .containsExactly("url", "width", "height", "size_bytes", "content_bounds");
        assertThat(body.get("content_bounds").fieldNames())
                .toIterable()
                .containsExactly("left", "top", "right", "bottom");
        assertThat(body.get("content_bounds").get("bottom").asInt()).isEqualTo(294);
    }

    @Test
    @DisplayName("요청은 응답에만 있는 값(id·z_order·tint)을 보내도 무시한다 — 응답의 그림을 그대로 되돌려 보낼 수 있다")
    void requestIgnoresResponseOnlyFields() throws Exception {
        ObjectMapper mapper = new LmObjectMapper();

        AvatarPartLayerRequest request =
                mapper.readValue(
                        mapper.writeValueAsString(layer(AvatarLayerPosition.BODY)),
                        AvatarPartLayerRequest.class);

        assertThat(request)
                .isEqualTo(
                        new AvatarPartLayerRequest(
                                AvatarGender.UNISEX,
                                AvatarDirection.SIDE,
                                AvatarLayerPosition.BODY,
                                "https://images.level-up-together.com/avatar/part/a.png"));
    }
}
