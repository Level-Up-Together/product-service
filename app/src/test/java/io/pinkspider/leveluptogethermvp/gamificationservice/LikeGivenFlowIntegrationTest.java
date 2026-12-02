package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.LikeTargetType;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.GivenLikeProgressDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentLikeResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedLikeResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.GivenLikeResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin.FeedGivenLikeBackfillResponse;
import io.pinkspider.leveluptogethermvp.feedservice.application.FeedCommandService;
import io.pinkspider.leveluptogethermvp.feedservice.application.FeedGivenLikeBackfillService;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.ActivityFeed;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.FeedComment;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.FeedCommentLike;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.FeedLike;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.ActivityType;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.FeedVisibility;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentLikeRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedLikeRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application.AchievementService;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Achievement;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.LikeGivenLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.AchievementRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.LikeGivenLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.userservice.profile.application.UserQueryFacadeService;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-890: 업적 "좋아요 주기"를 실제 DB(H2) 두 개(feed_db · gamification_db)로 확인한다 — 좋아요 켜기·끄기·다시 켜기, 게시물 + 댓글,
 * 내 댓글 제외, 다음 단계·단계 달성, 백필.
 *
 * <p>Mockito 단위 테스트로는 안 잡히는 것들이다: {@code ON CONFLICT DO NOTHING} 기록·원자적 +1·기록 수로 맞추기 같은 네이티브 쿼리,
 * 단계와 백필 대상을 읽는 JPQL, 엔티티가 누적 수를 덮어쓰지 않는 매핑({@code updatable = false}), 그리고 feed 트랜잭션 안에서 부른
 * gamification 트랜잭션이 낸 업적 판정 요청이 버려지지 않고 도는가(트랜잭션 매니저가 둘이라 단위 테스트로는 볼 수 없다 — 다른 매니저의 트랜잭션이 시작되면
 * Spring 이 feed 쪽 동기화를 잠시 내려놓으므로 판정은 gamification 커밋 뒤에 돈다).
 *
 * <p>트랜잭션을 실제로 커밋해야 하므로 테스트를 하나의 트랜잭션으로 감싸 되돌리지 않고, 만든 행을 끝에 직접 지운다. 업적 판정 자체({@link
 * AchievementService})는 가짜다 — 진짜를 돌리면 테스트 프로필이 물고 있는 공용 Redis 의 업적 캐시를 읽고 쓴다. 판정·칭호 지급 로직은 단위 테스트
 * (UserStatsCheckStrategyTest · AchievementServiceTest) 몫이고, 여기서는 "판정이 요청되는가"까지만 본다. 유저 프로필·알림도 같은
 * 이유로 가짜다. 단계 메모는 0초로 꺼서 테스트끼리 섞이지 않게 한다.
 */
@SpringBootTest(properties = "achievement.given-like.milestone-cache-seconds=0")
@ActiveProfiles("test")
@DisplayName("좋아요 주기 통합 테스트 (LUT-890)")
class LikeGivenFlowIntegrationTest {

    private static final String LIKER = "lut890-liker";
    private static final String OWNER = "lut890-owner";
    private static final String THIRD = "lut890-third";
    private static final List<String> USERS = List.of(LIKER, OWNER, THIRD);
    private static final String USER_STATS = "USER_STATS";

    @MockitoBean private UserQueryFacadeService userQueryFacade;
    @MockitoBean private AchievementService achievementService;
    @MockitoBean private NotificationService notificationService;

    @Autowired private FeedCommandService feedCommandService;
    @Autowired private FeedGivenLikeBackfillService backfillService;
    @Autowired private GamificationQueryFacade gamificationFacade;

    @Autowired private ActivityFeedRepository feedRepository;
    @Autowired private FeedCommentRepository commentRepository;
    @Autowired private FeedLikeRepository feedLikeRepository;
    @Autowired private FeedCommentLikeRepository commentLikeRepository;

    @Autowired private UserStatsRepository userStatsRepository;
    @Autowired private LikeGivenLogRepository likeGivenLogRepository;
    @Autowired private AchievementRepository achievementRepository;

