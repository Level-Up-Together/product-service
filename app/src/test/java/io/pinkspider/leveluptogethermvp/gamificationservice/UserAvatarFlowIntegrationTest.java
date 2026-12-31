package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPaletteAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarCreator;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteReplaceRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarRenderLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSkinColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRef;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarWearablePartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.MyAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.PublicAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.UserAvatarSaveRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatar;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.entity.Friendship;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.enums.FriendshipStatus;
import io.pinkspider.leveluptogethermvp.userservice.friend.infrastructure.FriendshipRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

/**
 * 유저의 아바타(조회·저장·남의 아바타)를 실제 DB(H2)·실제 빈으로 확인한다. Mockito 단위 테스트로는 보이지 않는 것들이다:
 *
 * <ul>
 *   <li>"없으면 만들기"(별도 트랜잭션의 {@code ON CONFLICT DO NOTHING}) → 행 잠금 → 저장이 한 요청에서 이어지는지, 거절된 요청이 빈 행을
 *       남기지 않는지.
 *   <li>입은 부위를 통째로 바꿀 때 유니크 제약({@code uk_user_avatar_slot})에 걸리지 않는지 — Hibernate 는 INSERT 를 DELETE
 *       보다 먼저 보낸다.
 *   <li>부위와 그림을 한 번에 읽는 JPQL(기본 제공 부위 + 요청한 ID), 색을 쓰는 유저 수 JPQL.
 *   <li>차단 목록이 실제 친구 관계 표에서 읽히는지(내가 차단한 경우만 가린다).
 *   <li>플랫폼 예외 핸들러·문구 번들이 함께 있는 실제 컨텍스트에서 거절이 4xx 와 요청 언어 문구로 나가는지.
 * </ul>
 *
 * <p>기본 스프링 컨텍스트를 그대로 쓴다. 서비스가 스스로 커밋하는 것까지 보려고 테스트 트랜잭션을 걸지 않고, 아바타 표는 테스트마다 비운다. "기본 구성이 준비됐는가"는
 * 표 전체로 정해지는 값이라 부위·색 표도 비우고 시작한다(다른 테스트는 자기 행을 끝에 지운다).
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("유저 아바타 통합 테스트")
class UserAvatarFlowIntegrationTest {

    private static final String ME = "lut988-me";
    private static final String OTHER = "lut988-other";
    private static final String NOBODY = "lut988-nobody";
    private static final AvatarGender MALE = AvatarGender.MALE;
    private static final AvatarGender FEMALE = AvatarGender.FEMALE;
    private static final AvatarGender UNISEX = AvatarGender.UNISEX;
    private static final AvatarDirection FRONT = AvatarDirection.FRONT;
    private static final AvatarDirection SIDE = AvatarDirection.SIDE;

    @Autowired private UserAvatarService service;
    @Autowired private UserAvatarCreator creator;
    @Autowired private AvatarPaletteAdminService paletteAdminService;
    @Autowired private AvatarPartRepository partRepository;
    @Autowired private AvatarPaletteRepository paletteRepository;
    @Autowired private UserAvatarRepository userAvatarRepository;
    @Autowired private UserAvatarPartRepository userAvatarPartRepository;
    @Autowired private FriendshipRepository friendshipRepository;
    @Autowired private WebApplicationContext webApplicationContext;

    @Autowired
    @Qualifier("gamificationTransactionManager")
    private PlatformTransactionManager gamificationTransactionManager;

    private final List<Long> friendshipIds = new ArrayList<>();

    // 기본 제공 부위(판매 중) — seedDefaults 가 채운다
    private Long body;
    private Long hair;
    private Long top;
    private Long bottom;

    @BeforeEach
    void emptyTables() {
        clearTables();
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        clearTables();
        friendshipRepository.deleteAllById(friendshipIds);
        friendshipIds.clear();
    }

    private void clearTables() {
        userAvatarRepository.deleteAll();
        userAvatarPartRepository.deleteAll();
        partRepository.deleteAll();
        paletteRepository.deleteAll();
    }

    // ---------- 도우미 ----------

    private record Layer(
            AvatarGender gender, AvatarDirection direction, AvatarLayerPosition position) {}

    /** 남·녀 × 정면·옆모습 네 장 */
    private static List<Layer> gendered(AvatarLayerPosition position) {
        return List.of(
                new Layer(MALE, FRONT, position),
                new Layer(MALE, SIDE, position),
                new Layer(FEMALE, FRONT, position),
                new Layer(FEMALE, SIDE, position));
    }

    /** 한 성별(또는 공용) × 정면·옆모습 두 장 */
    private static List<Layer> only(AvatarGender gender, AvatarLayerPosition position) {
        return List.of(new Layer(gender, FRONT, position), new Layer(gender, SIDE, position));
    }

    private static String url(
            String name,
            AvatarGender gender,
            AvatarDirection direction,
            AvatarLayerPosition position) {
        return "https://cdn.test/avatar/part/"
                + name
                + "-"
                + gender
                + "-"
                + direction
                + "-"
                + position
                + ".png";
    }

    /** 부위를 표에 바로 넣는다(어드민 API 의 판매 조건을 거치지 않고 원하는 상태를 만든다) */
    @SafeVarargs
    private Long seedPart(
            String name,
            AvatarSlot slot,
            AvatarAcquireType acquireType,
            AvatarSaleStatus status,
            int sortOrder,
            List<Layer>... layerGroups) {
        AvatarPart part =
                AvatarPart.builder().slot(slot).saleStatus(status).sortOrder(sortOrder).build();
        part.changeTexts(
                new AvatarPartTexts(
                        name + " 한국어",
                        name + " English",
                        null,
                        name + " 日本語",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null));
        part.changeAcquire(
                acquireType,
                acquireType == AvatarAcquireType.PURCHASE ? 30 : null,
                null,
                acquireType == AvatarAcquireType.LEVEL ? 5 : null);
        List<AvatarPartLayerSpec> specs = new ArrayList<>();
        for (List<Layer> group : layerGroups) {
            for (Layer layer : group) {
                specs.add(
                        new AvatarPartLayerSpec(
                                layer.gender(),
                                layer.direction(),
                                layer.position(),
                                url(name, layer.gender(), layer.direction(), layer.position())));
            }
        }
        part.replaceLayers(specs);
        return partRepository.saveAndFlush(part).getId();
    }

    private Long seedDefault(String name, AvatarSlot slot, int sortOrder, List<Layer> layers) {
        return seedPart(
                name, slot, AvatarAcquireType.DEFAULT, AvatarSaleStatus.ON_SALE, sortOrder, layers);
    }

    /** 남·녀 모두 몸·머리카락·상의·하의의 기본 부위가 있는 상태 */
    private void seedDefaults() {
        body =
                seedPart(
                        "body",
                        AvatarSlot.BODY,
                        AvatarAcquireType.DEFAULT,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        gendered(AvatarLayerPosition.BODY),
                        only(UNISEX, AvatarLayerPosition.BODY_DETAIL));
        hair =
                seedPart(
                        "hair",
                        AvatarSlot.HAIR,
                        AvatarAcquireType.DEFAULT,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        only(UNISEX, AvatarLayerPosition.HAIR_BACK),
                        only(UNISEX, AvatarLayerPosition.HAIR_FRONT));
        top = seedDefault("top", AvatarSlot.TOP, 0, gendered(AvatarLayerPosition.TOP));
        bottom =
                seedDefault(
                        "bottom", AvatarSlot.BOTTOM, 0, only(UNISEX, AvatarLayerPosition.BOTTOM));
    }

    private void changeStatus(Long partId, AvatarSaleStatus status) {
        AvatarPart part = partRepository.findById(partId).orElseThrow();
        part.changeSaleStatus(status);
        partRepository.saveAndFlush(part);
    }

    /** 피부색을 넣고 ID 를 순서대로 돌려준다 */
    private long[] seedSkin(String... colors) {
        List<AvatarPaletteColorRequest> requests = new ArrayList<>();
        for (String color : colors) {
            requests.add(new AvatarPaletteColorRequest(null, color));
        }
        return paletteAdminService
                .replace(new AvatarPaletteReplaceRequest(AvatarPaletteType.SKIN, requests))
                .palettes()
                .get(AvatarPaletteType.SKIN)
                .stream()
                .mapToLong(AvatarPaletteColorResponse::id)
                .toArray();
    }

    private void own(String userId, Long partId, AvatarAcquireSource source) {
        userAvatarPartRepository.saveAndFlush(
                new UserAvatarPart(
                        userId,
                        partId,
                        source,
                        source == AvatarAcquireSource.PURCHASE ? 30 : null,
                        LocalDateTime.of(2026, 12, 31, 3, 0)));
    }

    private static UserAvatarSaveRequest request(
            String gender, Long skinColorId, Object... slotsAndParts) {
        List<AvatarSlotRequest> slots = new ArrayList<>();
        for (int i = 0; i < slotsAndParts.length; i += 2) {
            slots.add(
                    new AvatarSlotRequest(
                            (AvatarSlot) slotsAndParts[i], (Long) slotsAndParts[i + 1]));
        }
        return new UserAvatarSaveRequest(gender, skinColorId, slots);
    }

    private MyAvatarResponse save(
            String userId, String gender, Long skinColorId, Object... slotsAndParts) {
        return service.save(userId, request(gender, skinColorId, slotsAndParts), "ko");
    }

    private AvatarException rejected(
            AvatarError error, String gender, Long skinColorId, Object... slotsAndParts) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(() -> save(ME, gender, skinColorId, slotsAndParts))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        return caught[0];
    }

    /** 저장된 입은 부위 행을 슬롯 순서로 — "슬롯=부위 ID" */
    private List<String> storedSlots(String userId) {
        return new TransactionTemplate(gamificationTransactionManager)
                .execute(
                        status ->
                                userAvatarRepository
                                        .findWithSlots(userId)
                                        .map(UserAvatar::slotsInOrder)
                                        .orElse(List.of())
                                        .stream()
                                        .map(slot -> slot.getSlot() + "=" + slot.getPartId())
                                        .toList());
    }

    private Long slotRowId(String userId, AvatarSlot slot) {
        return new TransactionTemplate(gamificationTransactionManager)
                .execute(
                        status ->
                                userAvatarRepository
                                        .findWithSlots(userId)
                                        .orElseThrow()
                                        .getSlots()
                                        .stream()
                                        .filter(row -> row.getSlot() == slot)
                                        .map(UserAvatarSlot::getId)
                                        .findFirst()
                                        .orElseThrow());
    }

    private static List<String> urls(List<AvatarRenderLayerResponse> layers) {
        return layers.stream().map(AvatarRenderLayerResponse::imageUrl).toList();
    }

    private void block(String blocker, String blocked) {
        Friendship friendship =
                Friendship.builder()
                        .userId(blocker)
                        .friendId(blocked)
                        .status(FriendshipStatus.BLOCKED)
                        .blockedAt(LocalDateTime.of(2026, 12, 31, 3, 0))
                        .build();
        friendshipIds.add(friendshipRepository.saveAndFlush(friendship).getId());
    }

    private static void loginAs(String userId) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(userId, null, List.of()));
    }

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    // ---------- 준비 전·만들기 전 ----------

    @Test
    @DisplayName("부위가 하나도 없다 — 내 아바타는 준비 안 됨·만들지 않음(키마다 빈 값), 남의 아바타는 없음")
    void nothingRegistered() {
        MyAvatarResponse mine = service.getMine(ME, "ko");

        assertThat(mine.available()).isFalse();
        assertThat(mine.configured()).isFalse();
        assertThat(mine.gender()).isNull();
        assertThat(mine.skinColor()).isNull();
        assertThat(mine.version()).isZero();
        assertThat(mine.slots()).isEmpty();
        assertThat(mine.render()).isNull();
        assertThat(mine.canvas().width()).isEqualTo(391);
        assertThat(mine.canvas().height()).isEqualTo(300);
        assertThat(mine.parts()).isEmpty();
        assertThat(mine.defaults())
                .containsExactly(Map.entry(MALE, List.of()), Map.entry(FEMALE, List.of()));
        assertThat(mine.palettes()).containsExactly(Map.entry(AvatarPaletteType.SKIN, List.of()));

        PublicAvatarResponse other = service.getPublic(null, NOBODY);
        assertThat(other.configured()).isFalse();
        assertThat(other.version()).isZero();
        assertThat(other.render()).isNull();
    }

    @Test
    @DisplayName("기본 구성 — 남·녀 각각 몸·상의·하의의 기본 부위(판매 중, 그 성별 그림 있음)가 모두 있어야 준비됨")
    void availability() {
        seedDefaults();
        assertThat(service.getMine(ME, "ko").available()).isTrue();

        // 상의가 판매 끝이 되면 새로 만들 수 없다 — 입을 수 있는 부위에는 남는다
        changeStatus(top, AvatarSaleStatus.ENDED);
        MyAvatarResponse ended = service.getMine(ME, "ko");
        assertThat(ended.available()).isFalse();
        assertThat(ended.parts()).extracting(AvatarWearablePartResponse::id).contains(top);
        assertThat(ended.defaults().get(MALE))
                .extracting(AvatarSlotRef::slot)
                .containsExactly(AvatarSlot.BODY, AvatarSlot.HAIR, AvatarSlot.BOTTOM);

        // 녀 그림뿐인 상의만 판매 중이면 남의 기본 구성에 상의가 없다 → 준비 안 됨
        Long femaleTop =
                seedDefault("female-top", AvatarSlot.TOP, 1, only(FEMALE, AvatarLayerPosition.TOP));
        MyAvatarResponse femaleOnly = service.getMine(ME, "ko");
        assertThat(femaleOnly.available()).isFalse();
        assertThat(femaleOnly.defaults().get(FEMALE))
                .contains(new AvatarSlotRef(AvatarSlot.TOP, femaleTop));
        assertThat(femaleOnly.defaults().get(MALE))
                .extracting(AvatarSlotRef::slot)
                .doesNotContain(AvatarSlot.TOP);

        // 남 그림이 있는 상의가 판매 중이 되면 다시 준비됨. 정렬 순서가 작은 것이 기본 부위다
        Long maleTop =
                seedDefault("male-top", AvatarSlot.TOP, 5, only(MALE, AvatarLayerPosition.TOP));
        MyAvatarResponse ready = service.getMine(ME, "ko");
        assertThat(ready.available()).isTrue();
        assertThat(ready.defaults().get(MALE)).contains(new AvatarSlotRef(AvatarSlot.TOP, maleTop));
        assertThat(ready.defaults().get(FEMALE))
                .contains(new AvatarSlotRef(AvatarSlot.TOP, femaleTop));

        // 준비 중인 부위는 세지 않는다
        changeStatus(top, AvatarSaleStatus.ON_SALE);
        seedPart(
                "draft-top",
                AvatarSlot.TOP,
                AvatarAcquireType.DEFAULT,
                AvatarSaleStatus.DRAFT,
                -9,
                gendered(AvatarLayerPosition.TOP));
        assertThat(service.getMine(ME, "ko").defaults().get(MALE))
                .contains(new AvatarSlotRef(AvatarSlot.TOP, top));
    }

    @Test
    @DisplayName("만들기 전 — 입을 수 있는 부위(기본 제공 + 내가 가진 것)·성별별 기본 구성·고를 수 있는 색을 준다. 이름은 요청 언어")
    void beforeFirstSave() {
        seedDefaults();
        long[] skin = seedSkin("#f6d7c3", "#e8b796");
        Long ownedShoes =
                seedPart(
                        "owned-shoes",
                        AvatarSlot.SHOES,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ENDED,
                        0,
                        only(UNISEX, AvatarLayerPosition.SHOES));
        Long notOwnedShoes =
                seedPart(
                        "shop-shoes",
                        AvatarSlot.SHOES,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE,
                        1,
                        only(UNISEX, AvatarLayerPosition.SHOES));
        Long levelHat =
                seedPart(
                        "level-hat",
                        AvatarSlot.HAT,
                        AvatarAcquireType.LEVEL,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        only(UNISEX, AvatarLayerPosition.HAT));
        own(ME, ownedShoes, AvatarAcquireSource.PURCHASE);
        own(ME, levelHat, AvatarAcquireSource.LEVEL);
        // 남이 가진 부위는 내 목록에 없다
        own(OTHER, notOwnedShoes, AvatarAcquireSource.ADMIN);

        MyAvatarResponse mine = service.getMine(ME, "ko");

        assertThat(mine.available()).isTrue();
        assertThat(mine.configured()).isFalse();
        assertThat(mine.render()).isNull();
        assertThat(mine.parts())
                .extracting(AvatarWearablePartResponse::id)
                .containsExactly(body, hair, top, bottom, ownedShoes, levelHat);
        assertThat(mine.parts().get(0).name()).isEqualTo("body 한국어");
        assertThat(mine.parts().get(0).layers()).hasSize(6);
        assertThat(mine.parts().get(0).layers().get(0).tint()).isEqualTo(AvatarLayerTint.SKIN);
        List<AvatarSlotRef> defaults =
                List.of(
                        new AvatarSlotRef(AvatarSlot.BODY, body),
                        new AvatarSlotRef(AvatarSlot.HAIR, hair),
                        new AvatarSlotRef(AvatarSlot.TOP, top),
                        new AvatarSlotRef(AvatarSlot.BOTTOM, bottom));
        assertThat(mine.defaults())
                .containsExactly(Map.entry(MALE, defaults), Map.entry(FEMALE, defaults));
        assertThat(mine.palettes())
                .containsExactly(
                        Map.entry(
                                AvatarPaletteType.SKIN,
                                List.of(
                                        new AvatarSkinColorResponse(skin[0], "#f6d7c3"),
                                        new AvatarSkinColorResponse(skin[1], "#e8b796"))));

        // 이름은 요청 언어 — 그 언어 이름이 없으면 한국어
        assertThat(service.getMine(ME, "en-US,en;q=0.9").parts().get(0).name())
                .isEqualTo("body English");
        assertThat(service.getMine(ME, "ja").parts().get(0).name()).isEqualTo("body 日本語");
        assertThat(service.getMine(ME, "zh").parts().get(0).name()).isEqualTo("body 한국어");
        assertThat(service.getMine(ME, null).parts().get(0).name()).isEqualTo("body 한국어");
    }

    // ---------- 저장 ----------

    @Test
    @DisplayName("처음 저장 → 다시 저장(입은 부위가 통째로 바뀜·버전) → 성별 바꾸기 → 남의 아바타")
    void saveFlow() {
        seedDefaults();
        long[] skin = seedSkin("#f6d7c3", "#e8b796");
        Long shoes =
                seedPart(
                        "shoes",
                        AvatarSlot.SHOES,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        only(UNISEX, AvatarLayerPosition.SHOES));
        Long otherTop = seedDefault("top2", AvatarSlot.TOP, 3, gendered(AvatarLayerPosition.TOP));
        Long femaleTop =
                seedDefault("female-top", AvatarSlot.TOP, 7, only(FEMALE, AvatarLayerPosition.TOP));
        own(ME, shoes, AvatarAcquireSource.PURCHASE);

        // ① 처음 저장 — 웹은 기본 구성을 몸·머리카락까지 통째로 보낸다. 가진 신발도 신는다
        MyAvatarResponse first =
                save(
                        ME,
                        "FEMALE",
                        skin[1],
                        AvatarSlot.SHOES,
                        shoes,
                        AvatarSlot.BODY,
                        body,
                        AvatarSlot.HAIR,
                        hair,
                        AvatarSlot.TOP,
                        top,
                        AvatarSlot.BOTTOM,
                        bottom);

        assertThat(first.available()).isTrue();
        assertThat(first.configured()).isTrue();
        assertThat(first.gender()).isEqualTo(FEMALE);
        assertThat(first.skinColor()).isEqualTo(new AvatarSkinColorResponse(skin[1], "#e8b796"));
        assertThat(first.version()).isEqualTo(1);
        assertThat(first.slots())
                .containsExactly(
                        new AvatarSlotRef(AvatarSlot.BODY, body),
                        new AvatarSlotRef(AvatarSlot.HAIR, hair),
                        new AvatarSlotRef(AvatarSlot.TOP, top),
                        new AvatarSlotRef(AvatarSlot.BOTTOM, bottom),
                        new AvatarSlotRef(AvatarSlot.SHOES, shoes));
        // 뒤 → 앞: 뒷머리 · 몸 · 몸의 선 · 신발 · 하의 · 상의 · 앞머리. 성별 그림이 있으면 그것, 없으면 공용
        assertThat(urls(first.render().front()))
                .containsExactly(
                        url("hair", UNISEX, FRONT, AvatarLayerPosition.HAIR_BACK),
                        url("body", FEMALE, FRONT, AvatarLayerPosition.BODY),
                        url("body", UNISEX, FRONT, AvatarLayerPosition.BODY_DETAIL),
                        url("shoes", UNISEX, FRONT, AvatarLayerPosition.SHOES),
                        url("bottom", UNISEX, FRONT, AvatarLayerPosition.BOTTOM),
                        url("top", FEMALE, FRONT, AvatarLayerPosition.TOP),
                        url("hair", UNISEX, FRONT, AvatarLayerPosition.HAIR_FRONT));
        assertThat(urls(first.render().side()))
                .containsExactly(
                        url("hair", UNISEX, SIDE, AvatarLayerPosition.HAIR_BACK),
                        url("body", FEMALE, SIDE, AvatarLayerPosition.BODY),
                        url("body", UNISEX, SIDE, AvatarLayerPosition.BODY_DETAIL),
                        url("shoes", UNISEX, SIDE, AvatarLayerPosition.SHOES),
                        url("bottom", UNISEX, SIDE, AvatarLayerPosition.BOTTOM),
                        url("top", FEMALE, SIDE, AvatarLayerPosition.TOP),
                        url("hair", UNISEX, SIDE, AvatarLayerPosition.HAIR_FRONT));
        assertThat(first.render().front())
                .extracting(AvatarRenderLayerResponse::zOrder)
                .containsExactly(20, 30, 40, 60, 70, 90, 160);
        assertThat(first.render().front())
                .extracting(AvatarRenderLayerResponse::tint)
                .containsExactly(null, AvatarLayerTint.SKIN, null, null, null, null, null);
        assertThat(first.render().front().get(1).partId()).isEqualTo(body);
        assertThat(first.render().front().get(1).slot()).isEqualTo(AvatarSlot.BODY);
        assertThat(first.render().front().get(1).layerPosition())
                .isEqualTo(AvatarLayerPosition.BODY);
        // 저장 응답은 조회와 같다
        assertThat(service.getMine(ME, "ko")).isEqualTo(first);
        assertThat(storedSlots(ME))
                .containsExactly(
                        "BODY=" + body,
                        "HAIR=" + hair,
                        "TOP=" + top,
                        "BOTTOM=" + bottom,
                        "SHOES=" + shoes);
        Long topRowId = slotRowId(ME, AvatarSlot.TOP);

        // ② 다시 저장 — 보낸 것이 전부다: 몸·머리카락·신발 행은 지워지고 상의는 같은 행의 부위만 바뀐다
        MyAvatarResponse second =
                save(ME, "FEMALE", null, AvatarSlot.BOTTOM, bottom, AvatarSlot.TOP, otherTop);

        assertThat(second.version()).isEqualTo(2);
        // 색을 고르지 않고 저장했다 — 저장된 값은 비어 있고, 응답에서만 색 목록의 첫 색으로 채운다
        assertThat(userAvatarRepository.findById(ME).orElseThrow().getSkinPaletteId()).isNull();
        assertThat(second.skinColor()).isEqualTo(new AvatarSkinColorResponse(skin[0], "#f6d7c3"));
        assertThat(service.getPublic(null, ME).skinColor())
                .isEqualTo(new AvatarSkinColorResponse(skin[0], "#f6d7c3"));
        assertThat(second.slots())
                .containsExactly(
                        new AvatarSlotRef(AvatarSlot.TOP, otherTop),
                        new AvatarSlotRef(AvatarSlot.BOTTOM, bottom));
        assertThat(storedSlots(ME)).containsExactly("TOP=" + otherTop, "BOTTOM=" + bottom);
        assertThat(slotRowId(ME, AvatarSlot.TOP)).isEqualTo(topRowId);
        // 고르지 않은 몸·머리카락은 그 성별의 기본 부위로 채워서 그린다
        assertThat(urls(second.render().front()))
                .containsExactly(
                        url("hair", UNISEX, FRONT, AvatarLayerPosition.HAIR_BACK),
                        url("body", FEMALE, FRONT, AvatarLayerPosition.BODY),
                        url("body", UNISEX, FRONT, AvatarLayerPosition.BODY_DETAIL),
                        url("bottom", UNISEX, FRONT, AvatarLayerPosition.BOTTOM),
                        url("top2", FEMALE, FRONT, AvatarLayerPosition.TOP),
                        url("hair", UNISEX, FRONT, AvatarLayerPosition.HAIR_FRONT));

        // ③ 성별 바꾸기 — 남의 그림이 없는 상의를 입은 채로는 거절되고 아무것도 바뀌지 않는다
        save(ME, "FEMALE", null, AvatarSlot.TOP, femaleTop, AvatarSlot.BOTTOM, bottom);
        AvatarException e =
                rejected(
                        AvatarError.ME_PART_GENDER_UNAVAILABLE,
                        "MALE",
                        null,
                        AvatarSlot.TOP,
                        femaleTop,
                        AvatarSlot.BOTTOM,
                        bottom);
        assertThat(e.getDetail())
                .isEqualTo(Map.of("slot", "TOP", "part_id", femaleTop, "gender", "MALE"));
        MyAvatarResponse unchanged = service.getMine(ME, "ko");
        assertThat(unchanged.version()).isEqualTo(3);
        assertThat(unchanged.gender()).isEqualTo(FEMALE);

        // 그림이 있는 상의로 바꿔 보내면 남으로 저장되고 남의 그림으로 그린다
        MyAvatarResponse male =
                save(ME, "MALE", skin[0], AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);
        assertThat(male.version()).isEqualTo(4);
        assertThat(male.gender()).isEqualTo(MALE);
        assertThat(urls(male.render().front()))
                .contains(
                        url("body", MALE, FRONT, AvatarLayerPosition.BODY),
                        url("top", MALE, FRONT, AvatarLayerPosition.TOP))
                .doesNotContain(url("body", FEMALE, FRONT, AvatarLayerPosition.BODY));

        // ④ 남의 아바타 — 그릴 것만. 비로그인·로그인 모두 같은 것을 본다
        PublicAvatarResponse anonymous = service.getPublic(null, ME);
        assertThat(anonymous.configured()).isTrue();
        assertThat(anonymous.gender()).isEqualTo(MALE);
        assertThat(anonymous.skinColor())
                .isEqualTo(new AvatarSkinColorResponse(skin[0], "#f6d7c3"));
        assertThat(anonymous.version()).isEqualTo(4);
        assertThat(anonymous.render()).isEqualTo(male.render());
        assertThat(anonymous.canvas()).isEqualTo(male.canvas());
        assertThat(service.getPublic(OTHER, ME)).isEqualTo(anonymous);
        assertThat(service.getPublic(ME, ME)).isEqualTo(anonymous);
        // 아바타를 만들지 않은 유저·없는 유저
        assertThat(service.getPublic(ME, OTHER).configured()).isFalse();
        assertThat(service.getPublic(null, NOBODY).configured()).isFalse();
    }

    @Test
    @DisplayName("남의 아바타 — 내가 차단한 유저는 아바타가 없는 것으로 답한다. 차단당한 쪽과 비로그인에는 그대로 보인다")
    void blockedUser() {
        seedDefaults();
        save(ME, "MALE", null, AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);
        save(OTHER, "FEMALE", null, AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);
        assertThat(service.getPublic(OTHER, ME).configured()).isTrue();

        // OTHER 가 ME 를 차단한다
        block(OTHER, ME);

        PublicAvatarResponse hidden = service.getPublic(OTHER, ME);
        assertThat(hidden.configured()).isFalse();
        assertThat(hidden.gender()).isNull();
        assertThat(hidden.version()).isZero();
        assertThat(hidden.render()).isNull();
        assertThat(hidden.canvas().width()).isEqualTo(391);
        // 차단당한 ME 가 OTHER 를 볼 때, 비로그인으로 ME 를 볼 때는 그대로
        assertThat(service.getPublic(ME, OTHER).configured()).isTrue();
        assertThat(service.getPublic(null, ME).configured()).isTrue();
        assertThat(service.getPublic(NOBODY, ME).configured()).isTrue();
    }

    @Test
    @DisplayName("거절된 저장은 아무것도 남기지 않는다 — 성별·색·슬롯·부위·보유·성별 그림. 빈 행도 만들지 않는다")
    void rejections() {
        seedDefaults();
        long[] skin = seedSkin("#f6d7c3");
        Long hairColor =
                paletteRepository
                        .saveAndFlush(new AvatarPalette(AvatarPaletteType.HAIR, "#222222", 0))
                        .getId();
        Long draftTop =
                seedPart(
                        "draft-top",
                        AvatarSlot.TOP,
                        AvatarAcquireType.DEFAULT,
                        AvatarSaleStatus.DRAFT,
                        0,
                        gendered(AvatarLayerPosition.TOP));
        Long shopShoes =
                seedPart(
                        "shop-shoes",
                        AvatarSlot.SHOES,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        only(UNISEX, AvatarLayerPosition.SHOES));
        Long levelHat =
                seedPart(
                        "level-hat",
                        AvatarSlot.HAT,
                        AvatarAcquireType.LEVEL,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        only(UNISEX, AvatarLayerPosition.HAT));
        Long femaleTop =
                seedDefault("female-top", AvatarSlot.TOP, 7, only(FEMALE, AvatarLayerPosition.TOP));
        // 남이 가진 부위는 내 것이 아니다
        own(OTHER, shopShoes, AvatarAcquireSource.PURCHASE);

        Object[] basic = {AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom};
        assertThat(rejected(AvatarError.ME_GENDER_INVALID, null, null, basic).getStatus().value())
                .isEqualTo(400);
        rejected(AvatarError.ME_GENDER_INVALID, "UNISEX", null, basic);
        rejected(AvatarError.ME_GENDER_INVALID, "female", null, basic);
        assertThat(
                        rejected(AvatarError.ME_SKIN_COLOR_NOT_FOUND, "MALE", 999_999L, basic)
                                .getDetail())
                .isEqualTo(Map.of("skin_color_id", 999_999L));
        rejected(AvatarError.ME_SKIN_COLOR_NOT_FOUND, "MALE", hairColor, basic);
        assertThat(
                        rejected(
                                        AvatarError.ME_SLOT_DUPLICATE,
                                        "MALE",
                                        null,
                                        AvatarSlot.TOP,
                                        top,
                                        AvatarSlot.BOTTOM,
                                        bottom,
                                        AvatarSlot.TOP,
                                        top)
                                .getDetail())
                .isEqualTo(Map.of("slot", "TOP"));
        rejected(
                AvatarError.ME_SLOT_NOT_OPEN,
                "MALE",
                null,
                AvatarSlot.TOP,
                top,
                AvatarSlot.BOTTOM,
                bottom,
                AvatarSlot.GLASSES,
                top);
        assertThat(
                        rejected(
                                        AvatarError.ME_REQUIRED_SLOT_MISSING,
                                        "MALE",
                                        null,
                                        AvatarSlot.TOP,
                                        top)
                                .getDetail())
                .isEqualTo(Map.of("missing_slots", List.of("BOTTOM")));
        assertThat(rejected(AvatarError.ME_REQUIRED_SLOT_MISSING, "MALE", null).getDetail())
                .isEqualTo(Map.of("missing_slots", List.of("TOP", "BOTTOM")));
        AvatarException notFound =
                rejected(
                        AvatarError.ME_PART_NOT_FOUND,
                        "MALE",
                        null,
                        AvatarSlot.TOP,
                        999_999L,
                        AvatarSlot.BOTTOM,
                        bottom);
        assertThat(notFound.getStatus().value()).isEqualTo(404);
        assertThat(notFound.getDetail()).isEqualTo(Map.of("slot", "TOP", "part_id", 999_999L));
        rejected(
                AvatarError.ME_PART_NOT_FOUND,
                "MALE",
                null,
                AvatarSlot.TOP,
                draftTop,
                AvatarSlot.BOTTOM,
                bottom);
        assertThat(
                        rejected(
                                        AvatarError.ME_PART_SLOT_MISMATCH,
                                        "MALE",
                                        null,
                                        AvatarSlot.TOP,
                                        bottom,
                                        AvatarSlot.BOTTOM,
                                        bottom)
                                .getDetail())
                .isEqualTo(Map.of("slot", "TOP", "part_id", bottom, "part_slot", "BOTTOM"));
        AvatarException notOwned =
                rejected(
                        AvatarError.ME_PART_NOT_OWNED,
                        "MALE",
                        null,
                        AvatarSlot.TOP,
                        top,
                        AvatarSlot.BOTTOM,
                        bottom,
                        AvatarSlot.SHOES,
                        shopShoes);
        assertThat(notOwned.getStatus().value()).isEqualTo(403);
        assertThat(notOwned.getDetail()).isEqualTo(Map.of("slot", "SHOES", "part_id", shopShoes));
        rejected(
                AvatarError.ME_PART_NOT_OWNED,
                "MALE",
                null,
                AvatarSlot.TOP,
                top,
                AvatarSlot.BOTTOM,
                bottom,
                AvatarSlot.HAT,
                levelHat);
        rejected(
                AvatarError.ME_PART_GENDER_UNAVAILABLE,
                "MALE",
                null,
                AvatarSlot.TOP,
                femaleTop,
                AvatarSlot.BOTTOM,
                bottom);

        // 거절된 요청은 빈 행도 남기지 않는다
        assertThat(userAvatarRepository.count()).isZero();
        assertThat(service.getMine(ME, "ko").configured()).isFalse();
        // 같은 구성이라도 맞게 보내면 저장된다(피부색은 고르지 않아도 된다)
        assertThat(save(ME, "MALE", skin[0], basic).version()).isEqualTo(1);
    }

    @Test
    @DisplayName("판매가 끝났어도 가진 부위·기본 제공 부위는 입을 수 있다")
    void endedPartsAreWearable() {
        seedDefaults();
        Long endedTop =
                seedPart(
                        "ended-top",
                        AvatarSlot.TOP,
                        AvatarAcquireType.DEFAULT,
                        AvatarSaleStatus.ENDED,
                        9,
                        gendered(AvatarLayerPosition.TOP));
        Long endedShoes =
                seedPart(
                        "ended-shoes",
                        AvatarSlot.SHOES,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ENDED,
                        0,
                        only(UNISEX, AvatarLayerPosition.SHOES));
        own(ME, endedShoes, AvatarAcquireSource.ADMIN);

        MyAvatarResponse saved =
                save(
                        ME,
                        "MALE",
                        null,
                        AvatarSlot.TOP,
                        endedTop,
                        AvatarSlot.BOTTOM,
                        bottom,
                        AvatarSlot.SHOES,
                        endedShoes);

        assertThat(saved.version()).isEqualTo(1);
        assertThat(urls(saved.render().front()))
                .contains(
                        url("ended-top", MALE, FRONT, AvatarLayerPosition.TOP),
                        url("ended-shoes", UNISEX, FRONT, AvatarLayerPosition.SHOES));
    }

    @Test
    @DisplayName("기본 구성이 준비되지 않아도 — 이미 만든 아바타는 그대로 보이고(몸은 판매 끝난 기본 부위로 채움), 저장도 보낸 구성만 검사한다")
    void availableOnlyGatesTheEntrance() {
        seedDefaults();
        save(ME, "FEMALE", null, AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);

        // 기본 몸의 판매가 끝났다 → 새로 만들 수 없다
        changeStatus(body, AvatarSaleStatus.ENDED);

        MyAvatarResponse mine = service.getMine(ME, "ko");
        assertThat(mine.available()).isFalse();
        assertThat(mine.configured()).isTrue();
        assertThat(mine.version()).isEqualTo(1);
        assertThat(mine.slots()).hasSize(2);
        // 새로 만들 때의 기본 구성에는 몸이 없지만, 이미 만든 아바타의 몸은 판매 끝난 기본 부위로 채운다
        assertThat(mine.defaults().get(FEMALE))
                .extracting(AvatarSlotRef::slot)
                .doesNotContain(AvatarSlot.BODY);
        assertThat(urls(mine.render().front()))
                .contains(url("body", FEMALE, FRONT, AvatarLayerPosition.BODY));
        PublicAvatarResponse seen = service.getPublic(null, ME);
        assertThat(seen.configured()).isTrue();
        assertThat(seen.render()).isEqualTo(mine.render());

        // 저장은 "준비됐는가"를 보지 않는다 — 이미 만든 유저도, 처음 만드는 유저도
        assertThat(save(ME, "MALE", null, AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom).version())
                .isEqualTo(2);
        assertThat(
                        save(
                                        OTHER,
                                        "MALE",
                                        null,
                                        AvatarSlot.BODY,
                                        body,
                                        AvatarSlot.TOP,
                                        top,
                                        AvatarSlot.BOTTOM,
                                        bottom)
                                .version())
                .isEqualTo(1);

        // 판매 중인 다른 몸이 생기면 채우는 몸은 그쪽이 먼저다
        Long newBody = seedDefault("body2", AvatarSlot.BODY, 4, gendered(AvatarLayerPosition.BODY));
        MyAvatarResponse refilled = service.getMine(ME, "ko");
        assertThat(refilled.available()).isTrue();
        assertThat(refilled.render().front())
                .extracting(AvatarRenderLayerResponse::partId)
                .contains(newBody)
                .doesNotContain(body);
        // 몸을 골라 저장한 유저는 고른 몸 그대로다
        assertThat(service.getPublic(null, OTHER).render().front())
                .extracting(AvatarRenderLayerResponse::partId)
                .contains(body)
                .doesNotContain(newBody);
    }

    @Test
    @DisplayName("빈 행(version 0)만 남은 유저는 만들지 않은 유저다 — 다음 저장이 그 행을 채워 버전 1 이 된다")
    void blankRowIsNotConfigured() {
        seedDefaults();
        assertThat(creator.createIfAbsent(ME, MALE)).isTrue();
        assertThat(creator.createIfAbsent(ME, FEMALE)).isFalse();
        assertThat(userAvatarRepository.count()).isEqualTo(1);

        MyAvatarResponse mine = service.getMine(ME, "ko");
        assertThat(mine.configured()).isFalse();
        assertThat(mine.gender()).isNull();
        assertThat(mine.version()).isZero();
        assertThat(mine.render()).isNull();
        assertThat(service.getPublic(null, ME).configured()).isFalse();

        MyAvatarResponse saved =
                save(ME, "FEMALE", null, AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);
        assertThat(saved.configured()).isTrue();
        assertThat(saved.version()).isEqualTo(1);
        assertThat(saved.gender()).isEqualTo(FEMALE);
        assertThat(userAvatarRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 유저의 첫 저장이 겹쳐도 오류가 나지 않는다 — 차례로 반영되고 입은 부위는 한 요청의 것만 남는다")
    void concurrentFirstSaves() throws Exception {
        seedDefaults();
        Long otherTop = seedDefault("top2", AvatarSlot.TOP, 3, gendered(AvatarLayerPosition.TOP));
        Long hat = seedDefault("hat", AvatarSlot.HAT, 0, only(UNISEX, AvatarLayerPosition.HAT));
        List<UserAvatarSaveRequest> requests =
                List.of(
                        request(
                                "FEMALE",
                                null,
                                AvatarSlot.TOP,
                                top,
                                AvatarSlot.BOTTOM,
                                bottom,
                                AvatarSlot.HAT,
                                hat),
                        request(
                                "MALE",
                                null,
                                AvatarSlot.BODY,
                                body,
                                AvatarSlot.TOP,
                                otherTop,
                                AvatarSlot.BOTTOM,
                                bottom));
        ExecutorService pool = Executors.newFixedThreadPool(requests.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<MyAvatarResponse>> results = new ArrayList<>();
            for (UserAvatarSaveRequest request : requests) {
                results.add(
                        pool.submit(
                                () -> {
                                    start.await();
                                    return service.save(ME, request, "ko");
                                }));
            }
            start.countDown();
            List<Integer> versions = new ArrayList<>();
            for (Future<MyAvatarResponse> result : results) {
                // 어느 쪽도 예외로 끝나지 않는다
                versions.add(result.get(30, TimeUnit.SECONDS).version());
            }
            assertThat(versions).containsExactlyInAnyOrder(1, 2);
        } finally {
            pool.shutdownNow();
        }

        MyAvatarResponse last = service.getMine(ME, "ko");
        assertThat(last.version()).isEqualTo(2);
        assertThat(userAvatarRepository.count()).isEqualTo(1);
        // 나중에 반영된 요청의 구성만 남는다(두 요청이 섞이지 않는다)
        List<String> femaleOutfit = List.of("TOP=" + top, "BOTTOM=" + bottom, "HAT=" + hat);
        List<String> maleOutfit = List.of("BODY=" + body, "TOP=" + otherTop, "BOTTOM=" + bottom);
        assertThat(storedSlots(ME)).isEqualTo(last.gender() == FEMALE ? femaleOutfit : maleOutfit);
    }

    // ---------- 색 목록과의 연결 ----------

    @Test
    @DisplayName("색 목록 — 유저가 고른 색은 쓰는 유저 수가 실제로 세어지고, 쓰는 색은 지울 수 없다(409). 아무도 안 쓰게 되면 지워진다")
    void paletteInUse() {
        seedDefaults();
        long[] skin = seedSkin("#f6d7c3", "#e8b796", "#8d5a3c");
        save(ME, "MALE", skin[0], AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);
        save(OTHER, "FEMALE", skin[0], AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);
        save(NOBODY, "FEMALE", skin[2], AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);
        // 저장을 끝내지 못한 빈 행은 색을 고르지 않았다
        creator.createIfAbsent("lut988-blank", MALE);

        assertThat(paletteAdminService.list().palettes().get(AvatarPaletteType.SKIN))
                .extracting(AvatarPaletteColorResponse::inUseCount)
                .containsExactly(2L, 0L, 1L);

        // 쓰는 색(첫 색)을 빼고 저장하면 거절되고 아무것도 바뀌지 않는다
        AvatarPaletteReplaceRequest withoutFirst =
                new AvatarPaletteReplaceRequest(
                        AvatarPaletteType.SKIN,
                        List.of(
                                new AvatarPaletteColorRequest(skin[1], "#e8b796"),
                                new AvatarPaletteColorRequest(skin[2], "#8d5a3c")));
        assertThatThrownBy(() -> paletteAdminService.replace(withoutFirst))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(AvatarError.PALETTE_IN_USE);
                            assertThat(e.getStatus().value()).isEqualTo(409);
                        });
        assertThat(paletteRepository.count()).isEqualTo(3);
        // 안 쓰는 색은 지울 수 있다. 색 값을 고치는 것은 쓰는 색이어도 된다
        paletteAdminService.replace(
                new AvatarPaletteReplaceRequest(
                        AvatarPaletteType.SKIN,
                        List.of(
                                new AvatarPaletteColorRequest(skin[0], "#ffe0cc"),
                                new AvatarPaletteColorRequest(skin[2], "#8d5a3c"))));
        assertThat(service.getMine(ME, "ko").skinColor())
                .isEqualTo(new AvatarSkinColorResponse(skin[0], "#ffe0cc"));
        assertThat(service.getMine(ME, "ko").palettes().get(AvatarPaletteType.SKIN))
                .containsExactly(
                        new AvatarSkinColorResponse(skin[0], "#ffe0cc"),
                        new AvatarSkinColorResponse(skin[2], "#8d5a3c"));

        // 두 유저가 다른 색·색 없음으로 바꾸면 첫 색을 지울 수 있다
        save(ME, "MALE", skin[2], AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);
        save(OTHER, "FEMALE", null, AvatarSlot.TOP, top, AvatarSlot.BOTTOM, bottom);
        paletteAdminService.replace(
                new AvatarPaletteReplaceRequest(
                        AvatarPaletteType.SKIN,
                        List.of(new AvatarPaletteColorRequest(skin[2], "#8d5a3c"))));
        assertThat(paletteAdminService.list().palettes().get(AvatarPaletteType.SKIN))
                .extracting(AvatarPaletteColorResponse::inUseCount)
                .containsExactly(2L);
        // 색을 고르지 않은 유저는 응답에서 첫 색(지금은 남은 색 하나)으로 채워지지만 쓰는 유저로 세지 않는다
        assertThat(service.getMine(OTHER, "ko").skinColor())
                .isEqualTo(new AvatarSkinColorResponse(skin[2], "#8d5a3c"));
        assertThat(service.getPublic(null, OTHER).skinColor())
                .isEqualTo(new AvatarSkinColorResponse(skin[2], "#8d5a3c"));
        // 지워진 색은 고를 수 없다
        rejected(
                AvatarError.ME_SKIN_COLOR_NOT_FOUND,
                "MALE",
                skin[0],
                AvatarSlot.TOP,
                top,
                AvatarSlot.BOTTOM,
                bottom);
    }

    // ---------- HTTP ----------

    @Test
    @DisplayName("HTTP — 내 아바타 조회·저장과 남의 아바타 조회가 계약의 JSON 모양으로 나간다(키는 늘 모두)")
    void httpContract() throws Exception {
        seedDefaults();
        long[] skin = seedSkin("#f6d7c3");
        MockMvc mockMvc = mockMvc();

        // 로그인하지 않으면 내 아바타는 401 — 남의 아바타는 볼 수 있다
        mockMvc.perform(get("/api/v1/avatar/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/avatars/{userId}", NOBODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("000000"))
                .andExpect(jsonPath("$.value.length()").value(6))
                .andExpect(jsonPath("$.value.configured").value(false))
                .andExpect(jsonPath("$.value", hasKey("gender")))
                .andExpect(jsonPath("$.value.gender").value(nullValue()))
                .andExpect(jsonPath("$.value", hasKey("skin_color")))
                .andExpect(jsonPath("$.value.skin_color").value(nullValue()))
                .andExpect(jsonPath("$.value.version").value(0))
                .andExpect(jsonPath("$.value", hasKey("render")))
                .andExpect(jsonPath("$.value.render").value(nullValue()))
                .andExpect(jsonPath("$.value.canvas.width").value(391))
                .andExpect(jsonPath("$.value.canvas.height").value(300));

        loginAs(ME);
        // 만들기 전
        mockMvc.perform(get("/api/v1/avatar/me").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(11))
                .andExpect(jsonPath("$.value.available").value(true))
                .andExpect(jsonPath("$.value.configured").value(false))
                .andExpect(jsonPath("$.value", hasKey("gender")))
                .andExpect(jsonPath("$.value.gender").value(nullValue()))
                .andExpect(jsonPath("$.value", hasKey("skin_color")))
                .andExpect(jsonPath("$.value.version").value(0))
                .andExpect(jsonPath("$.value.slots").isEmpty())
                .andExpect(jsonPath("$.value", hasKey("render")))
                .andExpect(jsonPath("$.value.render").value(nullValue()))
                .andExpect(jsonPath("$.value.parts.length()").value(4))
                .andExpect(jsonPath("$.value.parts[0].id").value(body))
                .andExpect(jsonPath("$.value.parts[0].slot").value("BODY"))
                .andExpect(jsonPath("$.value.parts[0].name").value("body English"))
                .andExpect(jsonPath("$.value.parts[0].acquire_type").value("DEFAULT"))
                .andExpect(jsonPath("$.value.parts[0].sale_status").value("ON_SALE"))
                .andExpect(jsonPath("$.value.parts[0].sort_order").value(0))
                .andExpect(jsonPath("$.value.parts[0].layers.length()").value(6))
                .andExpect(jsonPath("$.value.parts[0].layers[0].gender").value("MALE"))
                .andExpect(jsonPath("$.value.parts[0].layers[0].direction").value("FRONT"))
                .andExpect(jsonPath("$.value.parts[0].layers[0].layer_position").value("BODY"))
                .andExpect(jsonPath("$.value.parts[0].layers[0].z_order").value(30))
                .andExpect(jsonPath("$.value.parts[0].layers[0].tint").value("SKIN"))
                .andExpect(jsonPath("$.value.parts[0].layers[4]", hasKey("tint")))
                .andExpect(jsonPath("$.value.parts[0].layers[4].tint").value(nullValue()))
                .andExpect(jsonPath("$.value.defaults.MALE.length()").value(4))
                .andExpect(jsonPath("$.value.defaults.FEMALE[0].slot").value("BODY"))
                .andExpect(jsonPath("$.value.defaults.FEMALE[0].part_id").value(body))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].id").value(skin[0]))
                .andExpect(jsonPath("$.value.palettes.SKIN[0].color").value("#f6d7c3"));

        // 저장 — 응답은 조회와 같은 모양
        String saveBody =
                """
                {"gender": "FEMALE", "skin_color_id": %d,
                 "slots": [{"slot": "TOP", "part_id": %d}, {"slot": "BOTTOM", "part_id": %d}]}
                """
                        .formatted(skin[0], top, bottom);
        mockMvc.perform(
                        put("/api/v1/avatar/me")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(saveBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(11))
                .andExpect(jsonPath("$.value.configured").value(true))
                .andExpect(jsonPath("$.value.gender").value("FEMALE"))
                .andExpect(jsonPath("$.value.skin_color.id").value(skin[0]))
                .andExpect(jsonPath("$.value.skin_color.color").value("#f6d7c3"))
                .andExpect(jsonPath("$.value.version").value(1))
                .andExpect(jsonPath("$.value.slots.length()").value(2))
                .andExpect(jsonPath("$.value.slots[0].slot").value("TOP"))
                .andExpect(jsonPath("$.value.slots[0].part_id").value(top))
                .andExpect(jsonPath("$.value.render.front.length()").value(6))
                .andExpect(jsonPath("$.value.render.side.length()").value(6))
                .andExpect(jsonPath("$.value.render.front[1].part_id").value(body))
                .andExpect(jsonPath("$.value.render.front[1].slot").value("BODY"))
                .andExpect(jsonPath("$.value.render.front[1].layer_position").value("BODY"))
                .andExpect(jsonPath("$.value.render.front[1].z_order").value(30))
                .andExpect(
                        jsonPath("$.value.render.front[1].image_url")
                                .value(url("body", FEMALE, FRONT, AvatarLayerPosition.BODY)))
                .andExpect(jsonPath("$.value.render.front[1].tint").value("SKIN"))
                .andExpect(jsonPath("$.value.render.front[0]", hasKey("tint")))
                .andExpect(jsonPath("$.value.render.front[0].tint").value(nullValue()));

        // 남의 아바타 — 비로그인으로도 같다
        SecurityContextHolder.clearContext();
        mockMvc.perform(get("/api/v1/avatars/{userId}", ME))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(6))
                .andExpect(jsonPath("$.value.configured").value(true))
                .andExpect(jsonPath("$.value.gender").value("FEMALE"))
                .andExpect(jsonPath("$.value.skin_color.color").value("#f6d7c3"))
                .andExpect(jsonPath("$.value.version").value(1))
                .andExpect(jsonPath("$.value.render.front.length()").value(6))
                .andExpect(jsonPath("$.value.render.side.length()").value(6))
                .andExpect(jsonPath("$.value.canvas.width").value(391));

        // 로그인한 OTHER 가 ME 를 차단하면 없는 것으로 보인다
        block(OTHER, ME);
        loginAs(OTHER);
        mockMvc.perform(get("/api/v1/avatars/{userId}", ME))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.length()").value(6))
                .andExpect(jsonPath("$.value.configured").value(false))
                .andExpect(jsonPath("$.value.render").value(nullValue()));
    }

    @Test
    @DisplayName("HTTP — 저장 거절은 4xx·12114x 코드·요청 언어 문구로 나가고 value 에 걸린 슬롯과 부위가 실린다")
    void httpRejections() throws Exception {
        seedDefaults();
        Long shopShoes =
                seedPart(
                        "shop-shoes",
                        AvatarSlot.SHOES,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        only(UNISEX, AvatarLayerPosition.SHOES));
        MockMvc mockMvc = mockMvc();
        loginAs(ME);

        String notOwned =
                """
                {"gender": "MALE",
                 "slots": [{"slot": "TOP", "part_id": %d}, {"slot": "BOTTOM", "part_id": %d},
                           {"slot": "SHOES", "part_id": %d}]}
                """
                        .formatted(top, bottom, shopShoes);
        mockMvc.perform(
                        put("/api/v1/avatar/me")
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "ko")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(notOwned))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("121148"))
                .andExpect(jsonPath("$.message").value("가지고 있지 않은 아이템입니다."))
                .andExpect(jsonPath("$.value.slot").value("SHOES"))
                .andExpect(jsonPath("$.value.part_id").value(shopShoes));
        mockMvc.perform(
                        put("/api/v1/avatar/me")
                                .header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(notOwned))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("121148"))
                .andExpect(jsonPath("$.message").value("You do not own this item."));

        // 성별이 없다
        mockMvc.perform(
                        put("/api/v1/avatar/me")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"slots\":[{\"slot\":\"TOP\",\"part_id\":%d}]}"
                                                .formatted(top)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121141"));
        // 상의·하의를 비웠다
        mockMvc.perform(
                        put("/api/v1/avatar/me")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        ("{\"gender\":\"MALE\",\"slots\":[{\"slot\":\"TOP\","
                                                        + "\"part_id\":%d}]}")
                                                .formatted(top)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121145"))
                .andExpect(jsonPath("$.value.missing_slots[0]").value("BOTTOM"));
        // 없는 부위
        mockMvc.perform(
                        put("/api/v1/avatar/me")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        ("{\"gender\":\"MALE\",\"slots\":[{\"slot\":\"TOP\","
                                             + "\"part_id\":999999},{\"slot\":\"BOTTOM\","
                                             + "\"part_id\":%d}]}")
                                                .formatted(bottom)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("121146"))
                .andExpect(jsonPath("$.value.part_id").value(999999));
        // 요청 형식 오류는 플랫폼의 500 이 아니라 400 121102
        mockMvc.perform(
                        put("/api/v1/avatar/me")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"gender\":\"MALE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"))
                .andExpect(jsonPath("$.value.field").value("slots"));
        mockMvc.perform(
                        put("/api/v1/avatar/me")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"gender\":\"MALE\",\"slots\":[{\"slot\":\"WING\","
                                                + "\"part_id\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));
        mockMvc.perform(
                        put("/api/v1/avatar/me")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("121102"));

        assertThat(userAvatarRepository.count()).isZero();
    }
}
