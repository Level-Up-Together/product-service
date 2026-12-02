package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import io.pinkspider.leveluptogethermvp.towerservice.TowerTestFixtures;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpc;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpcWalk;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerNpcWalkArtFacing;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerNpcWalkRangeType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("TowerNpcWalkDto (LUT-879)")
class TowerNpcWalkDtoTest {

    private static final String MASK = "https://cdn.test/tower/mask/walk.png";
    private static final ObjectMapper JSON = new ObjectMapper();

    private static TowerNpcWalkDto numbers(
            Integer radius, Integer speed, Integer restMin, Integer restMax) {
        return new TowerNpcWalkDto(true, null, radius, null, speed, restMin, restMax, null);
    }

    private static Set<String> violations(TowerNpcWalkDto dto) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            Set<ConstraintViolation<TowerNpcWalkDto>> found = validator.validate(dto);
            Set<String> paths = new java.util.TreeSet<>();
            found.forEach(v -> paths.add(v.getPropertyPath().toString()));
            return paths;
        }
    }

    @Test
    @DisplayName("비운 값은 기본값 — 꺼짐·RADIUS·반경 90·초당 30px·쉬는 시간 4~10초·LEFT, 마스크 없음")
    void defaults() {
        TowerNpcWalk entity =
                new TowerNpcWalkDto(null, null, null, " ", null, null, null, null).toEntity();
        assertThat(entity.isEnabled()).isFalse();
        assertThat(entity.getRangeType()).isEqualTo(TowerNpcWalkRangeType.RADIUS);
        assertThat(entity.getRadius()).isEqualTo(90);
        assertThat(entity.getMaskUrl()).isNull();
        assertThat(entity.getSpeed()).isEqualTo(30);
        assertThat(entity.getRestMinSeconds()).isEqualTo(4);
        assertThat(entity.getRestMaxSeconds()).isEqualTo(10);
        assertThat(entity.getArtFacing()).isEqualTo(TowerNpcWalkArtFacing.LEFT);

        // 등록 때 설정을 넘기지 않은 NPC 도 같은 값
        assertThat(TowerNpcWalkDto.from(TowerNpcWalk.disabled()))
                .isEqualTo(TowerNpcWalkDto.from(entity));
    }

    @Test
    @DisplayName("넘긴 값은 그대로 — 마스크 주소는 앞뒤 공백만 뗀다 · 엔티티 ↔ DTO")
    void roundTrip() {
        TowerNpcWalkDto dto =
                new TowerNpcWalkDto(
                        true,
                        TowerNpcWalkRangeType.MASK,
                        400,
                        " " + MASK + " ",
                        150,
                        0,
                        120,
                        TowerNpcWalkArtFacing.RIGHT);
        assertThat(dto.maskUrlOrNull()).isEqualTo(MASK);
        assertThat(TowerNpcWalkDto.from(dto.toEntity()))
                .isEqualTo(
                        new TowerNpcWalkDto(
                                true,
                                TowerNpcWalkRangeType.MASK,
                                400,
                                MASK,
                                150,
                                0,
                                120,
                                TowerNpcWalkArtFacing.RIGHT));
    }

    @Test
    @DisplayName("어드민 응답은 늘 채운다 — 설정이 없거나(null) LUT-879 이전 행(값이 비어 있음)이면 기본값 + enabled:false")
    void fromFillsDefaults() {
        TowerNpcWalkDto expected =
                new TowerNpcWalkDto(
                        false,
                        TowerNpcWalkRangeType.RADIUS,
                        90,
                        null,
                        30,
                        4,
                        10,
                        TowerNpcWalkArtFacing.LEFT);
        assertThat(TowerNpcWalkDto.from(null)).isEqualTo(expected);
        // 마이그레이션 직후의 기존 NPC — walk_enabled 만 FALSE, 나머지는 NULL
        assertThat(TowerNpcWalkDto.from(TowerNpcWalk.builder().build())).isEqualTo(expected);
        assertThat(TowerNpcWalkDto.from(TowerNpcWalk.builder().enabled(null).build()))
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("입장 스냅샷은 켜져 있을 때만 — 꺼져 있으면 null(걷지 않음), 걷는 그림은 산책이 꺼져 있어도 내린다")
    void snapshotOnlyWhenEnabled() {
        assertThat(TowerNpcWalkDto.fromEnabled(null)).isNull();
        assertThat(TowerNpcWalkDto.fromEnabled(TowerNpcWalk.disabled())).isNull();
        assertThat(TowerNpcWalkDto.fromEnabled(TowerTestFixtures.npcWalk()))
                .isEqualTo(TowerNpcWalkDto.from(TowerTestFixtures.npcWalk()));

        // 기존 NPC(걷는 그림·산책 설정 없음) — 둘 다 null, 서 있는 그림은 그대로
        TowerNpcView plain = TowerNpcView.from(TowerTestFixtures.npcWithMotion(1L, 10L));
        assertThat(plain.walk()).isNull();
        assertThat(plain.walkMotion()).isNull();
        assertThat(plain.motion()).isNotNull();

        TowerNpc walking = TowerTestFixtures.npcWithWalk(2L, 10L);
        TowerNpcView on = TowerNpcView.from(walking);
        assertThat(on.walk().enabled()).isTrue();
        assertThat(on.walk().rangeType()).isEqualTo(TowerNpcWalkRangeType.MASK);
        assertThat(on.walk().maskUrl()).isEqualTo(MASK);
        assertThat(on.walk().artFacing()).isEqualTo(TowerNpcWalkArtFacing.RIGHT);
        assertThat(on.walkMotion().sheetUrl())
                .isEqualTo("https://cdn.test/tower/npc-motion/cat-walk.webp");
        assertThat(on.motion().sheetUrl()).isEqualTo("https://cdn.test/tower/npc-motion/cat.webp");

        // 산책을 끄면 walk 는 null, 걷는 그림은 값이 있으니 그대로 내린다
        walking.updateWalk(
                new TowerNpcWalkDto(false, null, null, null, null, null, null, null).toEntity());
        TowerNpcView off = TowerNpcView.from(walking);
        assertThat(off.walk()).isNull();
        assertThat(off.walkMotion()).isEqualTo(on.walkMotion());

        // 어드민 응답은 꺼져 있어도 채워서 준다
        TowerNpcAdminResponse admin = TowerNpcAdminResponse.from(walking);
        assertThat(admin.walk().enabled()).isFalse();
        assertThat(admin.walk().radius()).isEqualTo(90);
        assertThat(admin.walkMotion()).isEqualTo(on.walkMotion());
    }

    @Test
    @DisplayName("요청 검증 — 반경 20~400·속도 5~150·쉬는 시간 최소 0~60·최대 1~120·https 마스크(빈 문자열은 허용)")
    void beanValidation() {
        assertThat(violations(numbers(20, 5, 0, 1))).isEmpty();
        assertThat(violations(numbers(400, 150, 60, 120))).isEmpty();
        assertThat(violations(numbers(null, null, null, null))).isEmpty();
        assertThat(violations(numbers(19, null, null, null))).containsExactly("radius");
        assertThat(violations(numbers(401, null, null, null))).containsExactly("radius");
        assertThat(violations(numbers(null, 4, null, null))).containsExactly("speed");
        assertThat(violations(numbers(null, 151, null, null))).containsExactly("speed");
        assertThat(violations(numbers(null, null, -1, null))).containsExactly("restMinSeconds");
        assertThat(violations(numbers(null, null, 61, null))).containsExactly("restMinSeconds");
        assertThat(violations(numbers(null, null, null, 0))).containsExactly("restMaxSeconds");
        assertThat(violations(numbers(null, null, null, 121))).containsExactly("restMaxSeconds");

        assertThat(violations(new TowerNpcWalkDto(true, null, null, "", null, null, null, null)))
                .isEmpty();
        assertThat(violations(new TowerNpcWalkDto(true, null, null, MASK, null, null, null, null)))
                .isEmpty();
        assertThat(
                        violations(
                                new TowerNpcWalkDto(
                                        true,
                                        null,
                                        null,
                                        "http://cdn/walk.png",
                                        null,
                                        null,
                                        null,
                                        null)))
                .containsExactly("maskUrl");
        assertThat(
                        violations(
                                new TowerNpcWalkDto(
                                        true,
                                        null,
                                        null,
                                        "https://cdn/" + "a".repeat(500),
                                        null,
                                        null,
                                        null,
                                        null)))
                .containsExactly("maskUrl");
    }

    @Test
    @DisplayName("JSON 계약 — 필드 이름은 snake_case 8개뿐이고, 모르는 enum 값은 읽지 못한다(요청 400)")
    void jsonContract() throws Exception {
        JsonNode node =
                JSON.readTree(
                        JSON.writeValueAsString(TowerNpcWalkDto.from(TowerTestFixtures.npcWalk())));
        List<String> names = new ArrayList<>();
        for (Iterator<String> it = node.fieldNames(); it.hasNext(); ) {
            names.add(it.next());
        }
        assertThat(names)
                .containsExactly(
                        "enabled",
                        "range_type",
                        "radius",
                        "mask_url",
                        "speed",
                        "rest_min_seconds",
                        "rest_max_seconds",
                        "art_facing");
        assertThat(node.get("enabled").asBoolean()).isTrue();
        assertThat(node.get("range_type").asText()).isEqualTo("MASK");
        assertThat(node.get("art_facing").asText()).isEqualTo("RIGHT");

        TowerNpcWalkDto read =
                JSON.readValue(
                        "{\"enabled\":true,\"range_type\":\"RADIUS\",\"radius\":90,\"mask_url\":null,"
                            + "\"speed\":30,\"rest_min_seconds\":4,\"rest_max_seconds\":10,"
                            + "\"art_facing\":\"LEFT\"}",
                        TowerNpcWalkDto.class);
        assertThat(read)
                .isEqualTo(
                        new TowerNpcWalkDto(
                                true,
                                TowerNpcWalkRangeType.RADIUS,
                                90,
                                null,
                                30,
                                4,
                                10,
                                TowerNpcWalkArtFacing.LEFT));
        // 일부만 보낸 요청 — 나머지는 null(저장할 때 기본값)
        assertThat(
                        JSON.readValue("{\"enabled\":true}", TowerNpcWalkDto.class)
                                .toEntity()
                                .getSpeed())
                .isEqualTo(30);

        assertThatThrownBy(
                        () -> JSON.readValue("{\"range_type\":\"CIRCLE\"}", TowerNpcWalkDto.class))
                .isInstanceOf(InvalidFormatException.class);
        assertThatThrownBy(() -> JSON.readValue("{\"art_facing\":\"UP\"}", TowerNpcWalkDto.class))
                .isInstanceOf(InvalidFormatException.class);
    }
}
