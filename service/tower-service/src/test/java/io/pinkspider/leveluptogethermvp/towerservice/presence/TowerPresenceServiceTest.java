package io.pinkspider.leveluptogethermvp.towerservice.presence;

import static io.pinkspider.leveluptogethermvp.towerservice.TowerTestFixtures.floor;
import static io.pinkspider.leveluptogethermvp.towerservice.TowerTestFixtures.occupant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserItemDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerInstanceEvent;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerMissionInfo;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerFloor;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerOccupant;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerOccupantKind;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerFloorRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerOccupantRepository;
import io.pinkspider.leveluptogethermvp.towerservice.realtime.TowerRealtimePublisher;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/** LUT-631: presence 등록·퇴장·이동(마스크 보정)·재접속 복원·레벨 변경·스냅샷 차단 필터 */
class TowerPresenceServiceTest {

    private final TowerPresenceStore store = mock(TowerPresenceStore.class);
    private final TowerRealtimePublisher publisher = mock(TowerRealtimePublisher.class);
    private final TowerFloorMaskCache maskCache = mock(TowerFloorMaskCache.class);
    private final TowerFloorRepository floorRepository = mock(TowerFloorRepository.class);
    private final TowerOccupantRepository occupantRepository = mock(TowerOccupantRepository.class);
    private final UserQueryFacade userFacade = mock(UserQueryFacade.class);
    private final GamificationQueryFacade gamificationFacade = mock(GamificationQueryFacade.class);

    private TowerPresenceService service;
    private final TowerFloor f1 = floor(1L, 1, null, true, true); // 입장 지점 (100,200)
    private WalkableMask mask;

    @BeforeEach
    void setUp() {
        service =
                new TowerPresenceService(
                        store,
                        publisher,
                        maskCache,
                        floorRepository,
                        occupantRepository,
                        userFacade,
                        gamificationFacade,
                        50);
        BufferedImage img = new BufferedImage(400, 400, BufferedImage.TYPE_INT_ARGB);
        for (int x = 50; x < 300; x++) {
            for (int y = 150; y < 300; y++) {
                img.setRGB(x, y, new Color(255, 0, 0, 255).getRGB());
            }
        }
        mask = new WalkableMask(img, 400, 400);
        when(floorRepository.findByFloorNumber(1)).thenReturn(Optional.of(f1));
        when(maskCache.get(f1)).thenReturn(Optional.of(mask));
        when(store.find(any(), any())).thenReturn(Optional.empty());
    }

    /** LUT-1006: 공개 미션(이름·카테고리·미션 ID 가 presence 에 남는다) / 비공개 미션(아무것도 남지 않는다) */
    private static final TowerMissionInfo PUBLIC_MISSION =
            new TowerMissionInfo(41L, 900L, "REGULAR", "영어 단어 30개", 2L, "PUBLIC");

    private static final TowerMissionInfo PRIVATE_MISSION =
            new TowerMissionInfo(42L, 901L, "PINNED", "비밀 미션", 4L, "PRIVATE");

    private TowerPresence lastSaved() {
        ArgumentCaptor<TowerPresence> saved = ArgumentCaptor.forClass(TowerPresence.class);
        verify(store, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        return saved.getAllValues().get(saved.getAllValues().size() - 1);
    }

    private TowerInstanceEvent published(Long instanceId, int index) {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(publisher, org.mockito.Mockito.atLeast(index + 1))
                .publishToInstance(eq(instanceId), captor.capture());
        return (TowerInstanceEvent) captor.getAllValues().get(index);
    }

    @Test
    @DisplayName("등록: 로그인 유저는 프로필(썸네일·닉네임)·레벨·장착 아이템을 읽어 presence 에 넣고 ENTER 를 보낸다 · 조회 실패는 기본값")
    void registerUser() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, true);
        when(userFacade.getUserProfile("u1"))
                .thenReturn(new UserProfileInfo("u1", "닉", "pic.png", 3, null, null, null));
        when(gamificationFacade.getUserLevel("u1")).thenReturn(12);
        when(gamificationFacade.getEquippedItemsByUserId("u1"))
                .thenReturn(
                        List.of(
                                new UserItemDto(
                                        1L,
                                        "u1",
                                        5L,
                                        "날개",
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        "BASIC",
                                        TitleRarity.RARE,
                                        "wing.png",
                                        "BACK",
                                        null,
                                        true,
                                        null)));

        TowerPresence p = service.register(o, false);

