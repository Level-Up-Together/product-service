package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse.Balance;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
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
 * 웹이 읽는 아바타 상점 JSON 의 모양을 고정한다 — 필드 이름과 "키는 늘 모두 싣는다" 약속. 웹은 이 계약으로 상점 화면을 만들었다: 키가 빠지거나 이름이 바뀌면 오류
 * 없이 화면만 깨진다. null 을 빼도록 설정한 ObjectMapper 로도 키가 남는지 함께 본다.
 */
@DisplayName("아바타 상점 응답 JSON 계약")
class AvatarShopResponseJsonTest {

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

    private static AvatarCatalogResponse catalog() {
        Map<AvatarGender, List<AvatarSlotRef>> defaults = new EnumMap<>(AvatarGender.class);
        defaults.put(AvatarGender.MALE, List.of(new AvatarSlotRef(AvatarSlot.BODY, 1L)));
        defaults.put(AvatarGender.FEMALE, List.of());
        Map<AvatarPaletteType, List<AvatarSkinColorResponse>> palettes =
                new EnumMap<>(AvatarPaletteType.class);
        palettes.put(AvatarPaletteType.SKIN, List.of(new AvatarSkinColorResponse(1L, "#f6d7c3")));
        return new AvatarCatalogResponse(
                new AvatarCanvasResponse(391, 300),
                defaults,
                List.of(
                        new AvatarCatalogPartResponse(
                                31L,
                                AvatarSlot.TOP,
                                "초록 후드",
                                null,
                                AvatarAcquireType.PURCHASE,
                                AvatarSaleStatus.ON_SALE,
                                3,
                                30,
                                null,
                                null,
                                false,
                                false,
                                true,
                                List.of(
                                        new AvatarWearableLayerResponse(
                                                AvatarGender.UNISEX,
                                                AvatarDirection.FRONT,
                                                AvatarLayerPosition.TOP,
                                                90,
                                                "https://cdn/avatar/part/top.png",
                                                null,
                                                new AvatarContentBounds(120, 96, 270, 190)),
                                        new AvatarWearableLayerResponse(
                                                AvatarGender.UNISEX,
                                                AvatarDirection.SIDE,
                                                AvatarLayerPosition.TOP,
                                                90,
                                                "https://cdn/avatar/part/top-side.png",
                                                null))),
                        new AvatarCatalogPartResponse(
                                44L,
                                AvatarSlot.HAT,
                                "밀짚모자",
                                "여름 모자",
                                AvatarAcquireType.LEVEL,
                                AvatarSaleStatus.ON_SALE,
                                0,
                                null,
                                null,
                                7,
                                false,
                                false,
                                false,
                                List.of())),
                List.of(),
                palettes);
    }

    @ParameterizedTest(name = "null 을 빼는 ObjectMapper = {0}")
    @ValueSource(booleans = {false, true})
    @DisplayName("목록 — 계약의 필드 이름 그대로이고, 값이 null 인 키(설명·가격·레벨·보이는 범위)도 늘 있다")
    void catalogJson(boolean dropNulls) throws Exception {
        JsonNode body = json(mapper(dropNulls), catalog());

        assertThat(body.fieldNames())
                .toIterable()
                .containsExactly("canvas", "defaults", "parts", "bundles", "palettes");
        assertThat(body.get("palettes").fieldNames()).toIterable().containsExactly("SKIN");
        assertThat(body.get("palettes").get("SKIN").get(0).fieldNames())
                .toIterable()
                .containsExactly("id", "color");
        assertThat(body.get("canvas").fieldNames()).toIterable().containsExactly("width", "height");
        assertThat(body.get("defaults").fieldNames())
                .toIterable()
                .containsExactly("MALE", "FEMALE");
        assertThat(body.get("defaults").get("MALE").get(0).fieldNames())
                .toIterable()
                .containsExactly("slot", "part_id");
        assertThat(body.get("defaults").get("FEMALE").isArray()).isTrue();
        assertThat(body.get("bundles").isArray()).isTrue();
        assertThat(body.get("bundles")).isEmpty();

        JsonNode purchase = body.get("parts").get(0);
        assertThat(purchase.fieldNames())
                .toIterable()
                .containsExactly(
                        "id",
                        "slot",
                        "name",
                        "description",
                        "acquire_type",
                        "sale_status",
                        "sort_order",
                        "price",
                        "required_level",
                        "acquire_level",
                        "owned",
                        "locked",
                        "purchasable",
                        "layers");
        assertThat(purchase.get("description").isNull()).isTrue();
        assertThat(purchase.get("price").asInt()).isEqualTo(30);
        assertThat(purchase.get("required_level").isNull()).isTrue();
        assertThat(purchase.get("acquire_level").isNull()).isTrue();
        assertThat(purchase.get("owned").isBoolean()).isTrue();
        assertThat(purchase.get("locked").asBoolean()).isFalse();
        assertThat(purchase.get("purchasable").asBoolean()).isTrue();
        JsonNode measured = purchase.get("layers").get(0);
        assertThat(measured.fieldNames())
                .toIterable()
                .containsExactly(
                        "gender",
                        "direction",
                        "layer_position",
                        "z_order",
                        "image_url",
                        "tint",
                        "content_bounds");
        assertThat(measured.get("tint").isNull()).isTrue();
        assertThat(measured.get("content_bounds").fieldNames())
                .toIterable()
                .containsExactly("left", "top", "right", "bottom");
        assertThat(measured.get("content_bounds").get("left").asInt()).isEqualTo(120);
        assertThat(measured.get("content_bounds").get("bottom").asInt()).isEqualTo(190);
        // 재지 못한 그림 — 키는 있고 값이 null 이다
        JsonNode unmeasured = purchase.get("layers").get(1);
        assertThat(unmeasured.has("content_bounds")).isTrue();
        assertThat(unmeasured.get("content_bounds").isNull()).isTrue();

        JsonNode level = body.get("parts").get(1);
        assertThat(level.get("price").isNull()).isTrue();
        assertThat(level.has("required_level")).isTrue();
        assertThat(level.get("acquire_level").asInt()).isEqualTo(7);
        assertThat(level.get("layers").isArray()).isTrue();
    }

