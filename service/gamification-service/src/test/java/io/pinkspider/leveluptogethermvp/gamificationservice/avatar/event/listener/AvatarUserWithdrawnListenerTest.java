package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.event.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.event.UserWithdrawnEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarRemover;
import java.lang.reflect.Method;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarUserWithdrawnListener — 회원 탈퇴 때 아바타 구성 지우기")
class AvatarUserWithdrawnListenerTest {

    @Mock private UserAvatarRemover userAvatarRemover;

    @InjectMocks private AvatarUserWithdrawnListener listener;

    @Test
    @DisplayName("탈퇴 이벤트를 받으면 그 유저의 아바타 구성을 지운다")
    void removesConfiguration() {
        when(userAvatarRemover.removeConfiguration("user-1")).thenReturn(true);

        listener.onUserWithdrawn(new UserWithdrawnEvent("user-1"));

        verify(userAvatarRemover).removeConfiguration("user-1");
    }

    @Test
    @DisplayName("아바타가 없던 유저의 탈퇴도 그대로 지나간다")
    void nothingToRemove() {
        when(userAvatarRemover.removeConfiguration("user-1")).thenReturn(false);

        assertThatCode(() -> listener.onUserWithdrawn(new UserWithdrawnEvent("user-1")))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("지우다 실패해도 예외를 밖으로 내지 않는다 — 탈퇴를 깨지 않는다")
    void failureIsSwallowed() {
        when(userAvatarRemover.removeConfiguration("user-1"))
                .thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> listener.onUserWithdrawn(new UserWithdrawnEvent("user-1")))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("커밋 뒤에 돌고, 트랜잭션 밖에서 발행된 이벤트도 받는다(fallbackExecution)")
    void listenerDeclaration() throws NoSuchMethodException {
        Method method =
                AvatarUserWithdrawnListener.class.getMethod(
                        "onUserWithdrawn", UserWithdrawnEvent.class);
        TransactionalEventListener declared =
                method.getAnnotation(TransactionalEventListener.class);

        assertThat(declared.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
        assertThat(declared.fallbackExecution()).isTrue();
    }
}
