package io.pinkspider.leveluptogethermvp.gamificationservice.stats.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.strategy.UserStatsCheckStrategy;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.AchievementRepository;
import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * LUT-890: "좋아요 주기" 업적의 단계(달성 기준) — 좋아요 응답의 "다음 목표까지 n개"에 쓴다.
 *
 * <p>단계는 하드코딩하지 않고 <b>활성 업적</b> 중 데이터 소스 {@code USER_STATS}·데이터 필드 {@code givenLikeCount}(또는 표준 이름
 * {@code totalLikesGiven})인 것의 {@code required_count} 에서 읽는다 — 어드민에서 단계를 더하거나 끄면 따라간다.
 *
 * <p>좋아요마다 불리므로 숫자 목록을 인스턴스 로컬로 {@code achievement.given-like.milestone-cache-seconds}(기본 60초) 메모한다
 * — 어드민 변경은 그 안에 반영된다. Redis 업적 캐시({@code achievements})를 쓰지 않는 이유: 엔티티를 무기한 캐시하고 evict 에 전적으로 의존한다
 * (LUT-534). 여기서는 숫자만 짧게 든다.
 *
 * <p>조회 실패는 삼키지 않는다 — 호출자의 트랜잭션 안에서 저장소 예외를 잡아 정상 응답을 만들면 그 트랜잭션은 이미 rollback-only 라 커밋에서 다시 터진다.
 */
@Component
public class GivenLikeMilestoneReader {

    static final Set<String> DATA_FIELDS =
            Set.of(
                    UserStatsCheckStrategy.FIELD_GIVEN_LIKE_COUNT,
                    UserStatsCheckStrategy.FIELD_TOTAL_LIKES_GIVEN);

    private final AchievementRepository achievementRepository;
    private final long memoMillis;
    private final LongSupplier clock;

    private volatile List<Integer> memo;
    private volatile long memoAt;

    @Autowired
    public GivenLikeMilestoneReader(
            AchievementRepository achievementRepository,
            @Value("${achievement.given-like.milestone-cache-seconds:60}") long cacheSeconds) {
        this(achievementRepository, cacheSeconds, System::currentTimeMillis);
    }

    GivenLikeMilestoneReader(
            AchievementRepository achievementRepository, long cacheSeconds, LongSupplier clock) {
        this.achievementRepository = achievementRepository;
        this.memoMillis = cacheSeconds * 1000L;
        this.clock = clock;
    }

    /**
     * 누적 수보다 큰 가장 작은 단계.
     *
     * @return 다음 단계. 모든 단계를 달성했거나 활성 업적이 하나도 없으면 null
     */
    @Nullable
    public Integer nextRequired(long total) {
        // required_count 는 NOT NULL 컬럼이라 null 원소가 없다
        for (Integer required : milestones()) {
            if (required > total) {
                return required;
            }
        }
        return null;
    }

    /**
     * 누적 수가 단계 값 중 하나와 정확히 같은가 — 방금 +1 된 좋아요로 한 단계를 달성했는지({@code given_like.achieved}) 볼 때 쓴다. 실제
     * 업적 판정·칭호 지급 결과가 아니라 단계 값과의 일치만 본다(판정은 커밋 뒤 비동기라 늦거나 실패할 수 있다).
     */
    public boolean isMilestone(long total) {
        for (Integer required : milestones()) {
            if (required == total) {
                return true;
            }
        }
        return false;
    }

    /** 활성 "좋아요 주기" 업적의 달성 기준, 작은 것부터 */
    private List<Integer> milestones() {
        long now = clock.getAsLong();
        List<Integer> snapshot = memo;
        if (snapshot != null && now - memoAt < memoMillis) {
            return snapshot;
        }
        snapshot =
                List.copyOf(
                        achievementRepository.findActiveRequiredCounts(
                                UserStatsCheckStrategy.DATA_SOURCE, DATA_FIELDS));
        memo = snapshot;
        memoAt = now;
        return snapshot;
    }
}
