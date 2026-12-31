package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.event.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.event.UserLevelUpEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarLevelRewardService;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarLevelRewardListener — 레벨업 때 아바타 레벨 보상")
class AvatarLevelRewardListenerTest {

    @Mock private AvatarLevelRewardService levelRewardService;

    @InjectMocks private AvatarLevelRewardListener listener;

    @Test
    @DisplayName("레벨업 이벤트를 받으면 새 레벨로 보상을 준다 — 한 번에 여러 레벨이 올라도 새 레벨 하나로")
    void grantsForTheNewLevel() {
        when(levelRewardService.grantOnLevelUp("user-1", 5)).thenReturn(List.of(10L));

        listener.onLevelUp(new UserLevelUpEvent("user-1", 2, 5, 1_000L));

        verify(levelRewardService).grantOnLevelUp("user-1", 5);
    }

    @Test
    @DisplayName("지급이 실패해도 예외를 밖으로 내지 않는다 — 레벨업을 깨지 않는다")
    void failureIsSwallowed() {
        when(levelRewardService.grantOnLevelUp("user-1", 5))
                .thenThrow(new IllegalStateException("boom"));

        assertThatCode(() -> listener.onLevelUp(new UserLevelUpEvent("user-1", 5, 2_000L)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("커밋 뒤에 돌고, 트랜잭션 밖에서 발행된 이벤트도 받는다(fallbackExecution)")
    void listenerDeclaration() throws NoSuchMethodException {
        Method method =
                AvatarLevelRewardListener.class.getMethod("onLevelUp", UserLevelUpEvent.class);
        TransactionalEventListener declared =
                method.getAnnotation(TransactionalEventListener.class);

        assertThat(declared.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
        assertThat(declared.fallbackExecution()).isTrue();
    }
}
