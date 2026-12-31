package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageStorageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartLayerRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarPartAdminService — 아바타 아이템 등록·수정·삭제·판매 상태")
class AvatarPartAdminServiceTest {

    private static final String PREFIX = "https://images.level-up-together.com/avatar/part/";

    @Mock private AvatarPartRepository partRepository;
    @Mock private AvatarImageStorageService imageStorage;
    @Mock private AvatarStoredFileCleaner fileCleaner;
    @Mock private AvatarLayerBoundsMeasurer boundsMeasurer;
    @Mock private AvatarBundleRepository bundleRepository;
    @InjectMocks private AvatarPartAdminService service;

    @BeforeEach
    void setUp() {
        // 이 테스트의 저장소는 PREFIX 로 시작하는 주소만 발급한 것으로 본다
        lenient()
                .when(imageStorage.isOwned(anyString()))
                .thenAnswer(invocation -> invocation.<String>getArgument(0).startsWith(PREFIX));
    }

    private static String url(String name) {
        return PREFIX + name + ".png";
    }

    private static AvatarPartLayerRequest layer(
            AvatarGender gender, AvatarDirection direction, AvatarLayerPosition position) {
        return new AvatarPartLayerRequest(
                gender, direction, position, url(gender + "-" + direction + "-" + position));
    }

    /** 남·녀 × 정면·옆모습 네 장 */
    private static List<AvatarPartLayerRequest> fourLayers(AvatarLayerPosition position) {
        return List.of(
                layer(AvatarGender.MALE, AvatarDirection.FRONT, position),
                layer(AvatarGender.MALE, AvatarDirection.SIDE, position),
                layer(AvatarGender.FEMALE, AvatarDirection.FRONT, position),
                layer(AvatarGender.FEMALE, AvatarDirection.SIDE, position));
    }

    private static AvatarPartRequest request(
            AvatarSlot slot,
            String nameEn,
            AvatarAcquireType acquireType,
            Integer price,
            Integer requiredLevel,
            Integer acquireLevel,
            Integer sortOrder,
            List<AvatarPartLayerRequest> layers) {
        return new AvatarPartRequest(
                slot,
                "밀짚모자",
                nameEn,
                null,
                null,
                null,
                "여름에 쓰는 모자",
                null,
                null,
                null,
                null,
                acquireType,
                price,
                requiredLevel,
                acquireLevel,
                sortOrder,
                layers);
    }

    private static AvatarPartRequest hatRequest(List<AvatarPartLayerRequest> layers) {
        return request(
                AvatarSlot.HAT, "Straw hat", AvatarAcquireType.PURCHASE, 30, null, null, 1, layers);
    }

    /** 저장돼 있는 아이템 — 네 장의 그림을 가진 모자 */
    private AvatarPart existing(
            long id, AvatarSaleStatus status, AvatarAcquireType acquireType, Integer price) {
        AvatarPart part = AvatarPart.builder().slot(AvatarSlot.HAT).saleStatus(status).build();
        TestReflectionUtils.setId(part, id);
        part.changeTexts(
                new AvatarPartTexts(
                        "밀짚모자", "Straw hat", null, null, null, null, null, null, null, null));
        part.changeAcquire(
                acquireType, price, null, acquireType == AvatarAcquireType.LEVEL ? 5 : null);
        part.replaceLayers(
                fourLayers(AvatarLayerPosition.HAT).stream()
                        .map(
                                l ->
                                        new AvatarPartLayerSpec(
                                                l.gender(),
                                                l.direction(),
                                                l.layerPosition(),
                                                l.imageUrl()))
                        .toList());
        lenient().when(partRepository.findById(id)).thenReturn(Optional.of(part));
        lenient().when(partRepository.findByIdForUpdate(id)).thenReturn(Optional.of(part));
        return part;
    }

