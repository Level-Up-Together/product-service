package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarLevelRewardService — 레벨업 때 지급·읽을 때 채우기")
class AvatarLevelRewardServiceTest {

    private static final String USER = "user-1";

    @Mock private AvatarLevelRewardTxService txService;
    @Mock private AvatarPartRepository partRepository;
    @Mock private UserExperienceService userExperienceService;

    @InjectMocks private AvatarLevelRewardService service;

    @Test
    @DisplayName("레벨업 — 새 레벨로 지급 규칙을 돌리고 알림을 켠다")
    void grantOnLevelUp() {
        when(txService.grantMissing(USER, 5, true)).thenReturn(List.of(10L, 12L));

        assertThat(service.grantOnLevelUp(USER, 5)).containsExactly(10L, 12L);

        verifyNoInteractions(partRepository, userExperienceService);
    }

    @Test
    @DisplayName("레벨업 — 받을 것이 없으면 빈 목록")
    void grantOnLevelUpNothing() {
        when(txService.grantMissing(USER, 2, true)).thenReturn(List.of());

        assertThat(service.grantOnLevelUp(USER, 2)).isEmpty();
    }

    @Test
    @DisplayName("읽을 때 채우기 — 비로그인이면 아무것도 하지 않는다")
    void fillOnReadAnonymous() {
        service.fillOnRead(null);

        verifyNoInteractions(txService, partRepository, userExperienceService);
    }

    @Test
    @DisplayName("읽을 때 채우기 — 빠진 것이 없으면 조회 한 번으로 끝난다(레벨도 읽지 않고 쓰지도 않는다)")
    void fillOnReadNothingMissing() {
        when(partRepository.countMissingLevelRewardsAtCurrentLevel(USER)).thenReturn(0L);

        service.fillOnRead(USER);

        verify(partRepository).countMissingLevelRewardsAtCurrentLevel(USER);
        verifyNoInteractions(txService, userExperienceService);
    }

    @Test
    @DisplayName("읽을 때 채우기 — 빠진 것이 있으면 지금 레벨로 지급 규칙을 돌린다. 알림은 끈다")
    void fillOnReadGrants() {
        when(partRepository.countMissingLevelRewardsAtCurrentLevel(USER)).thenReturn(2L);
        when(userExperienceService.getUserLevel(USER)).thenReturn(7);
        when(txService.grantMissing(USER, 7, false)).thenReturn(List.of(10L, 11L));

        service.fillOnRead(USER);

        verify(txService).grantMissing(USER, 7, false);
        verify(txService, never()).grantMissing(USER, 7, true);
    }

    @Test
    @DisplayName("읽을 때 채우기 — 빠진 것을 세다 실패해도 예외를 밖으로 내지 않는다(조회는 응답해야 한다)")
    void fillOnReadCountFailure() {
        when(partRepository.countMissingLevelRewardsAtCurrentLevel(USER))
                .thenThrow(new DataAccessResourceFailureException("db down"));

        assertThatCode(() -> service.fillOnRead(USER)).doesNotThrowAnyException();

        verify(txService, never()).grantMissing(anyString(), anyInt(), anyBoolean());
    }

    @Test
    @DisplayName("읽을 때 채우기 — 지급이 실패해도 예외를 밖으로 내지 않는다")
    void fillOnReadGrantFailure() {
        when(partRepository.countMissingLevelRewardsAtCurrentLevel(USER)).thenReturn(1L);
        when(userExperienceService.getUserLevel(USER)).thenReturn(3);
        when(txService.grantMissing(USER, 3, false))
                .thenThrow(new DataAccessResourceFailureException("db down"));

        assertThatCode(() -> service.fillOnRead(USER)).doesNotThrowAnyException();
    }
}
