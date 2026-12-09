package io.pinkspider.leveluptogethermvp.translation;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.translation.entity.ContentTranslation;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.global.translation.origin.TranslationOrphanCleanupService;
import io.pinkspider.global.translation.repository.ContentTranslationRepository;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.ActivityFeed;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.FeedComment;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.ActivityType;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-947: 원문을 지우거나 고쳤을 때 번역문이 실제 DB(H2)에서 지워지는가.
 *
 * <ul>
 *   <li>무효화 이벤트 — 원문 트랜잭션(다른 트랜잭션 매니저)이 커밋된 뒤에만 meta_db 의 번역문을 지운다. 롤백되면 남는다.
 *   <li>원문 없는 번역문 정리 — 서비스별 원문 확인 JPQL 이 실제로 돌고, 원문이 없거나 지워진 글의 번역문만 지운다. 탑 채팅은 기간으로.
 * </ul>
 *
 * Mockito 단위 테스트로는 커밋 뒤 실행·JPQL 을 볼 수 없다. 공용 테스트 컨텍스트(목·속성 없음)를 그대로 쓰고, 정리가 표 전체를 보므로 만든 행을 끝에 직접
 * 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("번역문 삭제·원문 없는 번역문 정리 통합 테스트 (LUT-947)")
class TranslationOrphanCleanupIntegrationTest {

    /** 다른 테스트의 글과 겹치지 않는 가짜 글 ID */
    private static final long MISSING_ID = 947_000_001L;

    private static final long OTHER_MISSING_ID = 947_000_002L;

    @Autowired private ContentTranslationRepository translationRepository;
    @Autowired private TranslationOrphanCleanupService cleanupService;
    @Autowired private ApplicationEventPublisher eventPublisher;

    @Autowired private ActivityFeedRepository feedRepository;
    @Autowired private FeedCommentRepository feedCommentRepository;
    @Autowired private GuildRepository guildRepository;

    @Autowired
    @Qualifier("metaTransactionManager")
    private PlatformTransactionManager metaTransactionManager;

    @Autowired
    @Qualifier("feedTransactionManager")
    private PlatformTransactionManager feedTransactionManager;

    @Autowired
    @Qualifier("metaDataSource")
    private DataSource metaDataSource;

    @Test
    @DisplayName("무효화 이벤트: 원문 트랜잭션이 커밋된 뒤에만 지우고, 롤백되면 남긴다 (트랜잭션 밖이면 바로)")
    void invalidationRunsAfterCommit() {
        List<Long> rowIds = new ArrayList<>();
        try {
            rowIds.add(save(ContentType.FEED, MISSING_ID, "en"));
            rowIds.add(save(ContentType.FEED, MISSING_ID, "es"));
            rowIds.add(save(ContentType.FEED, OTHER_MISSING_ID, "en"));
            TransactionTemplate feedTx = new TransactionTemplate(feedTransactionManager);

            // 원문 트랜잭션이 롤백되면 번역문은 그대로
            feedTx.executeWithoutResult(
                    status -> {
                        eventPublisher.publishEvent(
                                TranslationInvalidatedEvent.of(ContentType.FEED, MISSING_ID));
                        status.setRollbackOnly();
                    });
            assertThat(count(ContentType.FEED, MISSING_ID)).isEqualTo(2);

            // 커밋되면 그 글의 번역문(모든 대상 언어)만 지운다
            feedTx.executeWithoutResult(
                    status ->
                            eventPublisher.publishEvent(
                                    TranslationInvalidatedEvent.of(ContentType.FEED, MISSING_ID)));
            assertThat(count(ContentType.FEED, MISSING_ID)).isZero();
            assertThat(count(ContentType.FEED, OTHER_MISSING_ID)).isEqualTo(1);

            // 트랜잭션 밖에서 낸 이벤트는 바로 처리한다
            eventPublisher.publishEvent(
                    TranslationInvalidatedEvent.of(ContentType.FEED, OTHER_MISSING_ID));
            assertThat(count(ContentType.FEED, OTHER_MISSING_ID)).isZero();
        } finally {
            deleteRows(rowIds);
        }
    }

