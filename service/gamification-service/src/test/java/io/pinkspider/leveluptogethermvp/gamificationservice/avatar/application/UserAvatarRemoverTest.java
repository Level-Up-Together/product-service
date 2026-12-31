package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import java.lang.reflect.Method;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserAvatarRemover — 유저의 아바타 구성 지우기")
class UserAvatarRemoverTest {

    @Mock private UserAvatarRepository userAvatarRepository;

    @InjectMocks private UserAvatarRemover remover;

    @Test
    @DisplayName("입은 부위를 먼저 지우고 아바타 행을 지운다 — 행을 지웠으면 true")
    void removesSlotsThenAvatar() {
        when(userAvatarRepository.deleteSlotsByUserId("user-1")).thenReturn(3);
        when(userAvatarRepository.deleteByUserIdInBulk("user-1")).thenReturn(1);

        assertThat(remover.removeConfiguration("user-1")).isTrue();

        InOrder order = inOrder(userAvatarRepository);
        order.verify(userAvatarRepository).deleteSlotsByUserId("user-1");
        order.verify(userAvatarRepository).deleteByUserIdInBulk("user-1");
    }

    @Test
    @DisplayName("아바타를 만든 적이 없거나 이미 지웠으면 아무 일도 없다 — false")
    void nothingToRemove() {
        when(userAvatarRepository.deleteSlotsByUserId("user-1")).thenReturn(0);
        when(userAvatarRepository.deleteByUserIdInBulk("user-1")).thenReturn(0);

        assertThat(remover.removeConfiguration("user-1")).isFalse();
    }

    @Test
    @DisplayName("호출자와 분리된 트랜잭션에서 돈다 (REQUIRES_NEW, gamificationTransactionManager)")
    void runsInItsOwnTransaction() throws NoSuchMethodException {
        Method method = UserAvatarRemover.class.getMethod("removeConfiguration", String.class);
        Transactional declared = method.getAnnotation(Transactional.class);

        assertThat(declared.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(declared.transactionManager()).isEqualTo("gamificationTransactionManager");
    }
}
