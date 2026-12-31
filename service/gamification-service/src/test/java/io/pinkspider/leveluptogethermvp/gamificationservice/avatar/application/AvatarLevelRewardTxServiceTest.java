package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.avatar.event.AvatarLevelRewardGrantedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarLevelRewardTxService — 아바타 레벨 보상 지급 규칙")
class AvatarLevelRewardTxServiceTest {

    private static final String USER = "user-1";

    @Mock private AvatarPartRepository partRepository;
    @Mock private UserAvatarPartRepository userAvatarPartRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private AvatarLevelRewardTxService service;

    /** 판매 중인 레벨 획득 부위 — 이름은 "부위{id}"·"Part {id}" … */
    private static AvatarPart levelPart(long id, AvatarSlot slot, int acquireLevel, int sortOrder) {
        AvatarPart part =
                AvatarTestParts.part(
                        id, slot, AvatarAcquireType.LEVEL, AvatarSaleStatus.ON_SALE, sortOrder);
        part.changeAcquire(AvatarAcquireType.LEVEL, null, null, acquireLevel);
        return part;
    }

    private void missing(int level, AvatarPart... parts) {
        when(partRepository.findMissingLevelRewards(USER, level)).thenReturn(List.of(parts));
    }

    private void inserted(long partId, int rows) {
        when(userAvatarPartRepository.insertIfAbsent(
                        eq(USER), eq(partId), eq("LEVEL"), any(LocalDateTime.class)))
                .thenReturn(rows);
    }

    private AvatarLevelRewardGrantedEvent publishedEvent() {
        ArgumentCaptor<AvatarLevelRewardGrantedEvent> captor =
                ArgumentCaptor.forClass(AvatarLevelRewardGrantedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("빠진 보상이 없으면 아무것도 넣지 않고 알림도 내지 않는다")
    void nothingMissing() {
        missing(5);

        assertThat(service.grantMissing(USER, 5, true)).isEmpty();

        verify(userAvatarPartRepository, never())
                .insertIfAbsent(anyString(), anyLong(), anyString(), any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("한 번에 여러 레벨이 올라도 그 레벨 이하의 빠진 부위를 모두 준다 — 알림은 한 건, 대표는 획득 레벨이 가장 높은 부위")
    void grantsEveryMissingPartUpToTheLevel() {
        AvatarPart level2 = levelPart(10L, AvatarSlot.HAT, 2, 0);
        AvatarPart level3 = levelPart(11L, AvatarSlot.TOP, 3, 0);
        AvatarPart level5 = levelPart(12L, AvatarSlot.SHOES, 5, 0);
        missing(5, level2, level3, level5);
        inserted(10L, 1);
        inserted(11L, 1);
        inserted(12L, 1);

        List<Long> granted = service.grantMissing(USER, 5, true);

        // 저장소가 준 순서(획득 레벨 → ID)대로 돌려준다
        assertThat(granted).containsExactly(10L, 11L, 12L);
        // 세 부위가 같은 시각으로 들어간다
        ArgumentCaptor<LocalDateTime> at = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(userAvatarPartRepository)
                .insertIfAbsent(eq(USER), eq(10L), eq("LEVEL"), at.capture());
        verify(userAvatarPartRepository).insertIfAbsent(USER, 11L, "LEVEL", at.getValue());
        verify(userAvatarPartRepository).insertIfAbsent(USER, 12L, "LEVEL", at.getValue());
        AvatarLevelRewardGrantedEvent event = publishedEvent();
        assertThat(event.userId()).isEqualTo(USER);
        assertThat(event.reachedLevel()).isEqualTo(5);
        assertThat(event.partId()).isEqualTo(12L);
        assertThat(event.itemName()).isEqualTo("부위12");
        assertThat(event.itemNameEn()).isEqualTo("Part 12");
        assertThat(event.itemNameAr()).isEqualTo("جزء 12");
        assertThat(event.itemNameJa()).isEqualTo("パーツ12");
        assertThat(event.itemNameZh()).isEqualTo("部件12");
        assertThat(event.otherCount()).isEqualTo(2);
        assertThat(event.occurredAt()).isNotNull();
    }

    @Test
    @DisplayName("부위 하나만 받으면 나머지 개수는 0 이다")
    void singlePart() {
        missing(2, levelPart(10L, AvatarSlot.HAT, 2, 0));
        inserted(10L, 1);

        assertThat(service.grantMissing(USER, 2, true)).containsExactly(10L);

        AvatarLevelRewardGrantedEvent event = publishedEvent();
        assertThat(event.partId()).isEqualTo(10L);
        assertThat(event.otherCount()).isZero();
    }

    @Test
    @DisplayName("그사이 이미 갖게 된 부위(넣은 행 0)는 받은 것으로 세지 않는다 — 실제로 새로 들어간 부위만 돌려주고 알린다")
    void conflictIsNotCounted() {
        AvatarPart already = levelPart(12L, AvatarSlot.SHOES, 5, 0);
        AvatarPart fresh = levelPart(10L, AvatarSlot.HAT, 2, 0);
        missing(5, fresh, already);
        inserted(10L, 1);
        inserted(12L, 0);

        assertThat(service.grantMissing(USER, 5, true)).containsExactly(10L);

        AvatarLevelRewardGrantedEvent event = publishedEvent();
        assertThat(event.partId()).isEqualTo(10L);
        assertThat(event.otherCount()).isZero();
    }

    @Test
    @DisplayName("겹친 지급에서 모두 진 쪽은 받은 것이 없다 — 알림을 내지 않는다")
    void everythingConflicted() {
        missing(5, levelPart(10L, AvatarSlot.HAT, 2, 0), levelPart(11L, AvatarSlot.TOP, 3, 0));
        inserted(10L, 0);
        inserted(11L, 0);

        assertThat(service.grantMissing(USER, 5, true)).isEmpty();

        verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("알림을 끄면(읽을 때 채우기·이미 넘은 유저 채우기) 부위만 주고 이벤트를 내지 않는다")
    void withoutNotification() {
        missing(3, levelPart(10L, AvatarSlot.HAT, 2, 0), levelPart(11L, AvatarSlot.TOP, 3, 0));
        inserted(10L, 1);
        inserted(11L, 1);

        assertThat(service.grantMissing(USER, 3, false)).containsExactly(10L, 11L);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("획득 레벨이 같으면 상점에 보이는 순서(부위 → 정렬 순서 → ID)로 앞선 것이 대표다")
    void representativeTieBreak() {
        AvatarPart shoes = levelPart(10L, AvatarSlot.SHOES, 5, 0);
        AvatarPart topLater = levelPart(11L, AvatarSlot.TOP, 5, 2);
        AvatarPart topFirst = levelPart(12L, AvatarSlot.TOP, 5, 1);
        AvatarPart lower = levelPart(13L, AvatarSlot.BODY, 4, 0);
        missing(5, lower, shoes, topLater, topFirst);
        inserted(10L, 1);
        inserted(11L, 1);
        inserted(12L, 1);
        inserted(13L, 1);

        service.grantMissing(USER, 5, true);

        AvatarLevelRewardGrantedEvent event = publishedEvent();
        assertThat(event.partId()).isEqualTo(12L);
        assertThat(event.otherCount()).isEqualTo(3);
    }
}
