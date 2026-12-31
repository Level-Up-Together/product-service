package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.NotificationPreference;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationPreferenceRepository;
import java.lang.reflect.Method;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 알림 설정 행(기본값)을 별도 트랜잭션(REQUIRES_NEW)에서 만드는 전용 빈. */
@ExtendWith(MockitoExtension.class)
class NotificationPreferenceCreatorTest {

    @Mock private NotificationPreferenceRepository preferenceRepository;

    @InjectMocks private NotificationPreferenceCreator creator;

    @Test
    @DisplayName("기본 설정 행을 바로 flush 하며 만든다 — 유니크 제약 위반이 이 호출 안에서 드러나게")
    void createsDefaultRow() {
        creator.create("user-1");

        ArgumentCaptor<NotificationPreference> captor =
                ArgumentCaptor.forClass(NotificationPreference.class);
        verify(preferenceRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo("user-1");
        assertThat(captor.getValue().getPushEnabled()).isTrue();
    }

    @Test
    @DisplayName("다른 요청이 먼저 만들었으면 예외를 삼키지 않고 호출자에게 던진다")
    void duplicateIsNotSwallowed() {
        when(preferenceRepository.saveAndFlush(any(NotificationPreference.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> creator.create("user-1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("호출자와 분리된 트랜잭션에서 돈다 (REQUIRES_NEW, notificationTransactionManager)")
    void runsInSeparateTransaction() throws NoSuchMethodException {
        Method method = NotificationPreferenceCreator.class.getMethod("create", String.class);
        Transactional declared = method.getAnnotation(Transactional.class);

        assertThat(declared.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(declared.transactionManager()).isEqualTo("notificationTransactionManager");
    }
}
