package io.pinkspider.leveluptogethermvp.gamificationservice.stats.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.AchievementRepository;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("GivenLikeMilestoneReader — 좋아요 주기 다음 단계 (LUT-890)")
class GivenLikeMilestoneReaderTest {

    @Mock private AchievementRepository achievementRepository;

    private final AtomicLong clock = new AtomicLong(1_000_000L);
    private GivenLikeMilestoneReader reader;

    @BeforeEach
    void setUp() {
        reader = new GivenLikeMilestoneReader(achievementRepository, 60, clock::get);
    }

    private void stubMilestones(List<Integer> requiredCounts) {
        when(achievementRepository.findActiveRequiredCounts(anyString(), anyCollection()))
                .thenReturn(requiredCounts);
    }

    @Test
    @DisplayName("단계 사이: 누적 수보다 큰 가장 작은 단계를 돌려준다")
    void betweenSteps() {
        stubMilestones(List.of(10, 50, 100));

        assertThat(reader.nextRequired(0)).isEqualTo(10);
        assertThat(reader.nextRequired(47)).isEqualTo(50);
        assertThat(reader.nextRequired(99)).isEqualTo(100);
    }

    @Test
    @DisplayName("단계에 딱 닿았으면 그 단계는 달성한 것 — 그다음 단계를 돌려준다")
    void exactlyOnStep() {
        stubMilestones(List.of(10, 50, 100));

        assertThat(reader.nextRequired(10)).isEqualTo(50);
        assertThat(reader.nextRequired(50)).isEqualTo(100);
    }

    @Test
    @DisplayName("모든 단계를 달성했으면 null")
    void allAchieved() {
        stubMilestones(List.of(10, 50, 100));

        assertThat(reader.nextRequired(100)).isNull();
        assertThat(reader.nextRequired(3_000)).isNull();
    }

    @Test
    @DisplayName("활성 업적이 하나도 없으면 null")
    void noAchievements() {
        stubMilestones(List.of());

        assertThat(reader.nextRequired(0)).isNull();
        assertThat(reader.nextRequired(47)).isNull();
    }

    @Test
    @DisplayName("isMilestone: 누적 수가 단계 값과 정확히 같을 때만 true (마지막 단계 포함)")
    void isMilestone() {
        stubMilestones(List.of(10, 50, 100));

        assertThat(reader.isMilestone(10)).isTrue();
        assertThat(reader.isMilestone(50)).isTrue();
        assertThat(reader.isMilestone(100)).isTrue();
        assertThat(reader.isMilestone(0)).isFalse();
        assertThat(reader.isMilestone(9)).isFalse();
        assertThat(reader.isMilestone(11)).isFalse();
        assertThat(reader.isMilestone(101)).isFalse();
    }

    @Test
    @DisplayName("isMilestone: 활성 업적이 하나도 없으면 늘 false")
    void isMilestone_noAchievements() {
        stubMilestones(List.of());

        assertThat(reader.isMilestone(0)).isFalse();
        assertThat(reader.isMilestone(10)).isFalse();
    }

    @Test
    @DisplayName("isMilestone 과 nextRequired 는 같은 메모(같은 단계 목록)를 쓴다 — DB 는 한 번만 읽는다")
    void isMilestoneSharesMemo() {
        stubMilestones(List.of(10, 50));

        assertThat(reader.isMilestone(10)).isTrue();
        assertThat(reader.nextRequired(10)).isEqualTo(50);

        verify(achievementRepository, times(1))
                .findActiveRequiredCounts(anyString(), anyCollection());
    }

    @Test
    @DisplayName("활성 업적 중 데이터 소스 USER_STATS · 필드 givenLikeCount/totalLikesGiven 인 것만 읽는다")
    void queriesGivenLikeAchievementsOnly() {
        stubMilestones(List.of(10));

        reader.nextRequired(0);

        // 비활성 업적·다른 필드(받은 좋아요 등)는 저장소 쿼리가 거른다 — 실제 실행은 app LikeGivenFlowIntegrationTest
        verify(achievementRepository)
                .findActiveRequiredCounts(
                        "USER_STATS", Set.of("givenLikeCount", "totalLikesGiven"));
    }

    @Test
    @DisplayName("메모 시간 안에서는 DB 를 다시 읽지 않고, 지나면 다시 읽어 어드민 변경을 따라간다")
    void memo() {
        when(achievementRepository.findActiveRequiredCounts(anyString(), anyCollection()))
                .thenReturn(List.of(10, 50))
                .thenReturn(List.of(10, 30, 50)); // 어드민이 30 단계를 더했다

        assertThat(reader.nextRequired(20)).isEqualTo(50);
        clock.addAndGet(59_999);
        assertThat(reader.nextRequired(20)).isEqualTo(50);
        verify(achievementRepository, times(1))
                .findActiveRequiredCounts(anyString(), anyCollection());

        clock.addAndGet(1);
        assertThat(reader.nextRequired(20)).isEqualTo(30);
        verify(achievementRepository, times(2))
                .findActiveRequiredCounts(anyString(), anyCollection());
    }

    @Test
    @DisplayName("조회 실패는 삼키지 않고 그대로 던진다 (호출 트랜잭션이 정상인 척하지 않게)")
    void failurePropagates() {
        when(achievementRepository.findActiveRequiredCounts(anyString(), anyCollection()))
                .thenThrow(new IllegalStateException("gamification_db down"));

        assertThatThrownBy(() -> reader.nextRequired(5))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("gamification_db down");
    }
}