    @Test
    @DisplayName("묶음(자리만 잡아 둔 모양) — 계약의 필드 이름 그대로")
    void bundleJson() throws Exception {
        JsonNode body =
                json(
                        mapper(true),
                        new AvatarCatalogBundleResponse(
                                4L,
                                "봄 나들이 한 벌",
                                null,
                                80,
                                50,
                                List.of(new AvatarCatalogBundleResponse.BundlePart(31L, 30, true)),
                                false,
                                false,
                                true));

        assertThat(body.fieldNames())
                .toIterable()
                .containsExactly(
                        "id",
                        "name",
                        "description",
                        "price",
                        "my_price",
                        "parts",
                        "owned_all",
                        "locked",
                        "purchasable");
        assertThat(body.get("description").isNull()).isTrue();
        assertThat(body.get("parts").get(0).fieldNames())
                .toIterable()
                .containsExactly("part_id", "price", "owned");
    }

    @Test
    @DisplayName("구매 — part_id · paid_price · blue_spent · pink_spent · balance{blue, pink, total}")
    void purchaseJson() throws Exception {
        JsonNode body =
                json(mapper(true), new AvatarPurchaseResponse(31L, 30, 10, 20, Balance.of(0, 15)));

        assertThat(body.fieldNames())
                .toIterable()
                .containsExactly("part_id", "paid_price", "blue_spent", "pink_spent", "balance");
        assertThat(body.get("balance").fieldNames())
                .toIterable()
                .containsExactly("blue", "pink", "total");
        assertThat(body.get("part_id").asLong()).isEqualTo(31L);
        assertThat(body.get("paid_price").asInt()).isEqualTo(30);
        assertThat(body.get("blue_spent").asInt()).isEqualTo(10);
        assertThat(body.get("pink_spent").asInt()).isEqualTo(20);
        assertThat(body.get("balance").get("total").asInt()).isEqualTo(15);
    }

    @Test
    @DisplayName(
            "묶음 구매 — bundle_id · granted_part_ids · paid_price · blue_spent · pink_spent · balance")
    void bundlePurchaseJson() throws Exception {
        JsonNode body =
                json(
                        mapper(true),
                        new AvatarBundlePurchaseResponse(
                                4L, List.of(44L, 45L), 0, 0, 0, Balance.of(3, 0)));

        assertThat(body.fieldNames())
                .toIterable()
                .containsExactly(
                        "bundle_id",
                        "granted_part_ids",
                        "paid_price",
                        "blue_spent",
                        "pink_spent",
                        "balance");
        assertThat(body.get("granted_part_ids").get(1).asLong()).isEqualTo(45L);
        assertThat(body.get("paid_price").asInt()).isZero();
        assertThat(body.get("balance").fieldNames())
                .toIterable()
                .containsExactly("blue", "pink", "total");
    }
}
