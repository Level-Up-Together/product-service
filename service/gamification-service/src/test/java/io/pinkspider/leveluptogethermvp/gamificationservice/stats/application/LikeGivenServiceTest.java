package io.pinkspider.leveluptogethermvp.gamificationservice.stats.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.LikeTargetType;
import io.pinkspider.global.facade.dto.GivenLikeBackfillItem;
import io.pinkspider.global.facade.dto.GivenLikeProgressDto;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.event.AchievementCheckRequestedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.LikeGivenLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
@DisplayName("LikeGivenService — 좋아요 주기 (LUT-890)")
class LikeGivenServiceTest {

    private static final String USER = "liker-1";

    @Mock private LikeGivenLogRepository likeGivenLogRepository;
    @Mock private UserStatsRepository userStatsRepository;
    @Mock private UserStatsService userStatsService;
    @Mock private GivenLikeMilestoneReader milestoneReader;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private LikeGivenService service;

    @Nested
    @DisplayName("record — 좋아요를 켰을 때")
    class Record {

        @Test
        @DisplayName("처음 누른 대상이면 +1 하고 USER_STATS 업적 판정을 예약한다")
        void firstTime_countsAndRequestsAchievementCheck() {
            when(likeGivenLogRepository.insertIfAbsent(USER, "FEED", 10L)).thenReturn(1);
            when(userStatsRepository.incrementLikesGiven(USER)).thenReturn(1);
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.of(47L));
            when(milestoneReader.nextRequired(47L)).thenReturn(50);

            GivenLikeProgressDto result = service.record(USER, LikeTargetType.FEED, 10L);

            assertThat(result).isEqualTo(new GivenLikeProgressDto(true, 47, 50, 3, false));
            // 기록 → +1 → 판정 예약 → 진행도 순
            InOrder order = inOrder(likeGivenLogRepository, userStatsRepository, eventPublisher);
            order.verify(likeGivenLogRepository).insertIfAbsent(USER, "FEED", 10L);
            order.verify(userStatsRepository).incrementLikesGiven(USER);
            order.verify(eventPublisher)
                    .publishEvent(new AchievementCheckRequestedEvent(USER, List.of("USER_STATS")));
            order.verify(userStatsRepository).findTotalLikesGiven(USER);
            verify(userStatsService, never()).getOrCreateUserStats(anyString());
        }

        @Test
        @DisplayName("이미 누른 적 있는 대상(취소 뒤 다시 켬)이면 세지 않고 판정도 예약하지 않는다")
        void alreadyRecorded_notCounted() {
            when(likeGivenLogRepository.insertIfAbsent(USER, "FEED", 10L)).thenReturn(0);
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.of(47L));
            when(milestoneReader.nextRequired(47L)).thenReturn(50);

            GivenLikeProgressDto result = service.record(USER, LikeTargetType.FEED, 10L);

            assertThat(result).isEqualTo(new GivenLikeProgressDto(false, 47, 50, 3, false));
            verify(userStatsRepository, never()).incrementLikesGiven(anyString());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("achieved: 방금 +1 된 누적 수가 단계 값과 같아지면 true — 다음 단계는 그 위 단계")
        void achieved_whenCountedReachesStep() {
            when(likeGivenLogRepository.insertIfAbsent(USER, "FEED", 10L)).thenReturn(1);
            when(userStatsRepository.incrementLikesGiven(USER)).thenReturn(1);
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.of(10L));
            when(milestoneReader.isMilestone(10L)).thenReturn(true);
            when(milestoneReader.nextRequired(10L)).thenReturn(50);

            GivenLikeProgressDto result = service.record(USER, LikeTargetType.FEED, 10L);

