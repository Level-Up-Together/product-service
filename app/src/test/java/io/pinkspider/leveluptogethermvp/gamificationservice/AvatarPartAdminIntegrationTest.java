package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartImageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageProperties;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse.ContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartLayerRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartLayerRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 아바타 아이템 어드민 API 를 실제 DB(H2)·실제 빈·실제 파일 저장소로 확인한다. Mockito 단위 테스트로는 보이지 않는 것들이다:
 *
 * <ul>
 *   <li>목록 JPQL — 거르기, 5개 언어 이름 검색(대소문자 무시·{@code %}/{@code _} 글자 그대로), 부위(enum 선언 순서) → 정렬 순서 → ID
 *       정렬, 페이지 수.
 *   <li>그림 목록을 통째로 바꿀 때 유니크 제약({@code uk_avatar_part_layer})에 걸리지 않는지 — Hibernate 는 INSERT 를 DELETE
 *       보다 먼저 보낸다.
 *   <li>안 쓰게 된 그림 파일이 <b>커밋 뒤에</b> 지워지고, 다른 아이템이 쓰는 파일은 남는지.
 *   <li>플랫폼 예외 핸들러가 함께 있는 실제 컨텍스트에서 요청 검증·형식 오류가 400 으로 나가는지, 문구가 요청 언어로 나가는지.
 * </ul>
 *
 * <p>기본 스프링 컨텍스트를 그대로 쓴다(빈을 바꾸지 않는다). 서비스가 스스로 커밋해야 "커밋 뒤 삭제"가 일어나므로 테스트 트랜잭션을 걸지 않고, 만든 행과 파일은 끝에
 * 지운다. 파일은 test 프로필의 로컬 저장소({@code uploads/avatar/part/})에 실제로 쓰인다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("아바타 아이템 어드민 통합 테스트")
class AvatarPartAdminIntegrationTest {

    /** 다른 테스트 데이터와 겹치지 않는 이름 조각 */
    private static final String MARK = "lut986";

    private static final String BASE = "/api/internal/avatar/parts";
    private static final int CANVAS_WIDTH = 391;
    private static final int CANVAS_HEIGHT = 300;

    @Autowired private AvatarPartAdminService service;
    @Autowired private AvatarPartImageService imageService;
    @Autowired private AvatarPartRepository partRepository;
    @Autowired private AvatarPartLayerRepository layerRepository;
    @Autowired private AvatarImageProperties imageProperties;
    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private ObjectMapper objectMapper;

    private final List<Long> partIds = new ArrayList<>();
    private final List<String> uploadedUrls = new ArrayList<>();

    @AfterEach
    void cleanUp() throws IOException {
        for (Long id : partIds) {
            if (partRepository.existsById(id)) {
                partRepository.deleteById(id);
            }
        }
        for (String url : uploadedUrls) {
            Files.deleteIfExists(fileOf(url));
        }
    }

    // ---------- 도우미 ----------

