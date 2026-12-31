package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.defaultPart;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.gendered;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.only;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.part;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.unisex;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCanvasResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarSlotRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.MyAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.PublicAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.UserAvatarSaveRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatar;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarFixtures;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserAvatarService — 내 아바타 저장·조회, 남의 아바타 조회")
class UserAvatarServiceTest {

    private static final String USER = "user-1";

    @Mock private UserAvatarReader reader;
    @Mock private UserAvatarCreator creator;
    @Mock private UserAvatarRepository userAvatarRepository;
    @Mock private UserAvatarPartRepository userAvatarPartRepository;
    @Mock private AvatarPartRepository partRepository;
    @Mock private AvatarPaletteRepository paletteRepository;
    @Mock private UserQueryFacade userQueryFacade;
    @Mock private AvatarLevelRewardService levelRewardService;
    private UserAvatarService service;

    private final List<AvatarPart> stored = new ArrayList<>();
    private final MyAvatarResponse mine =
            new MyAvatarResponse(
                    true,
                    true,
                    AvatarGender.FEMALE,
                    null,
                    1,
                    List.of(),
                    null,
                    new AvatarCanvasResponse(391, 300),
                    List.of(),
                    Map.of(),
                    Map.of());

    @BeforeEach
    void setUp() {
        service =
                new UserAvatarService(
                        reader,
                        creator,
                        userAvatarRepository,
                        userAvatarPartRepository,
                        partRepository,
                        paletteRepository,
                        userQueryFacade,
                        levelRewardService);
        lenient()
                .when(partRepository.findWearableWithLayers(anyCollection()))
                .thenAnswer(
                        invocation -> {
                            Collection<Long> ids = invocation.getArgument(0);
                            return stored.stream()
                                    .filter(
                                            p ->
                                                    AvatarOutfitRule.ownedByEveryone(p)
                                                            || ids.contains(p.getId()))
                                    .toList();
                        });
        lenient().when(reader.readMine(USER, "ko")).thenReturn(mine);
    }

    private void seedDefaults() {
        stored.add(defaultPart(1, AvatarSlot.BODY, 0, gendered(AvatarLayerPosition.BODY)));
        stored.add(defaultPart(2, AvatarSlot.HAIR, 0, unisex(AvatarLayerPosition.HAIR_FRONT)));
        stored.add(defaultPart(3, AvatarSlot.TOP, 0, gendered(AvatarLayerPosition.TOP)));
        stored.add(defaultPart(4, AvatarSlot.BOTTOM, 0, unisex(AvatarLayerPosition.BOTTOM)));
        stored.add(
                part(
                        17,
                        AvatarSlot.SHOES,
                        AvatarAcquireType.PURCHASE,
                        AvatarSaleStatus.ON_SALE,
                        0,
                        unisex(AvatarLayerPosition.SHOES)));
        stored.add(
                defaultPart(
                        14, AvatarSlot.TOP, 9, only(AvatarGender.FEMALE, AvatarLayerPosition.TOP)));
    }

    private static UserAvatarSaveRequest request(
            String gender, Long skinColorId, Object... slotsAndParts) {
        List<AvatarSlotRequest> slots = new ArrayList<>();
        for (int i = 0; i < slotsAndParts.length; i += 2) {
            slots.add(
                    new AvatarSlotRequest(
                            (AvatarSlot) slotsAndParts[i],
                            ((Number) slotsAndParts[i + 1]).longValue()));
        }
        return new UserAvatarSaveRequest(gender, skinColorId, slots);
    }

    private AvatarPalette palette(long id, AvatarPaletteType type) {
        AvatarPalette palette = new AvatarPalette(type, "#e8b796", 0);
        TestReflectionUtils.setId(palette, id);
        lenient().when(paletteRepository.findByIdForShare(id)).thenReturn(Optional.of(palette));
        return palette;
    }

