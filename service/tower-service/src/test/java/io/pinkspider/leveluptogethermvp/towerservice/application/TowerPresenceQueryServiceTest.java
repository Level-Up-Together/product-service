package io.pinkspider.leveluptogethermvp.towerservice.application;

import static io.pinkspider.leveluptogethermvp.towerservice.TowerTestFixtures.occupant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.leveluptogethermvp.towerservice.TowerTestFixtures;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerEntryException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcView;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerPresenceSnapshotResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerTraceView;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpc;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpcCard;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerNpcCardLinkType;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerOccupantKind;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerFloorRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerNpcRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerOccupantRepository;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresenceService;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresenceView;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TowerPresenceQueryServiceTest {

    private final TowerOccupantRepository occupantRepository = mock(TowerOccupantRepository.class);
    private final TowerPresenceService presenceService = mock(TowerPresenceService.class);
    private final TowerFloorRepository floorRepository = mock(TowerFloorRepository.class);
    private final TowerNpcRepository npcRepository = mock(TowerNpcRepository.class);
    private final TowerSettingService settingService = mock(TowerSettingService.class);
    private final TowerTraceService traceService = mock(TowerTraceService.class);
    private final GamificationQueryFacade gamificationQueryFacade =
            mock(GamificationQueryFacade.class);
    private final TowerNpcEntryService npcEntryService = mock(TowerNpcEntryService.class);
    private final TowerPresenceQueryService service =
            new TowerPresenceQueryService(
                    occupantRepository,
                    presenceService,
                    floorRepository,
                    npcRepository,
                    settingService,
                    traceService,
                    gamificationQueryFacade,
                    npcEntryService);

    {
        when(settingService.getNpcExposurePercent()).thenReturn(100);
        when(traceService.today(org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(TowerTraceView.EMPTY);
    }

    @Test
    @DisplayName("그 방의 점유자(로그인 유저·방문객 키)만 스냅샷을 받는다, 아니면 403 150205")
    void snapshot() {
        when(occupantRepository.findByUserId("u1"))
                .thenReturn(
                        Optional.of(occupant(7L, 9L, 2, "u1", TowerOccupantKind.DIRECT, false)));
        when(occupantRepository.findByVisitorKey("k1"))
                .thenReturn(
                        Optional.of(occupant(8L, 9L, 2, "k1", TowerOccupantKind.VISITOR, false)));
        List<TowerPresenceView> views =
                List.of(
                        new TowerPresenceView(
                                7L, "u1", "DIRECT", null, "닉", null, 3, List.of(), 1, 1, "REST",
                                null, null));
        when(presenceService.snapshot(9L, "u1")).thenReturn(views);
        when(presenceService.snapshot(9L, null)).thenReturn(views);

        TowerPresenceSnapshotResponse user = service.snapshot(9L, "u1", null);
        assertThat(user.me()).isEqualTo(7L);
        assertThat(user.floorNumber()).isEqualTo(2);
        assertThat(user.occupants()).isEqualTo(views);
        assertThat(service.snapshot(9L, null, "k1").me()).isEqualTo(8L);

        assertThatThrownBy(() -> service.snapshot(10L, "u1", null))
                .isInstanceOf(TowerEntryException.class)
                .extracting("code")
                .isEqualTo(TowerEntryException.NOT_IN_INSTANCE);
        when(occupantRepository.findByUserId("nobody")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.snapshot(9L, "nobody", null))
                .isInstanceOf(TowerEntryException.class);
        assertThatThrownBy(() -> service.snapshot(9L, null, " "))
                .isInstanceOf(TowerEntryException.class);
        assertThatThrownBy(() -> service.snapshot(9L, null, null))
                .isInstanceOf(TowerEntryException.class);
    }

    @Test
    @DisplayName("LUT-693: 공개 NPC 전원과 오늘 흔적을 함께 내린다 · 노출 비율 0 이면 NPC 없이 npc_shown=false")
    void npcsAndTraces() {
        when(occupantRepository.findByUserId("u1"))
                .thenReturn(
                        Optional.of(occupant(7L, 9L, 2, "u1", TowerOccupantKind.DIRECT, false)));
        when(presenceService.snapshot(9L, "u1")).thenReturn(List.of());
        when(floorRepository.findByFloorNumber(2))
                .thenReturn(Optional.of(TowerTestFixtures.floor(20L, 2, null, true, true)));
        when(npcRepository.findAllByFloorIdAndIsPublicTrueOrderBySortOrderAscIdAsc(20L))
                .thenReturn(
                        List.of(
                                TowerTestFixtures.npc(1L, 20L, true),
                                TowerTestFixtures.npc(2L, 20L, true)));
        TowerTraceView trace = new TowerTraceView(3, List.of(new TowerTraceView.Point(5, 6)));
        when(traceService.today(2)).thenReturn(trace);

        // LUT-760: 켜진 입력 받기 설정만 form 으로(공개 글 수 포함), 없는 NPC 는 null
        when(npcEntryService.formViews(List.of(1L, 2L)))
                .thenReturn(
                        java.util.Map.of(
                                1L,
                                io.pinkspider.leveluptogethermvp.towerservice.domain.dto
                                        .TowerNpcFormView.from(
                                        TowerTestFixtures.npcForm(1L), 128)));

        TowerPresenceSnapshotResponse shown = service.snapshot(9L, "u1", null);
        assertThat(shown.npcShown()).isTrue();
        assertThat(shown.npcs()).extracting(TowerNpcView::npcId).containsExactly(1L, 2L);
        assertThat(shown.npcs().get(0).lines()).hasSize(2);
        assertThat(shown.npcs().get(0).form()).isNotNull();
        assertThat(shown.npcs().get(0).form().entryCount()).isEqualTo(128);
        assertThat(shown.npcs().get(0).form().submitLabel()).isEqualTo("저장");
        assertThat(shown.npcs().get(1).form()).isNull();
        assertThat(shown.traces()).isEqualTo(trace);

        when(settingService.getNpcExposurePercent()).thenReturn(0);
        TowerPresenceSnapshotResponse hidden = service.snapshot(9L, "u1", null);
        assertThat(hidden.npcShown()).isFalse();
        assertThat(hidden.npcs()).isEmpty();
        assertThat(hidden.traces()).isEqualTo(trace);

        // 층 행이 없으면(삭제 직후 등) NPC 없음
        when(settingService.getNpcExposurePercent()).thenReturn(100);
        when(floorRepository.findByFloorNumber(2)).thenReturn(Optional.empty());
        assertThat(service.snapshot(9L, "u1", null).npcs()).isEmpty();
    }

    @Test
    @DisplayName(
            "LUT-882 구독자 전용 NPC: 구독자가 아니면(비로그인 방문객 포함) 대체 대사 + locked, 구독자는 실제 대사 · 이름·상태는 가리지"
                    + " 않는다 · 다른 NPC 는 그대로")
    void subscriberOnlyNpc() {
        when(occupantRepository.findByUserId("u1"))
                .thenReturn(
                        Optional.of(occupant(7L, 9L, 2, "u1", TowerOccupantKind.DIRECT, false)));
        when(occupantRepository.findByUserId("sub"))
                .thenReturn(
                        Optional.of(occupant(6L, 9L, 2, "sub", TowerOccupantKind.DIRECT, false)));
        when(occupantRepository.findByVisitorKey("k1"))
                .thenReturn(
                        Optional.of(occupant(8L, 9L, 2, "k1", TowerOccupantKind.VISITOR, false)));
        when(floorRepository.findByFloorNumber(2))
                .thenReturn(Optional.of(TowerTestFixtures.floor(20L, 2, null, true, true)));
        TowerNpc spirit = TowerTestFixtures.npc(1L, 20L, true);
        spirit.updateSubscriberOnly(
                true,
                List.of(
                        new io.pinkspider.leveluptogethermvp.towerservice.domain.entity
                                .TowerNpcLine("쉿", "Shh", "しっ", "صه")));
        TowerNpc fairy = TowerTestFixtures.npc(2L, 20L, true);
        when(npcRepository.findAllByFloorIdAndIsPublicTrueOrderBySortOrderAscIdAsc(20L))
                .thenReturn(List.of(spirit, fairy));
        when(npcEntryService.isSubscriber("u1")).thenReturn(false);
        when(npcEntryService.isSubscriber("sub")).thenReturn(true);
        when(npcEntryService.isSubscriber(null)).thenReturn(false);

        // 로그인한 비구독자 — 실제 대사는 응답에 없다
        List<TowerNpcView> forUser = service.snapshot(9L, "u1", null).npcs();
        assertThat(forUser.get(0).locked()).isTrue();
        assertThat(forUser.get(0).lines()).hasSize(1);
        assertThat(forUser.get(0).lines().get(0).text()).isEqualTo("쉿");
        assertThat(forUser.get(0).lines().get(0).textEn()).isEqualTo("Shh");
        assertThat(forUser.get(0).name()).isEqualTo("탑지기");
        assertThat(forUser.get(0).statusText()).isEqualTo("조는 중");
        assertThat(forUser.get(1).locked()).isFalse();
        assertThat(forUser.get(1).lines()).hasSize(2);

        // 방문객(비로그인)
        List<TowerNpcView> forVisitor = service.snapshot(9L, null, "k1").npcs();
        assertThat(forVisitor.get(0).locked()).isTrue();
        assertThat(forVisitor.get(0).lines().get(0).text()).isEqualTo("쉿");
        assertThat(forVisitor.get(1).locked()).isFalse();

        // 구독자 — 일반 NPC 와 같다
        List<TowerNpcView> forSubscriber = service.snapshot(9L, "sub", null).npcs();
        assertThat(forSubscriber.get(0).locked()).isFalse();
        assertThat(forSubscriber.get(0).lines()).hasSize(2);
        assertThat(forSubscriber.get(0).lines().get(0).text()).isEqualTo("어서 와");
    }

    @Test
    @DisplayName("LUT-882: 대체 대사를 비워 두면 기본 문장 한 줄 · 구독자 전용 NPC 가 없는 층은 구독 판정을 부르지 않는다")
    void lockedDefaultLineAndNoSubscriptionLookup() {
        when(occupantRepository.findByUserId("u1"))
                .thenReturn(
                        Optional.of(occupant(7L, 9L, 2, "u1", TowerOccupantKind.DIRECT, false)));
        when(floorRepository.findByFloorNumber(2))
                .thenReturn(Optional.of(TowerTestFixtures.floor(20L, 2, null, true, true)));
        when(npcRepository.findAllByFloorIdAndIsPublicTrueOrderBySortOrderAscIdAsc(20L))
                .thenReturn(List.of(TowerTestFixtures.npc(2L, 20L, true)));

        List<TowerNpcView> plain = service.snapshot(9L, "u1", null).npcs();
        assertThat(plain.get(0).locked()).isFalse();
        verify(npcEntryService, org.mockito.Mockito.never())
                .isSubscriber(org.mockito.ArgumentMatchers.any());

        TowerNpc spirit = TowerTestFixtures.npc(1L, 20L, true);
        spirit.updateSubscriberOnly(true, null);
        when(npcRepository.findAllByFloorIdAndIsPublicTrueOrderBySortOrderAscIdAsc(20L))
                .thenReturn(List.of(spirit));
        when(npcEntryService.isSubscriber("u1")).thenReturn(false);

        TowerNpcView locked = service.snapshot(9L, "u1", null).npcs().get(0);
        assertThat(locked.locked()).isTrue();
        assertThat(locked.lines()).hasSize(1);
        assertThat(locked.lines().get(0).text()).isEqualTo(TowerNpc.DEFAULT_LOCKED_LINE);
        assertThat(locked.lines().get(0).textAr()).isEqualTo(TowerNpc.DEFAULT_LOCKED_LINE);
    }

    @Test
    @DisplayName("LUT-693 A/B: 같은 유저는 늘 같은 그룹, 비율만큼 나뉜다 · 대상이 없으면 숨김")
    void npcGroup() {
        when(settingService.getNpcExposurePercent()).thenReturn(50);
        int shown = 0;
        for (int i = 0; i < 1000; i++) {
            String user = "user-" + i;
            boolean first = service.isNpcShown(user);
            assertThat(service.isNpcShown(user)).isEqualTo(first);
            if (first) shown++;
        }
        assertThat(shown).isBetween(400, 600);
        assertThat(service.isNpcShown(null)).isFalse();
        when(settingService.getNpcExposurePercent()).thenReturn(100);
        assertThat(service.isNpcShown(null)).isTrue();
    }

    private static TowerNpc npcWithCard(long id, TowerNpcCard card) {
        TowerNpc npc = TowerTestFixtures.npc(id, 20L, true);
        npc.updateCard(card);
        return npc;
    }

    @Test
    @DisplayName("LUT-733 창 묶음: 기간 밖·판매 중 아닌 아이템·없는 이벤트면 뺀다 · 대상 확인은 종류별 한 번 · 실패하면 그 종류만 뺀다")
    void cards() {
        LocalDate today = LocalDate.of(2026, 11, 5);
        TowerNpc shopOk =
                npcWithCard(
                        1L,
                        TowerNpcCard.builder()
                                .imageUrl("https://cdn/card1.png")
                                .linkType(TowerNpcCardLinkType.SHOP_ITEM)
                                .linkTargetId(15L)
                                .linkLabel("상점")
                                .startsOn(today)
                                .endsOn(today)
                                .build());
        TowerNpc shopOff =
                npcWithCard(
                        2L,
                        TowerNpcCard.builder()
                                .linkType(TowerNpcCardLinkType.SHOP_ITEM)
                                .linkTargetId(16L)
                                .build());
        TowerNpc eventGone =
                npcWithCard(
                        3L,
                        TowerNpcCard.builder()
                                .imageUrl("https://cdn/card3.png")
                                .linkType(TowerNpcCardLinkType.EVENT)
                                .linkTargetId(4L)
                                .build());
        TowerNpc ended =
                npcWithCard(
                        4L,
                        TowerNpcCard.builder()
                                .imageUrl("https://cdn/card4.png")
                                .endsOn(today.minusDays(1))
                                .build());
        TowerNpc notYet =
                npcWithCard(
                        5L,
                        TowerNpcCard.builder()
                                .linkType(TowerNpcCardLinkType.EVENT)
                                .linkTargetId(9L)
                                .startsOn(today.plusDays(1))
                                .build());
        TowerNpc path =
                npcWithCard(
                        6L,
                        TowerNpcCard.builder()
                                .linkType(TowerNpcCardLinkType.PATH)
                                .linkPath("/event")
                                .build());
        TowerNpc none = TowerTestFixtures.npc(7L, 20L, true);
        when(gamificationQueryFacade.findOnSaleShopItemIds(Set.of(15L, 16L)))
                .thenReturn(Set.of(15L));
        when(gamificationQueryFacade.findExistingEventIds(Set.of(4L))).thenReturn(Set.of());

        List<TowerNpcView> views =
                service.withCards(
                        List.of(shopOk, shopOff, eventGone, ended, notYet, path, none), today);

        assertThat(views.get(0).card().imageUrl()).isEqualTo("https://cdn/card1.png");
        assertThat(views.get(0).card().link().targetId()).isEqualTo(15L);
        assertThat(views.get(0).card().linkLabel()).isEqualTo("상점");
        assertThat(views.get(1).card()).isNull();
        assertThat(views.get(2).card()).isNull();
        assertThat(views.get(3).card()).isNull();
        assertThat(views.get(4).card()).isNull();
        assertThat(views.get(5).card().link().path()).isEqualTo("/event");
        assertThat(views.get(6).card()).isNull();
        // 기간 밖 이벤트(9)는 묻지 않는다
        verify(gamificationQueryFacade).findExistingEventIds(Set.of(4L));

        // 대상 확인이 실패하면 그 종류의 링크 창만 뺀다
        when(gamificationQueryFacade.findOnSaleShopItemIds(Set.of(15L, 16L)))
                .thenThrow(new IllegalStateException("db down"));
        List<TowerNpcView> failed = service.withCards(List.of(shopOk, shopOff, path), today);
        assertThat(failed.get(0).card()).isNull();
        assertThat(failed.get(2).card()).isNotNull();

        // 링크 대상이 없으면 조회하지 않는다
        org.mockito.Mockito.clearInvocations(gamificationQueryFacade);
        service.withCards(List.of(path, none), today);
        org.mockito.Mockito.verifyNoInteractions(gamificationQueryFacade);
    }
}