            assertThat(result).isEqualTo(new GivenLikeProgressDto(true, 10, 50, 40, true));
        }

        @Test
        @DisplayName("achieved: 단계 사이에서 +1 됐으면 false")
        void achieved_falseBetweenSteps() {
            when(likeGivenLogRepository.insertIfAbsent(USER, "FEED", 10L)).thenReturn(1);
            when(userStatsRepository.incrementLikesGiven(USER)).thenReturn(1);
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.of(11L));
            when(milestoneReader.isMilestone(11L)).thenReturn(false);
            when(milestoneReader.nextRequired(11L)).thenReturn(50);

            GivenLikeProgressDto result = service.record(USER, LikeTargetType.FEED, 10L);

            assertThat(result).isEqualTo(new GivenLikeProgressDto(true, 11, 50, 39, false));
        }

        @Test
        @DisplayName("achieved: 마지막 단계를 달성한 요청은 true 이고 다음 단계·남은 수는 null")
        void achieved_lastStep() {
            when(likeGivenLogRepository.insertIfAbsent(USER, "COMMENT", 7L)).thenReturn(1);
            when(userStatsRepository.incrementLikesGiven(USER)).thenReturn(1);
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.of(100L));
            when(milestoneReader.isMilestone(100L)).thenReturn(true);
            when(milestoneReader.nextRequired(100L)).thenReturn(null);

            GivenLikeProgressDto result = service.record(USER, LikeTargetType.COMMENT, 7L);

            assertThat(result).isEqualTo(new GivenLikeProgressDto(true, 100, null, null, true));
        }

        @Test
        @DisplayName("achieved: 세지 않은 요청(재클릭)은 누적이 단계 값과 같아도 false — 단계 일치를 보지도 않는다")
        void achieved_falseWhenNotCounted() {
            when(likeGivenLogRepository.insertIfAbsent(USER, "FEED", 10L)).thenReturn(0);
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.of(10L));
            when(milestoneReader.nextRequired(10L)).thenReturn(50);

            GivenLikeProgressDto result = service.record(USER, LikeTargetType.FEED, 10L);

            assertThat(result).isEqualTo(new GivenLikeProgressDto(false, 10, 50, 40, false));
            verify(milestoneReader, never()).isMilestone(anyLong());
        }

        @Test
        @DisplayName("댓글은 종류 COMMENT 로 기록한다 — 게시물과 ID 가 같아도 따로 센다")
        void commentTarget() {
            when(likeGivenLogRepository.insertIfAbsent(USER, "COMMENT", 10L)).thenReturn(1);
            when(userStatsRepository.incrementLikesGiven(USER)).thenReturn(1);
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.of(2L));
            when(milestoneReader.nextRequired(2L)).thenReturn(null);

            GivenLikeProgressDto result = service.record(USER, LikeTargetType.COMMENT, 10L);

            assertThat(result).isEqualTo(new GivenLikeProgressDto(true, 2, null, null, false));
            verify(likeGivenLogRepository).insertIfAbsent(USER, "COMMENT", 10L);
        }

        @Test
        @DisplayName("통계 행이 아직 없는 유저면 만든 뒤 다시 +1 한다")
        void noStatsRow_createsThenIncrements() {
            when(likeGivenLogRepository.insertIfAbsent(USER, "FEED", 10L)).thenReturn(1);
            when(userStatsRepository.incrementLikesGiven(USER)).thenReturn(0, 1);
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.of(1L));
            when(milestoneReader.nextRequired(1L)).thenReturn(10);

            GivenLikeProgressDto result = service.record(USER, LikeTargetType.FEED, 10L);

            assertThat(result).isEqualTo(new GivenLikeProgressDto(true, 1, 10, 9, false));
            InOrder order = inOrder(userStatsRepository, userStatsService);
            order.verify(userStatsRepository).incrementLikesGiven(USER);
            order.verify(userStatsService).getOrCreateUserStats(USER);
            order.verify(userStatsRepository).incrementLikesGiven(USER);
        }

        @Test
        @DisplayName("행을 만들고도 +1 이 안 되면 실패로 끝낸다 (기록만 남고 수가 안 오르는 일을 막는다)")
        void stillNoRow_fails() {
            when(likeGivenLogRepository.insertIfAbsent(USER, "FEED", 10L)).thenReturn(1);
            when(userStatsRepository.incrementLikesGiven(USER)).thenReturn(0);

            assertThatThrownBy(() -> service.record(USER, LikeTargetType.FEED, 10L))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(USER);

            verify(userStatsRepository, times(2)).incrementLikesGiven(USER);
            verifyNoInteractions(eventPublisher);
        }
    }

    @Nested
    @DisplayName("getProgress — 세지 않고 조회만")
    class GetProgress {

        @Test
        @DisplayName("지금 누적 수와 다음 단계를 돌려주고 아무것도 쓰지 않는다")
        void readsOnly() {
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.of(50L));
            when(milestoneReader.nextRequired(50L)).thenReturn(100);

            assertThat(service.getProgress(USER))
                    .isEqualTo(new GivenLikeProgressDto(false, 50, 100, 50, false));

            verifyNoInteractions(likeGivenLogRepository, eventPublisher, userStatsService);
            verify(userStatsRepository, never()).incrementLikesGiven(anyString());
            // 취소·내 댓글 응답은 누적이 단계 값(50)이어도 achieved 가 아니다
            verify(milestoneReader, never()).isMilestone(anyLong());
        }

        @Test
        @DisplayName("통계 행이 없는 유저는 누적 0")
        void noStatsRow_zero() {
            when(userStatsRepository.findTotalLikesGiven(USER)).thenReturn(Optional.empty());
            when(milestoneReader.nextRequired(0L)).thenReturn(1);

            assertThat(service.getProgress(USER))
                    .isEqualTo(new GivenLikeProgressDto(false, 0, 1, 1, false));
        }
    }

    @Nested
    @DisplayName("백필")
    class Backfill {

        @Test
        @DisplayName("backfill 은 기록만 넣고 새로 넣은 수를 돌려준다 — 누적 수·업적 판정은 건드리지 않는다")
        void backfill_insertsOnly() {
            when(likeGivenLogRepository.insertIfAbsent("u1", "COMMENT", 1L)).thenReturn(1);
            when(likeGivenLogRepository.insertIfAbsent("u1", "COMMENT", 2L)).thenReturn(0);
            when(likeGivenLogRepository.insertIfAbsent("u2", "COMMENT", 1L)).thenReturn(1);

            int inserted =
                    service.backfill(
                            LikeTargetType.COMMENT,
                            List.of(
                                    new GivenLikeBackfillItem("u1", 1L),
                                    new GivenLikeBackfillItem("u1", 2L),
                                    new GivenLikeBackfillItem("u2", 1L)));

            assertThat(inserted).isEqualTo(2);
            verifyNoInteractions(
                    userStatsRepository, userStatsService, eventPublisher, milestoneReader);
        }

        @Test
        @DisplayName("syncTotals 는 통계 행을 먼저 확보하고 기록 수로 맞춘다 — 같은 유저는 한 번만, 판정 없음")
        void syncTotals() {
            when(userStatsRepository.syncLikesGivenToLog(Set.of("u1", "u2"))).thenReturn(2);

            int updated = service.syncTotals(List.of("u1", "u2", "u1"));

            assertThat(updated).isEqualTo(2);
            InOrder order = inOrder(userStatsService, userStatsRepository);
            order.verify(userStatsService).getOrCreateUserStats("u1");
            order.verify(userStatsService).getOrCreateUserStats("u2");
            order.verify(userStatsRepository).syncLikesGivenToLog(Set.of("u1", "u2"));
            verify(userStatsService, times(2)).getOrCreateUserStats(any());
            verifyNoInteractions(eventPublisher, likeGivenLogRepository);
        }

        @Test
        @DisplayName("syncTotals 에 유저가 없으면 아무것도 하지 않는다")
        void syncTotals_empty() {
            assertThat(service.syncTotals(List.of())).isZero();

            verify(userStatsRepository, never()).syncLikesGivenToLog(anyCollection());
            verifyNoInteractions(userStatsService);
        }
    }
}
