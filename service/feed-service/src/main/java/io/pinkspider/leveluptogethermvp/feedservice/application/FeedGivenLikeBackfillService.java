package io.pinkspider.leveluptogethermvp.feedservice.application;

import io.pinkspider.global.enums.LikeTargetType;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.GivenLikeBackfillItem;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin.FeedGivenLikeBackfillResponse;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentLikeRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedLikeRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.GivenLikeRow;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * LUT-890: 업적 "좋아요 주기" 백필 — 배포 전에 눌러 둔 좋아요로 기록과 누적 수를 채운다. <b>운영자가 배포 뒤 한 번 실행한다</b>(서버 기동 때 자동 실행
 * 없음, {@code POST /api/internal/feeds/given-likes/backfill}).
 *
 * <p>지금 켜져 있는 피드 좋아요·댓글 좋아요 중 남의 것에 누른 것만 좋아요 ID 순으로 {@value #PAGE_SIZE}건씩 읽어 게이미피케이션에 넘긴다 → 기록이
 * 없으면 넣는다 → 끝에 등장한 유저들의 누적 수를 기록 수로 맞춘다. <b>업적 판정·알림은 하지 않는다</b> — 그 유저가 다음에 새 대상에 좋아요를 누를 때 판정이
 * 돌아, 이미 넘은 단계의 칭호가 그때 한꺼번에 지급된다(배포 직후 칭호 알림이 몰리지 않게).
 *
 * <p>여러 번 돌려도 결과가 같다(다시 돌리면 {@code inserted}·{@code users_updated} 가 0). 트랜잭션을 통째로 묶지 않는다 — 읽기는
 * 호출마다, 쓰기는 묶음마다 따로 커밋되므로 도중에 실패하면 다시 돌리면 된다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedGivenLikeBackfillService {

    static final int PAGE_SIZE = 500;

    private final FeedLikeRepository feedLikeRepository;
    private final FeedCommentLikeRepository feedCommentLikeRepository;
    private final GamificationQueryFacade gamificationQueryFacade;

    public FeedGivenLikeBackfillResponse backfill() {
        Set<String> likers = new LinkedHashSet<>();
        Tally feed =
                backfillType(LikeTargetType.FEED, feedLikeRepository::findGivenLikesAfter, likers);
        Tally comment =
                backfillType(
                        LikeTargetType.COMMENT,
                        feedCommentLikeRepository::findGivenLikesAfter,
                        likers);
        long usersUpdated = syncTotals(likers);

        FeedGivenLikeBackfillResponse result =
                new FeedGivenLikeBackfillResponse(
                        feed.read(),
                        comment.read(),
                        feed.inserted() + comment.inserted(),
                        usersUpdated);
        log.info(
                "좋아요 주기 백필 완료(LUT-890): feedLikes={}, commentLikes={}, inserted={},"
                        + " likers={}, usersUpdated={}",
                result.feedLikes(),
                result.commentLikes(),
                result.inserted(),
                likers.size(),
                result.usersUpdated());
        return result;
    }

    /** 한 종류에서 읽은 좋아요 수와 새로 넣은 기록 수 */
    private record Tally(long read, long inserted) {}

    /** 한 종류의 좋아요를 끝까지 읽어 기록으로 넘긴다. */
    private Tally backfillType(
            LikeTargetType targetType,
            BiFunction<Long, Pageable, List<GivenLikeRow>> reader,
            Set<String> likers) {
        long read = 0;
        long inserted = 0;
        long afterId = 0L;
        Pageable page = PageRequest.of(0, PAGE_SIZE);
        while (true) {
            List<GivenLikeRow> rows = reader.apply(afterId, page);
            if (rows.isEmpty()) {
                break;
            }
            List<GivenLikeBackfillItem> items = new ArrayList<>(rows.size());
            for (GivenLikeRow row : rows) {
                items.add(new GivenLikeBackfillItem(row.userId(), row.targetId()));
                likers.add(row.userId());
            }
            inserted += gamificationQueryFacade.backfillGivenLikes(targetType, items);
            read += rows.size();
            afterId = rows.get(rows.size() - 1).likeId();
        }
        return new Tally(read, inserted);
    }

    private long syncTotals(Set<String> likers) {
        long updated = 0;
        List<String> all = new ArrayList<>(likers);
        for (int from = 0; from < all.size(); from += PAGE_SIZE) {
            List<String> chunk = all.subList(from, Math.min(from + PAGE_SIZE, all.size()));
            updated += gamificationQueryFacade.syncGivenLikeTotals(chunk);
        }
        return updated;
    }
}
