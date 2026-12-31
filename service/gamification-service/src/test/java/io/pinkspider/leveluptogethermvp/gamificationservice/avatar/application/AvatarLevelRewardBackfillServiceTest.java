package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarLevelRewardBackfillResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarLevelRewardBackfillService — 이미 그 레벨을 넘은 유저 채우기")
class AvatarLevelRewardBackfillServiceTest {

    private static final Pageable PAGE =
            PageRequest.of(0, AvatarLevelRewardBackfillService.PAGE_SIZE);

    @Mock private AvatarPartRepository partRepository;
    @Mock private UserExperienceRepository userExperienceRepository;
    @Mock private UserQueryFacade userQueryFacade;
    @Mock private AvatarLevelRewardTxService txService;

    @InjectMocks private AvatarLevelRewardBackfillService service;

    private static UserExperience user(String userId, int level) {
        UserExperience experience = UserExperience.builder().userId(userId).build();
        experience.setCurrentLevel(level);
        return experience;
    }

    @Test
    @DisplayName("판매 중인 레벨 획득 부위가 없으면 아무도 훑지 않는다")
    void noLevelRewards() {
        when(partRepository.findLowestLevelRewardLevel()).thenReturn(null);

        assertThat(service.backfill())
                .isEqualTo(new AvatarLevelRewardBackfillResponse(null, 0, 0, 0, 0));

        verifyNoInteractions(userExperienceRepository, userQueryFacade, txService);
    }

    @Test
    @DisplayName("가장 낮은 획득 레벨 이상인 유저를 유저 ID 순으로 끝까지 훑는다 — 탈퇴·정지 유저는 건너뛰고, 알림 없이 준다")
    void scansToTheEnd() {
        when(partRepository.findLowestLevelRewardLevel()).thenReturn(2);
        when(userExperienceRepository.findAtLeastLevelAfter(2, "", PAGE))
                .thenReturn(List.of(user("u1", 3), user("u2", 2), user("u3", 9)));
        when(userExperienceRepository.findAtLeastLevelAfter(2, "u3", PAGE))
                .thenReturn(List.of(user("u4", 5)));
        when(userExperienceRepository.findAtLeastLevelAfter(2, "u4", PAGE)).thenReturn(List.of());
        // u2 는 활성 유저가 아니다
        when(userQueryFacade.getActiveUserIds(List.of("u1", "u2", "u3")))
                .thenReturn(List.of("u1", "u3"));
        when(userQueryFacade.getActiveUserIds(List.of("u4"))).thenReturn(List.of("u4"));
        when(txService.grantMissing("u1", 3, false)).thenReturn(List.of(10L, 11L));
        when(txService.grantMissing("u3", 9, false)).thenReturn(List.of());
        when(txService.grantMissing("u4", 5, false)).thenReturn(List.of(12L));

        AvatarLevelRewardBackfillResponse result = service.backfill();

        assertThat(result).isEqualTo(new AvatarLevelRewardBackfillResponse(2, 4, 1, 2, 3));
        verify(txService, never()).grantMissing("u2", 2, false);
        // 알림을 켜는 호출은 없다
        verify(txService, never()).grantMissing(anyString(), anyInt(), eq(true));
    }

    @Test
    @DisplayName("다시 부르면 훑기만 하고 받은 유저·부위 수는 0 이다")
    void secondRun() {
        when(partRepository.findLowestLevelRewardLevel()).thenReturn(2);
        when(userExperienceRepository.findAtLeastLevelAfter(2, "", PAGE))
                .thenReturn(List.of(user("u1", 3)));
        when(userExperienceRepository.findAtLeastLevelAfter(2, "u1", PAGE)).thenReturn(List.of());
        when(userQueryFacade.getActiveUserIds(List.of("u1"))).thenReturn(List.of("u1"));
        when(txService.grantMissing("u1", 3, false)).thenReturn(List.of());

        assertThat(service.backfill())
                .isEqualTo(new AvatarLevelRewardBackfillResponse(2, 1, 0, 0, 0));
        verify(txService).grantMissing("u1", 3, false);
    }
}