    private static AvatarException rejected(ThrowingCallable call, AvatarError error) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        return caught[0];
    }

    @Nested
    @DisplayName("목록·상세")
    class Read {

        @Test
        @DisplayName("거르는 값과 소문자 검색 패턴을 그대로 넘기고, 줄마다 그림을 겹치는 순서대로 싣는다")
        void search() {
            AvatarPart part =
                    existing(7L, AvatarSaleStatus.ON_SALE, AvatarAcquireType.PURCHASE, 30);
            when(partRepository.search(
                            eq(AvatarSlot.HAT),
                            eq(AvatarSaleStatus.ON_SALE),
                            eq("%straw hat%"),
                            any(Pageable.class)))
                    .thenAnswer(
                            invocation ->
                                    new PageImpl<>(
                                            List.of(part),
                                            invocation.<Pageable>getArgument(3),
                                            41));

            AvatarPartPageResponse page =
                    service.search(AvatarSlot.HAT, AvatarSaleStatus.ON_SALE, " Straw HAT ", 2, 20);

            assertThat(page.page()).isEqualTo(2);
            assertThat(page.size()).isEqualTo(20);
            assertThat(page.totalElements()).isEqualTo(41);
            assertThat(page.totalPages()).isEqualTo(3);
            assertThat(page.first()).isFalse();
            assertThat(page.last()).isTrue();
            assertThat(page.content()).hasSize(1);
            assertThat(page.content().get(0).id()).isEqualTo(7L);
            assertThat(page.content().get(0).layers()).hasSize(4);
        }

        @Test
        @DisplayName("페이지 번호·크기는 다듬는다 — 음수 페이지는 0, 크기 0 이하는 20, 100 초과는 100. 정렬은 넘기지 않는다")
        void pageBounds() {
            when(partRepository.search(isNull(), isNull(), isNull(), any(Pageable.class)))
                    .thenAnswer(
                            invocation ->
                                    new PageImpl<AvatarPart>(
                                            List.of(), invocation.<Pageable>getArgument(3), 0));
            ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);

            service.search(null, null, "   ", -3, 0);
            service.search(null, null, null, 1, 500);
            service.search(null, null, "", 0, 100);

            verify(partRepository, org.mockito.Mockito.times(3))
                    .search(isNull(), isNull(), isNull(), pageable.capture());
            assertThat(pageable.getAllValues())
                    .containsExactly(
                            PageRequest.of(0, 20), PageRequest.of(1, 100), PageRequest.of(0, 100));
            assertThat(pageable.getAllValues()).allMatch(p -> p.getSort().isUnsorted());
        }

        @Test
        @DisplayName("검색어의 %·_·! 는 글자 그대로 찾게 이스케이프한다")
        void likePattern() {
            assertThat(AvatarPartAdminService.likePattern(null)).isNull();
            assertThat(AvatarPartAdminService.likePattern("  ")).isNull();
            assertThat(AvatarPartAdminService.likePattern("모자")).isEqualTo("%모자%");
            assertThat(AvatarPartAdminService.likePattern("Hat")).isEqualTo("%hat%");
            assertThat(AvatarPartAdminService.likePattern("100%_a!")).isEqualTo("%100!%!_a!!%");
        }

        @Test
        @DisplayName("상세 — 그림은 겹치는 순서 → 방향 → 성별 순이고 자리의 순서 숫자와 색 입히기 값을 함께 싣는다")
        void get() {
            AvatarPart part = AvatarPart.builder().slot(AvatarSlot.BODY).build();
            TestReflectionUtils.setId(part, 3L);
            part.changeTexts(
                    new AvatarPartTexts(
                            "기본 몸", null, null, null, null, null, null, null, null, null));
            part.changeAcquire(AvatarAcquireType.DEFAULT, null, null, null);
            part.replaceLayers(
                    List.of(
                            new AvatarPartLayerSpec(
                                    AvatarGender.FEMALE,
                                    AvatarDirection.FRONT,
                                    AvatarLayerPosition.BODY_DETAIL,
                                    url("detail-f")),
                            new AvatarPartLayerSpec(
                                    AvatarGender.FEMALE,
                                    AvatarDirection.SIDE,
                                    AvatarLayerPosition.BODY,
                                    url("body-f-side")),
                            new AvatarPartLayerSpec(
                                    AvatarGender.FEMALE,
                                    AvatarDirection.FRONT,
                                    AvatarLayerPosition.BODY,
                                    url("body-f")),
                            new AvatarPartLayerSpec(
                                    AvatarGender.MALE,
                                    AvatarDirection.FRONT,
                                    AvatarLayerPosition.BODY,
                                    url("body-m"))));
            when(partRepository.findById(3L)).thenReturn(Optional.of(part));

            AvatarPartResponse response = service.get(3L);

            assertThat(response.slot()).isEqualTo(AvatarSlot.BODY);
            assertThat(response.saleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
            assertThat(response.layers())
                    .extracting(AvatarPartLayerResponse::imageUrl)
                    .containsExactly(
                            url("body-m"), url("body-f"), url("body-f-side"), url("detail-f"));
            assertThat(response.layers())
                    .extracting(AvatarPartLayerResponse::zOrder)
                    .containsExactly(30, 30, 30, 40);
            // 몸에는 피부색을 입히고, 그 위에 얹는 그림에는 입히지 않는다
            assertThat(response.layers())
                    .extracting(AvatarPartLayerResponse::tint)
                    .containsExactly(
                            AvatarLayerTint.SKIN, AvatarLayerTint.SKIN, AvatarLayerTint.SKIN, null);
        }

        @Test
        @DisplayName("없는 아이템은 404 121101")
        void notFound() {
            when(partRepository.findById(99L)).thenReturn(Optional.empty());

            AvatarException e = rejected(() -> service.get(99L), AvatarError.PART_NOT_FOUND);
            assertThat(e.getStatus().value()).isEqualTo(404);
            assertThat(e.getCode()).isEqualTo("121101");
        }
    }

    @Nested
    @DisplayName("등록")
    class Create {

        @Test
        @DisplayName("늘 준비 중으로 저장한다 — 이름·설명은 다듬고 그림을 함께 넣는다")
        void create() {
            AvatarPartRequest request =
                    new AvatarPartRequest(
                            AvatarSlot.HAT,
                            "  밀짚모자 ",
                            " Straw hat ",
                            " ",
                            null,
                            "草帽",
                            " 여름 모자 ",
                            "",
                            null,
                            null,
                            null,
                            AvatarAcquireType.PURCHASE,
                            30,
                            5,
                            null,
                            null,
                            fourLayers(AvatarLayerPosition.HAT));

            AvatarPartResponse response = service.create(request);

            ArgumentCaptor<AvatarPart> saved = ArgumentCaptor.forClass(AvatarPart.class);
            verify(partRepository).saveAndFlush(saved.capture());
            AvatarPart part = saved.getValue();
            assertThat(part.getSlot()).isEqualTo(AvatarSlot.HAT);
            assertThat(part.getSaleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
            assertThat(part.getName()).isEqualTo("밀짚모자");
            assertThat(part.getNameEn()).isEqualTo("Straw hat");
            assertThat(part.getNameAr()).isNull(); // 공백만 있으면 비운다
            assertThat(part.getNameZh()).isEqualTo("草帽");
            assertThat(part.getDescription()).isEqualTo("여름 모자");
            assertThat(part.getDescriptionEn()).isNull();
            assertThat(part.getPrice()).isEqualTo(30);
            assertThat(part.getRequiredLevel()).isEqualTo(5);
            assertThat(part.getSortOrder()).isZero(); // 비우면 0
            assertThat(part.getLayers()).hasSize(4);
            assertThat(response.saleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
            assertThat(response.layers()).hasSize(4);
            verifyNoInteractions(fileCleaner);
        }

        @Test
        @DisplayName("얻는 방법에 쓰이지 않는 값은 보내도 버린다")
        void dropsUnusedAcquireValues() {
            AvatarPartResponse level =
                    service.create(
                            request(
                                    AvatarSlot.TOP,
                                    null,
                                    AvatarAcquireType.LEVEL,
                                    30,
                                    5,
                                    7,
                                    4,
                                    List.of()));
            assertThat(level.price()).isNull();
            assertThat(level.requiredLevel()).isNull();
            assertThat(level.acquireLevel()).isEqualTo(7);
            assertThat(level.sortOrder()).isEqualTo(4);

            AvatarPartResponse basic =
                    service.create(
                            request(
                                    AvatarSlot.TOP,
                                    null,
                                    AvatarAcquireType.DEFAULT,
                                    30,
                                    5,
                                    7,
                                    null,
                                    List.of()));
            assertThat(basic.price()).isNull();
            assertThat(basic.requiredLevel()).isNull();
            assertThat(basic.acquireLevel()).isNull();
        }

        @Test
        @DisplayName("준비 중에는 그림·영어 이름·가격이 없어도 등록된다(판매 중으로 바꿀 때 본다)")
        void draftIsLenient() {
            AvatarPartResponse response =
                    service.create(
                            request(
                                    AvatarSlot.SHOES,
                                    null,
                                    AvatarAcquireType.PURCHASE,
                                    null,
                                    null,
                                    null,
                                    null,
                                    List.of()));

            assertThat(response.layers()).isEmpty();
            assertThat(response.price()).isNull();
        }

        @Test
        @DisplayName("자리만 잡아 둔 부위는 400 121103 — 저장하지 않는다")
        void reservedSlot() {
            rejected(
                    () ->
                            service.create(
                                    request(
                                            AvatarSlot.GLASSES,
                                            null,
                                            AvatarAcquireType.DEFAULT,
                                            null,
                                            null,
                                            null,
                                            null,
                                            List.of())),
                    AvatarError.SLOT_NOT_OPEN);
            verify(partRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("음수 가격·1 미만 레벨은 400 121105")
        void invalidNumbers() {
            rejected(
                    () ->
                            service.create(
                                    request(
                                            AvatarSlot.HAT,
                                            null,
                                            AvatarAcquireType.PURCHASE,
                                            -1,
                                            null,
                                            null,
                                            null,
                                            List.of())),
                    AvatarError.INVALID_NUMBER);
            // 버려질 값이어도 음수는 받지 않는다
            rejected(
                    () ->
                            service.create(
                                    request(
                                            AvatarSlot.HAT,
                                            null,
                                            AvatarAcquireType.DEFAULT,
                                            null,
                                            0,
                                            null,
                                            null,
                                            List.of())),
                    AvatarError.INVALID_NUMBER);
            verify(partRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("그림 올리기 API 가 발급하지 않은 주소는 400 121107")
        void foreignImageUrl() {
            AvatarException e =
                    rejected(
                            () ->
                                    service.create(
                                            hatRequest(
                                                    List.of(
                                                            new AvatarPartLayerRequest(
                                                                    AvatarGender.UNISEX,
                                                                    AvatarDirection.FRONT,
                                                                    AvatarLayerPosition.HAT,
                                                                    "https://evil.example.com/a.png")))),
                            AvatarError.LAYER_IMAGE_NOT_OWNED);

            assertThat(e.getDetail())
                    .isEqualTo(Map.of("image_url", "https://evil.example.com/a.png"));
            verify(partRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("그림 규칙(허용되지 않은 자리·중복·공용과 남녀 함께)을 어기면 저장하지 않는다")
        void layerRules() {
            rejected(
                    () ->
                            service.create(
                                    hatRequest(
                                            List.of(
                                                    layer(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.TOP)))),
                    AvatarError.LAYER_POSITION_NOT_ALLOWED);
            rejected(
                    () ->
                            service.create(
                                    hatRequest(
                                            List.of(
                                                    layer(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAT),
                                                    layer(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAT)))),
                    AvatarError.LAYER_DUPLICATE);
            rejected(
                    () ->
                            service.create(
                                    hatRequest(
                                            List.of(
                                                    layer(
                                                            AvatarGender.UNISEX,
                                                            AvatarDirection.SIDE,
                                                            AvatarLayerPosition.HAT),
                                                    layer(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.SIDE,
                                                            AvatarLayerPosition.HAT)))),
                    AvatarError.LAYER_UNISEX_CONFLICT);
            verify(partRepository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("수정")
    class Update {

        @Test
        @DisplayName("값과 그림 목록을 통째로 바꾸고, 안 쓰게 된 그림은 정리기에 넘긴다 — 판매 상태는 그대로")
        void update() {
            AvatarPart part = existing(7L, AvatarSaleStatus.DRAFT, AvatarAcquireType.PURCHASE, 30);
            List<String> previous = new ArrayList<>(part.layerImageUrls());
            List<AvatarPartLayerRequest> layers =
                    List.of(
                            layer(
                                    AvatarGender.UNISEX,
                                    AvatarDirection.FRONT,
                                    AvatarLayerPosition.HAT),
                            // 같은 (성별, 방향, 자리)인데 그림만 바꾼다
                            new AvatarPartLayerRequest(
                                    AvatarGender.MALE,
                                    AvatarDirection.SIDE,
                                    AvatarLayerPosition.HAT,
                                    " " + url("new-male-side") + " "));

            AvatarPartResponse response =
                    service.update(
                            7L,
                            request(
                                    AvatarSlot.HAT,
                                    "Sun hat",
                                    AvatarAcquireType.LEVEL,
                                    30,
                                    null,
                                    9,
                                    8,
                                    layers));

            verify(partRepository).saveAndFlush(part);
            assertThat(part.getNameEn()).isEqualTo("Sun hat");
            assertThat(part.getAcquireType()).isEqualTo(AvatarAcquireType.LEVEL);
            assertThat(part.getPrice()).isNull();
            assertThat(part.getAcquireLevel()).isEqualTo(9);
            assertThat(part.getSortOrder()).isEqualTo(8);
            assertThat(part.getSaleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
            assertThat(part.layerImageUrls())
                    .containsExactlyInAnyOrder(
                            url("UNISEX-FRONT-HAT"), url("new-male-side")); // 주소는 다듬는다
            verify(fileCleaner).scheduleCleanup(previous, part.layerImageUrls());
            assertThat(response.layers()).hasSize(2);
        }

        @Test
        @DisplayName("정렬 순서를 비우면 그대로 둔다")
        void keepsSortOrderWhenAbsent() {
            AvatarPart part = existing(7L, AvatarSaleStatus.DRAFT, AvatarAcquireType.PURCHASE, 30);
            part.changeSortOrder(5);

            service.update(
                    7L,
                    request(
                            AvatarSlot.HAT,
                            "Straw hat",
                            AvatarAcquireType.PURCHASE,
                            30,
                            null,
                            null,
                            null,
                            fourLayers(AvatarLayerPosition.HAT)));

            assertThat(part.getSortOrder()).isEqualTo(5);
        }

        @Test
        @DisplayName("없는 아이템은 404 121101")
        void notFound() {
            when(partRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

            rejected(() -> service.update(99L, hatRequest(List.of())), AvatarError.PART_NOT_FOUND);
        }

        @Test
        @DisplayName("부위를 바꾸려 하면 400 121104 — 아무것도 바꾸지 않는다")
        void slotImmutable() {
            AvatarPart part = existing(7L, AvatarSaleStatus.DRAFT, AvatarAcquireType.PURCHASE, 30);

            rejected(
                    () ->
                            service.update(
                                    7L,
                                    request(
                                            AvatarSlot.TOP,
                                            "Shirt",
                                            AvatarAcquireType.PURCHASE,
                                            30,
                                            null,
                                            null,
                                            null,
                                            List.of())),
                    AvatarError.SLOT_IMMUTABLE);

            assertThat(part.getNameEn()).isEqualTo("Straw hat");
            assertThat(part.getLayers()).hasSize(4);
            verify(partRepository, never()).saveAndFlush(any());
            verifyNoInteractions(fileCleaner);
        }

        @Test
        @DisplayName("숫자 범위와 그림 규칙은 수정에서도 같다")
        void validatesLikeCreate() {
            existing(7L, AvatarSaleStatus.DRAFT, AvatarAcquireType.PURCHASE, 30);

            rejected(
                    () ->
                            service.update(
                                    7L,
                                    request(
                                            AvatarSlot.HAT,
                                            null,
                                            AvatarAcquireType.PURCHASE,
                                            30,
                                            null,
                                            null,
                                            -1,
                                            List.of())),
                    AvatarError.INVALID_NUMBER);
            rejected(
                    () ->
                            service.update(
                                    7L,
                                    hatRequest(
                                            List.of(
                                                    new AvatarPartLayerRequest(
                                                            AvatarGender.UNISEX,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAT,
                                                            "/uploads/other/a.png")))),
                    AvatarError.LAYER_IMAGE_NOT_OWNED);
            rejected(
                    () ->
                            service.update(
                                    7L,
                                    hatRequest(
                                            List.of(
                                                    layer(
                                                            AvatarGender.UNISEX,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAIR_FRONT)))),
                    AvatarError.LAYER_POSITION_NOT_ALLOWED);
            verify(partRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("판매한 적이 있는 무료 아이템은 다이아 구매로 바꿀 수 없다 — 400 121106")
        void freeToPaidAfterSale() {
            AvatarPart ended =
                    existing(7L, AvatarSaleStatus.ENDED, AvatarAcquireType.DEFAULT, null);

            rejected(
                    () -> service.update(7L, hatRequest(fourLayers(AvatarLayerPosition.HAT))),
                    AvatarError.FREE_TO_PAID);

            assertThat(ended.getAcquireType()).isEqualTo(AvatarAcquireType.DEFAULT);
            verify(partRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("준비 중인 무료 아이템은 다이아 구매로 바꿀 수 있다")
        void freeToPaidInDraft() {
            AvatarPart draft = existing(7L, AvatarSaleStatus.DRAFT, AvatarAcquireType.LEVEL, null);

            service.update(7L, hatRequest(fourLayers(AvatarLayerPosition.HAT)));

            assertThat(draft.getAcquireType()).isEqualTo(AvatarAcquireType.PURCHASE);
            assertThat(draft.getPrice()).isEqualTo(30);
            assertThat(draft.getAcquireLevel()).isNull();
        }

        @Test
        @DisplayName("판매 중인 아이템은 고친 뒤에도 판매 조건을 지켜야 한다 — 어기면 400 121112 이고 값은 그대로다")
        void onSaleMustStayReady() {
            AvatarPart part =
                    existing(7L, AvatarSaleStatus.ON_SALE, AvatarAcquireType.PURCHASE, 30);

            // 영어 이름을 지우고, 가격을 0 으로, 그림을 한 장만 남긴다
            AvatarException e =
                    rejected(
                            () ->
                                    service.update(
                                            7L,
                                            request(
                                                    AvatarSlot.HAT,
                                                    " ",
                                                    AvatarAcquireType.PURCHASE,
                                                    0,
                                                    null,
                                                    null,
                                                    null,
                                                    List.of(
                                                            layer(
                                                                    AvatarGender.MALE,
                                                                    AvatarDirection.FRONT,
                                                                    AvatarLayerPosition.HAT)))),
                            AvatarError.NOT_READY_FOR_SALE);

            assertThat(e.getDetail())
                    .isEqualTo(
                            Map.of(
                                    "missing",
                                    List.of(
                                            "NAME_EN",
                                            "LAYER_MALE_SIDE",
                                            "LAYER_FEMALE_FRONT",
                                            "LAYER_FEMALE_SIDE",
                                            "PRICE")));
            assertThat(part.getNameEn()).isEqualTo("Straw hat");
            assertThat(part.getPrice()).isEqualTo(30);
            assertThat(part.getLayers()).hasSize(4);
            verify(partRepository, never()).saveAndFlush(any());
            verifyNoInteractions(fileCleaner);
        }

        @Test
        @DisplayName("판매 중인 아이템도 조건을 지키는 수정은 된다 — 판매 상태는 그대로 판매 중")
        void onSaleUpdate() {
            AvatarPart part =
                    existing(7L, AvatarSaleStatus.ON_SALE, AvatarAcquireType.PURCHASE, 30);

            service.update(
                    7L,
                    request(
                            AvatarSlot.HAT,
                            "Sun hat",
                            AvatarAcquireType.PURCHASE,
                            50,
                            3,
                            null,
                            2,
                            List.of(
                                    layer(
                                            AvatarGender.UNISEX,
                                            AvatarDirection.FRONT,
                                            AvatarLayerPosition.HAT),
                                    layer(
                                            AvatarGender.UNISEX,
                                            AvatarDirection.SIDE,
                                            AvatarLayerPosition.HAT))));

            assertThat(part.getSaleStatus()).isEqualTo(AvatarSaleStatus.ON_SALE);
            assertThat(part.getPrice()).isEqualTo(50);
            assertThat(part.getRequiredLevel()).isEqualTo(3);
            assertThat(part.getLayers()).hasSize(2);
        }

        @Test
        @DisplayName("판매 끝인 아이템은 판매 조건을 보지 않는다(다시 판매 중으로 바꿀 때 본다)")
        void endedSkipsReadiness() {
            AvatarPart part = existing(7L, AvatarSaleStatus.ENDED, AvatarAcquireType.PURCHASE, 30);

            service.update(
                    7L,
                    request(
                            AvatarSlot.HAT,
                            null,
                            AvatarAcquireType.PURCHASE,
                            null,
                            null,
                            null,
                            null,
                            List.of()));

            assertThat(part.getNameEn()).isNull();
            assertThat(part.getLayers()).isEmpty();
            assertThat(part.getSaleStatus()).isEqualTo(AvatarSaleStatus.ENDED);
        }
    }

    @Nested
    @DisplayName("삭제")
    class Delete {

        @Test
        @DisplayName("준비 중인 아이템은 지우고 그 그림을 정리기에 넘긴다")
        void deleteDraft() {
            AvatarPart part = existing(7L, AvatarSaleStatus.DRAFT, AvatarAcquireType.PURCHASE, 30);
            List<String> urls = new ArrayList<>(part.layerImageUrls());

            service.delete(7L);

            verify(partRepository).delete(part);
            verify(fileCleaner).scheduleCleanup(urls, List.of());
        }

        @Test
        @DisplayName("묶음에 든 아이템은 준비 중이어도 409 121169 — value.bundle_ids, 문구에 묶음 수")
        void inBundleCannotBeDeleted() {
            existing(7L, AvatarSaleStatus.DRAFT, AvatarAcquireType.PURCHASE, 30);
            when(bundleRepository.findBundleIdsByPartId(7L)).thenReturn(List.of(4L, 9L));

            AvatarException e = rejected(() -> service.delete(7L), AvatarError.PART_IN_BUNDLE);

            assertThat(e.getStatus().value()).isEqualTo(409);
            assertThat(e.getCode()).isEqualTo("121169");
            assertThat(e.getDetail()).isEqualTo(Map.of("bundle_ids", List.of(4L, 9L)));
            assertThat(e.getMessageArgs()).containsExactly("2");
            verify(partRepository, never()).delete(any(AvatarPart.class));
            verifyNoInteractions(fileCleaner);
        }

        @Test
        @DisplayName("판매 중·판매 끝은 409 121113 — 지우지 않는다")
        void soldCannotBeDeleted() {
            for (AvatarSaleStatus status :
                    List.of(AvatarSaleStatus.ON_SALE, AvatarSaleStatus.ENDED)) {
                existing(7L, status, AvatarAcquireType.PURCHASE, 30);

                AvatarException e =
                        rejected(() -> service.delete(7L), AvatarError.DELETE_NOT_DRAFT);
                assertThat(e.getStatus().value()).isEqualTo(409);
                assertThat(e.getDetail()).isEqualTo(Map.of("sale_status", status.name()));
            }
            verify(partRepository, never()).delete(any(AvatarPart.class));
            verifyNoInteractions(fileCleaner);
        }

        @Test
        @DisplayName("없는 아이템은 404 121101")
        void notFound() {
            when(partRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

            rejected(() -> service.delete(99L), AvatarError.PART_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("판매 상태 변경")
    class Status {

        private AvatarPartResponse change(long id, AvatarSaleStatus status) {
            return service.changeStatus(id, new AvatarPartStatusRequest(status));
        }

        @Test
        @DisplayName("준비 중 → 판매 중 → 판매 끝 → 판매 중")
        void transitions() {
            AvatarPart part = existing(7L, AvatarSaleStatus.DRAFT, AvatarAcquireType.PURCHASE, 30);

            assertThat(change(7L, AvatarSaleStatus.ON_SALE).saleStatus())
                    .isEqualTo(AvatarSaleStatus.ON_SALE);
            assertThat(change(7L, AvatarSaleStatus.ENDED).saleStatus())
                    .isEqualTo(AvatarSaleStatus.ENDED);
            assertThat(change(7L, AvatarSaleStatus.ON_SALE).saleStatus())
                    .isEqualTo(AvatarSaleStatus.ON_SALE);

            assertThat(part.getSaleStatus()).isEqualTo(AvatarSaleStatus.ON_SALE);
            verify(partRepository, org.mockito.Mockito.times(3)).saveAndFlush(part);
        }

        @Test
        @DisplayName("같은 상태로의 요청은 그대로 성공한다 — 조건이 모자라도 저장하지 않고 통과")
        void sameStatusIsNoOp() {
            AvatarPart part =
                    existing(7L, AvatarSaleStatus.ON_SALE, AvatarAcquireType.PURCHASE, 30);
            part.replaceLayers(List.of()); // 판매 조건이 깨진 상태라도

            assertThat(change(7L, AvatarSaleStatus.ON_SALE).saleStatus())
                    .isEqualTo(AvatarSaleStatus.ON_SALE);

            AvatarPart draft = existing(8L, AvatarSaleStatus.DRAFT, AvatarAcquireType.PURCHASE, 30);
            assertThat(change(8L, AvatarSaleStatus.DRAFT).saleStatus())
                    .isEqualTo(AvatarSaleStatus.DRAFT);
            assertThat(draft.getSaleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
            verify(partRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("준비 중으로는 되돌릴 수 없고 준비 중에서 바로 판매 끝으로 갈 수 없다 — 400 121111")
        void invalidTransitions() {
            existing(7L, AvatarSaleStatus.ON_SALE, AvatarAcquireType.PURCHASE, 30);
            rejected(
                    () -> change(7L, AvatarSaleStatus.DRAFT),
                    AvatarError.INVALID_STATUS_TRANSITION);

            existing(8L, AvatarSaleStatus.ENDED, AvatarAcquireType.PURCHASE, 30);
            rejected(
                    () -> change(8L, AvatarSaleStatus.DRAFT),
                    AvatarError.INVALID_STATUS_TRANSITION);

            existing(9L, AvatarSaleStatus.DRAFT, AvatarAcquireType.PURCHASE, 30);
            rejected(
                    () -> change(9L, AvatarSaleStatus.ENDED),
                    AvatarError.INVALID_STATUS_TRANSITION);
            verify(partRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("판매 중으로 바꿀 때 조건이 모자라면 400 121112 — 모자란 항목을 싣고 상태는 그대로")
        void notReady() {
            AvatarPart part = AvatarPart.builder().slot(AvatarSlot.TOP).build();
            TestReflectionUtils.setId(part, 5L);
            part.changeTexts(
                    new AvatarPartTexts(
                            "셔츠", null, null, null, null, null, null, null, null, null));
            part.changeAcquire(AvatarAcquireType.LEVEL, null, null, null);
            part.replaceLayers(
                    List.of(
                            new AvatarPartLayerSpec(
                                    AvatarGender.FEMALE,
                                    AvatarDirection.FRONT,
                                    AvatarLayerPosition.TOP,
                                    url("f-front")),
                            new AvatarPartLayerSpec(
                                    AvatarGender.FEMALE,
                                    AvatarDirection.SIDE,
                                    AvatarLayerPosition.TOP,
                                    url("f-side"))));
            when(partRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(part));

            AvatarException e =
                    rejected(
                            () -> change(5L, AvatarSaleStatus.ON_SALE),
                            AvatarError.NOT_READY_FOR_SALE);

            assertThat(e.getDetail())
                    .isEqualTo(
                            Map.of(
                                    "missing",
                                    List.of(
                                            "NAME_EN",
                                            "LAYER_MALE_FRONT",
                                            "LAYER_MALE_SIDE",
                                            "ACQUIRE_LEVEL")));
            assertThat(part.getSaleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
            verify(partRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("판매 끝에서 다시 판매 중으로 바꿀 때도 조건을 본다 · 판매 끝으로 바꿀 때는 보지 않는다")
        void readinessOnlyWhenGoingOnSale() {
            AvatarPart ended = existing(7L, AvatarSaleStatus.ENDED, AvatarAcquireType.PURCHASE, 30);
            ended.replaceLayers(List.of());
            rejected(() -> change(7L, AvatarSaleStatus.ON_SALE), AvatarError.NOT_READY_FOR_SALE);

            AvatarPart onSale =
                    existing(8L, AvatarSaleStatus.ON_SALE, AvatarAcquireType.PURCHASE, 30);
            onSale.replaceLayers(List.of());
            assertThat(change(8L, AvatarSaleStatus.ENDED).saleStatus())
                    .isEqualTo(AvatarSaleStatus.ENDED);
        }

        @Test
        @DisplayName("없는 아이템은 404 121101")
        void notFound() {
            when(partRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

            rejected(() -> change(99L, AvatarSaleStatus.ON_SALE), AvatarError.PART_NOT_FOUND);
        }
    }
}
