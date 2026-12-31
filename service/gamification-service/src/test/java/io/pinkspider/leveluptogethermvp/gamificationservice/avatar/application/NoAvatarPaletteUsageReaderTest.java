package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("NoAvatarPaletteUsageReader — 유저의 아바타 표가 생기기 전의 구현")
class NoAvatarPaletteUsageReaderTest {

    @Test
    @DisplayName("어느 색도 쓰이지 않는다고 답한다 — 그래서 지금은 모든 색을 지울 수 있다")
    void alwaysEmpty() {
        AvatarPaletteUsageReader reader = new NoAvatarPaletteUsageReader();

        assertThat(reader.countUsersByPaletteId(List.of(1L, 2L, 3L))).isEmpty();
        assertThat(reader.countUsersByPaletteId(List.of())).isEmpty();
    }
}
