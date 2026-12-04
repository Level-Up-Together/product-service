package io.pinkspider.leveluptogethermvp.towerservice.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.event.ItemEquippedEvent;
import io.pinkspider.global.event.UserProfileChangedEvent;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresenceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TowerAvatarChangeListenerTest {

    private final TowerPresenceService presenceService = mock(TowerPresenceService.class);
    private final TowerAvatarChangeListener listener =
            new TowerAvatarChangeListener(presenceService);

    @Test
    @DisplayName("LUT-737 장착·해제 이벤트 → 탑 아바타 다시 채우기 · 실패해도 예외를 밖으로 내지 않는다")
    void onItemEquipped() {
        listener.onItemEquipped(new ItemEquippedEvent("u1", 5L, true));
        verify(presenceService).avatarChanged("u1");

        when(presenceService.avatarChanged("u2"))
                .thenThrow(new IllegalStateException("redis down"));
        assertThatCode(() -> listener.onItemEquipped(new ItemEquippedEvent("u2", 5L, false)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("LUT-904 프로필 변경(국기 설정 포함) → 탑 아바타 다시 채우기 · 실패해도 예외를 밖으로 내지 않는다")
    void onProfileChanged() {
        listener.onProfileChanged(new UserProfileChangedEvent("u1", "닉", null, 3, "KR"));
        verify(presenceService).avatarChanged("u1");

        when(presenceService.avatarChanged("u2"))
                .thenThrow(new IllegalStateException("redis down"));
        assertThatCode(
                        () ->
                                listener.onProfileChanged(
                                        new UserProfileChangedEvent("u2", "닉", null, 3, null)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("LUT-904 레벨업 재발행(트랜잭션 밖)도 받는다 — fallbackExecution (LUT-653)")
    void onProfileChanged_fallbackExecution() throws NoSuchMethodException {
        org.springframework.transaction.event.TransactionalEventListener ann =
                TowerAvatarChangeListener.class
                        .getMethod("onProfileChanged", UserProfileChangedEvent.class)
                        .getAnnotation(
                                org.springframework.transaction.event.TransactionalEventListener
                                        .class);
        org.assertj.core.api.Assertions.assertThat(ann.fallbackExecution()).isTrue();
    }
}
