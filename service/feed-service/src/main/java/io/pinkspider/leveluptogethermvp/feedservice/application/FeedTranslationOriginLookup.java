package io.pinkspider.leveluptogethermvp.feedservice.application;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.origin.TranslationOriginLookup;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** LUT-947: 피드·피드 댓글의 원문이 아직 있는지 — 원문 없는 번역문 정리용. 삭제된 댓글(안내 문구로 바뀜)은 원문이 없는 것으로 본다. */
@Component
@RequiredArgsConstructor
public class FeedTranslationOriginLookup implements TranslationOriginLookup {

    private final ActivityFeedRepository activityFeedRepository;
    private final FeedCommentRepository feedCommentRepository;

    @Override
    public Set<ContentType> contentTypes() {
        return Set.of(ContentType.FEED, ContentType.FEED_COMMENT);
    }

    @Override
    @Transactional(transactionManager = "feedTransactionManager", readOnly = true)
    public Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return switch (contentType) {
            case FEED -> new HashSet<>(activityFeedRepository.findExistingIds(ids));
            case FEED_COMMENT -> new HashSet<>(feedCommentRepository.findLiveIds(ids));
            default -> throw new IllegalArgumentException("피드가 답하지 않는 종류: " + contentType);
        };
    }
}
