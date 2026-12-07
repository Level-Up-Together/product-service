package io.pinkspider.leveluptogethermvp.translation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.global.translation.entity.ContentTranslation;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.repository.ContentTranslationRepository;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin.FeedSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.feedservice.application.FeedSourceLocaleBackfillService;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.ActivityFeed;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.FeedComment;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.ActivityType;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildSourceLocaleBackfillService;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildPost;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildPostComment;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostCommentRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.sql.Timestamp;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-892: 원문 언어를 실제 DB(H2)로 확인한다 — 엔티티 콜백(@PrePersist·@PreUpdate)이 저장·수정 때 판정하는가, 백필 JPQL(커서
 * 읽기·"아직 빈 행만" 일괄 UPDATE)이 채우고 다시 돌려도 같은가, 번역 캐시의 감지값 조회·새 유니크 키.
 *
 * <p>Mockito 단위 테스트로는 콜백 호출·JPQL·제약을 볼 수 없다. 공용 테스트 컨텍스트(목·속성 없음)를 그대로 쓰고, 백필이 표 전체를 보므로 실제로 커밋한 뒤
 * 만든 행을 끝에 직접 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("원문 언어 판정·백필 통합 테스트 (LUT-892)")
class SourceLocaleIntegrationTest {

    @Autowired private ActivityFeedRepository feedRepository;
    @Autowired private FeedCommentRepository feedCommentRepository;
    @Autowired private FeedSourceLocaleBackfillService feedBackfillService;

    @Autowired private GuildRepository guildRepository;
    @Autowired private GuildPostRepository guildPostRepository;
    @Autowired private GuildPostCommentRepository guildPostCommentRepository;
    @Autowired private GuildSourceLocaleBackfillService guildBackfillService;

    @Autowired private ContentTranslationRepository contentTranslationRepository;

    @Autowired
    @Qualifier("feedTransactionManager")
    private PlatformTransactionManager feedTransactionManager;

    @Autowired
    @Qualifier("guildTransactionManager")
    private PlatformTransactionManager guildTransactionManager;

    @Autowired
    @Qualifier("metaTransactionManager")
    private PlatformTransactionManager metaTransactionManager;

    @Autowired
    @Qualifier("feedDataSource")
    private DataSource feedDataSource;

    @Autowired
    @Qualifier("guildDataSource")
    private DataSource guildDataSource;

    @Test
    @DisplayName("피드·피드 댓글: 저장·수정 때 판정, 백필은 빈 행만 채우고 삭제 댓글은 건너뛰며 다시 돌려도 같다")
    void feedSourceLocale() {
        TransactionTemplate tx = new TransactionTemplate(feedTransactionManager);
        JdbcTemplate jdbc = new JdbcTemplate(feedDataSource);

        ActivityFeed korean = feedRepository.saveAndFlush(feed("아침 운동", "오늘도 30분 달리기 완료"));
        ActivityFeed latin =
                feedRepository.saveAndFlush(feed("Morning run", "Finished my run today"));
        Long koreanId = korean.getId();
        Long latinId = latin.getId();
        try {
            // @PrePersist
            assertThat(feedRepository.findById(koreanId).orElseThrow().getSourceLocale())
                    .isEqualTo("ko");
            assertThat(feedRepository.findById(latinId).orElseThrow().getSourceLocale()).isNull();

            // @PreUpdate — 설명을 고치면 다시 판정
            tx.executeWithoutResult(
                    status -> {
                        ActivityFeed f = feedRepository.findById(koreanId).orElseThrow();
                        f.setTitle("朝のランニング");
                        f.setDescription("今日も朝のランニングを頑張りました");
                    });
            assertThat(feedRepository.findById(koreanId).orElseThrow().getSourceLocale())
                    .isEqualTo("ja");

            FeedComment comment =
                    feedCommentRepository.saveAndFlush(comment(korean, "한국어로 쓴 댓글입니다", false));
            FeedComment deleted =
                    feedCommentRepository.saveAndFlush(comment(korean, "지운 한국어 댓글입니다", true));
            assertThat(comment.getSourceLocale()).isEqualTo("ko");
            assertThat(deleted.getSourceLocale()).isNull();

            // 배포 전 행처럼 비운다 (엔티티로 비우면 @PreUpdate 가 다시 채운다)
            jdbc.update(
                    "UPDATE activity_feed SET source_locale = NULL WHERE id IN (?, ?)",
                    koreanId,
                    latinId);
            jdbc.update(
                    "UPDATE feed_comment SET source_locale = NULL WHERE id = ?", comment.getId());
            Timestamp modifiedBefore =
                    jdbc.queryForObject(
                            "SELECT modified_at FROM activity_feed WHERE id = ?",
                            Timestamp.class,
                            koreanId);

            FeedSourceLocaleBackfillResponse first = feedBackfillService.backfill();

            assertThat(first.feeds().filled()).isGreaterThanOrEqualTo(1);
            assertThat(first.comments().filled()).isGreaterThanOrEqualTo(1);
            assertThat(sourceLocale(jdbc, "activity_feed", koreanId)).isEqualTo("ja");
            assertThat(sourceLocale(jdbc, "activity_feed", latinId)).isNull();
            assertThat(sourceLocale(jdbc, "feed_comment", comment.getId())).isEqualTo("ko");
            assertThat(sourceLocale(jdbc, "feed_comment", deleted.getId())).isNull();
            // 일괄 UPDATE 라 수정 일시는 그대로
            assertThat(
                            jdbc.queryForObject(
                                    "SELECT modified_at FROM activity_feed WHERE id = ?",
                                    Timestamp.class,
                                    koreanId))
                    .isEqualTo(modifiedBefore);

            FeedSourceLocaleBackfillResponse second = feedBackfillService.backfill();
            assertThat(second.feeds().filled()).isZero();
            assertThat(second.comments().filled()).isZero();
            assertThat(sourceLocale(jdbc, "activity_feed", koreanId)).isEqualTo("ja");
        } finally {
            tx.executeWithoutResult(
                    status -> {
                        feedCommentRepository.deleteAll(
                                feedCommentRepository.findAll().stream()
                                        .filter(c -> c.getFeed().getId().equals(koreanId))
                                        .toList());
                        feedRepository.deleteAllById(List.of(koreanId, latinId));
                    });
        }
    }

