package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPaletteRule.PaletteColor;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("AvatarPaletteRule — 아바타 색 목록 저장 규칙")
class AvatarPaletteRuleTest {

    private static AvatarPaletteColorRequest color(Long id, String color) {
        return new AvatarPaletteColorRequest(id, color);
    }

    private static AvatarException rejected(ThrowingCallable call, AvatarError error) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            assertThat(e.getCode()).isEqualTo(error.code());
                            assertThat(e.getStatus()).isEqualTo(error.status());
                            caught[0] = e;
                        });
        return caught[0];
    }

    @Test
    @DisplayName("지금 쓰는 종류는 피부색 하나다 — 나머지는 값만 잡아 둔 것")
    void openTypes() {
        assertThat(AvatarPaletteType.values())
                .containsExactly(
                        AvatarPaletteType.SKIN, AvatarPaletteType.HAIR, AvatarPaletteType.EYE);
        assertThat(AvatarPaletteType.SKIN.isOpen()).isTrue();
        assertThat(AvatarPaletteType.HAIR.isOpen()).isFalse();
        assertThat(AvatarPaletteType.EYE.isOpen()).isFalse();

        assertThatCode(() -> AvatarPaletteRule.requireOpenType(AvatarPaletteType.SKIN))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(
            value = AvatarPaletteType.class,
            names = {"HAIR", "EYE"})
    @DisplayName("값만 잡아 둔 종류의 목록을 저장하려 하면 400 121130")
    void reservedType(AvatarPaletteType type) {
        AvatarException e =
                rejected(
                        () -> AvatarPaletteRule.requireOpenType(type),
                        AvatarError.PALETTE_TYPE_NOT_OPEN);

        assertThat(e.getStatus().value()).isEqualTo(400);
        assertThat(e.getMessageArgs()).containsExactly(type.name());
        assertThat(e.getDetail()).isEqualTo(Map.of("type", type.name()));
    }

    @Test
    @DisplayName("순서를 그대로 두고 색을 소문자로 다듬는다 — id 가 있으면 고칠 색, 없으면 새 색")
    void normalize() {
        List<PaletteColor> colors =
                AvatarPaletteRule.normalize(
                        List.of(
                                color(7L, " #F6D7C3 "),
                                color(null, "#c98f6b"),
                                color(3L, "#AbCdEf")),
                        Set.of(3L, 7L, 9L));

        assertThat(colors)
                .containsExactly(
                        new PaletteColor(7L, "#f6d7c3"),
                        new PaletteColor(null, "#c98f6b"),
                        new PaletteColor(3L, "#abcdef"));
    }

    @Test
    @DisplayName("빈 목록은 통과한다(모두 지움) · 20개까지 받는다")
    void emptyAndMax() {
        assertThat(AvatarPaletteRule.normalize(List.of(), Set.of(1L))).isEmpty();

        List<AvatarPaletteColorRequest> twenty = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            twenty.add(color(null, String.format("#0000%02x", i)));
        }
        assertThat(AvatarPaletteRule.normalize(twenty, Set.of())).hasSize(20);
    }

    @Test
    @DisplayName("20개를 넘으면 400 121133 — 상한과 보낸 개수를 싣는다")
    void tooMany() {
        List<AvatarPaletteColorRequest> many = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            many.add(color(null, String.format("#0000%02x", i)));
        }

        AvatarException e =
                rejected(
                        () -> AvatarPaletteRule.normalize(many, Set.of()),
                        AvatarError.PALETTE_TOO_MANY);

        assertThat(e.getMessageArgs()).containsExactly("20");
        assertThat(e.getDetail()).isEqualTo(Map.of("max", 20, "count", 21));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(
            strings = {
                "",
                "  ",
                "f6d7c3",
                "#f6d7c",
                "#f6d7c3a",
                "#f6d7cg",
                "#fff",
                "rgb(1,2,3)",
                "red",
                "# f6d7c3"
            })
    @DisplayName("색이 #rrggbb 형식이 아니면 400 121131 — 몇 번째 항목인지와 보낸 값을 싣는다")
    void invalidColor(String raw) {
        AvatarException e =
                rejected(
                        () ->
                                AvatarPaletteRule.normalize(
                                        List.of(color(null, "#ffffff"), color(null, raw)),
                                        Set.of()),
                        AvatarError.PALETTE_INVALID_COLOR);

        Map<String, Object> expected = new HashMap<>();
        expected.put("index", 1);
        expected.put("color", raw);
        assertThat(e.getDetail()).isEqualTo(expected);
        // 문구에는 다듬은 값을 넣고, 비었으면 "-" 로
        String trimmed = raw == null ? "" : raw.trim();
        assertThat(e.getMessageArgs()).containsExactly(trimmed.isEmpty() ? "-" : trimmed);
    }

    @Test
    @DisplayName("같은 색이 두 번이면 400 121132 — 대소문자만 다른 것도 같은 색이다")
    void duplicateColor() {
        AvatarException e =
                rejected(
                        () ->
                                AvatarPaletteRule.normalize(
                                        List.of(color(1L, "#f6d7c3"), color(null, "#F6D7C3")),
                                        Set.of(1L)),
                        AvatarError.PALETTE_DUPLICATE_COLOR);

        assertThat(e.getMessageArgs()).containsExactly("#f6d7c3");
        assertThat(e.getDetail()).isEqualTo(Map.of("color", "#f6d7c3"));
    }

    @Test
    @DisplayName("같은 id 가 두 번이면 400 121135")
    void duplicateId() {
        AvatarException e =
                rejected(
                        () ->
                                AvatarPaletteRule.normalize(
                                        List.of(color(1L, "#f6d7c3"), color(1L, "#c98f6b")),
                                        Set.of(1L)),
                        AvatarError.PALETTE_DUPLICATE_ID);

        assertThat(e.getMessageArgs()).containsExactly("1");
        assertThat(e.getDetail()).isEqualTo(Map.of("id", 1L));
    }

    @Test
    @DisplayName("그 종류에 없는 id 는 400 121134")
    void unknownId() {
        AvatarException e =
                rejected(
                        () ->
                                AvatarPaletteRule.normalize(
                                        List.of(color(1L, "#f6d7c3"), color(99L, "#c98f6b")),
                                        Set.of(1L, 2L)),
                        AvatarError.PALETTE_UNKNOWN_ID);

        assertThat(e.getMessageArgs()).containsExactly("99");
        assertThat(e.getDetail()).isEqualTo(Map.of("id", 99L));
    }
}
