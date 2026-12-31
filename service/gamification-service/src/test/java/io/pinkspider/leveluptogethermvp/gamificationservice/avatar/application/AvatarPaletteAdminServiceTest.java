package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.test.TestReflectionUtils;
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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 저장소를 흉내 낸다 — 표의 행을 메모리 목록 {@link #table} 로 두고, 서비스가 쓰는 순서(삭제 → 임시 값 → 수정 → 추가)를 {@link #steps} 에
 * 남긴다. 유니크 제약이 실제로 걸리지 않는지는 app 의 H2 통합 테스트가 본다.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarPaletteAdminService — 아바타 색 목록 조회·저장")
class AvatarPaletteAdminServiceTest {

    @Mock private AvatarPaletteRepository paletteRepository;
    @Mock private AvatarPaletteUsageReader usageReader;
    @InjectMocks private AvatarPaletteAdminService service;

    /** 표의 행 */
    private final List<AvatarPalette> table = new ArrayList<>();

    /** 서비스가 저장소에 한 일 — flush 때는 그 순간 표의 색을 함께 적는다 */
    private final List<String> steps = new ArrayList<>();

    private long nextId = 100;

    @BeforeEach
    void setUp() {
        lenient()
                .when(paletteRepository.findByPaletteTypeForUpdate(any()))
                .thenAnswer(
                        invocation ->
                                table.stream()
                                        .filter(
                                                palette ->
                                                        palette.getPaletteType()
                                                                == invocation.getArgument(0))
                                        .sorted(
                                                Comparator.comparing(AvatarPalette::getSortOrder)
                                                        .thenComparing(AvatarPalette::getId))
                                        .toList());
        lenient()
                .when(paletteRepository.findAllByOrderBySortOrderAscIdAsc())
                .thenAnswer(
                        invocation ->
                                table.stream()
                                        .sorted(
                                                Comparator.comparing(AvatarPalette::getSortOrder)
                                                        .thenComparing(AvatarPalette::getId))
                                        .toList());
        lenient()
                .doAnswer(
                        invocation -> {
                            List<AvatarPalette> removed = invocation.getArgument(0);
                            steps.add(
                                    "delete "
                                            + removed.stream().map(AvatarPalette::getId).toList());
                            table.removeAll(removed);
                            return null;
                        })
                .when(paletteRepository)
                .deleteAll(anyList());
        lenient()
                .doAnswer(
                        invocation -> {
                            steps.add("flush " + colorsOf(AvatarPaletteType.SKIN));
                            return null;
                        })
                .when(paletteRepository)
                .flush();
        lenient()
                .when(paletteRepository.saveAllAndFlush(anyList()))
                .thenAnswer(
                        invocation -> {
                            List<AvatarPalette> added = invocation.getArgument(0);
                            for (AvatarPalette palette : added) {
                                TestReflectionUtils.setId(palette, nextId++);
                                table.add(palette);
                            }
                            steps.add(
                                    "insert "
                                            + added.stream().map(AvatarPalette::getColor).toList());
                            return added;
                        });
    }

    private AvatarPalette row(long id, AvatarPaletteType type, String color, int sortOrder) {
        AvatarPalette palette = new AvatarPalette(type, color, sortOrder);
        TestReflectionUtils.setId(palette, id);
        table.add(palette);
        return palette;
    }

    private AvatarPalette skin(long id, String color, int sortOrder) {
        return row(id, AvatarPaletteType.SKIN, color, sortOrder);
    }

    /** 표의 색을 ID 순으로 */
    private List<String> colorsOf(AvatarPaletteType type) {
        return table.stream()
                .filter(palette -> palette.getPaletteType() == type)
                .sorted(Comparator.comparing(AvatarPalette::getId))
                .map(palette -> palette.getId() + "=" + palette.getColor())
                .toList();
    }

    private static AvatarPaletteColorRequest color(Long id, String color) {
        return new AvatarPaletteColorRequest(id, color);
    }

    private AvatarPaletteListResponse replaceSkin(AvatarPaletteColorRequest... colors) {
        return service.replace(
                new AvatarPaletteReplaceRequest(AvatarPaletteType.SKIN, List.of(colors)));
    }

    private static List<String> view(AvatarPaletteListResponse response, AvatarPaletteType type) {
        return response.palettes().get(type).stream()
                .map(c -> c.id() + ":" + c.color() + "@" + c.sortOrder() + "x" + c.inUseCount())
                .toList();
    }

    @Nested
    @DisplayName("조회")
    class Read {

        @Test
        @DisplayName("모든 종류가 키로 나간다 — 색이 없으면 빈 배열이고 유저 수를 묻지 않는다")
        void emptyList() {
            AvatarPaletteListResponse response = service.list();

            assertThat(response.palettes().keySet())
                    .containsExactly(
                            AvatarPaletteType.SKIN, AvatarPaletteType.HAIR, AvatarPaletteType.EYE);
            assertThat(response.palettes().values()).allMatch(List::isEmpty);
            verifyNoInteractions(usageReader);
        }

        @Test
        @DisplayName("종류마다 보이는 순서대로, 색마다 쓰는 유저 수를 싣는다(답이 없는 색은 0)")
        void list() {
            skin(2, "#c98f6b", 1);
            skin(1, "#f6d7c3", 0);
            row(5, AvatarPaletteType.HAIR, "#222222", 0);
            when(usageReader.countUsersByPaletteId(List.of(1L, 5L, 2L)))
                    .thenReturn(Map.of(1L, 12L));

            AvatarPaletteListResponse response = service.list();

            assertThat(view(response, AvatarPaletteType.SKIN))
                    .containsExactly("1:#f6d7c3@0x12", "2:#c98f6b@1x0");
            assertThat(view(response, AvatarPaletteType.HAIR)).containsExactly("5:#222222@0x0");
            assertThat(response.palettes().get(AvatarPaletteType.EYE)).isEmpty();
        }
    }

    @Nested
    @DisplayName("저장")
    class Replace {

        @Test
        @DisplayName("빈 표에 새 색을 넣는다 — 목록의 순서가 보이는 순서(0부터)이고 색은 소문자로 저장한다")
        void addToEmpty() {
            AvatarPaletteListResponse response =
                    replaceSkin(color(null, "#F6D7C3"), color(null, "#c98f6b"));

            assertThat(view(response, AvatarPaletteType.SKIN))
                    .containsExactly("100:#f6d7c3@0x0", "101:#c98f6b@1x0");
            assertThat(steps).containsExactly("flush []", "insert [#f6d7c3, #c98f6b]");
            verify(paletteRepository, never()).deleteAll(anyList());
        }

        @Test
        @DisplayName("id 있는 항목은 그 행의 색·순서를 고치고, 없는 항목은 새 행, 빠진 id 는 지운다")
        void mixed() {
            AvatarPalette first = skin(1, "#f6d7c3", 0);
            AvatarPalette second = skin(2, "#c98f6b", 1);
            skin(3, "#8d5a3c", 2);

            AvatarPaletteListResponse response =
                    replaceSkin(color(2L, "#c98f6b"), color(null, "#ffe0cc"), color(1L, "#f0c8b0"));

            assertThat(view(response, AvatarPaletteType.SKIN))
                    .containsExactly("2:#c98f6b@0x0", "100:#ffe0cc@1x0", "1:#f0c8b0@2x0");
            // 행은 그대로(같은 객체)이고 값만 바뀐다
            assertThat(first.getColor()).isEqualTo("#f0c8b0");
            assertThat(first.getSortOrder()).isEqualTo(2);
            assertThat(second.getSortOrder()).isZero();
            // 삭제 → (임시 값 없음) → 수정 → 추가 순서
            assertThat(steps)
                    .containsExactly(
                            "delete [3]",
                            "flush [1=#f6d7c3, 2=#c98f6b]",
                            "flush [1=#f0c8b0, 2=#c98f6b]",
                            "insert [#ffe0cc]");
        }

        @Test
        @DisplayName("두 색을 서로 맞바꾸면 먼저 임시 값으로 비운 뒤 고친다 — 유니크 제약에 걸리지 않게")
        void swap() {
            skin(1, "#f6d7c3", 0);
            skin(2, "#c98f6b", 1);
            skin(3, "#8d5a3c", 2);

            AvatarPaletteListResponse response =
                    replaceSkin(color(1L, "#c98f6b"), color(2L, "#f6d7c3"), color(3L, "#8d5a3c"));

            assertThat(view(response, AvatarPaletteType.SKIN))
                    .containsExactly("1:#c98f6b@0x0", "2:#f6d7c3@1x0", "3:#8d5a3c@2x0");
            // 색이 바뀌는 두 행만 임시 값을 거친다. 어느 순간에도 같은 색이 두 행에 있지 않다
            assertThat(steps)
                    .containsExactly(
                            "flush [1=~0, 2=~1, 3=#8d5a3c]",
                            "flush [1=#c98f6b, 2=#f6d7c3, 3=#8d5a3c]");
        }

        @Test
        @DisplayName("세 색을 돌려 바꾸고 한 색은 새 색으로 — 색이 바뀌는 행을 모두 임시 값으로 비운다")
        void rotate() {
            skin(1, "#aaaaaa", 0);
            skin(2, "#bbbbbb", 1);
            skin(3, "#cccccc", 2);
            skin(4, "#dddddd", 3);

            AvatarPaletteListResponse response =
                    replaceSkin(
                            color(1L, "#bbbbbb"),
                            color(2L, "#cccccc"),
                            color(3L, "#eeeeee"),
                            color(4L, "#dddddd"));

            assertThat(view(response, AvatarPaletteType.SKIN))
                    .containsExactly(
                            "1:#bbbbbb@0x0", "2:#cccccc@1x0", "3:#eeeeee@2x0", "4:#dddddd@3x0");
            assertThat(steps)
                    .containsExactly(
                            "flush [1=~0, 2=~1, 3=~2, 4=#dddddd]",
                            "flush [1=#bbbbbb, 2=#cccccc, 3=#eeeeee, 4=#dddddd]");
        }

        @Test
        @DisplayName("지운 색을 다른 행이 쓰거나 새 행이 쓸 수 있다 — 삭제를 먼저 내보낸다(임시 값은 쓰지 않는다)")
        void reuseColorOfRemovedRow() {
            skin(1, "#f6d7c3", 0);
            skin(2, "#c98f6b", 1);
            skin(3, "#8d5a3c", 2);

            // 2·3 을 지우고, 1 은 2 가 쓰던 색으로, 새 행은 3 이 쓰던 색으로
            AvatarPaletteListResponse response =
                    replaceSkin(color(1L, "#c98f6b"), color(null, "#8d5a3c"));

            assertThat(view(response, AvatarPaletteType.SKIN))
                    .containsExactly("1:#c98f6b@0x0", "100:#8d5a3c@1x0");
            assertThat(steps)
                    .containsExactly(
                            "delete [2, 3]",
                            "flush [1=#f6d7c3]",
                            "flush [1=#c98f6b]",
                            "insert [#8d5a3c]");
        }

        @Test
        @DisplayName("고쳐서 비운 색을 새 행이 쓸 수 있다 — 수정을 내보낸 뒤에 넣는다")
        void newRowTakesVacatedColor() {
            skin(1, "#f6d7c3", 0);

            AvatarPaletteListResponse response =
                    replaceSkin(color(null, "#f6d7c3"), color(1L, "#000000"));

            assertThat(view(response, AvatarPaletteType.SKIN))
                    .containsExactly("100:#f6d7c3@0x0", "1:#000000@1x0");
            assertThat(steps).containsExactly("flush [1=#000000]", "insert [#f6d7c3]");
        }

        @Test
        @DisplayName("순서만 바꾸면 색은 그대로다")
        void reorderOnly() {
            skin(1, "#f6d7c3", 0);
            skin(2, "#c98f6b", 1);

            AvatarPaletteListResponse response =
                    replaceSkin(color(2L, "#C98F6B"), color(1L, "#f6d7c3"));

            assertThat(view(response, AvatarPaletteType.SKIN))
                    .containsExactly("2:#c98f6b@0x0", "1:#f6d7c3@1x0");
            assertThat(steps).containsExactly("flush [1=#f6d7c3, 2=#c98f6b]");
        }

        @Test
        @DisplayName("빈 목록은 그 종류의 색을 모두 지운다 — 다른 종류는 그대로")
        void clear() {
            skin(1, "#f6d7c3", 0);
            skin(2, "#c98f6b", 1);
            row(5, AvatarPaletteType.HAIR, "#222222", 0);

            AvatarPaletteListResponse response = replaceSkin();

            assertThat(response.palettes().get(AvatarPaletteType.SKIN)).isEmpty();
            assertThat(view(response, AvatarPaletteType.HAIR)).containsExactly("5:#222222@0x0");
            assertThat(steps).containsExactly("delete [1, 2]", "flush []", "flush []");
        }

        @Test
        @DisplayName("쓰는 유저 수는 지울 색에 대해서만 묻고, 응답에는 저장 뒤 목록의 유저 수를 싣는다")
        void usageInResponse() {
            skin(1, "#f6d7c3", 0);
            skin(2, "#c98f6b", 1);
            when(usageReader.countUsersByPaletteId(List.of(2L))).thenReturn(Map.of());
            when(usageReader.countUsersByPaletteId(List.of(1L))).thenReturn(Map.of(1L, 4L));

            AvatarPaletteListResponse response = replaceSkin(color(1L, "#f6d7c3"));

            assertThat(view(response, AvatarPaletteType.SKIN)).containsExactly("1:#f6d7c3@0x4");
        }
    }

    @Nested
    @DisplayName("거절 — 아무것도 바꾸지 않는다")
    class Rejections {

        private AvatarException rejected(AvatarError error, AvatarPaletteReplaceRequest request) {
            AvatarException[] caught = new AvatarException[1];
            assertThatThrownBy(() -> service.replace(request))
                    .isInstanceOfSatisfying(
                            AvatarException.class,
                            e -> {
                                assertThat(e.getError()).isEqualTo(error);
                                caught[0] = e;
                            });
            assertThat(steps).isEmpty();
            return caught[0];
        }

        private AvatarPaletteReplaceRequest skinRequest(AvatarPaletteColorRequest... colors) {
            return new AvatarPaletteReplaceRequest(AvatarPaletteType.SKIN, List.of(colors));
        }

        @Test
        @DisplayName("쓰는 유저가 있는 색은 지울 수 없다 — 409 121136, 그 색과 유저 수를 싣는다")
        void inUse() {
            skin(1, "#f6d7c3", 0);
            skin(2, "#c98f6b", 1);
            skin(3, "#8d5a3c", 2);
            when(usageReader.countUsersByPaletteId(List.of(2L, 3L))).thenReturn(Map.of(3L, 7L));

            AvatarException e =
                    rejected(AvatarError.PALETTE_IN_USE, skinRequest(color(1L, "#000000")));

            assertThat(e.getStatus().value()).isEqualTo(409);
            assertThat(e.getCode()).isEqualTo("121136");
            assertThat(e.getMessageArgs()).containsExactly("#8d5a3c");
            assertThat(e.getDetail())
                    .isEqualTo(
                            Map.of(
                                    "colors",
                                    List.of(new AvatarPaletteColorResponse(3L, "#8d5a3c", 2, 7L))));
            // 함께 보낸 수정도 반영되지 않았다
            assertThat(colorsOf(AvatarPaletteType.SKIN))
                    .containsExactly("1=#f6d7c3", "2=#c98f6b", "3=#8d5a3c");
        }

        @Test
        @DisplayName("쓰는 유저가 있는 색 여러 개를 지우려 하면 모두 알려 준다 · 빈 목록으로 모두 지우는 것도 막는다")
        void inUseMany() {
            skin(1, "#f6d7c3", 0);
            skin(2, "#c98f6b", 1);
            when(usageReader.countUsersByPaletteId(anyCollection()))
                    .thenReturn(Map.of(1L, 1L, 2L, 30L));

            AvatarException e = rejected(AvatarError.PALETTE_IN_USE, skinRequest());

            assertThat(e.getMessageArgs()).containsExactly("#f6d7c3, #c98f6b");
        }

        @Test
        @DisplayName("쓰는 유저가 있어도 지우지 않고 색만 고치는 것은 된다")
        void recolorInUseIsAllowed() {
            skin(1, "#f6d7c3", 0);
            when(usageReader.countUsersByPaletteId(List.of(1L))).thenReturn(Map.of(1L, 9L));

            AvatarPaletteListResponse response = replaceSkin(color(1L, "#000000"));

            assertThat(view(response, AvatarPaletteType.SKIN)).containsExactly("1:#000000@0x9");
        }

        @Test
        @DisplayName("값만 잡아 둔 종류는 400 121130 — 표를 읽지도 않는다")
        void reservedType() {
            rejected(
                    AvatarError.PALETTE_TYPE_NOT_OPEN,
                    new AvatarPaletteReplaceRequest(
                            AvatarPaletteType.HAIR, List.of(color(null, "#222222"))));
            rejected(
                    AvatarError.PALETTE_TYPE_NOT_OPEN,
                    new AvatarPaletteReplaceRequest(AvatarPaletteType.EYE, List.of()));

            verify(paletteRepository, never()).findByPaletteTypeForUpdate(any());
            verifyNoInteractions(usageReader);
        }

        @Test
        @DisplayName("색 형식·같은 색 두 번·20개 초과는 400")
        void colorRules() {
            skin(1, "#f6d7c3", 0);

            rejected(AvatarError.PALETTE_INVALID_COLOR, skinRequest(color(1L, "f6d7c3")));
            rejected(
                    AvatarError.PALETTE_DUPLICATE_COLOR,
                    skinRequest(color(1L, "#f6d7c3"), color(null, "#F6D7C3")));
            AvatarPaletteColorRequest[] many = new AvatarPaletteColorRequest[21];
            for (int i = 0; i < many.length; i++) {
                many[i] = color(null, String.format("#0000%02x", i));
            }
            rejected(AvatarError.PALETTE_TOO_MANY, skinRequest(many));
            verifyNoInteractions(usageReader);
        }

        @Test
        @DisplayName("그 종류에 없는 id(다른 종류의 색·없는 색)와 같은 id 두 번은 400")
        void idRules() {
            skin(1, "#f6d7c3", 0);
            row(5, AvatarPaletteType.HAIR, "#222222", 0);

            // 5 는 있는 색이지만 피부색이 아니다
            rejected(AvatarError.PALETTE_UNKNOWN_ID, skinRequest(color(5L, "#222222")));
            rejected(AvatarError.PALETTE_UNKNOWN_ID, skinRequest(color(99L, "#222222")));
            rejected(
                    AvatarError.PALETTE_DUPLICATE_ID,
                    skinRequest(color(1L, "#f6d7c3"), color(1L, "#c98f6b")));
        }
    }
}