    /** 투명 배경 위에 (left, top)~(right, bottom) 을 칠한 캔버스 크기 PNG */
    private static byte[] png(int width, int height, int left, int top, int right, int bottom) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                image.setRGB(x, y, 0xFF3366CC);
            }
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String upload() {
        return upload(120, 40, 270, 294);
    }

    /** (left, top)~(right, bottom) 을 칠한 그림을 올린다 */
    private String upload(int left, int top, int right, int bottom) {
        AvatarPartImageUploadResponse uploaded =
                imageService.upload(
                        new MockMultipartFile(
                                "file",
                                "part.png",
                                "image/png",
                                png(CANVAS_WIDTH, CANVAS_HEIGHT, left, top, right, bottom)));
        uploadedUrls.add(uploaded.url());
        return uploaded.url();
    }

    private Path fileOf(String url) {
        return Paths.get(
                imageProperties.getPath(), "part", url.substring(url.lastIndexOf('/') + 1));
    }

    private static AvatarPartLayerRequest layer(
            AvatarGender gender,
            AvatarDirection direction,
            AvatarLayerPosition position,
            String url) {
        return new AvatarPartLayerRequest(gender, direction, position, url);
    }

    private static AvatarPartRequest request(
            AvatarSlot slot,
            String name,
            String nameEn,
            AvatarAcquireType acquireType,
            Integer price,
            Integer acquireLevel,
            Integer sortOrder,
            List<AvatarPartLayerRequest> layers) {
        return new AvatarPartRequest(
                slot,
                name,
                nameEn,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                acquireType,
                price,
                null,
                acquireLevel,
                sortOrder,
                layers);
    }

    private AvatarPartResponse create(AvatarPartRequest request) {
        AvatarPartResponse created = service.create(request);
        partIds.add(created.id());
        return created;
    }

    private AvatarPartResponse createNamed(
            AvatarSlot slot,
            String name,
            String nameEn,
            String nameAr,
            String nameJa,
            String nameZh,
            int sortOrder) {
        return create(
                new AvatarPartRequest(
                        slot,
                        name,
                        nameEn,
                        nameAr,
                        nameJa,
                        nameZh,
                        null,
                        null,
                        null,
                        null,
                        null,
                        AvatarAcquireType.DEFAULT,
                        null,
                        null,
                        null,
                        sortOrder,
                        List.of()));
    }

    private List<Long> searchIds(AvatarSlot slot, AvatarSaleStatus status, String keyword) {
        return service.search(slot, status, keyword, 0, 100).content().stream()
                .map(AvatarPartResponse::id)
                .toList();
    }

    private static AvatarException rejected(Runnable call, AvatarError error) {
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

    // ---------- 그림의 보이는 범위 ----------

    private static AvatarPartLayerResponse layerOf(
            AvatarPartResponse part, AvatarDirection direction) {
        return part.layers().stream()
                .filter(layer -> layer.direction() == direction)
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("그림의 보이는 범위 — 저장할 때 저장소의 파일을 읽어 채우고, 주소가 그대로면 다시 읽지 않고, 주소가 바뀐 그림만 다시 잰다")
    void contentBounds() throws IOException {
        String hatFront = upload(150, 8, 240, 60);
        String hatSide = upload(160, 10, 230, 58);
        AvatarPartRequest request =
                request(
                        AvatarSlot.HAT,
                        MARK + "-bounds 모자",
                        "Bounds hat",
                        AvatarAcquireType.DEFAULT,
                        null,
                        null,
                        0,
                        List.of(
                                layer(
                                        AvatarGender.UNISEX,
                                        AvatarDirection.FRONT,
                                        AvatarLayerPosition.HAT,
                                        hatFront),
                                layer(
                                        AvatarGender.UNISEX,
                                        AvatarDirection.SIDE,
                                        AvatarLayerPosition.HAT,
                                        hatSide)));

        // 등록 — 그림마다 범위가 채워진다(그림 올리기가 준 값과 같다)
        AvatarPartResponse created = create(request);
        assertThat(layerOf(created, AvatarDirection.FRONT).contentBounds())
                .isEqualTo(new AvatarContentBounds(150, 8, 240, 60));
        assertThat(layerOf(created, AvatarDirection.SIDE).contentBounds())
                .isEqualTo(new AvatarContentBounds(160, 10, 230, 58));
        assertThat(layerOf(service.get(created.id()), AvatarDirection.FRONT).contentBounds())
                .isEqualTo(new AvatarContentBounds(150, 8, 240, 60));

        // 주소가 그대로면 다시 읽지 않는다 — 파일을 지워도 재 둔 범위가 남는다
        Files.delete(fileOf(hatFront));
        AvatarPartResponse unchanged = service.update(created.id(), request);
        assertThat(layerOf(unchanged, AvatarDirection.FRONT).contentBounds())
                .isEqualTo(new AvatarContentBounds(150, 8, 240, 60));

        // 옆모습 그림만 바꾼다 — 그 그림만 다시 잰다
        String newSide = upload(100, 20, 200, 90);
        AvatarPartResponse changed =
                service.update(
                        created.id(),
                        request(
                                AvatarSlot.HAT,
                                MARK + "-bounds 모자",
                                "Bounds hat",
                                AvatarAcquireType.DEFAULT,
                                null,
                                null,
                                0,
                                List.of(
                                        layer(
                                                AvatarGender.UNISEX,
                                                AvatarDirection.FRONT,
                                                AvatarLayerPosition.HAT,
                                                hatFront),
                                        layer(
                                                AvatarGender.UNISEX,
                                                AvatarDirection.SIDE,
                                                AvatarLayerPosition.HAT,
                                                newSide))));
        assertThat(layerOf(changed, AvatarDirection.FRONT).contentBounds())
                .isEqualTo(new AvatarContentBounds(150, 8, 240, 60));
        assertThat(layerOf(changed, AvatarDirection.SIDE).contentBounds())
                .isEqualTo(new AvatarContentBounds(100, 20, 200, 90));
    }

    @Test
    @DisplayName("그림 파일을 읽지 못해도 아이템 저장은 성공한다 — 범위만 비고(null), 다음에 저장할 때 다시 잰다")
    void contentBoundsUnreadable() throws IOException {
        String url = upload(150, 8, 240, 60);
        Path file = fileOf(url);
        byte[] png = Files.readAllBytes(file);
        Files.delete(file);
        AvatarPartRequest request =
                request(
                        AvatarSlot.HAT,
                        MARK + "-unreadable 모자",
                        null,
                        AvatarAcquireType.DEFAULT,
                        null,
                        null,
                        0,
                        List.of(
                                layer(
                                        AvatarGender.UNISEX,
                                        AvatarDirection.FRONT,
                                        AvatarLayerPosition.HAT,
                                        url)));

        AvatarPartResponse created = create(request);

        assertThat(created.layers()).hasSize(1);
        assertThat(created.layers().get(0).contentBounds()).isNull();

        // 파일이 돌아온 뒤 같은 내용으로 다시 저장하면 비어 있던 범위가 채워진다
        Files.write(file, png);
        AvatarPartResponse saved = service.update(created.id(), request);
        assertThat(saved.layers().get(0).contentBounds())
                .isEqualTo(new AvatarContentBounds(150, 8, 240, 60));
    }

    // ---------- 목록 JPQL ----------

    @Test
    @DisplayName("목록 — 부위(enum 선언 순서) → 정렬 순서 → ID 순으로 나온다(부위 이름의 글자 순이 아니다)")
    void sortOrder() {
        // 만든 순서를 일부러 섞는다. 글자 순이면 BODY·BOTTOM·HAIR·HAT·SHOES·TOP 이 된다
        Long hat = createNamed(AvatarSlot.HAT, MARK + "-sort 모자", null, null, null, null, 0).id();
        Long top2 = createNamed(AvatarSlot.TOP, MARK + "-sort 상의2", null, null, null, null, 2).id();
        Long bottom =
                createNamed(AvatarSlot.BOTTOM, MARK + "-sort 하의", null, null, null, null, 0).id();
        Long top1 = createNamed(AvatarSlot.TOP, MARK + "-sort 상의1", null, null, null, null, 1).id();
        Long body = createNamed(AvatarSlot.BODY, MARK + "-sort 몸", null, null, null, null, 9).id();
        Long shoes =
                createNamed(AvatarSlot.SHOES, MARK + "-sort 신발", null, null, null, null, 0).id();
        Long hair = createNamed(AvatarSlot.HAIR, MARK + "-sort 머리", null, null, null, null, 0).id();
        // 같은 부위·같은 정렬 순서면 먼저 만든(ID 가 작은) 것이 먼저
        Long top1b =
                createNamed(AvatarSlot.TOP, MARK + "-sort 상의1b", null, null, null, null, 1).id();

        assertThat(searchIds(null, null, MARK + "-sort"))
                .containsExactly(body, hair, top1, top1b, top2, bottom, shoes, hat);
    }

    @Test
    @DisplayName("목록 — 부위와 판매 상태로 거른다")
    void filters() {
        String url = upload();
        Long draftHat =
                createNamed(AvatarSlot.HAT, MARK + "-filter 모자", null, null, null, null, 0).id();
        Long draftTop =
                createNamed(AvatarSlot.TOP, MARK + "-filter 상의", null, null, null, null, 0).id();
        Long onSaleHat =
                create(
                                request(
                                        AvatarSlot.HAT,
                                        MARK + "-filter 판매 모자",
                                        "On sale hat",
                                        AvatarAcquireType.DEFAULT,
                                        null,
                                        null,
                                        1,
                                        List.of(
                                                layer(
                                                        AvatarGender.UNISEX,
                                                        AvatarDirection.FRONT,
                                                        AvatarLayerPosition.HAT,
                                                        url),
                                                layer(
                                                        AvatarGender.UNISEX,
                                                        AvatarDirection.SIDE,
                                                        AvatarLayerPosition.HAT,
                                                        url))))
                        .id();
        service.changeStatus(onSaleHat, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE));

        String keyword = MARK + "-filter";
        assertThat(searchIds(null, null, keyword)).containsExactly(draftTop, draftHat, onSaleHat);
        assertThat(searchIds(AvatarSlot.HAT, null, keyword)).containsExactly(draftHat, onSaleHat);
        assertThat(searchIds(AvatarSlot.TOP, null, keyword)).containsExactly(draftTop);
        assertThat(searchIds(AvatarSlot.SHOES, null, keyword)).isEmpty();
        assertThat(searchIds(null, AvatarSaleStatus.ON_SALE, keyword)).containsExactly(onSaleHat);
        assertThat(searchIds(null, AvatarSaleStatus.DRAFT, keyword))
                .containsExactly(draftTop, draftHat);
        assertThat(searchIds(null, AvatarSaleStatus.ENDED, keyword)).isEmpty();
        assertThat(searchIds(AvatarSlot.HAT, AvatarSaleStatus.DRAFT, keyword))
                .containsExactly(draftHat);
        // 검색어 없이 거르기만 — 다른 테스트의 행이 섞여도 이 테스트의 행은 들어 있다
        assertThat(searchIds(AvatarSlot.HAT, AvatarSaleStatus.ON_SALE, null)).contains(onSaleHat);
        assertThat(searchIds(null, null, null)).contains(draftHat, draftTop, onSaleHat);
        assertThat(searchIds(null, null, "  ")).contains(draftHat, draftTop, onSaleHat);
    }

    @Test
    @DisplayName("목록 — 5개 언어 이름 어느 것으로든 찾고 대소문자를 가리지 않는다")
    void keywordSearch() {
        Long id =
                createNamed(
                                AvatarSlot.HAT,
                                MARK + " 밀짚모자",
                                MARK + " Straw HAT",
                                MARK + " قبعة قش",
                                MARK + " 麦わら帽子",
                                MARK + " 草帽子",
                                0)
                        .id();
        Long other = createNamed(AvatarSlot.HAT, MARK + " 야구 모자", null, null, null, null, 1).id();

        assertThat(searchIds(null, null, "밀짚모자")).containsExactly(id);
        assertThat(searchIds(null, null, MARK + " straw hat")).containsExactly(id);
        assertThat(searchIds(null, null, MARK.toUpperCase() + " STRAW")).containsExactly(id);
        assertThat(searchIds(null, null, "قبعة قش")).containsExactly(id);
        assertThat(searchIds(null, null, "麦わら")).containsExactly(id);
        assertThat(searchIds(null, null, "草帽子")).containsExactly(id);
        // 가운데 조각으로도 찾는다
        assertThat(searchIds(null, null, "986 밀짚")).containsExactly(id);
        assertThat(searchIds(null, null, MARK + " 야구")).containsExactly(other);
        assertThat(searchIds(null, null, MARK + " 없는 이름")).isEmpty();
    }

    @Test
    @DisplayName("목록 — 검색어의 %·_ 는 아무 글자가 아니라 그 글자 그대로 찾는다")
    void keywordWildcardsAreLiteral() {
        Long percent =
                createNamed(AvatarSlot.TOP, MARK + "-wild 50% 할인", null, null, null, null, 0).id();
        Long underscore =
                createNamed(AvatarSlot.TOP, MARK + "-wild a_b", null, null, null, null, 1).id();
        Long plain =
                createNamed(AvatarSlot.TOP, MARK + "-wild axb", null, null, null, null, 2).id();
        Long bang =
                createNamed(AvatarSlot.TOP, MARK + "-wild wow!", null, null, null, null, 3).id();

        assertThat(searchIds(null, null, MARK + "-wild 50%")).containsExactly(percent);
        assertThat(searchIds(null, null, MARK + "-wild a_b")).containsExactly(underscore);
        assertThat(searchIds(null, null, MARK + "-wild a")).containsExactly(underscore, plain);
        assertThat(searchIds(null, null, "wow!")).containsExactly(bang);
        // % 하나만으로 모든 행이 나오지 않는다
        assertThat(searchIds(null, null, "%")).contains(percent).doesNotContain(underscore, plain);
    }

    @Test
    @DisplayName("목록 — 페이지를 나눠도 전체 건수와 순서가 맞고 줄마다 그림이 실린다")
    void paging() {
        String url = upload();
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(
                    create(
                                    request(
                                            AvatarSlot.SHOES,
                                            MARK + "-page 신발" + i,
                                            null,
                                            AvatarAcquireType.DEFAULT,
                                            null,
                                            null,
                                            i,
                                            List.of(
                                                    layer(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.SHOES,
                                                            url),
                                                    layer(
                                                            AvatarGender.MALE,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.SHOES_OVER,
                                                            url))))
                            .id());
        }

        AvatarPartPageResponse first = service.search(null, null, MARK + "-page", 0, 2);
        AvatarPartPageResponse last = service.search(null, null, MARK + "-page", 2, 2);

        assertThat(first.totalElements()).isEqualTo(5);
        assertThat(first.totalPages()).isEqualTo(3);
        assertThat(first.first()).isTrue();
        assertThat(first.last()).isFalse();
        assertThat(first.content())
                .extracting(AvatarPartResponse::id)
                .containsExactly(ids.get(0), ids.get(1));
        assertThat(last.content()).extracting(AvatarPartResponse::id).containsExactly(ids.get(4));
        assertThat(last.last()).isTrue();
        // 줄마다 그림이 겹치는 순서로 실린다 (신발 60 → 바지를 덮는 부츠 80)
        assertThat(first.content())
                .allSatisfy(
                        part ->
                                assertThat(part.layers())
                                        .extracting(AvatarPartLayerResponse::zOrder)
                                        .containsExactly(60, 80));
    }

    // ---------- 등록 → 수정 → 판매 상태 → 삭제, 실제 파일 ----------

    @Test
    @DisplayName("그림 올리기 — 통과한 PNG 가 저장소에 그대로 쓰이고 보이는 범위(발끝 포함)를 돌려준다")
    void uploadStoresFile() throws IOException {
        byte[] png = png(CANVAS_WIDTH, CANVAS_HEIGHT, 120, 40, 270, 294);

        AvatarPartImageUploadResponse uploaded =
                imageService.upload(new MockMultipartFile("file", "hair.png", "image/png", png));
        uploadedUrls.add(uploaded.url());

        assertThat(uploaded.width()).isEqualTo(CANVAS_WIDTH);
        assertThat(uploaded.height()).isEqualTo(CANVAS_HEIGHT);
        assertThat(uploaded.sizeBytes()).isEqualTo(png.length);
        assertThat(uploaded.contentBounds()).isEqualTo(new ContentBounds(120, 40, 270, 294));
        assertThat(uploaded.url()).contains("/uploads/avatar/part/").endsWith(".png");
        assertThat(Files.readAllBytes(fileOf(uploaded.url()))).isEqualTo(png);

        // 크기가 다른 그림은 저장하지 않는다
        AvatarException e =
                rejected(
                        () ->
                                imageService.upload(
                                        new MockMultipartFile(
                                                "file",
                                                "big.png",
                                                "image/png",
                                                png(512, 512, 10, 10, 20, 20))),
                        AvatarError.IMAGE_CANVAS_MISMATCH);
        assertThat(e.getDetail())
                .isEqualTo(
                        Map.of(
                                "expected_width",
                                CANVAS_WIDTH,
                                "expected_height",
                                CANVAS_HEIGHT,
                                "actual_width",
                                512,
                                "actual_height",
                                512));
    }

    @Test
    @DisplayName("등록 → 판매 중 → 수정 → 판매 끝 → 다시 판매 중: 값이 DB 에 남고, 판매한 아이템은 지울 수 없다")
    void lifecycle() {
        String bodyUrl = upload();
        String detailUrl = upload();
        List<AvatarPartLayerRequest> layers = new ArrayList<>();
        for (AvatarGender gender : List.of(AvatarGender.MALE, AvatarGender.FEMALE)) {
            for (AvatarDirection direction : AvatarDirection.values()) {
                layers.add(layer(gender, direction, AvatarLayerPosition.BODY, bodyUrl));
            }
        }
        layers.add(
                layer(
                        AvatarGender.UNISEX,
                        AvatarDirection.FRONT,
                        AvatarLayerPosition.BODY_DETAIL,
                        detailUrl));

        // 등록 — 준비 중으로 시작하고, 얻는 방법에 쓰이지 않는 값은 버린다
        AvatarPartResponse created =
                create(
                        request(
                                AvatarSlot.BODY,
                                MARK + "-life 기본 몸",
                                null,
                                AvatarAcquireType.LEVEL,
                                30,
                                3,
                                null,
                                layers));
        assertThat(created.saleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
        assertThat(created.price()).isNull();
        assertThat(created.acquireLevel()).isEqualTo(3);
        assertThat(created.sortOrder()).isZero();
        assertThat(created.createdAt()).isNotNull();
        assertThat(created.layers()).hasSize(5).allSatisfy(l -> assertThat(l.id()).isNotNull());
        // 몸에는 피부색을 입히고 그 위에 얹는 그림에는 입히지 않는다. 얹는 그림이 가장 앞
        assertThat(created.layers())
                .extracting(AvatarPartLayerResponse::tint)
                .containsExactly(
                        AvatarLayerTint.SKIN,
                        AvatarLayerTint.SKIN,
                        AvatarLayerTint.SKIN,
                        AvatarLayerTint.SKIN,
                        null);
        assertThat(created.layers().get(4).layerPosition())
                .isEqualTo(AvatarLayerPosition.BODY_DETAIL);
        Long id = created.id();

        // 영어 이름이 없어 판매 중이 될 수 없다
        AvatarException notReady =
                rejected(
                        () ->
                                service.changeStatus(
                                        id, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE)),
                        AvatarError.NOT_READY_FOR_SALE);
        assertThat(notReady.getDetail()).isEqualTo(Map.of("missing", List.of("NAME_EN")));
        assertThat(service.get(id).saleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);

        // 영어 이름을 채우면 된다
        service.update(
                id,
                request(
                        AvatarSlot.BODY,
                        MARK + "-life 기본 몸",
                        "Basic body",
                        AvatarAcquireType.LEVEL,
                        null,
                        3,
                        4,
                        layers));
        assertThat(
                        service.changeStatus(
                                        id, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE))
                                .saleStatus())
                .isEqualTo(AvatarSaleStatus.ON_SALE);
        // 같은 상태로 다시 불러도 성공
        assertThat(
                        service.changeStatus(
                                        id, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE))
                                .saleStatus())
                .isEqualTo(AvatarSaleStatus.ON_SALE);

        AvatarPartResponse onSale = service.get(id);
        assertThat(onSale.nameEn()).isEqualTo("Basic body");
        assertThat(onSale.sortOrder()).isEqualTo(4);
        assertThat(onSale.modifiedAt()).isNotNull();

        // 판매 중에는: 준비 중으로 못 돌아가고, 무료 → 유료로 못 바꾸고, 판매 조건을 깨는 수정도 안 되고, 지울 수도 없다
        rejected(
                () -> service.changeStatus(id, new AvatarPartStatusRequest(AvatarSaleStatus.DRAFT)),
                AvatarError.INVALID_STATUS_TRANSITION);
        rejected(
                () ->
                        service.update(
                                id,
                                request(
                                        AvatarSlot.BODY,
                                        MARK + "-life 기본 몸",
                                        "Basic body",
                                        AvatarAcquireType.PURCHASE,
                                        30,
                                        null,
                                        null,
                                        layers)),
                AvatarError.FREE_TO_PAID);
        rejected(
                () ->
                        service.update(
                                id,
                                request(
                                        AvatarSlot.BODY,
                                        MARK + "-life 기본 몸",
                                        "Basic body",
                                        AvatarAcquireType.LEVEL,
                                        null,
                                        3,
                                        null,
                                        layers.subList(0, 1))),
                AvatarError.NOT_READY_FOR_SALE);
        rejected(() -> service.delete(id), AvatarError.DELETE_NOT_DRAFT);
        // 거절된 수정은 아무것도 바꾸지 않았다
        AvatarPartResponse unchanged = service.get(id);
        assertThat(unchanged.acquireType()).isEqualTo(AvatarAcquireType.LEVEL);
        assertThat(unchanged.layers()).hasSize(5);
        assertThat(unchanged.saleStatus()).isEqualTo(AvatarSaleStatus.ON_SALE);

        // 판매 끝 ↔ 판매 중
        assertThat(
                        service.changeStatus(
                                        id, new AvatarPartStatusRequest(AvatarSaleStatus.ENDED))
                                .saleStatus())
                .isEqualTo(AvatarSaleStatus.ENDED);
        rejected(() -> service.delete(id), AvatarError.DELETE_NOT_DRAFT);
        assertThat(
                        service.changeStatus(
                                        id, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE))
                                .saleStatus())
                .isEqualTo(AvatarSaleStatus.ON_SALE);
        assertThat(partRepository.existsById(id)).isTrue();
        assertThat(Files.exists(fileOf(bodyUrl))).isTrue();
        assertThat(Files.exists(fileOf(detailUrl))).isTrue();
    }

    @Test
    @DisplayName("수정 — 그림 목록을 통째로 바꿔도 유니크 제약에 걸리지 않고, 같은 (성별, 방향, 자리)는 행을 그대로 쓴다")
    void replaceLayersKeepsRowsWithSameKey() {
        String first = upload();
        String second = upload();
        AvatarPartResponse created =
                create(
                        request(
                                AvatarSlot.HAIR,
                                MARK + "-layers 단발",
                                null,
                                AvatarAcquireType.DEFAULT,
                                null,
                                null,
                                null,
                                List.of(
                                        layer(
                                                AvatarGender.MALE,
                                                AvatarDirection.FRONT,
                                                AvatarLayerPosition.HAIR_FRONT,
                                                first),
                                        layer(
                                                AvatarGender.MALE,
                                                AvatarDirection.SIDE,
                                                AvatarLayerPosition.HAIR_FRONT,
                                                first))));
        Long keptLayerId =
                created.layers().stream()
                        .filter(l -> l.direction() == AvatarDirection.FRONT)
                        .findFirst()
                        .orElseThrow()
                        .id();

        // ① 같은 (남, 정면, 앞머리) 의 그림만 바꾸고 ② (남, 옆모습) 은 빼고 ③ (녀, 정면, 뒷머리) 를 더한다
        AvatarPartResponse updated =
                service.update(
                        created.id(),
                        request(
                                AvatarSlot.HAIR,
                                MARK + "-layers 단발",
                                null,
                                AvatarAcquireType.DEFAULT,
                                null,
                                null,
                                null,
                                List.of(
                                        layer(
                                                AvatarGender.MALE,
                                                AvatarDirection.FRONT,
                                                AvatarLayerPosition.HAIR_FRONT,
                                                second),
                                        layer(
                                                AvatarGender.FEMALE,
                                                AvatarDirection.FRONT,
                                                AvatarLayerPosition.HAIR_BACK,
                                                first))));

        assertThat(updated.layers()).hasSize(2).allSatisfy(l -> assertThat(l.id()).isNotNull());
        // 뒷머리(20)가 앞머리(160)보다 먼저
        assertThat(updated.layers())
                .extracting(AvatarPartLayerResponse::layerPosition)
                .containsExactly(AvatarLayerPosition.HAIR_BACK, AvatarLayerPosition.HAIR_FRONT);
        AvatarPartLayerResponse kept = updated.layers().get(1);
        assertThat(kept.id()).isEqualTo(keptLayerId);
        assertThat(kept.imageUrl()).isEqualTo(second);
        // 다시 읽어도 같다 (DB 에 그렇게 저장됐다)
        assertThat(service.get(created.id()).layers()).isEqualTo(updated.layers());

        // 같은 요청을 한 번 더 보내도(모든 행이 같은 키) 그대로다
        AvatarPartResponse again =
                service.update(
                        created.id(),
                        request(
                                AvatarSlot.HAIR,
                                MARK + "-layers 단발",
                                null,
                                AvatarAcquireType.DEFAULT,
                                null,
                                null,
                                null,
                                List.of(
                                        layer(
                                                AvatarGender.MALE,
                                                AvatarDirection.FRONT,
                                                AvatarLayerPosition.HAIR_FRONT,
                                                second),
                                        layer(
                                                AvatarGender.FEMALE,
                                                AvatarDirection.FRONT,
                                                AvatarLayerPosition.HAIR_BACK,
                                                first))));
        assertThat(again.layers()).isEqualTo(updated.layers());
    }

    @Test
    @DisplayName("안 쓰게 된 그림 파일은 커밋 뒤에 지운다 — 다른 아이템이 쓰는 파일은 남고, 아이템을 지우면 그 그림도 지운다")
    void unusedFilesAreDeletedAfterCommit() {
        String shared = upload();
        String onlyA = upload();
        String replacement = upload();
        Long a =
                create(
                                request(
                                        AvatarSlot.TOP,
                                        MARK + "-file 셔츠A",
                                        null,
                                        AvatarAcquireType.DEFAULT,
                                        null,
                                        null,
                                        null,
                                        List.of(
                                                layer(
                                                        AvatarGender.MALE,
                                                        AvatarDirection.FRONT,
                                                        AvatarLayerPosition.TOP,
                                                        shared),
                                                layer(
                                                        AvatarGender.MALE,
                                                        AvatarDirection.SIDE,
                                                        AvatarLayerPosition.TOP,
                                                        onlyA))))
                        .id();
        Long b =
                create(
                                request(
                                        AvatarSlot.TOP,
                                        MARK + "-file 셔츠B",
                                        null,
                                        AvatarAcquireType.DEFAULT,
                                        null,
                                        null,
                                        null,
                                        List.of(
                                                layer(
                                                        AvatarGender.FEMALE,
                                                        AvatarDirection.FRONT,
                                                        AvatarLayerPosition.TOP,
                                                        shared))))
                        .id();
        assertThat(layerRepository.countByImageUrl(shared)).isEqualTo(2);

        // A 의 그림을 모두 새 그림 하나로 바꾼다 — A 만 쓰던 파일은 지워지고, B 도 쓰는 파일은 남는다
        service.update(
                a,
                request(
                        AvatarSlot.TOP,
                        MARK + "-file 셔츠A",
                        null,
                        AvatarAcquireType.DEFAULT,
                        null,
                        null,
                        null,
                        List.of(
                                layer(
                                        AvatarGender.UNISEX,
                                        AvatarDirection.FRONT,
                                        AvatarLayerPosition.TOP,
                                        replacement))));

        assertThat(Files.exists(fileOf(onlyA))).isFalse();
        assertThat(Files.exists(fileOf(shared))).isTrue();
        assertThat(Files.exists(fileOf(replacement))).isTrue();
        assertThat(layerRepository.countByImageUrl(shared)).isEqualTo(1);

        // 거절된 수정은 파일을 지우지 않는다 (롤백)
        rejected(
                () ->
                        service.update(
                                a,
                                request(
                                        AvatarSlot.HAT,
                                        MARK + "-file 셔츠A",
                                        null,
                                        AvatarAcquireType.DEFAULT,
                                        null,
                                        null,
                                        null,
                                        List.of())),
                AvatarError.SLOT_IMMUTABLE);
        assertThat(Files.exists(fileOf(replacement))).isTrue();

        // 준비 중인 아이템은 지울 수 있고, 그 아이템만 쓰던 그림도 함께 지운다
        service.delete(a);
        assertThat(partRepository.existsById(a)).isFalse();
        assertThat(layerRepository.countByImageUrl(replacement)).isZero();
        assertThat(Files.exists(fileOf(replacement))).isFalse();
        assertThat(Files.exists(fileOf(shared))).isTrue();

        // 마지막으로 쓰던 아이템까지 지우면 함께 쓰던 파일도 지운다
        service.delete(b);
        assertThat(Files.exists(fileOf(shared))).isFalse();
        rejected(() -> service.get(b), AvatarError.PART_NOT_FOUND);
    }

    @Test
    @DisplayName("이 서버의 그림 올리기 API 가 발급하지 않은 주소는 받지 않는다")
    void foreignImageUrlIsRejected() {
        for (String url :
                List.of(
                        "https://evil.example.com/uploads/avatar/part/0b6f8c1e-5d2a-4f0e-9a7b-3c1d2e4f5a6b.png",
                        "/uploads/tower/npc/0b6f8c1e-5d2a-4f0e-9a7b-3c1d2e4f5a6b.png",
                        "/uploads/avatar/part/../part/0b6f8c1e-5d2a-4f0e-9a7b-3c1d2e4f5a6b.png")) {
            rejected(
                    () ->
                            service.create(
                                    request(
                                            AvatarSlot.HAT,
                                            MARK + "-foreign 모자",
                                            null,
                                            AvatarAcquireType.DEFAULT,
                                            null,
                                            null,
                                            null,
                                            List.of(
                                                    layer(
                                                            AvatarGender.UNISEX,
                                                            AvatarDirection.FRONT,
                                                            AvatarLayerPosition.HAT,
                                                            url)))),
                    AvatarError.LAYER_IMAGE_NOT_OWNED);
        }
        assertThat(searchIds(null, null, MARK + "-foreign")).isEmpty();
    }

    // ---------- HTTP — 플랫폼 예외 핸들러가 함께 있는 실제 컨텍스트 ----------

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    @DisplayName("HTTP — 그림 올리기 → 등록 → 목록이 실제 컨텍스트에서 이어진다")
    void httpFlow() throws Exception {
        MockMvc mockMvc = mockMvc();

        String uploadBody =
                mockMvc.perform(
                                multipart(BASE + "/images")
                                        .file(
                                                new MockMultipartFile(
                                                        "file",
                                                        "hat.png",
                                                        "image/png",
                                                        png(
                                                                CANVAS_WIDTH,
                                                                CANVAS_HEIGHT,
                                                                150,
                                                                10,
                                                                240,
                                                                90))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.value.width").value(CANVAS_WIDTH))
                        .andExpect(jsonPath("$.value.content_bounds.left").value(150))
                        .andExpect(jsonPath("$.value.content_bounds.bottom").value(90))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        String url = objectMapper.readTree(uploadBody).path("value").path("url").asText();
        uploadedUrls.add(url);

        String createBody =
                mockMvc.perform(
                                post(BASE)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "slot",
                                                                "HAT",
                                                                "name",
                                                                MARK + "-http 모자",
                                                                "acquire_type",
                                                                "PURCHASE",
                                                                "price",
                                                                30,
                                                                "layers",
                                                                List.of(
                                                                        Map.of(
                                                                                "gender", "UNISEX",
                                                                                "direction",
                                                                                        "FRONT",
                                                                                "layer_position",
                                                                                        "HAT",
                                                                                "image_url", url,
                                                                                // 응답에만 있는 값은 보내도 무시
                                                                                "tint", "SKIN",
                                                                                "z_order", 1))))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.value.sale_status").value("DRAFT"))
                        .andExpect(jsonPath("$.value.price").value(30))
                        .andExpect(jsonPath("$.value.layers[0].z_order").value(170))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        JsonNode created = objectMapper.readTree(createBody).path("value");
        partIds.add(created.path("id").asLong());
        // 색을 입히지 않는 자리 — tint 키는 있고 값은 null
        assertThat(created.path("layers").get(0).has("tint")).isTrue();
        assertThat(created.path("layers").get(0).get("tint").isNull()).isTrue();

        mockMvc.perform(
                        get(BASE)
                                .queryParam("slot", "HAT")
                                .queryParam("sale_status", "DRAFT")
                                .queryParam("keyword", MARK + "-HTTP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.total_elements").value(1))
                .andExpect(jsonPath("$.value.content[0].id").value(created.path("id").asLong()))
                .andExpect(jsonPath("$.value.content[0].layers[0].image_url").value(url));
    }

    @Test
    @DisplayName("HTTP — 요청 검증·형식 오류와 규칙 위반이 500 이 아니라 4xx 1211xx 로, 요청 언어의 문구로 나간다")
    void httpRejections() throws Exception {
        MockMvc mockMvc = mockMvc();

        // 요청 검증(Bean Validation)
        mockMvc.perform(
                        post(BASE)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"slot\":\"HAT\",\"acquire_type\":\"DEFAULT\",\"layers\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.message").value("요청 값을 확인해 주세요: name"))
                .andExpect(jsonPath("$.value.field").value("name"));
        // 본문 형식(모르는 enum 값)
        mockMvc.perform(
                        post(BASE)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"slot\":\"WING\",\"name\":\"x\",\"acquire_type\":\"DEFAULT\","
                                            + "\"layers\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.message").value("Please check the request value: slot"));
        // 쿼리·경로 값의 형식 — 플랫폼 핸들러만 있으면 500 000500 이다
        mockMvc.perform(get(BASE).queryParam("sale_status", "SOLD"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.value.field").value("sale_status"));
        mockMvc.perform(get(BASE + "/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
        // 파일 파트 없음 — 플랫폼 핸들러만 있으면 500 이다
        mockMvc.perform(multipart(BASE + "/images").header(HttpHeaders.ACCEPT_LANGUAGE, "ja"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121120"))
                .andExpect(jsonPath("$.message").value("画像ファイルをアップロードしてください。"));
        // 규칙 위반 — 열리지 않은 부위
        mockMvc.perform(
                        post(BASE)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "zh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"slot\":\"GLASSES\",\"name\":\""
                                                + MARK
                                                + "-reject\","
                                                + "\"acquire_type\":\"DEFAULT\",\"layers\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121103"))
                .andExpect(jsonPath("$.message").value("该部位暂时无法登记：GLASSES"))
                .andExpect(jsonPath("$.value.slot").value("GLASSES"));
        // 없는 아이템
        mockMvc.perform(
                        get(BASE + "/{id}", Long.MAX_VALUE)
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ar"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121101"))
                .andExpect(jsonPath("$.message").value("لم يتم العثور على عنصر الأفاتار."));
        // 그림 검사 — PNG 가 아닌 파일
        mockMvc.perform(
                        multipart(BASE + "/images")
                                .file(
                                        new MockMultipartFile(
                                                "file",
                                                "a.png",
                                                "image/png",
                                                "not an image".getBytes()))
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121121"))
                .andExpect(jsonPath("$.message").value("PNG 파일만 올릴 수 있습니다."));

        assertThat(searchIds(null, null, MARK + "-reject")).isEmpty();
    }
}