        assertThat(p.nickname()).isEqualTo("닉");
        assertThat(p.picture()).isEqualTo("pic.png");
        assertThat(p.level()).isEqualTo(12);
        assertThat(p.items())
                .containsExactly(new TowerAvatarItem("BASIC", "wing.png", "BACK", null, "RARE"));
        assertThat(p.state()).isEqualTo(TowerPresence.STATE_MISSION);
        assertThat(p.isConnected()).isFalse();
        assertThat(p.x()).isEqualTo(100);
        verify(store).save(p);
        TowerInstanceEvent enter = published(9L, 0);
        assertThat(enter.type()).isEqualTo(TowerInstanceEvent.TYPE_ENTER);
        assertThat(enter.occupant().nickname()).isEqualTo("닉");
        assertThat(enter.occupant().level()).isEqualTo(12);

        when(userFacade.getUserProfile("u2")).thenThrow(new RuntimeException("down"));
        when(gamificationFacade.getUserLevel("u2")).thenThrow(new RuntimeException("down"));
        when(gamificationFacade.getEquippedItemsByUserId("u2"))
                .thenThrow(new RuntimeException("down"));
        TowerPresence fallback =
                service.register(occupant(8L, 9L, 1, "u2", TowerOccupantKind.DIRECT, false), true);
        assertThat(fallback.level()).isEqualTo(1);
        assertThat(fallback.items()).isEmpty();
        assertThat(fallback.state()).isEqualTo(TowerPresence.STATE_REST);
    }

    @Test
    @DisplayName("등록: 방문객은 프로필 조회 없이 visitor_no 만 — 레벨 없음")
    void registerVisitor() {
        TowerOccupant v = TowerOccupant.visitor(9L, 1, "k", 4821, 100, 200, LocalDateTime.now());
        ReflectionTestUtils.setField(v, "id", 3L);
        TowerPresence p = service.register(v, true);
        assertThat(p.level()).isNull();
        assertThat(p.visitorNo()).isEqualTo(4821);
        assertThat(p.isVisitor()).isTrue();
        assertThat(p.toView().userId()).isNull();
        verify(userFacade, never()).getUserProfile(any());
        // LUT-705: 방문객 세션 태그(키는 내리지 않는다) — 이동해도 유지
        String tag =
                io.pinkspider.leveluptogethermvp.towerservice.application.visitor.TowerVisitorTag
                        .of("k");
        assertThat(p.visitorTag()).isEqualTo(tag);
        assertThat(p.toView().visitorTag()).isEqualTo(tag);
        assertThat(p.withPosition(1, 2, LocalDateTime.now()).visitorTag()).isEqualTo(tag);
    }

    @Test
    @DisplayName("퇴장: presence·세션을 지우고 LEAVE · 자리 양보: 옛 방 LEAVE + 새 방 ENTER")
    void unregisterAndMoveInstance() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.AUTO_SEATED, true);
        service.unregister(o);
        verify(store).delete(9L, 7L);
        verify(store).unbindOccupant(7L);
        assertThat(published(9L, 0).type()).isEqualTo(TowerInstanceEvent.TYPE_LEAVE);

        TowerPresence existing =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        "u1",
                        "AUTO_SEATED",
                        null,
                        "닉",
                        null,
                        3,
                        List.of(),
                        120,
                        220,
                        "MISSION",
                        false,
                        true,
                        LocalDateTime.now(),
                        null,
                        null);
        when(store.find(9L, 7L)).thenReturn(Optional.of(existing));
        service.moveInstance(o, 9L, 11L);
        verify(store).save(existing.withInstance(11L));
        assertThat(published(11L, 0).type()).isEqualTo(TowerInstanceEvent.TYPE_ENTER);
        assertThat(published(11L, 0).occupant().x()).isEqualTo(120);

        when(store.find(9L, 7L)).thenReturn(Optional.empty());
        service.moveInstance(o, 9L, 12L); // presence 가 없으면 새로 만든다
        assertThat(published(12L, 0).type()).isEqualTo(TowerInstanceEvent.TYPE_ENTER);
    }

    @Test
    @DisplayName("이동: 마스크 안은 그대로, 밖은 가장 가까운 안쪽으로 보정해 MOVE 로 알린다 · 너무 멀면 무시 · presence 없으면 무시")
    void move() {
        TowerPresence p =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        "u1",
                        "DIRECT",
                        null,
                        "닉",
                        null,
                        3,
                        List.of(),
                        100,
                        200,
                        "REST",
                        true,
                        false,
                        LocalDateTime.now(),
                        null,
                        null);
        when(store.find(9L, 7L)).thenReturn(Optional.of(p));

        assertThat(service.move(9L, 7L, 200, 250)).contains(new WalkableMask.Point(200, 250));
        TowerInstanceEvent move = published(9L, 0);
        assertThat(move.type()).isEqualTo(TowerInstanceEvent.TYPE_MOVE);
        assertThat(move.x()).isEqualTo(200);

        Optional<WalkableMask.Point> snapped = service.move(9L, 7L, 320, 250); // 오른쪽 밖(300 경계)
        assertThat(snapped).isPresent();
        assertThat(mask.isWalkable(snapped.get().x(), snapped.get().y())).isTrue();
        assertThat(snapped.get().x()).isLessThan(300);

        assertThat(service.move(9L, 7L, 399, 10)).isEmpty(); // 반지름 50 밖
        assertThat(service.move(9L, 99L, 200, 250)).isEmpty();
        when(floorRepository.findByFloorNumber(1)).thenReturn(Optional.empty());
        assertThat(service.move(9L, 7L, 200, 250)).isEmpty();
    }

    @Test
    @DisplayName("LUT-869 점프: 그 방에 있으면 같은 방에 JUMP 만 알린다(저장 없음) · 그 방에 없으면 알리지 않는다")
    void jump() {
        TowerPresence p =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        null,
                        "VISITOR",
                        1234,
                        null,
                        null,
                        null,
                        List.of(),
                        100,
                        200,
                        "REST",
                        true,
                        false,
                        LocalDateTime.now(),
                        null,
                        null);
        when(store.find(9L, 7L)).thenReturn(Optional.of(p));

        assertThat(service.jump(9L, 7L)).isTrue();
        TowerInstanceEvent jump = published(9L, 0);
        assertThat(jump.type()).isEqualTo(TowerInstanceEvent.TYPE_JUMP);
        assertThat(jump.occupantId()).isEqualTo(7L);
        assertThat(jump.x()).isNull();
        verify(store, never()).save(any());

        assertThat(service.jump(10L, 7L)).isFalse(); // 다른 방
        assertThat(service.jump(9L, 99L)).isFalse(); // 없는 점유자
        verify(publisher).publishToInstance(any(), any()); // 위 한 번뿐
    }

    @Test
    @DisplayName("재접속 join: 마지막 위치를 마스크로 재검증해 복원(MOVE), 밖이면 입장 지점 · presence 가 없으면 다시 만든다")
    void join() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, true);
        TowerPresence last =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        "u1",
                        "DIRECT",
                        null,
                        "닉",
                        null,
                        3,
                        List.of(),
                        250,
                        280,
                        "MISSION",
                        false,
                        false,
                        LocalDateTime.now(),
                        null,
                        null);
        when(store.find(9L, 7L)).thenReturn(Optional.of(last));

        TowerPresence joined = service.join(o);
        assertThat(joined.isConnected()).isTrue();
        assertThat(joined.x()).isEqualTo(250);
        TowerInstanceEvent move = published(9L, 0);
        assertThat(move.type()).isEqualTo(TowerInstanceEvent.TYPE_MOVE);
        assertThat(move.x()).isEqualTo(250);

        TowerPresence outside = last.withPosition(10, 10, LocalDateTime.now()); // 마스크 밖
        when(store.find(9L, 7L)).thenReturn(Optional.of(outside));
        TowerPresence restored = service.join(o);
        assertThat(restored.x()).isEqualTo(100);
        assertThat(restored.y()).isEqualTo(200);

        when(store.find(9L, 7L)).thenReturn(Optional.empty());
        when(userFacade.getUserProfile("u1")).thenReturn(null);
        TowerPresence rebuilt = service.join(o);
        assertThat(rebuilt.occupantId()).isEqualTo(7L);
        assertThat(rebuilt.isConnected()).isTrue();

        when(floorRepository.findByFloorNumber(1)).thenReturn(Optional.empty());
        assertThat(service.join(o).x()).isEqualTo(100);
    }

    @Test
    @DisplayName("레벨 변경: 탑에 있으면 presence 갱신 + LEVEL 브로드캐스트, 없으면 false · 연결 여부·상태·끊김 표시")
    void levelAndConnected() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, true);
        when(occupantRepository.findByUserId("u1")).thenReturn(Optional.of(o));
        TowerPresence p =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        "u1",
                        "DIRECT",
                        null,
                        "닉",
                        null,
                        3,
                        List.of(),
                        100,
                        200,
                        "REST",
                        true,
                        false,
                        LocalDateTime.now(),
                        null,
                        null);
        when(store.find(9L, 7L)).thenReturn(Optional.of(p));

        assertThat(service.levelChanged("u1", 13)).isTrue();
        verify(store).save(p.withLevel(13));
        TowerInstanceEvent level = published(9L, 0);
        assertThat(level.type()).isEqualTo(TowerInstanceEvent.TYPE_LEVEL);
        assertThat(level.level()).isEqualTo(13);
        assertThat(service.isConnected("u1")).isTrue();

        when(occupantRepository.findByUserId("nobody")).thenReturn(Optional.empty());
        assertThat(service.levelChanged("nobody", 2)).isFalse();
        assertThat(service.isConnected("nobody")).isFalse();

        // LUT-749: 상태와 함께 공개 미션 정보 — 휴식이면 미션 정보는 늘 비운다. LUT-1006: 미션 ID(서버만 본다)도 같이
        TowerInstanceEvent.MissionInfo info = new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L);
        service.updateState(o, TowerPresence.STATE_MISSION, PUBLIC_MISSION);
        verify(store).save(p.withState(TowerPresence.STATE_MISSION, info, 41L));
        assertThat(p.withState(TowerPresence.STATE_MISSION, info, 41L).toView().mission())
                .isEqualTo(info);
        assertThat(p.withState(TowerPresence.STATE_REST, info, 41L).mission()).isNull();
        assertThat(
                        p.withState(TowerPresence.STATE_MISSION, info, 41L)
                                .withState(TowerPresence.STATE_REST, null, null)
                                .toView()
                                .mission())
                .isNull();
        service.markDisconnected(9L, 7L);
        ArgumentCaptor<TowerPresence> saved = ArgumentCaptor.forClass(TowerPresence.class);
        verify(store, org.mockito.Mockito.atLeast(3)).save(saved.capture());
        assertThat(saved.getAllValues().get(saved.getAllValues().size() - 1).isConnected())
                .isFalse();
    }

    @Test
    @DisplayName("스냅샷: 요청자와 차단 관계인 유저는 빠지고 나 자신·방문객은 남는다 · 연결·자동 착석 여부는 내리지 않는다")
    void snapshotFiltersBlocked() {
        TowerPresence me =
                new TowerPresence(
                        1L, 9L, 1, "me", "DIRECT", null, "나", null, 3, List.of(), 1, 1, "REST",
                        true, false, null, null, null);
        TowerPresence blocked =
                new TowerPresence(
                        2L, 9L, 1, "bad", "DIRECT", null, "차단", null, 3, List.of(), 2, 2, "REST",
                        true, false, null, null, null);
        TowerPresence visitor =
                new TowerPresence(
                        3L, 9L, 1, null, "VISITOR", 4821, null, null, null, List.of(), 3, 3, "REST",
                        true, false, null, null, null);
        TowerPresence other =
                new TowerPresence(
                        4L,
                        9L,
                        1,
                        "ok",
                        "AUTO_SEATED",
                        null,
                        "남",
                        null,
                        5,
                        List.of(),
                        4,
                        4,
                        "MISSION",
                        false,
                        true,
                        null,
                        null,
                        null);
        when(store.listByInstance(9L)).thenReturn(List.of(me, blocked, visitor, other));
        when(userFacade.isBlockedBetween("me", "bad")).thenReturn(true);
        when(userFacade.isBlockedBetween("me", "ok")).thenReturn(false);

        List<TowerPresenceView> views = service.snapshot(9L, "me");
        assertThat(views).extracting(TowerPresenceView::occupantId).containsExactly(1L, 3L, 4L);
        assertThat(views.get(1).visitorNo()).isEqualTo(4821);
        assertThat(views.get(2).state()).isEqualTo("MISSION");

        assertThat(service.snapshot(9L, null)).hasSize(4); // 방문객 요청자는 필터 없음
        when(userFacade.isBlockedBetween("me", "bad")).thenThrow(new RuntimeException("down"));
        assertThat(service.snapshot(9L, "me")).hasSize(4); // 차단 조회 실패는 숨기지 않음
        assertThat(service.listRaw(9L)).hasSize(4);

        service.deleteOrphan(blocked);
        verify(store).delete(9L, 2L);
        assertThat(published(9L, 0).type()).isEqualTo(TowerInstanceEvent.TYPE_LEAVE);
    }

    @Test
    @DisplayName("마스크를 못 읽으면 이동은 화면 밖만 막고 그대로, 복원은 그대로")
    void withoutMask() {
        when(maskCache.get(f1)).thenReturn(Optional.empty());
        TowerPresence p =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        "u1",
                        "DIRECT",
                        null,
                        "닉",
                        null,
                        3,
                        List.of(),
                        100,
                        200,
                        "REST",
                        true,
                        false,
                        LocalDateTime.now(),
                        null,
                        null);
        when(store.find(9L, 7L)).thenReturn(Optional.of(p));
        assertThat(service.move(9L, 7L, 5, 5)).contains(new WalkableMask.Point(5, 5));
        assertThat(service.move(9L, 7L, -1, 5)).isEmpty();
        assertThat(service.join(occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, false)).x())
                .isEqualTo(100);
    }

    private static UserItemDto equipped(String type, String image) {
        return new UserItemDto(
                1L,
                "u1",
                5L,
                "아이템",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                type,
                TitleRarity.RARE,
                image,
                "BACK",
                null,
                true,
                null);
    }

    @Test
    @DisplayName("LUT-737 아바타 다시 채우기: 닉네임·사진·레벨·장착 아이템만 지금 값으로, 위치·연결·상태는 그대로 + ENTER · 없으면 새로 만든다")
    void refreshAvatar() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, true);
        TowerPresence old =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        "u1",
                        "DIRECT",
                        null,
                        "옛닉",
                        "old.png",
                        3,
                        List.of(new TowerAvatarItem("BASIC", "old-wing.png", "BACK", null, "RARE")),
                        150,
                        250,
                        "MISSION",
                        true,
                        false,
                        LocalDateTime.now(),
                        null,
                        null);
        when(store.find(9L, 7L)).thenReturn(Optional.of(old));
        when(userFacade.getUserProfile("u1"))
                .thenReturn(new UserProfileInfo("u1", "새닉", "new.png", 4, null, null, null));
        when(gamificationFacade.getUserLevel("u1")).thenReturn(5);
        when(gamificationFacade.getEquippedItemsByUserId("u1"))
                .thenReturn(List.of(equipped("HEAD", "new-hat.png")));

        TowerPresence refreshed = service.refreshAvatar(o);

        assertThat(refreshed.nickname()).isEqualTo("새닉");
        assertThat(refreshed.picture()).isEqualTo("new.png");
        assertThat(refreshed.level()).isEqualTo(5);
        assertThat(refreshed.items())
                .extracting(TowerAvatarItem::imageUrl)
                .containsExactly("new-hat.png");
        assertThat(refreshed.x()).isEqualTo(150);
        assertThat(refreshed.y()).isEqualTo(250);
        assertThat(refreshed.state()).isEqualTo("MISSION");
        assertThat(refreshed.isConnected()).isTrue();
        verify(store).save(refreshed);
        TowerInstanceEvent enter = published(9L, 0);
        assertThat(enter.type()).isEqualTo(TowerInstanceEvent.TYPE_ENTER);

        // presence 가 없으면(Redis 유실) 새로 만든다
        when(store.find(9L, 7L)).thenReturn(Optional.empty());
        TowerPresence rebuilt = service.refreshAvatar(o);
        assertThat(rebuilt.nickname()).isEqualTo("새닉");
        assertThat(rebuilt.isConnected()).isFalse();
    }

    @Test
    @DisplayName(
            "LUT-886 아바타 다시 채우기: 프로필·장착 아이템 조회가 실패하면 그 묶음은 지금 값을 유지한다(빈 값으로 덮지 않는다) · 한쪽만"
                    + " 실패하면 성공한 쪽만 바뀐다")
    void refreshAvatarKeepsOldValuesWhenLookupFails() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, true);
        TowerPresence old =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        "u1",
                        "DIRECT",
                        null,
                        "옛닉",
                        "old.png",
                        3,
                        List.of(new TowerAvatarItem("BASIC", "old-wing.png", "BACK", null, "RARE")),
                        150,
                        250,
                        "REST",
                        true,
                        false,
                        LocalDateTime.now(),
                        null,
                        null);
        when(store.find(9L, 7L)).thenReturn(Optional.of(old));

        // 전부 실패 — 사진·날개·닉네임·레벨이 그대로 남는다
        when(userFacade.getUserProfile("u1")).thenThrow(new IllegalStateException("user down"));
        when(gamificationFacade.getUserLevel("u1"))
                .thenThrow(new IllegalStateException("gamification down"));
        when(gamificationFacade.getEquippedItemsByUserId("u1"))
                .thenThrow(new IllegalStateException("gamification down"));
        TowerPresence kept = service.refreshAvatar(o);
        assertThat(kept.nickname()).isEqualTo("옛닉");
        assertThat(kept.picture()).isEqualTo("old.png");
        assertThat(kept.level()).isEqualTo(3);
        assertThat(kept.items())
                .extracting(TowerAvatarItem::imageUrl)
                .containsExactly("old-wing.png");

        // 프로필이 null 로 와도(조회 못 함) 사진을 지우지 않는다, 장착 아이템은 성공 — 아이템만 바뀐다
        org.mockito.Mockito.reset(userFacade, gamificationFacade);
        when(userFacade.getUserProfile("u1")).thenReturn(null);
        when(gamificationFacade.getUserLevel("u1"))
                .thenThrow(new IllegalStateException("gamification down"));
        when(gamificationFacade.getEquippedItemsByUserId("u1"))
                .thenReturn(List.of(equipped("HEAD", "new-hat.png")));
        TowerPresence itemsOnly = service.refreshAvatar(o);
        assertThat(itemsOnly.picture()).isEqualTo("old.png");
        assertThat(itemsOnly.nickname()).isEqualTo("옛닉");
        assertThat(itemsOnly.level()).isEqualTo(3);
        assertThat(itemsOnly.items())
                .extracting(TowerAvatarItem::imageUrl)
                .containsExactly("new-hat.png");

        // 프로필은 성공(사진을 지운 유저 = null 이 맞는 값), 장착 아이템은 실패 — 사진만 바뀐다
        org.mockito.Mockito.reset(userFacade, gamificationFacade);
        when(userFacade.getUserProfile("u1"))
                .thenReturn(new UserProfileInfo("u1", "새닉", null, 4, null, null, null));
        when(gamificationFacade.getUserLevel("u1")).thenReturn(6);
        when(gamificationFacade.getEquippedItemsByUserId("u1")).thenReturn(null);
        TowerPresence profileOnly = service.refreshAvatar(o);
        assertThat(profileOnly.nickname()).isEqualTo("새닉");
        assertThat(profileOnly.picture()).isNull();
        assertThat(profileOnly.level()).isEqualTo(6);
        assertThat(profileOnly.items())
                .extracting(TowerAvatarItem::imageUrl)
                .containsExactly("old-wing.png");

        // 장착을 모두 푼 유저(빈 목록 = 조회 성공)는 비워진다
        org.mockito.Mockito.reset(userFacade, gamificationFacade);
        when(userFacade.getUserProfile("u1"))
                .thenReturn(new UserProfileInfo("u1", "새닉", "new.png", 4, null, null, null));
        when(gamificationFacade.getEquippedItemsByUserId("u1")).thenReturn(List.of());
        assertThat(service.refreshAvatar(o).items()).isEmpty();
    }

    @Test
    @DisplayName(
            "LUT-904 공개 국가: 등록·ENTER·스냅샷에 프로필의 공개 국가 · 다시 채우면 바뀌고(끄면 null) 프로필 조회가 실패하면 유지 ·"
                    + " 방문객은 없음")
    void publicCountryCode() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, true);
        when(userFacade.getUserProfile("u1"))
                .thenReturn(new UserProfileInfo("u1", "닉", "pic.png", 3, null, null, null, "KR"));

        TowerPresence registered = service.register(o, true);

        assertThat(registered.countryCode()).isEqualTo("KR");
        assertThat(registered.toView().countryCode()).isEqualTo("KR");
        assertThat(published(9L, 0).occupant().countryCode()).isEqualTo("KR");
        when(store.listByInstance(9L)).thenReturn(List.of(registered));
        assertThat(service.snapshot(9L, null)).extracting("countryCode").containsExactly("KR");

        // 국기를 끄면(공개 국가 null) 다시 채울 때 지운다
        when(store.find(9L, 7L)).thenReturn(Optional.of(registered));
        when(userFacade.getUserProfile("u1"))
                .thenReturn(new UserProfileInfo("u1", "닉", "pic.png", 3, null, null, null, null));
        TowerPresence hidden = service.refreshAvatar(o);
        assertThat(hidden.countryCode()).isNull();
        assertThat(hidden.toView().countryCode()).isNull();

        // 프로필 조회 실패 — 지금 값 유지
        when(store.find(9L, 7L))
                .thenReturn(Optional.of(registered.withAvatar("닉", "pic.png", 3, List.of(), "JP")));
        when(userFacade.getUserProfile("u1")).thenThrow(new IllegalStateException("user down"));
        assertThat(service.refreshAvatar(o).countryCode()).isEqualTo("JP");

        // 방문객 — 국가 없음
        TowerOccupant visitor =
                TowerOccupant.visitor(9L, 1, "k", 4821, 100, 200, LocalDateTime.now());
        ReflectionTestUtils.setField(visitor, "id", 8L);
        assertThat(service.register(visitor, true).countryCode()).isNull();
    }

    @Test
    @DisplayName("LUT-737 방문객은 아바타 데이터가 없어 그대로 · 장착 변경: 탑에 있으면 다시 채우고 true, 없으면 false")
    void visitorAndAvatarChanged() {
        TowerOccupant visitor = occupant(8L, 9L, 1, null, TowerOccupantKind.VISITOR, false);
        TowerPresence vp =
                new TowerPresence(
                        8L,
                        9L,
                        1,
                        null,
                        "VISITOR",
                        4821,
                        null,
                        null,
                        null,
                        List.of(),
                        100,
                        200,
                        "REST",
                        true,
                        false,
                        LocalDateTime.now(),
                        "tag",
                        null);
        when(store.find(9L, 8L)).thenReturn(Optional.of(vp));
        assertThat(service.refreshAvatar(visitor)).isSameAs(vp);
        verify(publisher, never()).publishToInstance(eq(9L), any());

        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, false);
        when(occupantRepository.findByUserId("u1")).thenReturn(Optional.of(o));
        when(gamificationFacade.getEquippedItemsByUserId("u1"))
                .thenReturn(List.of(equipped("FULL", "full.png")));
        assertThat(service.avatarChanged("u1")).isTrue();
        assertThat(published(9L, 0).type()).isEqualTo(TowerInstanceEvent.TYPE_ENTER);
        when(occupantRepository.findByUserId("nobody")).thenReturn(Optional.empty());
        assertThat(service.avatarChanged("nobody")).isFalse();
    }

    // LUT-1006: presence 의 미션 ID — 서버만 본다. 다른 사람의 '미션 중' 카드 이름을 읽는 사람 언어로 번역할 때 미션을 찾는 값이라,
    // 미션 정보를 채우는 모든 곳에서 같이 채우고 다시 쓰는 길에서 떨어뜨리지 않아야 한다(떨어지면 번역이 조용히 사라진다)

    @Test
    @DisplayName(
            "LUT-1006 등록(미션 중 입장·자동 착석): 공개 미션이면 이름·카테고리와 함께 미션 ID 를 presence 에 두고, ENTER 에는"
                    + " 미션 ID 를 싣지 않는다")
    void registerWithPublicMissionKeepsMissionId() throws Exception {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.AUTO_SEATED, true);

        TowerPresence p = service.register(o, false, PUBLIC_MISSION);

        assertThat(p.mission()).isEqualTo(new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L));
        assertThat(p.missionId()).isEqualTo(41L);
        verify(store).save(p);
        TowerInstanceEvent enter = published(9L, 0);
        assertThat(enter.occupant().mission())
                .isEqualTo(new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L));
        // 방 전체에 나가는 JSON 에 미션 ID 가 없다
        String json = new io.pinkspider.global.component.LmObjectMapper().writeValueAsString(enter);
        assertThat(json).contains("\"title\":\"영어 단어 30개\"").doesNotContain("mission_id");
    }

    @Test
    @DisplayName("LUT-1006 비공개 미션: 등록·상태 변경 모두 이름·카테고리·미션 ID 를 남기지 않는다 — 앞 미션이 공개였어도 지운다")
    void privateMissionLeavesNoTrace() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, true);

        TowerPresence registered = service.register(o, false, PRIVATE_MISSION);

        assertThat(registered.state()).isEqualTo(TowerPresence.STATE_MISSION);
        assertThat(registered.mission()).isNull();
        assertThat(registered.missionId()).isNull();

        // 공개 미션 중이던 presence — 비공개 미션을 시작하면 앞 미션의 이름·ID 가 지워진다
        TowerPresence onPublic =
                registered.withState(
                        TowerPresence.STATE_MISSION,
                        new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L),
                        41L);
        when(store.find(9L, 7L)).thenReturn(Optional.of(onPublic));
        service.updateState(o, TowerPresence.STATE_MISSION, PRIVATE_MISSION);

        TowerPresence saved = lastSaved();
        assertThat(saved.state()).isEqualTo(TowerPresence.STATE_MISSION);
        assertThat(saved.mission()).isNull();
        assertThat(saved.missionId()).isNull();
    }

    @Test
    @DisplayName(
            "LUT-1006 미션 중이 아닌 점유자로 등록하면(휴식 입장) 미션 정보를 넘겨도 이름·미션 ID 를 두지 않는다 · 미션 정보 없이 등록하면"
                    + " 둘 다 없다")
    void registerRestingKeepsNoMission() {
        TowerOccupant resting = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, false);
        TowerPresence p = service.register(resting, false, PUBLIC_MISSION);
        assertThat(p.state()).isEqualTo(TowerPresence.STATE_REST);
        assertThat(p.mission()).isNull();
        assertThat(p.missionId()).isNull();

        TowerOccupant onMission = occupant(8L, 9L, 1, "u2", TowerOccupantKind.DIRECT, true);
        TowerPresence unknown = service.register(onMission, false);
        assertThat(unknown.state()).isEqualTo(TowerPresence.STATE_MISSION);
        assertThat(unknown.mission()).isNull();
        assertThat(unknown.missionId()).isNull();
    }

    @Test
    @DisplayName("LUT-1006 상태 변경: 미션 시작·미션 중 복귀는 미션 ID 를 지금 미션으로 바꾸고, 휴식으로 바뀌면 이름과 함께 비운다")
    void updateStateSetsAndClearsMissionId() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, true);
        TowerPresence resting =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        "u1",
                        "DIRECT",
                        null,
                        "닉",
                        null,
                        3,
                        List.of(),
                        100,
                        200,
                        "REST",
                        true,
                        false,
                        LocalDateTime.now(),
                        null,
                        null);
        when(store.find(9L, 7L)).thenReturn(Optional.of(resting));

        service.updateState(o, TowerPresence.STATE_MISSION, PUBLIC_MISSION);
        TowerPresence started = lastSaved();
        assertThat(started.state()).isEqualTo(TowerPresence.STATE_MISSION);
        assertThat(started.mission())
                .isEqualTo(new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L));
        assertThat(started.missionId()).isEqualTo(41L);

        // 다른 공개 미션으로 복귀 — 이름과 ID 가 함께 바뀐다
        when(store.find(9L, 7L)).thenReturn(Optional.of(started));
        service.updateState(
                o,
                TowerPresence.STATE_MISSION,
                new TowerMissionInfo(77L, null, null, "달리기", 3L, "PUBLIC"));
        TowerPresence switched = lastSaved();
        assertThat(switched.mission()).isEqualTo(new TowerInstanceEvent.MissionInfo("달리기", 3L));
        assertThat(switched.missionId()).isEqualTo(77L);

        when(store.find(9L, 7L)).thenReturn(Optional.of(switched));
        service.updateState(o, TowerPresence.STATE_REST, null);
        TowerPresence rested = lastSaved();
        assertThat(rested.state()).isEqualTo(TowerPresence.STATE_REST);
        assertThat(rested.mission()).isNull();
        assertThat(rested.missionId()).isNull();
    }

    @Test
    @DisplayName("LUT-1006 presence 를 읽고 다시 쓰는 길(이동·재접속·끊김·레벨·아바타 재조회·방 이동)은 미션 ID 를 보존한다")
    void rewritesPreserveMissionId() {
        TowerOccupant o = occupant(7L, 9L, 1, "u1", TowerOccupantKind.DIRECT, true);
        when(occupantRepository.findByUserId("u1")).thenReturn(Optional.of(o));
        TowerPresence onMission =
                new TowerPresence(
                        7L,
                        9L,
                        1,
                        "u1",
                        "DIRECT",
                        null,
                        "닉",
                        null,
                        3,
                        List.of(),
                        100,
                        200,
                        "MISSION",
                        true,
                        false,
                        LocalDateTime.now(),
                        null,
                        new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L),
                        null,
                        41L);
        when(store.find(9L, 7L)).thenReturn(Optional.of(onMission));

        assertThat(service.move(9L, 7L, 120, 220)).isPresent();
        assertThat(lastSaved().missionId()).isEqualTo(41L);

        assertThat(service.join(o).missionId()).isEqualTo(41L);
        assertThat(lastSaved().missionId()).isEqualTo(41L);

        service.markDisconnected(9L, 7L);
        assertThat(lastSaved().missionId()).isEqualTo(41L);

        service.levelChanged("u1", 13);
        assertThat(lastSaved().missionId()).isEqualTo(41L);

        assertThat(service.refreshAvatar(o).missionId()).isEqualTo(41L);
        assertThat(lastSaved().missionId()).isEqualTo(41L);
        assertThat(lastSaved().mission())
                .isEqualTo(new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L));

        service.moveInstance(o, 9L, 11L);
        TowerPresence moved = lastSaved();
        assertThat(moved.instanceId()).isEqualTo(11L);
        assertThat(moved.missionId()).isEqualTo(41L);
    }
}
