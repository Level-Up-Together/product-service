package io.pinkspider.leveluptogethermvp.feedservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.event.UserProfileChangedEvent;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.ActivityFeedResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentResponse;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.ActivityFeed;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.FeedComment;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.ActivityType;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.FeedVisibility;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-904: 국기 설정을 바꾸면 그 유저의 <b>지난</b> 피드 글·댓글 작성자 국가 스냅샷이 따라 바뀌는지(닉네임 변경과 같은 경로) 실제 트랜잭션·H2 로 확인한다
 * — 켜면 코드, 끄면 null(숨긴 국가가 남지 않는다).
 *
 * <p>{@code FeedProfileSnapshotEventListener} 는 AFTER_COMMIT + {@code @Async} 라 Mockito 단위 테스트로는 커밋
 * 뒤 전달과 일괄 UPDATE JPQL 을 볼 수 없다. 공용 테스트 컨텍스트(목·속성 없음)를 그대로 쓰고, 만든 행은 끝에 직접 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("국기 설정 → 피드 글·댓글 국가 스냅샷 동기화 통합 테스트 (LUT-904)")
class FeedCountrySnapshotSyncIntegrationTest {

    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private ActivityFeedRepository feedRepository;
    @Autowired private FeedCommentRepository commentRepository;

    @Autowired
    @Qualifier("userTransactionManager")
    private PlatformTransactionManager userTransactionManager;

    @Test
    @DisplayName("국기를 켜면 지난 글·댓글에 코드가, 끄면 null 이 남는다 — 닉네임·사진도 같은 이벤트로 맞춘다")
    void countrySettingSyncsPastFeedsAndComments() throws InterruptedException {
        String userId = "lut904-" + UUID.randomUUID();
        ActivityFeed feed =
                feedRepository.saveAndFlush(
                        ActivityFeed.builder()
                                .userId(userId)
                                .userNickname("옛닉")
                                .activityType(ActivityType.MISSION_SHARED)
                                .title("아침 달리기")
                                .visibility(FeedVisibility.PUBLIC)
                                .build());
        FeedComment comment =
                commentRepository.saveAndFlush(
                        FeedComment.builder()
                                .feed(feed)
                                .userId(userId)
                                .userNickname("옛닉")
                                .content("응원합니다")
                                .build());
        try {
            assertThat(feed.getUserCountryCode()).isNull();

            publishCommitted(new UserProfileChangedEvent(userId, "새닉", "pic.png", 3, "KR"));
            awaitFeedCountry(feed.getId(), comment.getId(), "KR");

            ActivityFeed shownFeed = feedRepository.findById(feed.getId()).orElseThrow();
            assertThat(shownFeed.getUserNickname()).isEqualTo("새닉");
            assertThat(shownFeed.getUserProfileImageUrl()).isEqualTo("pic.png");
            assertThat(ActivityFeedResponse.from(shownFeed).getCountryCode()).isEqualTo("KR");
            // 댓글 응답도 같은 스냅샷 (feed 는 프록시 ID 만 읽는다)
            assertThat(
                            FeedCommentResponse.from(
                                            commentRepository
                                                    .findById(comment.getId())
                                                    .orElseThrow())
                                    .getCountryCode())
                    .isEqualTo("KR");

            publishCommitted(new UserProfileChangedEvent(userId, "새닉", "pic.png", 3, null));
            awaitFeedCountry(feed.getId(), comment.getId(), null);

            assertThat(
                            ActivityFeedResponse.from(
                                            feedRepository.findById(feed.getId()).orElseThrow())
                                    .getCountryCode())
                    .isNull();
        } finally {
            commentRepository.deleteById(comment.getId());
            feedRepository.deleteById(feed.getId());
        }
    }

    /** 프로필 변경 이벤트를 user 트랜잭션 안에서 내고 커밋한다 — 실제 국기 설정 API 와 같은 단계 */
    private void publishCommitted(UserProfileChangedEvent event) {
        new TransactionTemplate(userTransactionManager)
                .executeWithoutResult(status -> eventPublisher.publishEvent(event));
    }

    /** 리스너는 @Async(eventExecutor) 라 최대 5초 기다린다 */
    private void awaitFeedCountry(Long feedId, Long commentId, String expected)
            throws InterruptedException {
        Supplier<Boolean> done =
                () ->
                        Objects.equals(
                                        feedRepository
                                                .findById(feedId)
                                                .orElseThrow()
                                                .getUserCountryCode(),
                                        expected)
                                && Objects.equals(
                                        commentRepository
                                                .findById(commentId)
                                                .map(FeedComment::getUserCountryCode)
                                                .orElse("missing"),
                                        expected);
        long deadline = System.currentTimeMillis() + 5_000;
        while (!done.get() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertThat(feedRepository.findById(feedId).orElseThrow().getUserCountryCode())
                .isEqualTo(expected);
        assertThat(commentRepository.findById(commentId).orElseThrow().getUserCountryCode())
                .isEqualTo(expected);
    }
}
