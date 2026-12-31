package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPaletteAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPaletteUsageReader;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteListResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteReplaceRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

/**
 * 아바타 색 목록 저장을 실제 DB(H2)·실제 빈으로 확인한다. 색 목록은 {@code (종류, 색)} 유니크 제약이 있는 표를 "통째로 바꾸는" 저장이라, 쓰는 순서가
 * 틀리면 제약에 걸린다 — 두 색을 서로 맞바꾸기, 지운 색을 다른 행이 쓰기, 고쳐서 비운 색을 새 행이 쓰기. Mockito 로는 제약이 보이지 않는다.
 *
 * <p>기본 스프링 컨텍스트를 그대로 쓴다. 서비스가 스스로 커밋하는 것까지 보려고 테스트 트랜잭션을 걸지 않고, 표는 테스트마다 비운다(이 표를 쓰는 다른 테스트는 없다).
 * 이 테스트에는 아바타를 만든 유저가 없어 "쓰는 유저 수"가 0 이다 — 지울 수 없는 경우는 테스트 동안만 서비스의 조회기를 가짜로 바꿔 끼워 본다(끝나면 되돌린다). 실제
 * 유저의 아바타로 세는 것은 {@code UserAvatarFlowIntegrationTest} 가 본다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("아바타 색 목록 어드민 통합 테스트")
class AvatarPaletteAdminIntegrationTest {

    private static final String BASE = "/api/internal/avatar/palettes";

    @Autowired private AvatarPaletteAdminService service;
    @Autowired private AvatarPaletteRepository paletteRepository;
    @Autowired private AvatarPaletteUsageReader usageReader;
    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired
    @Qualifier("gamificationTransactionManager")
    private PlatformTransactionManager gamificationTransactionManager;

    private final List<Runnable> restores = new ArrayList<>();

    @BeforeEach
    void emptyTable() {
        paletteRepository.deleteAll();
    }

    @AfterEach
    void cleanUp() {
        restores.forEach(Runnable::run);
        restores.clear();
        paletteRepository.deleteAll();
    }

    // ---------- 도우미 ----------

    private static AvatarPaletteColorRequest color(Long id, String color) {
        return new AvatarPaletteColorRequest(id, color);
    }

    private AvatarPaletteListResponse replaceSkin(AvatarPaletteColorRequest... colors) {
        return service.replace(
                new AvatarPaletteReplaceRequest(AvatarPaletteType.SKIN, List.of(colors)));
    }

    private static List<AvatarPaletteColorResponse> skin(AvatarPaletteListResponse response) {
        return response.palettes().get(AvatarPaletteType.SKIN);
    }

    /** 표의 피부색을 보이는 순서대로 — "id:색@순서" */
    private List<String> storedSkin() {
        return paletteRepository
                .findByPaletteTypeOrderBySortOrderAscIdAsc(AvatarPaletteType.SKIN)
                .stream()
                .map(p -> p.getId() + ":" + p.getColor() + "@" + p.getSortOrder())
                .toList();
    }

    /** 색 세 개를 넣고 ID 를 순서대로 돌려준다 */
    private long[] seedThree() {
        List<AvatarPaletteColorResponse> saved =
                skin(
                        replaceSkin(
                                color(null, "#f6d7c3"),
                                color(null, "#c98f6b"),
                                color(null, "#8d5a3c")));
        return saved.stream().mapToLong(AvatarPaletteColorResponse::id).toArray();
    }

    private AvatarException rejected(AvatarError error, Runnable call) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        return caught[0];
    }

    /** 테스트 동안만 서비스의 "쓰는 유저 수" 조회기를 가짜로 바꾼다 */
    private void useUsage(Map<Long, Long> usage) {
        Object target = AopTestUtils.getTargetObject(service);
        Object original = ReflectionTestUtils.getField(target, "usageReader");
        ReflectionTestUtils.setField(
                target,
                "usageReader",
                (AvatarPaletteUsageReader)
                        ids -> {
                            Map<Long, Long> found = new HashMap<>();
                            for (Long id : ids) {
                                if (usage.containsKey(id)) {
                                    found.put(id, usage.get(id));
                                }
                            }
                            return found;
                        });
        restores.add(() -> ReflectionTestUtils.setField(target, "usageReader", original));
    }

    // ---------- 저장 ----------

    @Test
    @DisplayName("처음 넣기 — 목록의 순서가 보이는 순서(0부터)이고 색은 소문자로 저장된다. 조회는 모든 종류를 키로 준다")
    void createAndList() {
        AvatarPaletteListResponse saved =
                replaceSkin(
                        color(null, "#F6D7C3"), color(null, " #c98f6b "), color(null, "#8D5a3C"));

        assertThat(skin(saved))
                .extracting(AvatarPaletteColorResponse::color)
                .containsExactly("#f6d7c3", "#c98f6b", "#8d5a3c");
        assertThat(skin(saved))
                .extracting(AvatarPaletteColorResponse::sortOrder)
                .containsExactly(0, 1, 2);
        assertThat(skin(saved)).allSatisfy(c -> assertThat(c.id()).isNotNull());
        // 아바타를 만든 유저가 없어 쓰는 유저는 0 이다
        assertThat(skin(saved)).allSatisfy(c -> assertThat(c.inUseCount()).isZero());
        assertThat(usageReader.countUsersByPaletteId(List.of(skin(saved).get(0).id()))).isEmpty();

        AvatarPaletteListResponse listed = service.list();
        assertThat(listed).isEqualTo(saved);
        assertThat(listed.palettes().keySet())
                .containsExactly(
                        AvatarPaletteType.SKIN, AvatarPaletteType.HAIR, AvatarPaletteType.EYE);
        assertThat(listed.palettes().get(AvatarPaletteType.HAIR)).isEmpty();
        assertThat(listed.palettes().get(AvatarPaletteType.EYE)).isEmpty();
        assertThat(paletteRepository.findAll())
                .allSatisfy(p -> assertThat(p.getCreatedAt()).isNotNull());
    }

    @Test
    @DisplayName("대조 — 이 표는 두 색을 그냥 맞바꾸면 유니크 제약에 걸린다(그래서 서비스가 임시 값을 거친다)")
    void naiveSwapViolatesUniqueConstraint() {
        long[] ids = seedThree();
        TransactionTemplate tx = new TransactionTemplate(gamificationTransactionManager);

        assertThatThrownBy(
                        () ->
                                tx.executeWithoutResult(
                                        status -> {
                                            AvatarPalette first =
                                                    paletteRepository
                                                            .findById(ids[0])
                                                            .orElseThrow();
                                            AvatarPalette second =
                                                    paletteRepository
                                                            .findById(ids[1])
                                                            .orElseThrow();
                                            first.changeColor("#c98f6b");
                                            second.changeColor("#f6d7c3");
                                            paletteRepository.flush();
                                        }))
                .isInstanceOf(DataIntegrityViolationException.class);

        // 롤백돼 그대로다
        assertThat(storedSkin())
                .containsExactly(
                        ids[0] + ":#f6d7c3@0", ids[1] + ":#c98f6b@1", ids[2] + ":#8d5a3c@2");
    }

    @Test
    @DisplayName("두 색을 서로 맞바꾼다 — 행(ID)은 그대로이고 색만 바뀐다")
    void swapTwoColors() {
        long[] ids = seedThree();

        AvatarPaletteListResponse response =
                replaceSkin(
                        color(ids[0], "#c98f6b"),
                        color(ids[1], "#f6d7c3"),
                        color(ids[2], "#8d5a3c"));

        assertThat(skin(response))
                .extracting(c -> c.id() + ":" + c.color() + "@" + c.sortOrder())
                .containsExactly(
                        ids[0] + ":#c98f6b@0", ids[1] + ":#f6d7c3@1", ids[2] + ":#8d5a3c@2");
        assertThat(storedSkin())
                .containsExactly(
                        ids[0] + ":#c98f6b@0", ids[1] + ":#f6d7c3@1", ids[2] + ":#8d5a3c@2");
        // 임시 값이 남지 않았다
        assertThat(paletteRepository.findAll())
                .allSatisfy(p -> assertThat(p.getColor()).matches("#[0-9a-f]{6}"));
    }

    @Test
    @DisplayName("세 색을 돌려 바꾸면서 순서도 뒤집는다")
    void rotateThreeColors() {
        long[] ids = seedThree();

        // 0 ← 1 의 색, 1 ← 2 의 색, 2 ← 0 의 색. 보이는 순서는 2, 1, 0
        replaceSkin(color(ids[2], "#f6d7c3"), color(ids[1], "#8d5a3c"), color(ids[0], "#c98f6b"));

        assertThat(storedSkin())
                .containsExactly(
                        ids[2] + ":#f6d7c3@0", ids[1] + ":#8d5a3c@1", ids[0] + ":#c98f6b@2");
    }

    @Test
    @DisplayName("한 번에 — 하나 지우고, 지운 색을 다른 행이 쓰고, 고쳐서 비운 색을 새 행이 쓰고, 새 색을 더한다")
    void deleteRecolorAndAddInOneRequest() {
        long[] ids = seedThree();

        // ids[1](#c98f6b) 삭제 · ids[0] 은 지운 색(#c98f6b)으로 · 새 행이 ids[0] 이 쓰던 색(#f6d7c3)을 · 새 색 하나
        AvatarPaletteListResponse response =
                replaceSkin(
                        color(null, "#f6d7c3"),
                        color(ids[0], "#c98f6b"),
                        color(ids[2], "#8d5a3c"),
                        color(null, "#3b2219"));

        List<AvatarPaletteColorResponse> saved = skin(response);
        assertThat(saved)
                .extracting(AvatarPaletteColorResponse::color)
                .containsExactly("#f6d7c3", "#c98f6b", "#8d5a3c", "#3b2219");
        assertThat(saved)
                .extracting(AvatarPaletteColorResponse::sortOrder)
                .containsExactly(0, 1, 2, 3);
        assertThat(saved.get(1).id()).isEqualTo(ids[0]);
        assertThat(saved.get(2).id()).isEqualTo(ids[2]);
        // 새 행은 새 ID — 지운 행의 ID 를 다시 쓰지 않는다
        assertThat(saved.get(0).id()).isNotIn(ids[0], ids[1], ids[2]);
        assertThat(saved.get(3).id()).isNotIn(ids[0], ids[1], ids[2]);
        assertThat(paletteRepository.existsById(ids[1])).isFalse();
        assertThat(paletteRepository.count()).isEqualTo(4);
    }

    @Test
    @DisplayName("순서만 바꾸기 · 같은 요청을 다시 보내도 그대로 · 빈 목록은 모두 지운다")
    void reorderRepeatAndClear() {
        long[] ids = seedThree();

        replaceSkin(color(ids[2], "#8d5a3c"), color(ids[0], "#f6d7c3"), color(ids[1], "#c98f6b"));
        assertThat(storedSkin())
                .containsExactly(
                        ids[2] + ":#8d5a3c@0", ids[0] + ":#f6d7c3@1", ids[1] + ":#c98f6b@2");

        AvatarPaletteListResponse again =
                replaceSkin(
                        color(ids[2], "#8D5A3C"),
                        color(ids[0], "#f6d7c3"),
                        color(ids[1], "#c98f6b"));
        assertThat(skin(again))
                .extracting(AvatarPaletteColorResponse::id)
                .containsExactly(ids[2], ids[0], ids[1]);

        assertThat(skin(replaceSkin())).isEmpty();
        assertThat(paletteRepository.count()).isZero();
    }

    @Test
    @DisplayName("다른 종류의 색은 건드리지 않고, 다른 종류의 색 ID 로는 고칠 수 없다")
    void otherTypesAreUntouched() {
        // 값만 잡아 둔 종류는 API 로 넣을 수 없어 표에 직접 넣는다
        AvatarPalette hair =
                paletteRepository.save(new AvatarPalette(AvatarPaletteType.HAIR, "#f6d7c3", 0));
        long[] ids = seedThree();

        // 같은 색이 다른 종류에 있어도 된다(유니크는 종류 안에서)
        assertThat(storedSkin()).hasSize(3);

        rejected(
                AvatarError.PALETTE_UNKNOWN_ID,
                () -> replaceSkin(color(hair.getId(), "#000000"), color(ids[0], "#f6d7c3")));
        assertThat(storedSkin()).hasSize(3);

        AvatarPaletteListResponse cleared = replaceSkin();
        assertThat(skin(cleared)).isEmpty();
        assertThat(cleared.palettes().get(AvatarPaletteType.HAIR))
                .containsExactly(new AvatarPaletteColorResponse(hair.getId(), "#f6d7c3", 0, 0));
    }

    @Test
    @DisplayName("거절된 저장은 아무것도 바꾸지 않는다 — 종류·색 형식·같은 색·같은 id·없는 id·20개 초과")
    void rejectionsChangeNothing() {
        long[] ids = seedThree();
        List<String> before = storedSkin();

        rejected(
                AvatarError.PALETTE_TYPE_NOT_OPEN,
                () ->
                        service.replace(
                                new AvatarPaletteReplaceRequest(
                                        AvatarPaletteType.HAIR, List.of(color(null, "#222222")))));
        rejected(
                AvatarError.PALETTE_INVALID_COLOR,
                () -> replaceSkin(color(ids[0], "#000000"), color(null, "red")));
        rejected(
                AvatarError.PALETTE_DUPLICATE_COLOR,
                () -> replaceSkin(color(ids[0], "#000000"), color(ids[1], "#000000")));
        rejected(
                AvatarError.PALETTE_DUPLICATE_ID,
                () -> replaceSkin(color(ids[0], "#000000"), color(ids[0], "#111111")));
        rejected(
                AvatarError.PALETTE_UNKNOWN_ID,
                () -> replaceSkin(color(Long.MAX_VALUE, "#000000")));
        AvatarPaletteColorRequest[] many = new AvatarPaletteColorRequest[21];
        for (int i = 0; i < many.length; i++) {
            many[i] = color(null, String.format("#0000%02x", i));
        }
        AvatarException tooMany = rejected(AvatarError.PALETTE_TOO_MANY, () -> replaceSkin(many));
        assertThat(tooMany.getDetail()).isEqualTo(Map.of("max", 20, "count", 21));

        assertThat(storedSkin()).isEqualTo(before);
        assertThat(paletteRepository.count()).isEqualTo(3);

        // 20개까지는 된다
        AvatarPaletteColorRequest[] twenty = new AvatarPaletteColorRequest[20];
        for (int i = 0; i < twenty.length; i++) {
            twenty[i] = color(null, String.format("#0000%02x", i));
        }
        assertThat(skin(replaceSkin(twenty))).hasSize(20);
    }

    @Test
    @DisplayName("쓰는 유저가 있는 색은 지울 수 없다(409) — 색을 고치는 것은 되고, 목록에 유저 수가 실린다")
    void inUseColorCannotBeRemoved() {
        long[] ids = seedThree();
        useUsage(Map.of(ids[1], 5L));

        assertThat(skin(service.list()))
                .extracting(AvatarPaletteColorResponse::inUseCount)
                .containsExactly(0L, 5L, 0L);

        // ids[1] 을 빼고 저장 → 거절. 함께 보낸 수정·추가도 반영되지 않는다
        AvatarException e =
                rejected(
                        AvatarError.PALETTE_IN_USE,
                        () -> replaceSkin(color(ids[0], "#000000"), color(null, "#111111")));
        assertThat(e.getStatus().value()).isEqualTo(409);
        assertThat(e.getDetail())
                .isEqualTo(
                        Map.of(
                                "colors",
                                List.of(new AvatarPaletteColorResponse(ids[1], "#c98f6b", 1, 5L))));
        assertThat(storedSkin())
                .containsExactly(
                        ids[0] + ":#f6d7c3@0", ids[1] + ":#c98f6b@1", ids[2] + ":#8d5a3c@2");
        rejected(AvatarError.PALETTE_IN_USE, this::replaceSkin);

        // 쓰는 색을 남기면 — 색을 고치고 순서를 바꾸고 다른 색을 지우는 것은 된다
        AvatarPaletteListResponse response =
                replaceSkin(color(ids[1], "#aa7755"), color(ids[0], "#f6d7c3"));
        assertThat(skin(response))
                .containsExactly(
                        new AvatarPaletteColorResponse(ids[1], "#aa7755", 0, 5L),
                        new AvatarPaletteColorResponse(ids[0], "#f6d7c3", 1, 0L));
    }

    // ---------- HTTP — 플랫폼 예외 핸들러가 함께 있는 실제 컨텍스트 ----------

    @Test
    @DisplayName("HTTP — 조회·저장·맞바꾸기가 계약의 모양으로 이어지고, 거절은 4xx 12113x 와 요청 언어의 문구로 나간다")
    void http() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        // 빈 표 — 모든 종류가 빈 배열로
        mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.palettes.length()").value(3))
                .andExpect(jsonPath("$.value.palettes.SKIN").isEmpty())
                .andExpect(jsonPath("$.value.palettes.HAIR").isEmpty())
                .andExpect(jsonPath("$.value.palettes.EYE").isEmpty());

        mockMvc.perform(
                        put(BASE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"type\":\"SKIN\",\"colors\":"
                                            + "[{\"color\":\"#F6D7C3\"},{\"color\":\"#c98f6b\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.palettes.SKIN.length()").value(2))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].color").value("#f6d7c3"))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].sort_order").value(0))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].in_use_count").value(0))
                .andExpect(jsonPath("$.value.palettes.SKIN[1].sort_order").value(1))
                .andExpect(jsonPath("$.value.palettes.HAIR").isEmpty());
        List<AvatarPalette> stored =
                paletteRepository.findByPaletteTypeOrderBySortOrderAscIdAsc(AvatarPaletteType.SKIN);
        long first = stored.get(0).getId();
        long second = stored.get(1).getId();

        // 두 색을 맞바꾸고 새 색을 더한다
        mockMvc.perform(
                        put(BASE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"type\":\"SKIN\",\"colors\":["
                                                + "{\"id\":"
                                                + first
                                                + ",\"color\":\"#c98f6b\"},"
                                                + "{\"id\":"
                                                + second
                                                + ",\"color\":\"#f6d7c3\"},"
                                                + "{\"color\":\"#3b2219\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.palettes.SKIN[0].id").value(first))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].color").value("#c98f6b"))
                .andExpect(jsonPath("$.value.palettes.SKIN[1].id").value(second))
                .andExpect(jsonPath("$.value.palettes.SKIN[1].color").value("#f6d7c3"))
                .andExpect(jsonPath("$.value.palettes.SKIN[2].color").value("#3b2219"));
        mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.palettes.SKIN.length()").value(3))
                .andExpect(jsonPath("$.value.palettes.SKIN[2].sort_order").value(2));

        // 거절
        mockMvc.perform(
                        put(BASE)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"type\":\"HAIR\",\"colors\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121130"))
                .andExpect(jsonPath("$.message").value("아직 쓰지 않는 색 종류입니다: HAIR"))
                .andExpect(jsonPath("$.value.type").value("HAIR"));
        mockMvc.perform(
                        put(BASE)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"type\":\"SKIN\",\"colors\":[{\"color\":\"red\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121131"))
                .andExpect(jsonPath("$.message").value("A color must be in #rrggbb format: red"));
        mockMvc.perform(
                        put(BASE)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ja")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"type\":\"SKIN\",\"colors\":"
                                            + "[{\"color\":\"#000000\"},{\"color\":\"#000000\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121132"))
                .andExpect(jsonPath("$.message").value("同じ色が重複しています: #000000"));
        mockMvc.perform(
                        put(BASE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"type\":\"SKIN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.value.field").value("colors"));
        mockMvc.perform(
                        put(BASE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"type\":\"NAIL\",\"colors\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));

        // 쓰는 유저가 있는 색을 지우려 하면 409
        useUsage(Map.of(second, 3L));
        mockMvc.perform(
                        put(BASE)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "zh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"type\":\"SKIN\",\"colors\":[]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("121136"))
                .andExpect(jsonPath("$.message").value("有用户正在使用的颜色无法删除：#f6d7c3"))
                .andExpect(jsonPath("$.value.colors.length()").value(1))
                .andExpect(jsonPath("$.value.colors[0].id").value(second))
                .andExpect(jsonPath("$.value.colors[0].color").value("#f6d7c3"))
                .andExpect(jsonPath("$.value.colors[0].in_use_count").value(3));
        assertThat(paletteRepository.count()).isEqualTo(3);
    }
}