    @Autowired
    @Qualifier("feedTransactionManager")
    private PlatformTransactionManager feedTransactionManager;

    @Autowired
    @Qualifier("gamificationTransactionManager")
    private PlatformTransactionManager gamificationTransactionManager;

    private TransactionTemplate feedTx;
    private TransactionTemplate gamificationTx;

    private final List<Long> feedIds = new ArrayList<>();
    private final List<Long> achievementIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        feedTx = new TransactionTemplate(feedTransactionManager);
        gamificationTx = new TransactionTemplate(gamificationTransactionManager);
        when(userQueryFacade.getUserProfile(anyString()))
                .thenAnswer(
                        inv ->
                                new UserProfileInfo(
                                        inv.getArgument(0), "닉네임", null, 1, null, null, null));
    }

    @AfterEach
    void cleanUp() {
        feedTx.executeWithoutResult(
                status -> {
                    commentLikeRepository.deleteAll(
                            commentLikeRepository.findAll().stream()
                                    .filter(l -> feedIds.contains(l.getComment().getFeed().getId()))
                                    .toList());
                    feedLikeRepository.deleteAll(
                            feedLikeRepository.findAll().stream()
                                    .filter(l -> feedIds.contains(l.getFeed().getId()))
                                    .toList());
                    commentRepository.deleteAll(
                            commentRepository.findAll().stream()
                                    .filter(c -> feedIds.contains(c.getFeed().getId()))
                                    .toList());
                    feedRepository.deleteAllById(feedIds);
                });
        gamificationTx.executeWithoutResult(
                status -> {
                    // 일괄 삭제 — 비동기 "받은 좋아요" 카운터가 같은 행을 건드려도 행 수 확인으로 실패하지 않게
                    likeGivenLogRepository.deleteAllInBatch(
                            likeGivenLogRepository.findAll().stream()
                                    .filter(l -> USERS.contains(l.getUserId()))
                                    .toList());
                    userStatsRepository.deleteAllInBatch(
                            userStatsRepository.findAll().stream()
                                    .filter(us -> USERS.contains(us.getUserId()))
                                    .toList());
                    achievementRepository.deleteAllByIdInBatch(achievementIds);
                });
    }

    // ---------- 준비 ----------

    private Long saveFeed(String ownerId) {
        Long id =
                feedRepository
                        .saveAndFlush(
                                ActivityFeed.builder()
                                        .userId(ownerId)
                                        .userNickname("닉네임")
                                        .userLevel(1)
                                        .activityType(ActivityType.MISSION_COMPLETED)
                                        .title("lut890 피드")
                                        .visibility(FeedVisibility.PUBLIC)
                                        .likeCount(0)
                                        .commentCount(0)
                                        .build())
                        .getId();
        feedIds.add(id);
        return id;
    }

    private Long saveComment(Long feedId, String authorId) {
        return feedTx.execute(
                status ->
                        commentRepository
                                .saveAndFlush(
                                        FeedComment.builder()
                                                .feed(feedRepository.getReferenceById(feedId))
                                                .userId(authorId)
                                                .content("lut890 댓글")
                                                .build())
                                .getId());
    }

    /** 좋아요 행을 API 를 거치지 않고 직접 넣는다 — 배포 전에 눌러 둔 좋아요(백필 대상) */
    private void saveFeedLikeRow(Long feedId, String userId) {
        feedTx.executeWithoutResult(
                status ->
                        feedLikeRepository.saveAndFlush(
                                FeedLike.builder()
                                        .feed(feedRepository.getReferenceById(feedId))
                                        .userId(userId)
                                        .build()));
    }

    private void saveCommentLikeRow(Long commentId, String userId) {
        feedTx.executeWithoutResult(
                status ->
                        commentLikeRepository.saveAndFlush(
                                FeedCommentLike.builder()
                                        .comment(commentRepository.getReferenceById(commentId))
                                        .userId(userId)
                                        .build()));
    }

    private void saveAchievement(
            String dataSource, String dataField, int requiredCount, boolean active) {
        achievementIds.add(
                achievementRepository
                        .saveAndFlush(
                                Achievement.builder()
                                        .name("lut890 " + dataField + " " + requiredCount)
                                        .checkLogicDataSource(dataSource)
                                        .checkLogicDataField(dataField)
                                        .comparisonOperator("GTE")
                                        .requiredCount(requiredCount)
                                        .isActive(active)
                                        .build())
                        .getId());
    }

    private long total(String userId) {
        return userStatsRepository.findTotalLikesGiven(userId).orElse(0L);
    }

    private List<LikeGivenLog> logsOf(String userId) {
        return likeGivenLogRepository.findAll().stream()
                .filter(l -> userId.equals(l.getUserId()))
                .toList();
    }

    /** 피드 좋아요는 주인의 "받은 좋아요" 카운터도 비동기로 올린다 — 끝나기를 기다려 정리와 겹치지 않게 한다 */
    private void awaitOwnerCounter(int feedLikes) {
        verify(achievementService, timeout(5_000).times(feedLikes))
                .checkAchievementsByDataSource(OWNER, "FEED_SERVICE");
    }

    // ---------- 좋아요 켜기·끄기 ----------

    @Test
    @DisplayName("같은 게시물을 켜고·끄고·다시 켜도 +1 은 한 번, 취소해도 수와 기록이 그대로다")
    void sameFeed_onOffOn_countsOnce() {
        Long feedId = saveFeed(OWNER);

        FeedLikeResponse on = feedCommandService.toggleLike(feedId, LIKER);
        FeedLikeResponse off = feedCommandService.toggleLike(feedId, LIKER);
        FeedLikeResponse onAgain = feedCommandService.toggleLike(feedId, LIKER);

        assertThat(on.isLiked()).isTrue();
        assertThat(on.givenLike()).isEqualTo(new GivenLikeResponse(true, 1, null, null, false));
        assertThat(off.isLiked()).isFalse();
        assertThat(off.givenLike()).isEqualTo(new GivenLikeResponse(false, 1, null, null, false));
        assertThat(onAgain.isLiked()).isTrue();
        assertThat(onAgain.givenLike())
                .isEqualTo(new GivenLikeResponse(false, 1, null, null, false));

        assertThat(total(LIKER)).isEqualTo(1);
        assertThat(logsOf(LIKER))
                .singleElement()
                .satisfies(
                        log -> {
                            assertThat(log.getTargetType()).isEqualTo(LikeTargetType.FEED);
                            assertThat(log.getTargetId()).isEqualTo(feedId);
                            assertThat(log.getCreatedAt()).isNotNull();
                        });
        // 업적 판정은 +1 된 한 번만 요청된다 (커밋 뒤 비동기)
        verify(achievementService, timeout(5_000).times(1))
                .checkAchievementsByDataSource(LIKER, USER_STATS);
        verify(achievementService, after(500).times(1))
                .checkAchievementsByDataSource(LIKER, USER_STATS);
        awaitOwnerCounter(2);
    }

    @Test
    @DisplayName("게시물 1 + 다른 사람 댓글 2 = 3, 내 댓글은 세지 않고, 같은 댓글을 다시 켜도 그대로다")
    void feedAndComments() {
        Long feedId = saveFeed(OWNER);
        Long commentA = saveComment(feedId, OWNER);
        Long commentB = saveComment(feedId, THIRD);
        Long myComment = saveComment(feedId, LIKER);

        feedCommandService.toggleLike(feedId, LIKER);
        FeedCommentLikeResponse first =
                feedCommandService.toggleCommentLike(feedId, commentA, LIKER);
        FeedCommentLikeResponse second =
                feedCommandService.toggleCommentLike(feedId, commentB, LIKER);
        assertThat(first.getGivenLike())
                .isEqualTo(new GivenLikeResponse(true, 2, null, null, false));
        assertThat(second.getGivenLike())
                .isEqualTo(new GivenLikeResponse(true, 3, null, null, false));

        // 내 댓글: 좋아요는 켜지지만 세지 않는다
        FeedCommentLikeResponse mine =
                feedCommandService.toggleCommentLike(feedId, myComment, LIKER);
        assertThat(mine.isLiked()).isTrue();
        assertThat(mine.getGivenLike())
                .isEqualTo(new GivenLikeResponse(false, 3, null, null, false));

        // 같은 댓글 취소 → 다시 켜기: 그대로 3
        FeedCommentLikeResponse off = feedCommandService.toggleCommentLike(feedId, commentA, LIKER);
        FeedCommentLikeResponse onAgain =
                feedCommandService.toggleCommentLike(feedId, commentA, LIKER);
        assertThat(off.isLiked()).isFalse();
        assertThat(off.getGivenLike())
                .isEqualTo(new GivenLikeResponse(false, 3, null, null, false));
        assertThat(onAgain.getGivenLike())
                .isEqualTo(new GivenLikeResponse(false, 3, null, null, false));

        assertThat(total(LIKER)).isEqualTo(3);
        assertThat(logsOf(LIKER))
                .extracting(LikeGivenLog::getTargetType, LikeGivenLog::getTargetId)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(LikeTargetType.FEED, feedId),
                        org.assertj.core.groups.Tuple.tuple(LikeTargetType.COMMENT, commentA),
                        org.assertj.core.groups.Tuple.tuple(LikeTargetType.COMMENT, commentB));
        awaitOwnerCounter(1);
    }

    @Test
    @DisplayName("feed 트랜잭션 안에서 센 좋아요의 업적 판정은 버려지지 않고, feed 커밋을 기다리지 않고 gamification 커밋 뒤에 돈다")
    void achievementCheckRunsAfterGamificationCommit() {
        Long feedId = saveFeed(OWNER);

        feedTx.executeWithoutResult(
                status -> {
                    FeedLikeResponse response = feedCommandService.toggleLike(feedId, LIKER);
                    assertThat(response.givenLike().counted()).isTrue();
                    // gamification 쪽은 이미 커밋됐다(트랜잭션 매니저가 다르다)
                    assertThat(total(LIKER)).isEqualTo(1);
                    // feed 트랜잭션이 아직 열려 있는데 판정이 돈다 — 판정이 읽는 수는 이미 커밋된 값이다
                    verify(achievementService, timeout(5_000))
                            .checkAchievementsByDataSource(LIKER, USER_STATS);
                    // 받은 좋아요(FeedLikedEvent)는 feed 이벤트라 feed 커밋 전에는 돌지 않는다
                    verify(achievementService, after(300).never())
                            .checkAchievementsByDataSource(OWNER, "FEED_SERVICE");
                });

        awaitOwnerCounter(1);
    }

    // ---------- 다음 단계 · 단계 달성 ----------

    @Test
    @DisplayName("다음 단계·단계 달성은 활성 좋아요 주기 업적의 달성 기준만 본다 — 비활성·다른 필드·다른 데이터 소스 제외")
    void nextRequiredAndAchieved() {
        // 업적이 하나도 없을 때
        assertThat(gamificationFacade.getGivenLikeProgress(LIKER))
                .isEqualTo(new GivenLikeProgressDto(false, 0, null, null, false));

        saveAchievement(USER_STATS, "givenLikeCount", 2, true);
        saveAchievement(USER_STATS, "givenLikeCount", 4, false); // 비활성 — 단계가 아니다
        saveAchievement(USER_STATS, "totalLikesGiven", 5, true); // 표준 이름도 같은 업적
        saveAchievement(USER_STATS, "receivedLikeCount", 1, true); // 받은 좋아요 — 다른 필드
        saveAchievement("FEED_SERVICE", "givenLikeCount", 3, true); // 다른 데이터 소스

        assertThat(gamificationFacade.getGivenLikeProgress(LIKER))
                .isEqualTo(new GivenLikeProgressDto(false, 0, 2, 2, false));

        assertThat(gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.FEED, 1L))
                .isEqualTo(new GivenLikeProgressDto(true, 1, 2, 1, false));
        // 2개째 = 단계 달성. 다음 단계는 5 (4 는 비활성, 3 은 다른 데이터 소스)
        assertThat(gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.FEED, 2L))
                .isEqualTo(new GivenLikeProgressDto(true, 2, 5, 3, true));
        // 게시물 1 과 ID 가 같은 댓글 1 은 다른 대상이다
        assertThat(gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.COMMENT, 1L))
                .isEqualTo(new GivenLikeProgressDto(true, 3, 5, 2, false));
        assertThat(gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.COMMENT, 2L))
                .isEqualTo(new GivenLikeProgressDto(true, 4, 5, 1, false));
        // 5개째 = 마지막 단계 달성 — 다음 단계·남은 수 없음
        assertThat(gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.COMMENT, 3L))
                .isEqualTo(new GivenLikeProgressDto(true, 5, null, null, true));
        // 이미 누른 대상을 다시: 세지 않고, 누적이 단계 값(5)이어도 달성한 요청이 아니다
        assertThat(gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.COMMENT, 3L))
                .isEqualTo(new GivenLikeProgressDto(false, 5, null, null, false));
        assertThat(gamificationFacade.getGivenLikeProgress(LIKER))
                .isEqualTo(new GivenLikeProgressDto(false, 5, null, null, false));
        assertThat(gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.FEED, 3L))
                .isEqualTo(new GivenLikeProgressDto(true, 6, null, null, false));

        assertThat(total(LIKER)).isEqualTo(6);
        assertThat(likeGivenLogRepository.countByUserId(LIKER)).isEqualTo(6);
        // feed 트랜잭션 없이 불러도 +1 마다 판정이 요청된다 (6번)
        verify(achievementService, timeout(5_000).times(6))
                .checkAchievementsByDataSource(LIKER, USER_STATS);
    }

    // ---------- 누적 수는 원자적 UPDATE 로만 바뀐다 ----------

    @Test
    @DisplayName("통계 엔티티를 먼저 읽어 둔 다른 갱신(받은 좋아요 등)이 나중에 저장돼도 준 좋아요 수를 옛 값으로 덮어쓰지 않는다")
    void staleEntityUpdateDoesNotOverwriteCount() {
        gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.FEED, 1L);
        assertThat(total(LIKER)).isEqualTo(1);

        gamificationTx.executeWithoutResult(
                status -> {
                    // 다른 요청이 통계 행을 읽어 둔 상태(준 좋아요 1)
                    UserStats stale = userStatsRepository.findByUserId(LIKER).orElseThrow();
                    assertThat(stale.getTotalLikesGiven()).isEqualTo(1);

                    // 그 사이 다른 트랜잭션에서 좋아요 2건이 더 세어져 커밋된다
                    TransactionTemplate other =
                            new TransactionTemplate(gamificationTransactionManager);
                    other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                    other.executeWithoutResult(
                            inner -> {
                                gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.FEED, 2L);
                                gamificationFacade.recordLikeGiven(LIKER, LikeTargetType.FEED, 3L);
                            });

                    // 읽어 둔 엔티티로 다른 값을 바꿔 저장한다 (Hibernate 는 UPDATE 때 쓸 수 있는 컬럼을 전부 다시 쓴다)
                    stale.incrementLikesReceived();
                    userStatsRepository.saveAndFlush(stale);
                });

        assertThat(total(LIKER)).isEqualTo(3);
        UserStats reloaded =
                gamificationTx.execute(
                        status -> userStatsRepository.findByUserId(LIKER).orElseThrow());
        assertThat(reloaded.getTotalLikesGiven()).isEqualTo(3);
        assertThat(reloaded.getTotalLikesReceived()).isEqualTo(1);
    }

    // ---------- 백필 ----------

    @Test
    @DisplayName("백필: 지금 켜져 있는 남의 게시물·댓글 좋아요만 기록하고 누적 수를 맞춘다 — 다시 돌려도 같고, 업적 판정은 없다")
    void backfill() {
        Long ownerFeed = saveFeed(OWNER);
        Long likerFeed = saveFeed(LIKER);
        Long ownerComment = saveComment(ownerFeed, OWNER);
        Long likerComment = saveComment(ownerFeed, LIKER);

        // 배포 뒤 실제 좋아요로 이미 한 번 센 게시물 (기록 있음, 누적 1)
        feedCommandService.toggleLike(ownerFeed, LIKER);
        verify(achievementService, timeout(5_000)).checkAchievementsByDataSource(LIKER, USER_STATS);
        awaitOwnerCounter(1);
        // 배포 전에 눌러 둔 좋아요들 (기록 없음)
        saveCommentLikeRow(ownerComment, LIKER); // 남의 댓글 → 센다
        saveCommentLikeRow(likerComment, LIKER); // 내 댓글 → 제외
        saveFeedLikeRow(likerFeed, LIKER); // 내 피드 → 제외 (API 로는 못 만들지만 행이 있어도 세지 않는다)
        saveFeedLikeRow(ownerFeed, THIRD); // 통계 행이 아직 없는 유저
        saveFeedLikeRow(likerFeed, THIRD);
        clearInvocations(achievementService);

        FeedGivenLikeBackfillResponse first = backfillService.backfill();

        // 읽은 좋아요: 피드 3 (LIKER→owner, THIRD→owner, THIRD→liker) · 댓글 1. 새 기록 3 (LIKER→owner 피드는 이미
        // 있음)
        assertThat(first).isEqualTo(new FeedGivenLikeBackfillResponse(3, 1, 3, 2));
        assertThat(total(LIKER)).isEqualTo(2);
        assertThat(total(THIRD)).isEqualTo(2);
        assertThat(logsOf(LIKER))
                .extracting(LikeGivenLog::getTargetType, LikeGivenLog::getTargetId)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(LikeTargetType.FEED, ownerFeed),
                        org.assertj.core.groups.Tuple.tuple(LikeTargetType.COMMENT, ownerComment));
        assertThat(logsOf(THIRD))
                .extracting(LikeGivenLog::getTargetType, LikeGivenLog::getTargetId)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(LikeTargetType.FEED, ownerFeed),
                        org.assertj.core.groups.Tuple.tuple(LikeTargetType.FEED, likerFeed));

        // 다시 돌려도 같은 결과 — 새 기록 0, 바뀐 유저 0
        FeedGivenLikeBackfillResponse second = backfillService.backfill();
        assertThat(second).isEqualTo(new FeedGivenLikeBackfillResponse(3, 1, 0, 0));
        assertThat(total(LIKER)).isEqualTo(2);
        assertThat(total(THIRD)).isEqualTo(2);
        assertThat(likeGivenLogRepository.countByUserId(LIKER)).isEqualTo(2);
        assertThat(likeGivenLogRepository.countByUserId(THIRD)).isEqualTo(2);

        // 백필은 업적 판정을 요청하지 않는다 — 판정은 그 유저의 다음 좋아요 때
        verify(achievementService, after(500).never())
                .checkAchievementsByDataSource(anyString(), anyString());

        // 백필 뒤 좋아요: 이미 기록된 대상은 다시 세지 않고, 새 대상은 센다(그때 판정이 돈다)
        FeedCommentLikeResponse again =
                feedCommandService.toggleCommentLike(ownerFeed, ownerComment, LIKER); // 취소
        assertThat(again.isLiked()).isFalse();
        assertThat(again.getGivenLike().total()).isEqualTo(2);
        Long newFeed = saveFeed(OWNER);
        FeedLikeResponse fresh = feedCommandService.toggleLike(newFeed, LIKER);
        assertThat(fresh.givenLike()).isEqualTo(new GivenLikeResponse(true, 3, null, null, false));
        verify(achievementService, timeout(5_000)).checkAchievementsByDataSource(LIKER, USER_STATS);
        awaitOwnerCounter(1);
    }
}
