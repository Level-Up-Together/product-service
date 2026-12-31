package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("유저 아바타 — 행 만들기·색 사용 수")
class UserAvatarSupportTest {

    @Mock private UserAvatarRepository userAvatarRepository;

    @Test
    @DisplayName("행 만들기 — 새로 넣었으면 true, 이미 있으면 false(예외 없음)")
    void createIfAbsent() {
        UserAvatarCreator creator = new UserAvatarCreator(userAvatarRepository);
        when(userAvatarRepository.insertIfAbsent("user-1", "FEMALE")).thenReturn(1, 0);

        assertThat(creator.createIfAbsent("user-1", AvatarGender.FEMALE)).isTrue();
        assertThat(creator.createIfAbsent("user-1", AvatarGender.FEMALE)).isFalse();
    }

    @Test
    @DisplayName("색 사용 수 — 그 색을 피부색으로 고른 유저 수. 아무도 안 고른 색은 결과에 없다")
    void usage() {
        UserAvatarPaletteUsageReader reader =
                new UserAvatarPaletteUsageReader(userAvatarRepository);
        when(userAvatarRepository.countUsersBySkinPaletteId(List.of(1L, 2L, 3L)))
                .thenReturn(List.of(new Object[] {1L, 12L}, new Object[] {3L, 1}));

        assertThat(reader.countUsersByPaletteId(List.of(1L, 2L, 3L)))
                .isEqualTo(Map.of(1L, 12L, 3L, 1L));
    }

    @Test
    @DisplayName("색 사용 수 — 물을 색이 없으면 DB 를 읽지 않는다")
    void usageOfNothing() {
        UserAvatarPaletteUsageReader reader =
                new UserAvatarPaletteUsageReader(userAvatarRepository);

        assertThat(reader.countUsersByPaletteId(List.of())).isEmpty();

        verifyNoInteractions(userAvatarRepository);
    }
}
