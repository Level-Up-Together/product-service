package io.pinkspider.leveluptogethermvp.missionservice.saga;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("MissionCompletionContext 단위 테스트")
class MissionCompletionContextTest {

    private static MissionCompletionContext context(Integer before, Integer after) {
        MissionCompletionContext context = new MissionCompletionContext(1L, "user-1", null);
        context.setUserLevelBefore(before);
        context.setUserLevelAfter(after);
        return context;
    }

    @Nested
    @DisplayName("isLeveledUp — 완료 응답의 leveled_up 판정")
    class LeveledUp {

        @Test
        @DisplayName("지급 뒤 레벨이 지급 전보다 높으면 레벨업이다")
        void afterHigher_true() {
            assertThat(context(1, 2).isLeveledUp()).isTrue();
        }

        @Test
        @DisplayName("한 번에 두 레벨 이상 올라도 레벨업이다")
        void multiLevel_true() {
            assertThat(context(1, 4).isLeveledUp()).isTrue();
        }

        @Test
        @DisplayName("레벨이 그대로면 레벨업이 아니다")
        void sameLevel_false() {
            assertThat(context(3, 3).isLeveledUp()).isFalse();
        }

        @Test
        @DisplayName("지급 뒤 레벨이 더 낮게 읽혀도 레벨업이 아니다")
        void afterLower_false() {
            assertThat(context(3, 2).isLeveledUp()).isFalse();
        }

        @Test
        @DisplayName("지급 전 레벨을 모르면 레벨업으로 보지 않는다")
        void beforeUnknown_false() {
            assertThat(context(null, 2).isLeveledUp()).isFalse();
        }

        @Test
        @DisplayName("지급 뒤 레벨을 모르면 레벨업으로 보지 않는다")
        void afterUnknown_false() {
            assertThat(context(1, null).isLeveledUp()).isFalse();
        }

        @Test
        @DisplayName("지급 Step 이 돌기 전(전후 레벨 없음)에는 레벨업이 아니다")
        void untouched_false() {
            assertThat(new MissionCompletionContext(1L, "user-1", null).isLeveledUp()).isFalse();
        }
    }
}