    private AvatarException rejected(UserAvatarSaveRequest request, AvatarError error) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(() -> service.save(USER, request, "ko"))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        // 거절된 요청은 빈 행도 만들지 않는다
        verifyNoInteractions(creator);
        verify(userAvatarRepository, never()).findByUserIdForUpdate(anyString());
        verify(userAvatarRepository, never()).flush();
        return caught[0];
    }

    @Nested
    @DisplayName("저장")
    class Save {

        @Test
        @DisplayName("처음 저장 — 검사를 통과한 뒤에 행을 만들고, 잠그고, 채우고, 내보낸 다음 조회와 같은 응답을 낸다")
        void firstSave() {
            seedDefaults();
            palette(3, AvatarPaletteType.SKIN);
            when(userAvatarPartRepository.findPartIdsByUserId(USER)).thenReturn(List.of(17L));
            UserAvatar blank = UserAvatarFixtures.blank(USER, AvatarGender.FEMALE);
            when(userAvatarRepository.findByUserIdForUpdate(USER)).thenReturn(Optional.of(blank));

            MyAvatarResponse response =
                    service.save(
                            USER,
                            request(
                                    "FEMALE",
                                    3L,
                                    AvatarSlot.SHOES,
                                    17,
                                    AvatarSlot.TOP,
                                    3,
                                    AvatarSlot.BOTTOM,
                                    4),
                            "ko");

            assertThat(response).isSameAs(mine);
            assertThat(blank.getVersion()).isEqualTo(1);
            assertThat(blank.getGender()).isEqualTo(AvatarGender.FEMALE);
            assertThat(blank.getSkinPaletteId()).isEqualTo(3L);
            assertThat(blank.slotsInOrder())
                    .extracting(s -> s.getSlot() + "=" + s.getPartId())
                    .containsExactly("TOP=3", "BOTTOM=4", "SHOES=17");
            InOrder order = inOrder(creator, userAvatarRepository, reader);
            order.verify(creator).createIfAbsent(USER, AvatarGender.FEMALE);
            order.verify(userAvatarRepository).findByUserIdForUpdate(USER);
            order.verify(userAvatarRepository).flush();
            order.verify(reader).readMine(USER, "ko");
            // 기본 제공 부위 + 요청에 나온 부위만 읽는다
            ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
            verify(partRepository).findWearableWithLayers(ids.capture());
            assertThat(ids.getValue()).containsExactlyInAnyOrder(17L, 3L, 4L);
        }

        @Test
        @DisplayName("다시 저장 — 이미 있는 행의 버전을 1 올리고 입은 부위를 통째로 바꾼다. 피부색을 비우면 지운다")
        void saveAgain() {
            seedDefaults();
            Map<AvatarSlot, Long> before = new EnumMap<>(AvatarSlot.class);
            before.put(AvatarSlot.TOP, 3L);
            before.put(AvatarSlot.BOTTOM, 4L);
            before.put(AvatarSlot.HAIR, 2L);
            UserAvatar avatar = UserAvatarFixtures.saved(USER, AvatarGender.FEMALE, 3L, 4, before);
            when(userAvatarRepository.findByUserIdForUpdate(USER)).thenReturn(Optional.of(avatar));

            service.save(
                    USER,
                    request(
                            "MALE",
                            null,
                            AvatarSlot.TOP,
                            3,
                            AvatarSlot.BOTTOM,
                            4,
                            AvatarSlot.BODY,
                            1),
                    "ko");

            assertThat(avatar.getVersion()).isEqualTo(5);
            assertThat(avatar.getGender()).isEqualTo(AvatarGender.MALE);
            assertThat(avatar.getSkinPaletteId()).isNull();
            assertThat(avatar.slotsInOrder())
                    .extracting(s -> s.getSlot() + "=" + s.getPartId())
                    .containsExactly("BODY=1", "TOP=3", "BOTTOM=4");
            // 이미 있어도 "없으면 만들기"는 부른다 — 진 쪽은 아무것도 하지 않는다
            verify(creator).createIfAbsent(USER, AvatarGender.MALE);
            verify(paletteRepository, never()).findByIdForShare(any());
        }

        @Test
        @DisplayName("기본 구성이 준비됐는지는 보지 않는다 — 준비되지 않았어도 보낸 구성이 맞으면 저장한다")
        void savesEvenWhenNotAvailable() {
            seedDefaults();
            stored.removeIf(p -> p.getSlot() == AvatarSlot.BODY);
            assertThat(AvatarOutfitRule.available(stored)).isFalse();
            UserAvatar blank = UserAvatarFixtures.blank(USER, AvatarGender.FEMALE);
            when(userAvatarRepository.findByUserIdForUpdate(USER)).thenReturn(Optional.of(blank));

            service.save(
                    USER, request("FEMALE", null, AvatarSlot.TOP, 3, AvatarSlot.BOTTOM, 4), "ko");

            assertThat(blank.getVersion()).isEqualTo(1);
            verify(creator).createIfAbsent(USER, AvatarGender.FEMALE);
        }

        @Test
        @DisplayName("성별이 없거나 모르는 값이면 400 121141 — 부위를 읽기도 전에 거절한다")
        void genderInvalid() {
            rejected(
                    request(null, null, AvatarSlot.TOP, 3, AvatarSlot.BOTTOM, 4),
                    AvatarError.ME_GENDER_INVALID);
            rejected(
                    request("UNISEX", null, AvatarSlot.TOP, 3, AvatarSlot.BOTTOM, 4),
                    AvatarError.ME_GENDER_INVALID);

            verifyNoInteractions(partRepository, userAvatarPartRepository, paletteRepository);
        }

        @Test
        @DisplayName("색 목록(피부색)에 없는 색은 400 121142 — 없는 id·다른 종류의 색")
        void skinColorNotFound() {
            seedDefaults();
            when(paletteRepository.findByIdForShare(99L)).thenReturn(Optional.empty());
            palette(5, AvatarPaletteType.HAIR);

            AvatarException e =
                    rejected(
                            request("FEMALE", 99L, AvatarSlot.TOP, 3, AvatarSlot.BOTTOM, 4),
                            AvatarError.ME_SKIN_COLOR_NOT_FOUND);
            assertThat(e.getDetail()).isEqualTo(Map.of("skin_color_id", 99L));
            rejected(
                    request("FEMALE", 5L, AvatarSlot.TOP, 3, AvatarSlot.BOTTOM, 4),
                    AvatarError.ME_SKIN_COLOR_NOT_FOUND);
        }

        @Test
        @DisplayName("입으려는 부위의 검사에 걸리면 저장하지 않는다 — 슬롯·부위·보유·성별")
        void outfitRules() {
            seedDefaults();

            rejected(
                    request(
                            "FEMALE",
                            null,
                            AvatarSlot.TOP,
                            3,
                            AvatarSlot.BOTTOM,
                            4,
                            AvatarSlot.TOP,
                            14),
                    AvatarError.ME_SLOT_DUPLICATE);
            rejected(
                    request(
                            "FEMALE",
                            null,
                            AvatarSlot.TOP,
                            3,
                            AvatarSlot.BOTTOM,
                            4,
                            AvatarSlot.RING,
                            1),
                    AvatarError.ME_SLOT_NOT_OPEN);
            rejected(
                    request("FEMALE", null, AvatarSlot.TOP, 3),
                    AvatarError.ME_REQUIRED_SLOT_MISSING);
            rejected(request("FEMALE", null), AvatarError.ME_REQUIRED_SLOT_MISSING);
            rejected(
                    request("FEMALE", null, AvatarSlot.TOP, 999, AvatarSlot.BOTTOM, 4),
                    AvatarError.ME_PART_NOT_FOUND);
            rejected(
                    request("FEMALE", null, AvatarSlot.TOP, 4, AvatarSlot.BOTTOM, 4),
                    AvatarError.ME_PART_SLOT_MISMATCH);
            // 구매 부위인데 보유 행이 없다
            rejected(
                    request(
                            "FEMALE",
                            null,
                            AvatarSlot.TOP,
                            3,
                            AvatarSlot.BOTTOM,
                            4,
                            AvatarSlot.SHOES,
                            17),
                    AvatarError.ME_PART_NOT_OWNED);
            // 녀 그림뿐인 상의를 남이 입으려 한다
            rejected(
                    request("MALE", null, AvatarSlot.TOP, 14, AvatarSlot.BOTTOM, 4),
                    AvatarError.ME_PART_GENDER_UNAVAILABLE);
        }

        @Test
        @DisplayName("행을 만든 직후에 그 행이 없으면(그사이 지워짐) 오류로 끝낸다")
        void rowMissingAfterCreate() {
            seedDefaults();
            when(userAvatarRepository.findByUserIdForUpdate(USER)).thenReturn(Optional.empty());

            assertThatThrownBy(
                            () ->
                                    service.save(
                                            USER,
                                            request(
                                                    "FEMALE",
                                                    null,
                                                    AvatarSlot.TOP,
                                                    3,
                                                    AvatarSlot.BOTTOM,
                                                    4),
                                            "ko"))
                    .isInstanceOf(IllegalStateException.class);
            verify(userAvatarRepository, never()).flush();
        }
    }

    @Nested
    @DisplayName("조회")
    class Read {

        private final PublicAvatarResponse hidden =
                PublicAvatarResponse.notConfigured(new AvatarCanvasResponse(391, 300));
        private final PublicAvatarResponse shown =
                new PublicAvatarResponse(
                        true, AvatarGender.MALE, null, 2, null, new AvatarCanvasResponse(391, 300));

        @BeforeEach
        void stubReader() {
            lenient().when(reader.notConfigured()).thenReturn(hidden);
            lenient().when(reader.readPublic("target")).thenReturn(shown);
        }

        @Test
        @DisplayName("내 아바타 — 빠진 레벨 보상을 먼저 채우고, 읽는 일은 읽기 서비스에 맡긴다")
        void getMine() {
            assertThat(service.getMine(USER, "ko")).isSameAs(mine);

            InOrder order = inOrder(levelRewardService, reader);
            order.verify(levelRewardService).fillOnRead(USER);
            order.verify(reader).readMine(USER, "ko");
        }

        @Test
        @DisplayName("비로그인·내 아바타를 남의 아바타 경로로 보는 경우는 차단 목록을 읽지 않는다")
        void noBlockCheck() {
            when(reader.readPublic(USER)).thenReturn(shown);

            assertThat(service.getPublic(null, "target")).isSameAs(shown);
            assertThat(service.getPublic(USER, USER)).isSameAs(shown);

            verifyNoInteractions(userQueryFacade);
        }

        @Test
        @DisplayName("로그인한 내가 차단하지 않은 유저의 아바타는 그대로 준다")
        void notBlocked() {
            when(userQueryFacade.getBlockedUserIds(USER)).thenReturn(List.of("someone-else"));

            assertThat(service.getPublic(USER, "target")).isSameAs(shown);
        }

        @Test
        @DisplayName("내가 차단한 유저는 아바타가 없는 것으로 답한다 — 아바타를 읽지도 않는다")
        void blocked() {
            when(userQueryFacade.getBlockedUserIds(USER)).thenReturn(List.of("x", "target"));

            assertThat(service.getPublic(USER, "target")).isSameAs(hidden);

            verify(reader, never()).readPublic(anyString());
        }

        @Test
        @DisplayName("차단 목록을 읽지 못하면 아바타를 주지 않는다")
        void blockLookupFails() {
            when(userQueryFacade.getBlockedUserIds(USER))
                    .thenThrow(new IllegalStateException("user db"));

            assertThat(service.getPublic(USER, "target")).isSameAs(hidden);

            verify(reader, never()).readPublic(anyString());
        }
    }
}
