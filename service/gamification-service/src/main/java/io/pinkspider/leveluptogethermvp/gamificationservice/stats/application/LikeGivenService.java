package io.pinkspider.leveluptogethermvp.gamificationservice.stats.application;

import io.pinkspider.global.enums.LikeTargetType;
import io.pinkspider.global.facade.dto.GivenLikeBackfillItem;
import io.pinkspider.global.facade.dto.GivenLikeProgressDto;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.event.AchievementCheckRequestedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.strategy.UserStatsCheckStrategy;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.LikeGivenLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-890: 업적 "좋아요 주기" — 좋아요를 누른 서로 다른 게시물 수 + 서로 다른 댓글 수({@code user_stats.total_likes_given}).
 *
 * <p><b>세는 규칙</b>: (유저, 종류, 대상 ID) 기록({@code like_given_log})이 처음 생길 때만 +1. 같은 대상의 취소·재클릭은 다시 세지
 * 않고, 취소해도 기록을 지우거나 수를 줄이지 않는다. 대상이 지워져도 그대로다. 내 게시물·내 댓글은 호출하는 쪽(feed)이 거른다 — 여기서는 대상의 주인을 모른다.
 *
 * <p><b>동시성</b>: 기록은 {@code ON CONFLICT DO NOTHING} 의 반환 행 수(1/0)로 "새로 들어갔는가"를 판정하고(같은 대상 동시 요청은
 * 한쪽만 1), 누적 수는 원자적 UPDATE 로 올린다(같은 유저의 서로 다른 대상 동시 요청도 잃지 않는다). 기록과 +1 은 한 트랜잭션이다.
 *
 * <p><b>진행도</b>: 다음 단계({@code nextRequired})와 이번 요청의 단계 달성 여부({@code achieved})는 같은 단계 목록(활성 업적의 달성
 * 기준, {@link GivenLikeMilestoneReader})으로 정한다. {@code achieved} 는 방금 +1 된 누적 수가 단계 값과 정확히 같을 때만
 * true — 백필 뒤 첫 좋아요로 이미 지나간 단계의 칭호가 한꺼번에 지급될 때는 false 다(그때는 남은 개수 안내 그대로).
 *
 * <p><b>업적 판정</b>: +1 됐을 때만 {@link AchievementCheckRequestedEvent}(USER_STATS)를 낸다 — 커밋 뒤 비동기로 판정하고
 * 달성하면 보상 칭호가 지급된다(출석·경험치와 같은 경로). feed 트랜잭션 안에서 불려도 이 gamification 트랜잭션의 커밋 뒤에 돈다(다른 트랜잭션 매니저의
 * 트랜잭션을 시작하면 Spring 이 feed 쪽 동기화를 잠시 내려놓는다) — 판정이 읽는 수는 이미 커밋된 값이다. 백필은 이벤트를 내지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LikeGivenService {

    private final LikeGivenLogRepository likeGivenLogRepository;
    private final UserStatsRepository userStatsRepository;
    private final UserStatsService userStatsService;
    private final GivenLikeMilestoneReader milestoneReader;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 좋아요를 켠 것을 반영한다. 처음 누른 대상이면 +1 하고 업적 판정을 예약한다.
     *
     * @return 반영 뒤 진행도 — 이번에 셌으면 {@code counted=true}
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public GivenLikeProgressDto record(String userId, LikeTargetType targetType, Long targetId) {
        boolean counted =
                likeGivenLogRepository.insertIfAbsent(userId, targetType.name(), targetId) > 0;
        if (counted) {
            increment(userId);
            eventPublisher.publishEvent(
                    new AchievementCheckRequestedEvent(
                            userId, List.of(UserStatsCheckStrategy.DATA_SOURCE)));
            log.debug(
                    "좋아요 주기 +1: userId={}, targetType={}, targetId={}",
                    userId,
                    targetType,
                    targetId);
        }
        return progress(userId, counted);
    }

    /** 세지 않고 지금 진행도만 — 좋아요 취소, 내 댓글에 누른 좋아요 응답용 */
    @Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
    public GivenLikeProgressDto getProgress(String userId) {
        return progress(userId, false);
    }

    /**
     * 백필: 지금 켜져 있는 좋아요 묶음을 기록으로 남긴다. 누적 수는 바꾸지 않고(끝에 {@link #syncTotals}) 업적 판정도 하지 않는다.
     *
     * @return 새로 넣은 기록 수
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public int backfill(LikeTargetType targetType, List<GivenLikeBackfillItem> likes) {
        int inserted = 0;
        for (GivenLikeBackfillItem like : likes) {
            inserted +=
                    likeGivenLogRepository.insertIfAbsent(
                            like.userId(), targetType.name(), like.targetId());
        }
        return inserted;
    }

    /**
     * 백필: 주어진 유저들의 누적 수를 기록 수로 맞춘다(통계 행이 없으면 만든다). 업적 판정·알림 없음.
     *
     * @return 누적 수가 바뀐 유저 수
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public int syncTotals(Collection<String> userIds) {
        Set<String> distinct = new LinkedHashSet<>(userIds);
        if (distinct.isEmpty()) {
            return 0;
        }
        // 행이 없는 유저는 UPDATE 가 닿지 않는다 — 기존 "없으면 생성"(UserStatsCreator, REQUIRES_NEW)으로 먼저 만든다
        distinct.forEach(userStatsService::getOrCreateUserStats);
        return userStatsRepository.syncLikesGivenToLog(distinct);
    }

    private void increment(String userId) {
        if (userStatsRepository.incrementLikesGiven(userId) > 0) {
            return;
        }
        // user_stats 행이 아직 없는 유저(통계가 생기기 전의 첫 좋아요) — 만든 뒤 다시 올린다
        userStatsService.getOrCreateUserStats(userId);
        if (userStatsRepository.incrementLikesGiven(userId) == 0) {
            throw new IllegalStateException(
                    "user_stats 행을 만들었는데 준 좋아요 수를 올리지 못했다: userId=" + userId);
        }
    }

    private GivenLikeProgressDto progress(String userId, boolean counted) {
        long total = userStatsRepository.findTotalLikesGiven(userId).orElse(0L);
        // 달성(achieved)은 방금 +1 된 수가 단계 값과 같아졌을 때만 — 세지 않은 요청은 누적이 단계 값이어도 달성한 요청이 아니다
        boolean reachedStep = counted && milestoneReader.isMilestone(total);
        return GivenLikeProgressDto.of(
                counted, total, milestoneReader.nextRequired(total), reachedStep);
    }
}