    @Test
    @DisplayName("길드 글·길드 댓글: 저장 때 판정, 백필은 빈 행만 채우고 다시 돌려도 같다")
    void guildSourceLocale() {
        TransactionTemplate tx = new TransactionTemplate(guildTransactionManager);
        JdbcTemplate jdbc = new JdbcTemplate(guildDataSource);

        Guild guild =
                guildRepository.saveAndFlush(
                        Guild.builder()
                                .name("lut892-guild")
                                .visibility(GuildVisibility.PUBLIC)
                                .masterId("lut892-master")
                                .categoryId(1L)
                                .build());
        GuildPost post =
                guildPostRepository.saveAndFlush(
                        GuildPost.builder()
                                .guild(guild)
                                .authorId("lut892-master")
                                .title("공지")
                                .content("이번 주 모임 안내입니다")
                                .build());
        GuildPostComment comment =
                guildPostCommentRepository.saveAndFlush(
                        GuildPostComment.builder()
                                .post(post)
                                .authorId("lut892-master")
                                .content("أكملت مهمتي اليوم بنجاح")
                                .build());
        try {
            assertThat(post.getSourceLocale()).isEqualTo("ko");
            assertThat(comment.getSourceLocale()).isEqualTo("ar");

            jdbc.update("UPDATE guild_post SET source_locale = NULL WHERE id = ?", post.getId());
            jdbc.update(
                    "UPDATE guild_post_comment SET source_locale = NULL WHERE id = ?",
                    comment.getId());

            GuildSourceLocaleBackfillResponse first = guildBackfillService.backfill();

            assertThat(first.posts().filled()).isGreaterThanOrEqualTo(1);
            assertThat(first.comments().filled()).isGreaterThanOrEqualTo(1);
            assertThat(sourceLocale(jdbc, "guild_post", post.getId())).isEqualTo("ko");
            assertThat(sourceLocale(jdbc, "guild_post_comment", comment.getId())).isEqualTo("ar");

            GuildSourceLocaleBackfillResponse second = guildBackfillService.backfill();
            assertThat(second.posts().filled()).isZero();
            assertThat(second.comments().filled()).isZero();
        } finally {
            tx.executeWithoutResult(
                    status -> {
                        guildPostCommentRepository.deleteById(comment.getId());
                        guildPostRepository.deleteById(post.getId());
                        guildRepository.deleteById(guild.getId());
                    });
        }
    }

    @Test
    @DisplayName("번역 캐시: 감지값이 있는 행만 읽고, (글, 필드, 대상 언어)당 1행만 허용한다")
    void contentTranslationDetectionAndUniqueKey() {
        TransactionTemplate tx = new TransactionTemplate(metaTransactionManager);
        long id1 = 892_001L;
        long id2 = 892_002L;
        contentTranslationRepository.saveAndFlush(translation(id1, "en", "ko"));
        contentTranslationRepository.saveAndFlush(translation(id1, "ja", null));
        contentTranslationRepository.saveAndFlush(translation(id2, "ko", "zh-TW"));
        try {
            List<ContentTranslation> rows =
                    contentTranslationRepository
                            .findByContentTypeAndFieldNameAndContentIdInAndSourceLocaleIsNotNull(
                                    ContentType.FEED, "content", List.of(id1, id2, 892_003L));

            assertThat(rows)
                    .extracting(
                            ContentTranslation::getContentId, ContentTranslation::getSourceLocale)
                    .containsExactlyInAnyOrder(
                            org.assertj.core.groups.Tuple.tuple(id1, "ko"),
                            org.assertj.core.groups.Tuple.tuple(id2, "zh-TW"));

            // 원문 언어가 달라도 같은 (글, 필드, 대상 언어) 행은 하나뿐
            assertThatThrownBy(
                            () ->
                                    contentTranslationRepository.saveAndFlush(
                                            translation(id1, "en", null)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            tx.executeWithoutResult(
                    status -> {
                        contentTranslationRepository.deleteByContentTypeAndContentId(
                                ContentType.FEED, id1);
                        contentTranslationRepository.deleteByContentTypeAndContentId(
                                ContentType.FEED, id2);
                    });
        }
    }

    // ---------- 준비 ----------

    private static ActivityFeed feed(String title, String description) {
        return ActivityFeed.builder()
                .userId("lut892-user")
                .activityType(ActivityType.MISSION_SHARED)
                .title(title)
                .description(description)
                .build();
    }

    private static FeedComment comment(ActivityFeed feed, String content, boolean deleted) {
        return FeedComment.builder()
                .feed(feed)
                .userId("lut892-user")
                .content(content)
                .isDeleted(deleted)
                .build();
    }

    private static ContentTranslation translation(long contentId, String target, String source) {
        return ContentTranslation.builder()
                .contentType(ContentType.FEED)
                .contentId(contentId)
                .fieldName("content")
                .sourceLocale(source)
                .targetLocale(target)
                .originalHash("hash-" + contentId)
                .translatedText("번역문")
                .build();
    }

    private static String sourceLocale(JdbcTemplate jdbc, String table, Long id) {
        return jdbc.queryForObject(
                "SELECT source_locale FROM " + table + " WHERE id = ?", String.class, id);
    }
}
