package io.pinkspider.leveluptogethermvp.feedservice.application;

import io.pinkspider.global.translation.backfill.SourceLocaleBackfill;
import io.pinkspider.global.translation.dto.SourceLocaleBackfillTally;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin.FeedSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * LUT-892: 기존 피드·피드 댓글의 원문 언어 채우기. <b>운영자가 배포 뒤 한 번 실행한다</b>(서버 기동 때 자동 실행 없음, {@code POST
 * /api/internal/feeds/source-locale/backfill}). 순서·멱등성은 {@link SourceLocaleBackfill} — 여러 번 돌려도 결과가
 * 같다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedSourceLocaleBackfillService {

    private final ActivityFeedRepository activityFeedRepository;
    private final FeedCommentRepository feedCommentRepository;

    public FeedSourceLocaleBackfillResponse backfill() {
        SourceLocaleBackfillTally feeds =
                SourceLocaleBackfill.run(
                        activityFeedRepository::findSourceLocaleBackfillRows,
                        activityFeedRepository::fillSourceLocale);
        SourceLocaleBackfillTally comments =
                SourceLocaleBackfill.run(
                        feedCommentRepository::findSourceLocaleBackfillRows,
                        feedCommentRepository::fillSourceLocale);
        log.info(
                "피드 원문 언어 백필 완료(LUT-892): feeds read={} filled={} {}, comments read={} filled={}"
                        + " {}",
                feeds.read(),
                feeds.filled(),
                feeds.byLocale(),
                comments.read(),
                comments.filled(),
                comments.byLocale());
        return new FeedSourceLocaleBackfillResponse(feeds, comments);
    }
}