    @Test
    @DisplayName("원문 없는 번역문 정리: 원문이 없거나 지워진 글·기간 지난 탑 채팅만 지운다")
    void cleanupRemovesOnlyOrphans() {
        TransactionTemplate feedTx = new TransactionTemplate(feedTransactionManager);
        ActivityFeed feed =
                feedRepository.saveAndFlush(
                        ActivityFeed.builder()
                                .userId("lut947-user")
                                .activityType(ActivityType.MISSION_SHARED)
                                .title("번역문 정리 lut947")
                                .description("설명")
                                .build());
        FeedComment liveComment =
                feedCommentRepository.saveAndFlush(
                        FeedComment.builder()
                                .feed(feed)
                                .userId("lut947-user")
                                .content("살아 있는 댓글")
                                .isDeleted(false)
                                .build());
        FeedComment deletedComment =
                feedCommentRepository.saveAndFlush(
                        FeedComment.builder()
                                .feed(feed)
                                .userId("lut947-user")
                                .content("[삭제된 댓글입니다]")
                                .isDeleted(true)
                                .build());
        Guild activeGuild =
                guildRepository.saveAndFlush(
                        Guild.builder()
                                .name("번역문 정리 길드 lut947")
                                .description("소개")
                                .visibility(GuildVisibility.PUBLIC)
                                .masterId("lut947-master")
                                .categoryId(1L)
                                .build());

        List<Long> rowIds = new ArrayList<>();
        try {
            // 피드를 지우면 DB 가 함께 지우는 댓글 — 지우기 전에 ID 를 읽는다
            assertThat(feedCommentRepository.findIdsByFeedId(feed.getId()))
                    .containsExactlyInAnyOrder(liveComment.getId(), deletedComment.getId());

            // 남아야 하는 것
            long keepFeed = save(ContentType.FEED, feed.getId(), "en");
            long keepComment = save(ContentType.FEED_COMMENT, liveComment.getId(), "en");
            long keepGuild = save(ContentType.GUILD, activeGuild.getId(), "en");
            long keepRecentTower = save(ContentType.TOWER_CHAT, MISSING_ID, "en");
            rowIds.addAll(List.of(keepFeed, keepComment, keepGuild, keepRecentTower));
            // 지워져야 하는 것 — 원문이 없거나 지워졌다
            List<Long> orphans =
                    List.of(
                            save(ContentType.FEED, MISSING_ID, "en"),
                            save(ContentType.FEED_COMMENT, deletedComment.getId(), "en"),
                            save(ContentType.FEED_COMMENT, MISSING_ID, "ja"),
                            save(ContentType.GUILD, MISSING_ID, "en"),
                            save(ContentType.GUILD_POST, MISSING_ID, "en"),
                            save(ContentType.GUILD_COMMENT, MISSING_ID, "en"),
                            save(ContentType.MISSION, MISSING_ID, "en"),
                            save(ContentType.GUILD_CHAT, MISSING_ID, "en"),
                            save(ContentType.DM, MISSING_ID, "en"),
                            save(ContentType.FRIEND_REQUEST, MISSING_ID, "en"),
                            save(ContentType.GIFT_MESSAGE, MISSING_ID, "en"),
                            save(ContentType.GUILD_INVITATION, MISSING_ID, "en"),
                            save(ContentType.USER_BIO, MISSING_ID, "en"),
                            save(ContentType.TOWER_NPC_ENTRY, MISSING_ID, "en"));
            long oldTower = save(ContentType.TOWER_CHAT, OTHER_MISSING_ID, "en");
            new JdbcTemplate(metaDataSource)
                    .update(
                            "UPDATE content_translation SET created_at = ? WHERE id = ?",
                            Timestamp.valueOf(LocalDateTime.now().minusDays(8)),
                            oldTower);
            rowIds.addAll(orphans);
            rowIds.add(oldTower);

            // 커서 조회: 중복 없이 오름차순
            assertThat(
                            translationRepository.findContentIdsAfter(
                                    ContentType.FEED_COMMENT, 0L, PageRequest.of(0, 10)))
                    .containsSubsequence(liveComment.getId(), deletedComment.getId(), MISSING_ID)
                    .doesNotHaveDuplicates();

            TranslationOrphanCleanupService.Result result = cleanupService.cleanup();

            assertThat(result.failedTypes()).isEmpty();
            assertThat(result.towerChatRows()).isEqualTo(1);
            for (Long id : orphans) {
                assertThat(translationRepository.findById(id)).as("orphan %s", id).isEmpty();
            }
            assertThat(translationRepository.findById(oldTower)).isEmpty();
            for (Long id : List.of(keepFeed, keepComment, keepGuild, keepRecentTower)) {
                assertThat(translationRepository.findById(id)).as("kept %s", id).isPresent();
            }

            // 다시 돌려도 같다
            TranslationOrphanCleanupService.Result again = cleanupService.cleanup();
            assertThat(again.deletedRows().values()).allMatch(n -> n == 0);
            assertThat(again.towerChatRows()).isZero();
        } finally {
            deleteRows(rowIds);
            feedTx.executeWithoutResult(
                    status -> {
                        feedCommentRepository.deleteAllById(
                                List.of(liveComment.getId(), deletedComment.getId()));
                        feedRepository.deleteById(feed.getId());
                    });
            guildRepository.deleteById(activeGuild.getId());
        }
    }

    // ---------- 준비 ----------

    private long save(ContentType type, long contentId, String target) {
        return translationRepository
                .saveAndFlush(
                        ContentTranslation.builder()
                                .contentType(type)
                                .contentId(contentId)
                                .fieldName("content")
                                .targetLocale(target)
                                .originalHash("hash-lut947-" + contentId)
                                .translatedText("번역문")
                                .build())
                .getId();
    }

    private long count(ContentType type, long contentId) {
        return translationRepository
                .findByContentTypeAndContentIdIn(type, List.of(contentId))
                .size();
    }

    private void deleteRows(List<Long> rowIds) {
        new TransactionTemplate(metaTransactionManager)
                .executeWithoutResult(status -> translationRepository.deleteAllById(rowIds));
    }
}
