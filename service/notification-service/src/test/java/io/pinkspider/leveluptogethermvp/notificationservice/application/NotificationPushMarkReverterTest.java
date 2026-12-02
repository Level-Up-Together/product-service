package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static org.mockito.Mockito.verify;

import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationPushMarkReverter 테스트 (LUT-891)")
class NotificationPushMarkReverterTest {

    @Mock private NotificationRepository notificationRepository;

    @InjectMocks private NotificationPushMarkReverter reverter;

    @Test
    @DisplayName("알림의 is_pushed/pushed_at 을 되돌린다")
    void revert() {
        reverter.revert(7L);

        verify(notificationRepository).revertPushMark(7L);
    }
}
