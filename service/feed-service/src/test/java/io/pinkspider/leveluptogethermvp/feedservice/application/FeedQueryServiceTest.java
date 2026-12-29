package io.pinkspider.leveluptogethermvp.feedservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.ReportTargetType;
import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.GuildMembershipInfo;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.feign.admin.AdminInternalFeignClient;
import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.ActivityFeedResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin.FeedAdminPageResponse;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.ActivityFeed;
import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.FeedComment;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.ActivityType;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.FeedSearchType;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.FeedVisibility;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentLikeRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedLikeRepository;
import io.pinkspider.leveluptogethermvp.supportservice.report.application.ReportService;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class FeedQueryServiceTest {

    @Mock private ActivityFeedRepository activityFeedRepository;

    @Mock
    private io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedImageRepository
            activityFeedImageRepository;

    @Mock private FeedLikeRepository feedLikeRepository;

    @Mock private FeedCommentRepository feedCommentRepository;

    @Mock private FeedCommentLikeRepository feedCommentLikeRepository;

    @Mock private AdminInternalFeignClient adminInternalFeignClient;

    @Mock private UserQueryFacade userQueryFacadeService;

    @Mock private TranslationService translationService;

    @Mock private ReportService reportService;

    @Mock private GuildQueryFacade guildQueryFacadeService;

    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    @Mock private FeedAccessChecker feedAccessChecker;

    @Mock
    private io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService
            missionCategoryService;

    @InjectMocks private FeedQueryService feedQueryService;

    private static final String TEST_USER_ID = "test-user-123";
    private static final String OTHER_USER_ID = "other-user-456";

    private ActivityFeed createTestFeed(Long id, String userId) {
        ActivityFeed feed =
                ActivityFeed.builder()
                        .userId(userId)
                        .userNickname("테스트유저")
                        .userProfileImageUrl("https://example.com/profile.jpg")
                        .userLevel(5)
                        .activityType(ActivityType.MISSION_COMPLETED)
                        .title("테스트 피드")
                        .description("테스트 설명")
                        .visibility(FeedVisibility.PUBLIC)
                        .likeCount(0)
                        .commentCount(0)
                        .build();
        setId(feed, id);
        return feed;
    }

    @Nested
    @DisplayName("getPublicFeeds 테스트")
    class GetPublicFeedsTest {

        @Test
        @DisplayName("전체 공개 피드를 조회한다")
        void getPublicFeeds_success() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("QA-168: 친구ID와 길드ID를 조회한 뒤 Repository 로 전달한다")
        void getPublicFeeds_resolvesFriendAndGuildIds() {
            // given
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            List<String> friendIds = List.of("friend-1", "friend-2");
            GuildMembershipInfo membership =
                    new GuildMembershipInfo(100L, "길드A", null, 1, false, false);
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID)).thenReturn(friendIds);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(membership));
            when(activityFeedRepository.findAccessibleFeeds(
                            eq(TEST_USER_ID),
                            eq(friendIds),
                            eq(List.of(100L)),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(activityFeedRepository)
                    .findAccessibleFeeds(
                            eq(TEST_USER_ID),
                            eq(friendIds),
                            eq(List.of(100L)),
                            anyList(),
                            any(Pageable.class));
        }

        @Test
        @DisplayName("QA-168: 비로그인(userId=null)은 친구/길드 조회 없이 빈 리스트로 호출한다")
        void getPublicFeeds_anonymousUserSkipsFacades() {
            // given
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            when(activityFeedRepository.findAccessibleFeeds(
                            eq(null), eq(List.of()), eq(List.of()), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));

            // when
            Page<ActivityFeedResponse> result = feedQueryService.getPublicFeeds(null, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(userQueryFacadeService, never()).getFriendIds(anyString());
            verify(guildQueryFacadeService, never()).getUserGuildMemberships(anyString());
        }

        @Test
        @DisplayName("QA-168: facade가 null을 반환해도 빈 리스트로 정상 처리한다")
        void getPublicFeeds_nullFacadeResultsTreatedAsEmpty() {
            // given
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID)).thenReturn(null);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID)).thenReturn(null);
            when(activityFeedRepository.findAccessibleFeeds(
                            eq(TEST_USER_ID),
                            eq(List.of()),
                            eq(List.of()),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).isEmpty();
        }
    }

    @Nested
    @DisplayName("getTimelineFeeds 테스트")
    class GetTimelineFeedsTest {

        @Test
        @DisplayName("친구가 없는 경우 내 피드만 조회한다")
        void getTimelineFeeds_noFriends() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(activityFeedRepository.findByUserId(eq(TEST_USER_ID), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getTimelineFeeds(TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(activityFeedRepository).findByUserId(eq(TEST_USER_ID), any(Pageable.class));
        }

        @Test
        @DisplayName("친구가 있는 경우 타임라인 피드를 조회한다")
        void getTimelineFeeds_withFriends() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));
            List<String> friendIds = List.of("friend-1", "friend-2");

            when(userQueryFacadeService.getFriendIds(TEST_USER_ID)).thenReturn(friendIds);
            when(activityFeedRepository.findTimelineFeeds(
                            eq(TEST_USER_ID), eq(friendIds), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getTimelineFeeds(TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(activityFeedRepository)
                    .findTimelineFeeds(eq(TEST_USER_ID), eq(friendIds), any(Pageable.class));
        }
    }

    @Nested
    @DisplayName("getUserFeeds 테스트")
    class GetUserFeedsTest {

        @Test
        @DisplayName("특정 사용자의 피드를 조회한다")
        void getUserFeeds_success() {
            // given
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeedsByUserId(
                            eq(OTHER_USER_ID),
                            eq(TEST_USER_ID),
                            anyList(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(guildQueryFacadeService.getUserGuildMemberships(anyString()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getUserFeeds(OTHER_USER_ID, TEST_USER_ID, 0, 10);

            // then
            assertThat(result).isNotNull();
        }
    }

    @Nested
    @DisplayName("getGuildFeeds 테스트")
    class GetGuildFeedsTest {

        @Test
        @DisplayName("길드 피드를 조회한다")
        void getGuildFeeds_success() {
            // given
            Long guildId = 1L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(
                            List.of(
                                    new GuildMembershipInfo(
                                            guildId, "테스트길드", null, 1, false, false)));
            when(activityFeedRepository.findGuildFeeds(eq(guildId), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getGuildFeeds(guildId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("getFeed 테스트")
    class GetFeedTest {

        @Test
        @DisplayName("피드 상세를 조회한다")
        void getFeed_success() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(false);

            // when
            ActivityFeedResponse result = feedQueryService.getFeed(feedId, TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("존재하지 않는 피드 조회 시 예외 발생")
        void getFeed_notFound() {
            // given
            when(activityFeedRepository.findById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> feedQueryService.getFeed(999L, TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.not_found");
        }
    }

    @Nested
    @DisplayName("getComments 테스트")
    class GetCommentsTest {

        @Test
        @DisplayName("댓글 목록을 조회한다")
        void getComments_success() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(comment, 1L);

            Page<FeedComment> commentPage = new PageImpl<>(List.of(comment));
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("대댓글이 있는 댓글은 replies 배열에 트리로 반환된다")
        void getComments_tree_success() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment parent =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(OTHER_USER_ID)
                            .userNickname("부모유저")
                            .content("부모 댓글")
                            .isDeleted(false)
                            .isEdited(false)
                            .build();
            setId(parent, 10L);

            FeedComment reply =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("나")
                            .parent(parent)
                            .content("대댓글")
                            .isDeleted(false)
                            .isEdited(false)
                            .build();
            setId(reply, 11L);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(parent)));
            when(feedCommentRepository.findRepliesByParentIds(List.of(10L)))
                    .thenReturn(List.of(reply));
            when(feedCommentLikeRepository.countByCommentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.findLikedCommentIds(anyString(), anyList()))
                    .thenReturn(List.of());
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED_COMMENT), anyList()))
                    .thenReturn(new HashMap<>());
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            Map.of(
                                    OTHER_USER_ID,
                                            new UserProfileInfo(
                                                    OTHER_USER_ID,
                                                    "부모유저",
                                                    null,
                                                    5,
                                                    null,
                                                    null,
                                                    null),
                                    TEST_USER_ID,
                                            new UserProfileInfo(
                                                    TEST_USER_ID, "나", null, 5, null, null, null)));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            FeedCommentResponse parentResponse = result.getContent().get(0);
            assertThat(parentResponse.getReplies()).hasSize(1);
            assertThat(parentResponse.getReplies().get(0).getParentId()).isEqualTo(10L);
            // 부모는 대댓글 있어서 수정 불가
            assertThat(parentResponse.getIsEditable()).isFalse();
        }

        @Test
        @DisplayName("내 댓글에 대댓글 없으면 is_editable=true")
        void getComments_myComment_editable() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment myComment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("나")
                            .content("내 댓글")
                            .isDeleted(false)
                            .isEdited(false)
                            .build();
            setId(myComment, 10L);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(myComment)));
            when(feedCommentRepository.findRepliesByParentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.countByCommentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.findLikedCommentIds(anyString(), anyList()))
                    .thenReturn(List.of());
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED_COMMENT), anyList()))
                    .thenReturn(new HashMap<>());
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    new UserProfileInfo(
                                            TEST_USER_ID, "나", null, 5, null, null, null)));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then
            FeedCommentResponse response = result.getContent().get(0);
            assertThat(response.getIsMyComment()).isTrue();
            assertThat(response.getIsEditable()).isTrue();
            assertThat(response.getReplies()).isEmpty();
        }

        private UserTitleDto commentTitleDto(
                String userId,
                String name,
                String nameEn,
                TitleRarity rarity,
                TitlePosition position) {
            return new UserTitleDto(
                    1L,
                    userId,
                    1L,
                    name,
                    nameEn,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    rarity,
                    position,
                    "#FFFFFF",
                    null,
                    true,
                    position,
                    java.time.LocalDateTime.now());
        }

        private FeedComment rootComment(ActivityFeed feed, Long id, String userId) {
            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(userId)
                            .userNickname("nick-" + userId)
                            .content("댓글")
                            .isDeleted(false)
                            .isEdited(false)
                            .build();
            setId(comment, id);
            return comment;
        }

        private void stubCommentCollaborators() {
            when(feedCommentRepository.findRepliesByParentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.countByCommentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.findLikedCommentIds(anyString(), anyList()))
                    .thenReturn(List.of());
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED_COMMENT), anyList()))
                    .thenReturn(new HashMap<>());
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
        }

        @Test
        @DisplayName("LUT-422: 댓글·대댓글 유저의 좌/우 칭호와 희귀도가 응답에 포함된다")
        void getComments_withEquippedTitles_setsLeftRightTitles() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment parent = rootComment(feed, 10L, OTHER_USER_ID);
            FeedComment reply =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("나")
                            .parent(parent)
                            .content("대댓글")
                            .isDeleted(false)
                            .isEdited(false)
                            .build();
            setId(reply, 11L);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(parent)));
            when(feedCommentRepository.findRepliesByParentIds(List.of(10L)))
                    .thenReturn(List.of(reply));
            when(feedCommentLikeRepository.countByCommentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.findLikedCommentIds(anyString(), anyList()))
                    .thenReturn(List.of());
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED_COMMENT), anyList()))
                    .thenReturn(new HashMap<>());
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(anyList()))
                    .thenReturn(
                            Map.of(
                                    OTHER_USER_ID,
                                            List.of(
                                                    commentTitleDto(
                                                            OTHER_USER_ID,
                                                            "용감한",
                                                            "Brave",
                                                            TitleRarity.RARE,
                                                            TitlePosition.LEFT),
                                                    commentTitleDto(
                                                            OTHER_USER_ID,
                                                            "전사",
                                                            "Warrior",
                                                            TitleRarity.RARE,
                                                            TitlePosition.RIGHT)),
                                    TEST_USER_ID,
                                            List.of(
                                                    commentTitleDto(
                                                            TEST_USER_ID,
                                                            "성실한",
                                                            "Diligent",
                                                            TitleRarity.COMMON,
                                                            TitlePosition.LEFT))));

            // when (Accept-Language 미지정 시 기본 언어가 영어라 한국어 검증은 ko 명시)
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10, "ko");

            // then - 최상위 댓글: 좌/우 칭호 + 동일 희귀도
            FeedCommentResponse parentResponse = result.getContent().get(0);
            assertThat(parentResponse.getUserLeftTitle()).isEqualTo("용감한");
            assertThat(parentResponse.getUserLeftTitleRarity()).isEqualTo(TitleRarity.RARE);
            assertThat(parentResponse.getUserRightTitle()).isEqualTo("전사");
            assertThat(parentResponse.getUserRightTitleRarity()).isEqualTo(TitleRarity.RARE);

            // then - 대댓글: 좌측만 장착
            FeedCommentResponse replyResponse = parentResponse.getReplies().get(0);
            assertThat(replyResponse.getUserLeftTitle()).isEqualTo("성실한");
            assertThat(replyResponse.getUserLeftTitleRarity()).isEqualTo(TitleRarity.COMMON);
            assertThat(replyResponse.getUserRightTitle()).isNull();
            assertThat(replyResponse.getUserRightTitleRarity()).isNull();
        }

        @Test
        @DisplayName("LUT-422: locale=en이면 댓글 칭호가 영어명으로 내려간다")
        void getComments_localeEn_localizesTitles() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = rootComment(feed, 10L, OTHER_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(comment)));
            stubCommentCollaborators();
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(anyList()))
                    .thenReturn(
                            Map.of(
                                    OTHER_USER_ID,
                                    List.of(
                                            commentTitleDto(
                                                    OTHER_USER_ID,
                                                    "용감한",
                                                    "Brave",
                                                    TitleRarity.EPIC,
                                                    TitlePosition.LEFT))));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10, "en");

            // then
            assertThat(result.getContent().get(0).getUserLeftTitle()).isEqualTo("Brave");
            assertThat(result.getContent().get(0).getUserLeftTitleRarity())
                    .isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("LUT-422: 칭호 미장착 유저는 칭호 필드가 null이다")
        void getComments_noEquippedTitles_titleFieldsNull() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = rootComment(feed, 10L, OTHER_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(comment)));
            stubCommentCollaborators();
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(anyList()))
                    .thenReturn(Map.of());

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then
            FeedCommentResponse response = result.getContent().get(0);
            assertThat(response.getUserLeftTitle()).isNull();
            assertThat(response.getUserLeftTitleRarity()).isNull();
            assertThat(response.getUserRightTitle()).isNull();
            assertThat(response.getUserRightTitleRarity()).isNull();
        }

        @Test
        @DisplayName("LUT-422: 칭호 조회가 실패해도 댓글 목록은 정상 반환된다 (칭호만 미표시)")
        void getComments_titleFacadeFails_gracefullyOmitsTitles() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = rootComment(feed, 10L, OTHER_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(comment)));
            stubCommentCollaborators();
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(anyList()))
                    .thenThrow(new RuntimeException("gamification-db unavailable"));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getUserLeftTitle()).isNull();
        }
    }

    @Nested
    @DisplayName("LUT-424 장착 아이템 희귀도 테스트")
    class EquippedItemRaritiesTest {

        private FeedComment rootComment(ActivityFeed feed, Long id, String userId) {
            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(userId)
                            .userNickname("nick-" + userId)
                            .content("댓글")
                            .isDeleted(false)
                            .isEdited(false)
                            .build();
            setId(comment, id);
            return comment;
        }

        private void stubCommentCollaborators() {
            when(feedCommentRepository.findRepliesByParentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.countByCommentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.findLikedCommentIds(anyString(), anyList()))
                    .thenReturn(List.of());
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED_COMMENT), anyList()))
                    .thenReturn(new HashMap<>());
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
        }

        @Test
        @DisplayName("피드 목록에 작성자 장착 아이템 타입·희귀도가 포함된다")
        void getPublicFeeds_setsEquippedItemRarities() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    List.of(
                                            new EquippedItemRarityDto("HEAD", TitleRarity.EPIC),
                                            new EquippedItemRarityDto(
                                                    "EFFECT", TitleRarity.RARE))));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            // then
            List<EquippedItemRarityDto> rarities =
                    result.getContent().get(0).getEquippedItemRarities();
            assertThat(rarities).hasSize(2);
            assertThat(rarities.get(0).itemType()).isEqualTo("HEAD");
            assertThat(rarities.get(0).rarity()).isEqualTo(TitleRarity.EPIC);
            assertThat(rarities.get(1).itemType()).isEqualTo("EFFECT");
            assertThat(rarities.get(1).rarity()).isEqualTo(TitleRarity.RARE);
        }

        @Test
        @DisplayName("피드: 아이템 조회가 실패해도 피드 목록은 정상 반환되고 빈 배열을 유지한다")
        void getPublicFeeds_itemFacadeFails_keepsEmptyList() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(anyList()))
                    .thenThrow(new RuntimeException("gamification-db unavailable"));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getEquippedItemRarities()).isEmpty();
        }

        @Test
        @DisplayName("댓글·대댓글 유저의 장착 아이템 타입·희귀도가 응답에 포함된다")
        void getComments_setsEquippedItemRarities() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment parent = rootComment(feed, 10L, OTHER_USER_ID);
            FeedComment reply =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("나")
                            .parent(parent)
                            .content("대댓글")
                            .isDeleted(false)
                            .isEdited(false)
                            .build();
            setId(reply, 11L);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(parent)));
            when(feedCommentRepository.findRepliesByParentIds(List.of(10L)))
                    .thenReturn(List.of(reply));
            when(feedCommentLikeRepository.countByCommentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.findLikedCommentIds(anyString(), anyList()))
                    .thenReturn(List.of());
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED_COMMENT), anyList()))
                    .thenReturn(new HashMap<>());
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(anyList()))
                    .thenReturn(
                            Map.of(
                                    OTHER_USER_ID,
                                            List.of(
                                                    new EquippedItemRarityDto(
                                                            "HEAD", TitleRarity.EPIC)),
                                    TEST_USER_ID,
                                            List.of(
                                                    new EquippedItemRarityDto(
                                                            "BACK", TitleRarity.RARE))));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then - 최상위 댓글
            FeedCommentResponse parentResponse = result.getContent().get(0);
            assertThat(parentResponse.getEquippedItemRarities()).hasSize(1);
            assertThat(parentResponse.getEquippedItemRarities().get(0).itemType())
                    .isEqualTo("HEAD");
            assertThat(parentResponse.getEquippedItemRarities().get(0).rarity())
                    .isEqualTo(TitleRarity.EPIC);

            // then - 대댓글
            FeedCommentResponse replyResponse = parentResponse.getReplies().get(0);
            assertThat(replyResponse.getEquippedItemRarities()).hasSize(1);
            assertThat(replyResponse.getEquippedItemRarities().get(0).itemType()).isEqualTo("BACK");
            assertThat(replyResponse.getEquippedItemRarities().get(0).rarity())
                    .isEqualTo(TitleRarity.RARE);
        }

        @Test
        @DisplayName("댓글: 아이템 미장착 유저는 빈 배열이다")
        void getComments_noEquippedItems_emptyList() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = rootComment(feed, 10L, OTHER_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(comment)));
            stubCommentCollaborators();
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(anyList()))
                    .thenReturn(Map.of());

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent().get(0).getEquippedItemRarities()).isEmpty();
        }

        @Test
        @DisplayName("댓글: 아이템 조회가 실패해도 댓글 목록은 정상 반환된다 (빈 배열 유지)")
        void getComments_itemFacadeFails_gracefullyKeepsEmptyList() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = rootComment(feed, 10L, OTHER_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(comment)));
            stubCommentCollaborators();
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(anyList()))
                    .thenThrow(new RuntimeException("gamification-db unavailable"));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getEquippedItemRarities()).isEmpty();
        }
    }

    @Nested
    @DisplayName("LUT-1037 댓글 작성자 구독자 여부 테스트")
    class CommentSubscriberTest {

        private static final Long FEED_ID = 1L;

        private FeedComment comment(
                ActivityFeed feed, Long id, String userId, FeedComment parent, boolean deleted) {
            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(userId)
                            .userNickname("nick-" + userId)
                            .parent(parent)
                            .content("댓글")
                            .isDeleted(deleted)
                            .isEdited(false)
                            .build();
            setId(comment, id);
            return comment;
        }

        /** 최상위 댓글 목록과 대댓글 목록으로 댓글 조회에 필요한 협력 객체를 준비한다 */
        private void stubComments(
                ActivityFeed feed, List<FeedComment> roots, List<FeedComment> replies) {
            when(activityFeedRepository.findById(FEED_ID)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(FEED_ID), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(roots));
            when(feedCommentRepository.findRepliesByParentIds(anyList())).thenReturn(replies);
            when(feedCommentLikeRepository.countByCommentIds(anyList())).thenReturn(List.of());
            when(feedCommentLikeRepository.findLikedCommentIds(anyString(), anyList()))
                    .thenReturn(List.of());
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED_COMMENT), anyList()))
                    .thenReturn(new HashMap<>());
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(Map.of());
        }

        @Test
        @DisplayName("댓글·대댓글 작성자가 구독자면 true, 아니면 false — 구독 조회는 작성자 전체로 한 번")
        void getComments_setsIsSubscriber_withSingleBatchLookup() {
            // given - 최상위 댓글 2개(구독자·비구독자) + 구독자가 쓴 대댓글 1개
            ActivityFeed feed = createTestFeed(FEED_ID, OTHER_USER_ID);
            FeedComment subscriberRoot = comment(feed, 10L, OTHER_USER_ID, null, false);
            FeedComment plainRoot = comment(feed, 11L, "plain-user", null, false);
            FeedComment subscriberReply = comment(feed, 12L, TEST_USER_ID, subscriberRoot, false);
            stubComments(feed, List.of(subscriberRoot, plainRoot), List.of(subscriberReply));
            when(gamificationQueryFacadeService.getSubscribedUserIds(anyList()))
                    .thenReturn(java.util.Set.of(OTHER_USER_ID, TEST_USER_ID));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(FEED_ID, TEST_USER_ID, 0, 10);

            // then
            FeedCommentResponse subscriberRootResponse = result.getContent().get(0);
            assertThat(subscriberRootResponse.getIsSubscriber()).isTrue();
            assertThat(subscriberRootResponse.getReplies().get(0).getIsSubscriber()).isTrue();
            assertThat(result.getContent().get(1).getIsSubscriber()).isFalse();

            // 유저마다 부르지 않는다 — 댓글·대댓글 작성자 전체를 한 번에
            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<String>> idsCaptor = ArgumentCaptor.forClass(List.class);
            verify(gamificationQueryFacadeService).getSubscribedUserIds(idsCaptor.capture());
            assertThat(idsCaptor.getValue())
                    .containsExactlyInAnyOrder(OTHER_USER_ID, "plain-user", TEST_USER_ID);
            verify(gamificationQueryFacadeService, never()).isSubscriptionEntitled(anyString());
        }

        @Test
        @DisplayName("구독 조회가 실패해도 댓글 목록은 정상 반환되고 false 다")
        void getComments_subscriberLookupFails_keepsFalse() {
            // given
            ActivityFeed feed = createTestFeed(FEED_ID, OTHER_USER_ID);
            FeedComment root = comment(feed, 10L, OTHER_USER_ID, null, false);
            stubComments(feed, List.of(root), List.of());
            when(gamificationQueryFacadeService.getSubscribedUserIds(anyList()))
                    .thenThrow(new RuntimeException("gamification-db unavailable"));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(FEED_ID, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsSubscriber()).isFalse();
            assertThat(result.getContent().get(0).getContent()).isEqualTo("댓글");
        }

        @Test
        @DisplayName("삭제된 댓글은 작성자가 구독자여도 false 다 (작성자 정보를 내보내지 않는다)")
        void getComments_deletedComment_isSubscriberFalse() {
            // given
            ActivityFeed feed = createTestFeed(FEED_ID, OTHER_USER_ID);
            FeedComment deletedRoot = comment(feed, 10L, OTHER_USER_ID, null, true);
            FeedComment liveReply = comment(feed, 11L, OTHER_USER_ID, deletedRoot, false);
            stubComments(feed, List.of(deletedRoot), List.of(liveReply));
            when(gamificationQueryFacadeService.getSubscribedUserIds(anyList()))
                    .thenReturn(java.util.Set.of(OTHER_USER_ID));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(FEED_ID, TEST_USER_ID, 0, 10);

            // then - 같은 작성자라도 삭제된 댓글만 false
            FeedCommentResponse deletedResponse = result.getContent().get(0);
            assertThat(deletedResponse.getIsDeleted()).isTrue();
            assertThat(deletedResponse.getIsSubscriber()).isFalse();
            assertThat(deletedResponse.getEquippedItemRarities()).isEmpty();
            assertThat(deletedResponse.getReplies().get(0).getIsSubscriber()).isTrue();
        }

        @Test
        @DisplayName("댓글이 없으면 구독 조회를 하지 않는다")
        void getComments_noComments_skipsSubscriberLookup() {
            // given
            ActivityFeed feed = createTestFeed(FEED_ID, OTHER_USER_ID);
            when(activityFeedRepository.findById(FEED_ID)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(FEED_ID), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(FEED_ID, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).isEmpty();
            verify(gamificationQueryFacadeService, never()).getSubscribedUserIds(anyList());
        }
    }

    @Nested
    @DisplayName("searchFeeds 테스트")
    class SearchFeedsTest {

        @Test
        @DisplayName("키워드로 피드를 검색한다")
        void searchFeeds_success() {
            // given
            String keyword = "테스트";
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.searchByKeyword(
                            eq(keyword), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.searchFeeds(keyword, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("getFeedsByCategory 테스트")
    class GetFeedsByCategoryTest {

        @Test
        @DisplayName("카테고리별 피드를 조회한다")
        void getFeedsByCategory_success() {
            // given
            String category = "MISSION";
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findByCategoryTypes(
                            anyList(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFeedsByCategory(category, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("존재하지 않는 카테고리 조회 시 빈 결과 반환")
        void getFeedsByCategory_emptyCategory() {
            // given
            String invalidCategory = "INVALID_CATEGORY";

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFeedsByCategory(invalidCategory, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).isEmpty();
            verify(activityFeedRepository, never())
                    .findByCategoryTypes(anyList(), anyList(), any(Pageable.class));
        }
    }

    @Nested
    @DisplayName("LUT-895: 4개 밖 기기·브라우저 언어로 사용자 글 번역 (X-Content-Language)")
    class ContentLanguageTest {

        @org.junit.jupiter.api.AfterEach
        void tearDown() {
            ContentLocaleContextHolder.reset();
        }

        @Test
        @DisplayName("스페인어 브라우저 + 화면 한국어 — 피드 내용은 es 로 번역, 화면 문구(칭호)는 한국어 그대로")
        void publicFeedsTranslateToContentLanguage() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            ContentLocaleContextHolder.setFromHeader("es-MX");
            feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "ko");

            verify(translationService).translateContents(eq(ContentType.FEED), anyList(), eq("es"));
            // 화면 언어가 한국어라 칭호 현지화(4개 언어)는 하지 않는다 — X-Content-Language 는 번역에만 쓴다
            verify(gamificationQueryFacadeService, never()).getEquippedTitlesByUserIds(anyList());
        }

        @Test
        @DisplayName("헤더가 없으면 지금처럼 Accept-Language(4개 언어)로 번역한다")
        void withoutHeaderUsesAcceptLanguage() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(1L, TEST_USER_ID)).thenReturn(false);
            when(reportService.isUnderReview(any(), anyString())).thenReturn(false);

            feedQueryService.getFeed(1L, TEST_USER_ID, "ja-JP,ja;q=0.9");

            verify(translationService)
                    .translateContent(eq(ContentType.FEED), eq(1L), any(), any(), any(), eq("ja"));
        }

        @Test
        @DisplayName("피드 상세·댓글도 기기·브라우저 언어(zh-Hant → zh-TW)로 번역한다")
        void feedDetailAndCommentsTranslateToContentLanguage() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(comment, 1L);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(1L, TEST_USER_ID)).thenReturn(false);
            when(reportService.isUnderReview(any(), anyString())).thenReturn(false);
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(1L), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(comment)));
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    new UserProfileInfo(
                                            TEST_USER_ID, "테스트유저", null, 5, null, null, null)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            ContentLocaleContextHolder.setFromHeader("zh-Hant");
            feedQueryService.getFeed(1L, TEST_USER_ID, "en");
            feedQueryService.getComments(1L, TEST_USER_ID, 0, 10, "en");

            verify(translationService)
                    .translateContent(
                            eq(ContentType.FEED), eq(1L), any(), any(), any(), eq("zh-TW"));
            verify(translationService)
                    .translateContents(eq(ContentType.FEED_COMMENT), anyList(), eq("zh-TW"));
        }
    }

    @Nested
    @DisplayName("다국어 지원 조회 테스트")
    class MultilingualFeedTest {

        @Test
        @DisplayName("Accept-Language 헤더와 함께 공개 피드를 조회한다")
        void getPublicFeeds_withAcceptLanguage() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));
            String acceptLanguage = "en-US,en;q=0.9";

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, acceptLanguage);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("Accept-Language 헤더와 함께 타임라인 피드를 조회한다")
        void getTimelineFeeds_withAcceptLanguage() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));
            String acceptLanguage = "ar";

            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(activityFeedRepository.findByUserId(eq(TEST_USER_ID), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getTimelineFeeds(TEST_USER_ID, 0, 10, acceptLanguage);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("Accept-Language 헤더와 함께 사용자 피드를 조회한다")
        void getUserFeeds_withAcceptLanguage() {
            // given
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));
            String acceptLanguage = "ja";

            when(activityFeedRepository.findAccessibleFeedsByUserId(
                            eq(OTHER_USER_ID),
                            eq(TEST_USER_ID),
                            anyList(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(guildQueryFacadeService.getUserGuildMemberships(anyString()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getUserFeeds(
                            OTHER_USER_ID, TEST_USER_ID, 0, 10, acceptLanguage);

            // then
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("Accept-Language 헤더와 함께 길드 피드를 조회한다")
        void getGuildFeeds_withAcceptLanguage() {
            // given
            Long guildId = 1L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));
            String acceptLanguage = "ko";

            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(
                            List.of(
                                    new GuildMembershipInfo(
                                            guildId, "테스트길드", null, 1, false, false)));
            when(activityFeedRepository.findGuildFeeds(eq(guildId), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getGuildFeeds(guildId, TEST_USER_ID, 0, 10, acceptLanguage);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("Accept-Language 헤더와 함께 카테고리별 피드를 조회한다")
        void getFeedsByCategory_withAcceptLanguage() {
            // given
            String category = "MISSION";
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));
            String acceptLanguage = "zh";

            when(activityFeedRepository.findByCategoryTypes(
                            anyList(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFeedsByCategory(
                            category, TEST_USER_ID, 0, 10, acceptLanguage);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("Accept-Language 헤더와 함께 피드를 검색한다")
        void searchFeeds_withAcceptLanguage() {
            // given
            String keyword = "테스트";
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));
            String acceptLanguage = "en";

            when(activityFeedRepository.searchByKeyword(
                            eq(keyword), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.searchFeeds(keyword, TEST_USER_ID, 0, 10, acceptLanguage);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("Accept-Language 헤더와 함께 카테고리별 피드를 검색한다")
        void searchFeedsByCategory_withAcceptLanguage() {
            // given
            String keyword = "테스트";
            String category = "MISSION";
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));
            String acceptLanguage = "fr";

            when(activityFeedRepository.searchByKeywordAndCategory(
                            eq(keyword), anyList(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.searchFeedsByCategory(
                            keyword, category, TEST_USER_ID, 0, 10, acceptLanguage);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("Accept-Language 헤더와 함께 피드 상세를 조회한다")
        void getFeed_withAcceptLanguage() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);
            String acceptLanguage = "de";

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(false);
            when(reportService.isUnderReview(any(), anyString())).thenReturn(false);

            // when
            ActivityFeedResponse result =
                    feedQueryService.getFeed(feedId, TEST_USER_ID, acceptLanguage);

            // then
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("Accept-Language 헤더와 함께 댓글 목록을 조회한다")
        void getComments_withAcceptLanguage() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(comment, 1L);
            Page<FeedComment> commentPage = new PageImpl<>(List.of(comment));
            String acceptLanguage = "es";

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    new UserProfileInfo(
                                            TEST_USER_ID, "테스트유저", null, 5, null, null, null)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10, acceptLanguage);

            // then
            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("카테고리별 공개 피드 조회 하이브리드 테스트")
    class GetPublicFeedsByCategoryTest {

        @Test
        @DisplayName("카테고리별 공개 피드를 조회한다")
        void getPublicFeedsByCategory_success() {
            // given
            Long categoryId = 1L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId))
                    .thenReturn(Collections.emptyList());
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(categoryId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("Featured Feed가 있는 경우 먼저 표시된다")
        void getPublicFeedsByCategory_withFeaturedFeeds() {
            // given
            Long categoryId = 1L;
            ActivityFeed featuredFeed = createTestFeed(1L, TEST_USER_ID);
            ActivityFeed normalFeed = createTestFeed(2L, OTHER_USER_ID);

            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId)).thenReturn(List.of(1L));
            when(activityFeedRepository.findByIdIn(List.of(1L))).thenReturn(List.of(featuredFeed));
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(normalFeed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(categoryId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(2);
        }

        @Test
        @DisplayName("중복된 피드는 제거된다")
        void getPublicFeedsByCategory_removeDuplicates() {
            // given
            Long categoryId = 1L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);

            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId)).thenReturn(List.of(1L));
            when(activityFeedRepository.findByIdIn(List.of(1L))).thenReturn(List.of(feed));
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed))); // 동일한 피드
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(categoryId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1); // 중복 제거됨
        }

        @Test
        @DisplayName("Accept-Language와 함께 카테고리별 공개 피드를 조회한다")
        void getPublicFeedsByCategory_withAcceptLanguage() {
            // given
            Long categoryId = 1L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));
            String acceptLanguage = "en";

            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId))
                    .thenReturn(Collections.emptyList());
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(
                            categoryId, TEST_USER_ID, 0, 10, acceptLanguage);

            // then
            assertThat(result.getContent()).hasSize(1);
        }
    }

    /**
     * LUT-334: 공개범위 판정이 DB 쿼리(findAccessibleFeedsByUserId)로 내려갔으므로, 서비스 단위 테스트는 "쿼리에 올바른 조회자
     * 컨텍스트(viewerId/친구/길드)를 넘기는가"와 "결과에 null 이 섞이지 않는가"를 검증한다. 공개범위 판정식 자체는 홈
     * 피드(findAccessibleFeeds)와 동일한 JPQL 을 공유한다.
     */
    @Nested
    @DisplayName("사용자 피드 가시성 테스트")
    class UserFeedVisibilityTest {

        @Test
        @DisplayName("LUT-334: 조회자의 친구·길드 ID를 쿼리에 전달한다")
        void getUserFeeds_passesViewerContextToQuery() {
            // given
            ActivityFeed publicFeed = createTestFeed(1L, OTHER_USER_ID);
            when(activityFeedRepository.findAccessibleFeedsByUserId(
                            anyString(), anyString(), anyList(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(publicFeed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID)).thenReturn(List.of("friend-1"));
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(new GuildMembershipInfo(7L, "길드", null, 1, false, false)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            feedQueryService.getUserFeeds(OTHER_USER_ID, TEST_USER_ID, 0, 10);

            // then
            verify(activityFeedRepository)
                    .findAccessibleFeedsByUserId(
                            eq(OTHER_USER_ID),
                            eq(TEST_USER_ID),
                            eq(List.of("friend-1")),
                            eq(List.of(7L)),
                            any(Pageable.class));
        }

        @Test
        @DisplayName("LUT-334: 비로그인은 친구·길드 조회 없이 빈 리스트로 조회한다")
        void getUserFeeds_anonymous_usesEmptyRelationLists() {
            // given
            when(activityFeedRepository.findAccessibleFeedsByUserId(
                            anyString(), eq(null), anyList(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(createTestFeed(1L, OTHER_USER_ID))));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getUserFeeds(OTHER_USER_ID, null, 0, 10);

            // then — 비로그인은 관계 조회 자체를 하지 않는다 (facade 호출 없음)
            verify(userQueryFacadeService, never()).getFriendIds(anyString());
            verify(guildQueryFacadeService, never()).getUserGuildMemberships(anyString());
            verify(activityFeedRepository)
                    .findAccessibleFeedsByUserId(
                            eq(OTHER_USER_ID),
                            eq(null),
                            eq(List.of()),
                            eq(List.of()),
                            any(Pageable.class));
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("LUT-334: 볼 수 없는 피드는 쿼리에서 제외되므로 content 에 null 이 없다")
        void getUserFeeds_noNullEntriesInContent() {
            // given — 쿼리가 이미 걸러낸 결과만 돌려준다
            ActivityFeed visibleFeed = createTestFeed(1L, OTHER_USER_ID);
            when(activityFeedRepository.findAccessibleFeedsByUserId(
                            anyString(), anyString(), anyList(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(visibleFeed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getUserFeeds(OTHER_USER_ID, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1).doesNotContainNull();
            assertThat(result.getTotalElements()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("신고 처리중 상태 통합 테스트")
    class IsUnderReviewIntegrationTest {

        @Test
        @DisplayName("피드 상세 조회 시 신고 처리중 상태가 true로 반환된다")
        void getFeed_underReview_true() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(false);
            when(reportService.isUnderReview(ReportTargetType.FEED, "1")).thenReturn(true);

            // when
            ActivityFeedResponse result = feedQueryService.getFeed(feedId, TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getIsUnderReview()).isTrue();
            verify(reportService).isUnderReview(ReportTargetType.FEED, "1");
        }

        @Test
        @DisplayName("피드 상세 조회 시 신고 처리중 상태가 false로 반환된다")
        void getFeed_underReview_false() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(false);
            when(reportService.isUnderReview(ReportTargetType.FEED, "1")).thenReturn(false);

            // when
            ActivityFeedResponse result = feedQueryService.getFeed(feedId, TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getIsUnderReview()).isFalse();
        }

        @Test
        @DisplayName("전체 공개 피드 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getPublicFeeds_batchUnderReviewCheck() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED), anyList()))
                    .thenReturn(underReviewMap);

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isTrue();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.FEED), anyList());
        }

        @Test
        @DisplayName("타임라인 피드 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getTimelineFeeds_batchUnderReviewCheck() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(activityFeedRepository.findByUserId(eq(TEST_USER_ID), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", false);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED), anyList()))
                    .thenReturn(underReviewMap);

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getTimelineFeeds(TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isFalse();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.FEED), anyList());
        }

        @Test
        @DisplayName("사용자 피드 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getUserFeeds_batchUnderReviewCheck() {
            // given
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeedsByUserId(
                            eq(OTHER_USER_ID),
                            eq(TEST_USER_ID),
                            anyList(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(guildQueryFacadeService.getUserGuildMemberships(anyString()))
                    .thenReturn(Collections.emptyList());

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED), anyList()))
                    .thenReturn(underReviewMap);

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getUserFeeds(OTHER_USER_ID, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isTrue();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.FEED), anyList());
        }

        @Test
        @DisplayName("길드 피드 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getGuildFeeds_batchUnderReviewCheck() {
            // given
            Long guildId = 1L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(
                            List.of(
                                    new GuildMembershipInfo(
                                            guildId, "테스트길드", null, 1, false, false)));
            when(activityFeedRepository.findGuildFeeds(eq(guildId), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED), anyList()))
                    .thenReturn(underReviewMap);

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getGuildFeeds(guildId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isTrue();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.FEED), anyList());
        }

        @Test
        @DisplayName("피드 검색 시 신고 처리중 상태가 일괄 조회된다")
        void searchFeeds_batchUnderReviewCheck() {
            // given
            String keyword = "테스트";
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.searchByKeyword(
                            eq(keyword), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", false);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED), anyList()))
                    .thenReturn(underReviewMap);

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.searchFeeds(keyword, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isFalse();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.FEED), anyList());
        }

        @Test
        @DisplayName("빈 피드 목록 조회 시 빈 맵이 반환되어도 정상 동작한다")
        void getPublicFeeds_emptyList_emptyMapReturned() {
            // given
            Page<ActivityFeed> emptyPage = new PageImpl<>(Collections.emptyList());

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(emptyPage);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).isEmpty();
        }

        @Test
        @DisplayName("currentUserId가 null이어도 피드 상세를 조회한다")
        void getFeed_currentUserIdNull_success() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(reportService.isUnderReview(ReportTargetType.FEED, "1")).thenReturn(false);

            // when
            ActivityFeedResponse result = feedQueryService.getFeed(feedId, null);

            // then - currentUserId null이면 likedByMe=false, isMyFeed=false
            assertThat(result).isNotNull();
            assertThat(result.isLikedByMe()).isFalse();
        }

        @Test
        @DisplayName("댓글 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getComments_batchUnderReviewCheck() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(comment, 1L);

            Page<FeedComment> commentPage = new PageImpl<>(List.of(comment));
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.FEED_COMMENT), anyList()))
                    .thenReturn(underReviewMap);

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isTrue();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.FEED_COMMENT), anyList());
        }
    }

    @Nested
    @DisplayName("translateFeed 분기 테스트")
    class TranslateFeedTest {

        @Test
        @DisplayName("LUT-892: 영어 독자도 번역 대상 — 피드의 원문 언어를 함께 넘긴다")
        @SuppressWarnings("unchecked")
        void getPublicFeeds_englishReader_translates() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setSourceLocale("ko");
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "en");

            // then - 영어도 다른 언어와 같은 규칙 (예전엔 en 이면 건너뛰었다)
            ArgumentCaptor<List<TranslationService.BatchItem>> captor =
                    ArgumentCaptor.forClass(List.class);
            verify(translationService)
                    .translateContents(
                            eq(io.pinkspider.global.translation.enums.ContentType.FEED),
                            captor.capture(),
                            eq("en"));
            assertThat(captor.getValue())
                    .singleElement()
                    .satisfies(
                            item -> {
                                assertThat(item.contentId()).isEqualTo(1L);
                                assertThat(item.sourceLocale()).isEqualTo("ko");
                            });
            // 번역 결과가 없으면 원문 언어만 담은 "번역 안 됨"
            assertThat(result.getContent().get(0).getTranslation().isTranslated()).isFalse();
            assertThat(result.getContent().get(0).getTranslation().getSourceLocale())
                    .isEqualTo("ko");
        }

        @Test
        @DisplayName("acceptLanguage가 null이면 기본 언어(en)로 번역을 요청한다")
        void getPublicFeeds_nullLocale_translatesToDefault() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, null);

            // then - null locale 은 기본 언어(en)
            verify(translationService).translateContents(any(), anyList(), eq("en"));
        }
    }

    @Nested
    @DisplayName("translateComment 분기 테스트")
    class TranslateCommentTest {

        @Test
        @DisplayName("삭제된 댓글은 번역을 호출하지 않는다")
        void getComments_deletedComment_noTranslation() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment deletedComment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("삭제된 댓글")
                            .isDeleted(true)
                            .build();
            setId(deletedComment, 1L);

            Page<FeedComment> commentPage = new PageImpl<>(List.of(deletedComment));
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    new UserProfileInfo(
                                            TEST_USER_ID, "테스트유저", null, 3, null, null, null)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10, "en");

            // then - 삭제된 댓글은 번역 대상에서 빠진다
            verify(translationService)
                    .translateContents(
                            eq(io.pinkspider.global.translation.enums.ContentType.FEED_COMMENT),
                            eq(List.of()),
                            eq("en"));
        }

        @Test
        @DisplayName("LUT-892: 영어 독자의 댓글 조회도 번역을 요청한다 — 댓글의 원문 언어를 함께 넘긴다")
        void getComments_englishReader_translates() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("댓글")
                            .isDeleted(false)
                            .sourceLocale("ko")
                            .build();
            setId(comment, 2L);

            Page<FeedComment> commentPage = new PageImpl<>(List.of(comment));
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    new UserProfileInfo(
                                            TEST_USER_ID, "테스트유저", null, 3, null, null, null)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10, "en");

            // then
            verify(translationService)
                    .translateContents(
                            eq(io.pinkspider.global.translation.enums.ContentType.FEED_COMMENT),
                            eq(List.of(new TranslationService.BatchItem(2L, null, "댓글", "ko"))),
                            eq("en"));
            assertThat(result.getContent().get(0).getTranslation().getSourceLocale())
                    .isEqualTo("ko");
        }
    }

    @Nested
    @DisplayName("getComments getUserProfiles 예외 폴백 테스트")
    class GetCommentsFallbackTest {

        @Test
        @DisplayName("userProfile 조회 실패 시 comment에 저장된 userLevel로 폴백한다")
        void getComments_userProfileException_fallbackToCommentLevel() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("댓글")
                            .isDeleted(false)
                            .userLevel(7) // 저장된 레벨
                            .build();
            setId(comment, 3L);

            Page<FeedComment> commentPage = new PageImpl<>(List.of(comment));
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenThrow(new RuntimeException("사용자 조회 실패"));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then - 예외가 전파되지 않고 저장된 userLevel 사용
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getUserLevel()).isEqualTo(7);
        }

        @Test
        @DisplayName("userProfile 조회 실패 및 comment.userLevel도 null이면 기본값 1을 사용한다")
        void getComments_userProfileException_userLevelNull_defaultsTo1() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("댓글")
                            .isDeleted(false)
                            // userLevel = null
                            .build();
            setId(comment, 4L);

            Page<FeedComment> commentPage = new PageImpl<>(List.of(comment));
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenThrow(new RuntimeException("사용자 조회 실패"));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then - 기본값 1 사용
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getUserLevel()).isEqualTo(1);
        }

        // LUT-276: 레벨은 작성 당시 스냅샷 — 현재 프로필 레벨이 있어도 스냅샷이 우선한다
        @Test
        @DisplayName("LUT-276: 현재 프로필 레벨이 달라도 comment에 저장된 작성 당시 레벨을 사용한다")
        void getComments_prefersSnapshotLevelOverCurrentProfile() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("댓글")
                            .isDeleted(false)
                            .userLevel(7) // 작성 당시 레벨 스냅샷
                            .build();
            setId(comment, 5L);

            Page<FeedComment> commentPage = new PageImpl<>(List.of(comment));
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);
            // 현재 프로필은 레벨 20으로 성장한 상태
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    new UserProfileInfo(
                                            TEST_USER_ID, "테스트유저", null, 20, null, null, null)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10);

            // then - 작성 당시 스냅샷(7) 유지
            assertThat(result.getContent().get(0).getUserLevel()).isEqualTo(7);
        }
    }

    @Nested
    @DisplayName("getLikedFeedIds 분기 테스트")
    class GetLikedFeedIdsTest {

        @Test
        @DisplayName("currentUserId가 null이면 빈 좋아요 목록을 반환한다")
        void getPublicFeeds_userIdNull_emptyLikedIds() {
            // given
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result = feedQueryService.getPublicFeeds(null, 0, 10);

            // then - userId null이면 feedLikeRepository 호출 안됨
            assertThat(result.getContent()).hasSize(1);
            org.mockito.Mockito.verify(feedLikeRepository, org.mockito.Mockito.never())
                    .findLikedFeedIds(any(), anyList());
        }

        @Test
        @DisplayName("피드 목록이 비어있으면 좋아요 조회를 하지 않는다")
        void getPublicFeeds_emptyFeeds_noLikeQuery() {
            // given
            Page<ActivityFeed> emptyPage = new PageImpl<>(Collections.emptyList());
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(emptyPage);
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            // then - 빈 피드 목록이면 findLikedFeedIds 호출 안됨
            assertThat(result.getContent()).isEmpty();
            org.mockito.Mockito.verify(feedLikeRepository, org.mockito.Mockito.never())
                    .findLikedFeedIds(any(), anyList());
        }
    }

    @Nested
    @DisplayName("getPublicFeedsByCategory 추가 분기 테스트")
    class GetPublicFeedsByCategoryExtraTest {

        @Test
        @DisplayName("page > 0이면 Featured 피드를 추가하지 않는다")
        void getPublicFeedsByCategory_pageGreaterThanZero_noFeatured() {
            // given
            Long categoryId = 1L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId)).thenReturn(List.of(99L));
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when - page=1 (첫 페이지 아님)
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(categoryId, TEST_USER_ID, 1, 10);

            // then - featured는 첫 페이지에만 적용
            assertThat(result.getContent()).hasSize(1);
            // findByIdIn이 호출되지 않음 (featuredFeedIds가 비어있지 않아도 page>0이면 featured 추가 안됨)
        }

        @Test
        @DisplayName("combined 피드가 size를 초과하면 잘라낸다")
        void getPublicFeedsByCategory_oversizedCombined_truncated() {
            // given
            Long categoryId = 1L;
            // 5개 featured + 5개 normal → size=5 초과
            List<ActivityFeed> featuredFeeds = new java.util.ArrayList<>();
            List<Long> featuredIds = new java.util.ArrayList<>();
            for (int i = 1; i <= 5; i++) {
                ActivityFeed f = createTestFeed((long) i, TEST_USER_ID);
                featuredFeeds.add(f);
                featuredIds.add((long) i);
            }
            // normal 피드 1개 (duplicate 아닌 것)
            ActivityFeed normalFeed = createTestFeed(10L, OTHER_USER_ID);
            Page<ActivityFeed> normalPage = new PageImpl<>(List.of(normalFeed));

            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId)).thenReturn(featuredIds);
            when(activityFeedRepository.findByIdIn(featuredIds)).thenReturn(featuredFeeds);
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(normalPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when - size=5
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(categoryId, TEST_USER_ID, 0, 5);

            // then - 5개로 제한됨
            assertThat(result.getContent()).hasSize(5);
        }
    }

    @Nested
    @DisplayName("searchFeedsByCategory 분기 테스트")
    class SearchFeedsByCategoryExtraTest {

        @Test
        @DisplayName("유효하지 않은 카테고리로 피드 검색 시 빈 결과 반환")
        void searchFeedsByCategory_invalidCategory_returnsEmpty() {
            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.searchFeedsByCategory(
                            "키워드", "INVALID_CATEGORY", TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).isEmpty();
            org.mockito.Mockito.verify(activityFeedRepository, org.mockito.Mockito.never())
                    .searchByKeywordAndCategory(any(), anyList(), anyList(), any());
        }
    }

    // ==================== 새로 추가된 테스트 ====================

    @Nested
    @DisplayName("searchFeedsForAdmin 테스트")
    class SearchFeedsForAdminTest {

        @Test
        @DisplayName("모든 파라미터가 null인 경우 전체 검색을 수행한다")
        void searchFeedsForAdmin_allParamsNull() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.searchFeedsForAdmin(
                            eq(null), eq(null), eq(null), eq(null), eq(null), any(Pageable.class)))
                    .thenReturn(feedPage);

            // when
            FeedAdminPageResponse result =
                    feedQueryService.searchFeedsForAdmin(
                            null, null, null, null, null, 0, 10, null, null);

            // then
            assertThat(result).isNotNull();
            assertThat(result.content()).hasSize(1);
        }

        @Test
        @DisplayName("activityType과 visibility 파라미터가 있으면 enum으로 변환하여 검색한다")
        void searchFeedsForAdmin_withActivityTypeAndVisibility() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.searchFeedsForAdmin(
                            eq(ActivityType.MISSION_COMPLETED),
                            eq(FeedVisibility.PUBLIC),
                            eq(TEST_USER_ID),
                            eq(1L),
                            eq("keyword"),
                            any(Pageable.class)))
                    .thenReturn(feedPage);

            // when
            FeedAdminPageResponse result =
                    feedQueryService.searchFeedsForAdmin(
                            "MISSION_COMPLETED",
                            "PUBLIC",
                            TEST_USER_ID,
                            1L,
                            "keyword",
                            0,
                            10,
                            "id",
                            "ASC");

            // then
            assertThat(result).isNotNull();
            assertThat(result.content()).hasSize(1);
        }

        @Test
        @DisplayName("sortDirection이 ASC이면 오름차순 정렬을 적용한다")
        void searchFeedsForAdmin_sortAscending() {
            // given
            Page<ActivityFeed> feedPage = new PageImpl<>(Collections.emptyList());
            when(activityFeedRepository.searchFeedsForAdmin(
                            any(), any(), any(), any(), any(), any(Pageable.class)))
                    .thenReturn(feedPage);

            // when
            FeedAdminPageResponse result =
                    feedQueryService.searchFeedsForAdmin(
                            null, null, null, null, null, 0, 10, "createdAt", "ASC");

            // then
            assertThat(result).isNotNull();
            verify(activityFeedRepository)
                    .searchFeedsForAdmin(any(), any(), any(), any(), any(), any(Pageable.class));
        }

        @Test
        @DisplayName("sortDirection이 DESC이면 내림차순 정렬을 적용한다")
        void searchFeedsForAdmin_sortDescending() {
            // given
            Page<ActivityFeed> feedPage = new PageImpl<>(Collections.emptyList());
            when(activityFeedRepository.searchFeedsForAdmin(
                            any(), any(), any(), any(), any(), any(Pageable.class)))
                    .thenReturn(feedPage);

            // when
            FeedAdminPageResponse result =
                    feedQueryService.searchFeedsForAdmin(
                            null, null, null, null, null, 0, 10, "createdAt", "DESC");

            // then
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("sortBy가 null이면 기본 정렬 기준 id를 사용한다")
        void searchFeedsForAdmin_sortByNull_defaultsToId() {
            // given
            Page<ActivityFeed> feedPage = new PageImpl<>(Collections.emptyList());
            when(activityFeedRepository.searchFeedsForAdmin(
                            any(), any(), any(), any(), any(), any(Pageable.class)))
                    .thenReturn(feedPage);

            // when — sortBy=null, sortDirection=ASC
            FeedAdminPageResponse result =
                    feedQueryService.searchFeedsForAdmin(
                            null, null, null, null, null, 0, 10, null, "ASC");

            // then
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("sortDirection이 null이면 DESC(기본값)으로 처리한다")
        void searchFeedsForAdmin_sortDirectionNull_defaultsToDesc() {
            // given
            Page<ActivityFeed> feedPage = new PageImpl<>(Collections.emptyList());
            when(activityFeedRepository.searchFeedsForAdmin(
                            any(), any(), any(), any(), any(), any(Pageable.class)))
                    .thenReturn(feedPage);

            // when — sortDirection=null → else 분기(DESC)
            FeedAdminPageResponse result =
                    feedQueryService.searchFeedsForAdmin(
                            null, null, null, null, null, 0, 10, "id", null);

            // then
            assertThat(result).isNotNull();
        }
    }

    @Nested
    @DisplayName("getFilteredFeeds 테스트")
    class GetFilteredFeedsTest {

        @Test
        @DisplayName("searchType이 null이면 전체 공개 피드를 반환한다")
        void getFilteredFeeds_searchTypeNull_returnsPublic() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(null, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result).isNotNull();
            verify(activityFeedRepository)
                    .findAccessibleFeeds(any(), any(), any(), anyList(), any(Pageable.class));
        }

        @Test
        @DisplayName("userId가 null이면 전체 공개 피드를 반환한다")
        void getFilteredFeeds_userIdNull_returnsPublic() {
            // given
            Page<ActivityFeed> feedPage = new PageImpl<>(Collections.emptyList());

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(FeedSearchType.ALL, null, 0, 10, null);

            // then
            assertThat(result).isNotNull();
            verify(activityFeedRepository)
                    .findAccessibleFeeds(any(), any(), any(), anyList(), any(Pageable.class));
        }

        @Test
        @DisplayName("searchType=ALL이면 전체 공개 피드를 반환한다")
        void getFilteredFeeds_searchTypeAll() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.ALL, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(activityFeedRepository)
                    .findAccessibleFeeds(any(), any(), any(), anyList(), any(Pageable.class));
        }

        @Test
        @DisplayName("LUT-559: searchType=FRIENDS이고 친구가 없으면 빈 페이지 — 본인 친구공개 피드는 노출되지 않는다")
        void getFilteredFeeds_searchTypeFriends_noFriends_returnsEmpty() {
            // given
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.FRIENDS, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).isEmpty();
            assertThat(result.getTotalElements()).isZero();
            verify(activityFeedRepository, never())
                    .findFriendsFeeds(anyList(), any(Pageable.class));
        }

        @Test
        @DisplayName("LUT-559: searchType=FRIENDS이고 친구가 있으면 친구 피드만 — friendIds 에 본인은 없다")
        void getFilteredFeeds_searchTypeFriends_withFriends_excludesSelf() {
            // given
            List<String> friendIds = List.of("friend-1", "friend-2");
            ActivityFeed feed = createTestFeed(1L, "friend-1");
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(userQueryFacadeService.getFriendIds(TEST_USER_ID)).thenReturn(friendIds);
            when(activityFeedRepository.findFriendsFeeds(eq(friendIds), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.FRIENDS, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(activityFeedRepository)
                    .findFriendsFeeds(
                            argThat(ids -> ids.equals(friendIds) && !ids.contains(TEST_USER_ID)),
                            any(Pageable.class));
        }

        @Test
        @DisplayName("LUT-559: 친구 ID 목록에 본인이 섞여 와도 제거하고 조회한다 (방어)")
        void getFilteredFeeds_searchTypeFriends_selfInFriendIds_isRemoved() {
            // given
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(List.of("friend-1", TEST_USER_ID));
            when(activityFeedRepository.findFriendsFeeds(anyList(), any(Pageable.class)))
                    .thenReturn(Page.empty());

            // when
            feedQueryService.getFilteredFeeds(FeedSearchType.FRIENDS, TEST_USER_ID, 0, 10, null);

            // then
            verify(activityFeedRepository)
                    .findFriendsFeeds(eq(List.of("friend-1")), any(Pageable.class));
        }

        @Test
        @DisplayName("LUT-559: 친구 ID 목록이 본인만이면 빈 페이지 (조회 생략)")
        void getFilteredFeeds_searchTypeFriends_onlySelf_returnsEmpty() {
            // given
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(List.of(TEST_USER_ID));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.FRIENDS, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).isEmpty();
            verify(activityFeedRepository, never())
                    .findFriendsFeeds(anyList(), any(Pageable.class));
        }

        @Test
        @DisplayName("searchType=GUILD이고 소속 길드가 없으면 빈 페이지를 반환한다")
        void getFilteredFeeds_searchTypeGuild_noGuilds_returnsEmpty() {
            // given
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.GUILD, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).isEmpty();
            verify(activityFeedRepository, never())
                    .findGuildOnlyFeedsByGuildIds(anyList(), anyList(), any(Pageable.class));
        }

        @Test
        @DisplayName("searchType=GUILD이고 소속 길드가 있으면 길드 피드를 반환한다")
        void getFilteredFeeds_searchTypeGuild_withGuilds() {
            // given
            Long guildId = 10L;
            GuildMembershipInfo membership =
                    new GuildMembershipInfo(guildId, "테스트길드", null, 1, false, false);
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(membership));
            when(activityFeedRepository.findGuildOnlyFeedsByGuildIds(
                            eq(List.of(guildId)), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.GUILD, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            // LUT-559: 본인은 차단 센티널과 함께 NOT IN 제외 목록에 들어간다
            verify(activityFeedRepository)
                    .findGuildOnlyFeedsByGuildIds(
                            eq(List.of(guildId)),
                            argThat(
                                    excluded ->
                                            excluded.contains(TEST_USER_ID)
                                                    && excluded.contains("__none__")),
                            any(Pageable.class));
        }

        @Test
        @DisplayName("LUT-559: searchType=GUILD 제외 목록은 차단 유저 + 본인이다")
        void getFilteredFeeds_searchTypeGuild_excludesBlockedAndSelf() {
            // given
            GuildMembershipInfo membership =
                    new GuildMembershipInfo(10L, "테스트길드", null, 1, false, false);
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(membership));
            when(userQueryFacadeService.getBlockedUserIds(TEST_USER_ID))
                    .thenReturn(List.of("blocked-1"));
            when(activityFeedRepository.findGuildOnlyFeedsByGuildIds(
                            anyList(), anyList(), any(Pageable.class)))
                    .thenReturn(Page.empty());

            // when
            feedQueryService.getFilteredFeeds(FeedSearchType.GUILD, TEST_USER_ID, 0, 10, null);

            // then
            verify(activityFeedRepository)
                    .findGuildOnlyFeedsByGuildIds(
                            eq(List.of(10L)),
                            argThat(
                                    excluded ->
                                            excluded.containsAll(List.of("blocked-1", TEST_USER_ID))
                                                    && !excluded.contains("__none__")),
                            any(Pageable.class));
        }

        @Test
        @DisplayName("searchType=MINE이면 내 공개 피드를 반환한다")
        void getFilteredFeeds_searchTypeMine() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findPublicFeedsByUserId(
                            eq(TEST_USER_ID), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.MINE, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(activityFeedRepository)
                    .findPublicFeedsByUserId(eq(TEST_USER_ID), any(Pageable.class));
        }

        @Test
        @DisplayName("QA-139: searchType=MINE 응답에도 다중 이미지(imageUrls)가 포함된다")
        void getFilteredFeeds_searchTypeMine_includesMultipleImageUrls() {
            // given
            Long feedId = 7L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            io.pinkspider.leveluptogethermvp.feedservice.domain.entity.ActivityFeedImage img1 =
                    io.pinkspider.leveluptogethermvp.feedservice.domain.entity.ActivityFeedImage
                            .builder()
                            .feed(feed)
                            .imageUrl("https://cdn/x.jpg")
                            .sortOrder(0)
                            .build();
            io.pinkspider.leveluptogethermvp.feedservice.domain.entity.ActivityFeedImage img2 =
                    io.pinkspider.leveluptogethermvp.feedservice.domain.entity.ActivityFeedImage
                            .builder()
                            .feed(feed)
                            .imageUrl("https://cdn/y.jpg")
                            .sortOrder(1)
                            .build();

            when(activityFeedRepository.findPublicFeedsByUserId(
                            eq(TEST_USER_ID), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
            when(activityFeedImageRepository.findByFeedIdInOrderBySortOrder(anyList()))
                    .thenReturn(List.of(img1, img2));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.MINE, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getImageUrls())
                    .containsExactly("https://cdn/x.jpg", "https://cdn/y.jpg");
        }
    }

    @Nested
    @DisplayName("getFeed 추가 분기 테스트")
    class GetFeedAdditionalTest {

        @Test
        @DisplayName("현재 유저가 피드 작성자이면 isMyFeed=true를 반환한다")
        void getFeed_isMyFeed_true() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(feedId, TEST_USER_ID)).thenReturn(true);
            when(reportService.isUnderReview(any(), anyString())).thenReturn(false);

            // when
            ActivityFeedResponse result = feedQueryService.getFeed(feedId, TEST_USER_ID, null);

            // then
            assertThat(result.isMyFeed()).isTrue();
            assertThat(result.isLikedByMe()).isTrue();
        }

        @Test
        @DisplayName("현재 유저가 피드 작성자가 아니면 isMyFeed=false를 반환한다")
        void getFeed_isMyFeed_false() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(false);
            when(reportService.isUnderReview(any(), anyString())).thenReturn(false);

            // when
            ActivityFeedResponse result = feedQueryService.getFeed(feedId, TEST_USER_ID, null);

            // then
            assertThat(result.isMyFeed()).isFalse();
        }
    }

    @Nested
    @DisplayName("enrichFeeds lambda 분기 테스트")
    class EnrichFeedsLambdaTest {

        @Test
        @DisplayName("enrichFeeds에서 피드 작성자와 현재 유저가 같으면 isMyFeed=true로 매핑된다")
        void enrichFeeds_isMyFeed_true_viaGetFilteredFeedsMine() {
            // given
            ActivityFeed myFeed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(myFeed));

            when(activityFeedRepository.findPublicFeedsByUserId(
                            eq(TEST_USER_ID), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(List.of(1L)); // 좋아요한 피드
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.MINE, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).isMyFeed()).isTrue();
            assertThat(result.getContent().get(0).isLikedByMe()).isTrue();
        }

        @Test
        @DisplayName("enrichFeeds에서 신고 처리중인 피드는 isUnderReview=true로 설정된다")
        void enrichFeeds_underReview_true_viaFriendsFeeds() {
            // given
            List<String> friendIds = List.of("friend-1");
            ActivityFeed feed = createTestFeed(5L, "friend-1");
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(userQueryFacadeService.getFriendIds(TEST_USER_ID)).thenReturn(friendIds);
            // LUT-559: friendIds 는 친구만 (본인 미포함)
            when(activityFeedRepository.findFriendsFeeds(eq(friendIds), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("5", true);
            when(reportService.isUnderReviewBatch(any(), anyList())).thenReturn(underReviewMap);

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.FRIENDS, TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isTrue();
        }

        @Test
        @DisplayName("enrichFeeds에서 userId가 null이면 isMyFeed=false로 매핑된다")
        void enrichFeeds_userId_null_isMyFeed_false() {
            // given — getFilteredFeeds(null, null) → null/null 분기로 getPublicFeeds() 호출
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(createTestFeed(1L, TEST_USER_ID)));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(null, null, 0, 10, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            // currentUserId=null → isMyFeed 평가 시 null!=null이면 false
            assertThat(result.getContent().get(0).isMyFeed()).isFalse();
        }
    }

    @Nested
    @DisplayName("translateComment 분기 테스트 (비기본 언어)")
    class TranslateCommentNonDefaultLocaleTest {

        @Test
        @DisplayName("비기본 언어이고 삭제되지 않은 댓글은 번역 서비스를 호출한다")
        void getComments_nonDefaultLocale_notDeleted_callsTranslation() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("댓글 내용")
                            .isDeleted(false)
                            .userLevel(3)
                            .build();
            setId(comment, 10L);

            Page<FeedComment> commentPage = new PageImpl<>(List.of(comment));
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    new UserProfileInfo(
                                            TEST_USER_ID, "테스트유저", null, 3, null, null, null)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
            when(translationService.translateContents(any(), anyList(), any()))
                    .thenReturn(Map.of());

            // when
            feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10, "ja");

            // then — ja는 기본 언어(en) 아니므로 배치 번역 호출됨
            verify(translationService)
                    .translateContents(
                            eq(io.pinkspider.global.translation.enums.ContentType.FEED_COMMENT),
                            anyList(),
                            eq("ja"));
        }

        @Test
        @DisplayName("비기본 언어이지만 삭제된 댓글은 번역 서비스를 호출하지 않는다")
        void getComments_nonDefaultLocale_deleted_noTranslation() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment deletedComment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .content("삭제된 댓글")
                            .isDeleted(true)
                            .userLevel(3)
                            .build();
            setId(deletedComment, 11L);

            Page<FeedComment> commentPage = new PageImpl<>(List.of(deletedComment));
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(feedId), anyList(), any(Pageable.class)))
                    .thenReturn(commentPage);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    new UserProfileInfo(
                                            TEST_USER_ID, "테스트유저", null, 3, null, null, null)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            feedQueryService.getComments(feedId, TEST_USER_ID, 0, 10, "ja");

            // then — 삭제된 댓글은 번역 대상에서 빠진다
            verify(translationService)
                    .translateContents(
                            eq(io.pinkspider.global.translation.enums.ContentType.FEED_COMMENT),
                            eq(List.of()),
                            eq("ja"));
        }
    }

    @Nested
    @DisplayName("getFriendsOnlyFeeds 분기 테스트")
    class GetFriendsOnlyFeedsTest {

        @Test
        @DisplayName("LUT-559: 친구 목록이 비어있으면 Repository 를 호출하지 않고 빈 페이지를 돌려준다 (빈 IN 절 방지)")
        void getFriendsOnlyFeeds_emptyFriendIds_returnsEmptyWithoutQuery() {
            // given
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.FRIENDS, TEST_USER_ID, 0, 10, "ko");

            // then
            assertThat(result.getContent()).isEmpty();
            verify(activityFeedRepository, never())
                    .findFriendsFeeds(anyList(), any(Pageable.class));
        }

        @Test
        @DisplayName("LUT-559: 파사드가 null 을 돌려줘도 빈 페이지로 처리한다")
        void getFriendsOnlyFeeds_nullFriendIds_returnsEmpty() {
            // given
            when(userQueryFacadeService.getFriendIds(TEST_USER_ID)).thenReturn(null);

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.FRIENDS, TEST_USER_ID, 0, 10, "ko");

            // then
            assertThat(result.getContent()).isEmpty();
            verify(activityFeedRepository, never())
                    .findFriendsFeeds(anyList(), any(Pageable.class));
        }

        @Test
        @DisplayName("LUT-559: 친구 목록이 있으면 친구 ID 만으로 조회한다 (본인 미포함)")
        void getFriendsOnlyFeeds_withFriends_fetchesFeedsWithoutSelf() {
            // given
            List<String> friendIds = List.of("friend-A");
            ActivityFeed feed = createTestFeed(1L, "friend-A");
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(userQueryFacadeService.getFriendIds(TEST_USER_ID)).thenReturn(friendIds);
            when(activityFeedRepository.findFriendsFeeds(eq(friendIds), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.FRIENDS, TEST_USER_ID, 0, 10, "en");

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getUserId()).isEqualTo("friend-A");
        }
    }

    @Nested
    @DisplayName("getMyGuildFeeds 분기 테스트")
    class GetMyGuildFeedsTest {

        @Test
        @DisplayName("소속 길드가 없으면 빈 페이지를 즉시 반환한다")
        void getMyGuildFeeds_noGuilds_returnsEmpty() {
            // given
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.GUILD, TEST_USER_ID, 0, 10, "ko");

            // then
            assertThat(result.getContent()).isEmpty();
            verify(activityFeedRepository, never())
                    .findGuildOnlyFeedsByGuildIds(anyList(), anyList(), any(Pageable.class));
        }

        @Test
        @DisplayName("소속 길드가 있으면 해당 길드 피드를 조회한다")
        void getMyGuildFeeds_withGuilds_fetchesFeeds() {
            // given
            Long guildId = 7L;
            GuildMembershipInfo membership =
                    new GuildMembershipInfo(guildId, "내길드", null, 2, false, false);
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(List.of(membership));
            when(activityFeedRepository.findGuildOnlyFeedsByGuildIds(
                            eq(List.of(guildId)), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.GUILD, TEST_USER_ID, 0, 10, "en");

            // then
            assertThat(result.getContent()).hasSize(1);
            // LUT-559: 본인 피드는 NOT IN 제외 목록으로 걸러진다
            verify(activityFeedRepository)
                    .findGuildOnlyFeedsByGuildIds(
                            eq(List.of(guildId)),
                            argThat(excluded -> excluded.contains(TEST_USER_ID)),
                            any(Pageable.class));
        }
    }

    @Nested
    @DisplayName("getGuildFeeds 비멤버 분기 테스트")
    class GetGuildFeedsNonMemberTest {

        @Test
        @DisplayName("비멤버는 PUBLIC 피드만 조회된다")
        void getGuildFeeds_nonMember_seesPublicOnly() {
            // given
            Long guildId = 1L;
            ActivityFeed publicFeed = createTestFeed(1L, OTHER_USER_ID);
            Page<ActivityFeed> publicFeedPage = new PageImpl<>(List.of(publicFeed));

            // 현재 유저는 해당 길드의 멤버가 아님
            when(guildQueryFacadeService.getUserGuildMemberships(TEST_USER_ID))
                    .thenReturn(Collections.emptyList());
            when(activityFeedRepository.findPublicFeedsByGuildId(
                            eq(guildId), anyList(), any(Pageable.class)))
                    .thenReturn(publicFeedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getGuildFeeds(guildId, TEST_USER_ID, 0, 10);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(activityFeedRepository)
                    .findPublicFeedsByGuildId(eq(guildId), anyList(), any(Pageable.class));
            verify(activityFeedRepository, never())
                    .findGuildFeeds(eq(guildId), anyList(), any(Pageable.class));
        }
    }

    @Nested
    @DisplayName("LUT-255 다국어")
    class LocaleUserTitleTest {

        private UserTitleDto titleDto(
                String userId, String name, String nameEn, TitlePosition position) {
            return new UserTitleDto(
                    1L,
                    userId,
                    1L,
                    name,
                    nameEn,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    TitleRarity.COMMON,
                    position,
                    "#FFFFFF",
                    null,
                    true,
                    position,
                    java.time.LocalDateTime.now());
        }

        @Test
        @DisplayName("locale=en이면 응답의 userTitle이 장착 칭호 기반 영어 조합으로 교체된다")
        void getPublicFeeds_localeEn_replacesUserTitleWithEnglishCombined() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setUserTitle("용감한 전사"); // 작성 시점 한국어 스냅샷
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    List.of(
                                            titleDto(
                                                    TEST_USER_ID,
                                                    "용감한",
                                                    "Brave",
                                                    TitlePosition.LEFT),
                                            titleDto(
                                                    TEST_USER_ID,
                                                    "전사",
                                                    "Warrior",
                                                    TitlePosition.RIGHT))));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "en");

            // then
            assertThat(result.getContent().get(0).getUserTitle()).isEqualTo("Brave Warrior");
        }

        @Test
        @DisplayName("locale=ko이면 스냅샷을 유지하고 facade를 호출하지 않는다")
        void getPublicFeeds_localeKo_keepsSnapshotAndSkipsFacade() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setUserTitle("용감한 전사");
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "ko");

            // then
            assertThat(result.getContent().get(0).getUserTitle()).isEqualTo("용감한 전사");
            verify(gamificationQueryFacadeService, never()).getEquippedTitlesByUserIds(anyList());
        }

        @Test
        @DisplayName("장착 칭호가 없는 유저는 스냅샷을 유지한다")
        void getPublicFeeds_noEquippedTitle_keepsSnapshot() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setUserTitle("용감한 전사");
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(Map.of());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "en");

            // then
            assertThat(result.getContent().get(0).getUserTitle()).isEqualTo("용감한 전사");
        }

        // LUT-274: 웹은 user_left_title / user_right_title 로 렌더하므로 (좌/우 개별 rarity 색상)
        // 조합명(userTitle)만 교체하면 화면에는 여전히 한국어 스냅샷이 노출된다.
        @Test
        @DisplayName("LUT-274: locale=en이면 좌/우 칭호명과 rarity도 함께 교체된다")
        void getPublicFeeds_localeEn_replacesLeftRightTitlesToo() {
            // given — 작성 시점 한국어 좌/우 스냅샷
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setUserTitle("용감한 전사");
            feed.setUserLeftTitle("용감한");
            feed.setUserRightTitle("전사");
            Page<ActivityFeed> feedPage = new PageImpl<>(List.of(feed));

            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    List.of(
                                            titleDto(
                                                    TEST_USER_ID,
                                                    "용감한",
                                                    "Brave",
                                                    TitlePosition.LEFT),
                                            titleDto(
                                                    TEST_USER_ID,
                                                    "전사",
                                                    "Warrior",
                                                    TitlePosition.RIGHT))));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "en");

            // then — 조합명 + 좌/우 칭호명 + rarity 모두 현재 장착 칭호 기준으로 교체
            ActivityFeedResponse response = result.getContent().get(0);
            assertThat(response.getUserTitle()).isEqualTo("Brave Warrior");
            assertThat(response.getUserLeftTitle()).isEqualTo("Brave");
            assertThat(response.getUserRightTitle()).isEqualTo("Warrior");
            assertThat(response.getUserLeftTitleRarity()).isEqualTo(TitleRarity.COMMON);
            assertThat(response.getUserRightTitleRarity()).isEqualTo(TitleRarity.COMMON);
        }
    }

    // LUT-381: execution_id 는 MissionExecution.id 와 DailyMissionInstance.id 라는 별도 시퀀스가
    // 섞여 있어, executionId 단독 조회는 ID 충돌 시 타인의 피드를 근거로 오판한다.
    @Nested
    @DisplayName("LUT-381: executionId 조회 userId 스코프 테스트")
    class ExecutionIdScopedReadTest {

        @Test
        @DisplayName("getFeedVisibilityByExecutionId 는 userId 로 좁혀 조회한다")
        void getFeedVisibilityByExecutionId_scopedByUserId() {
            ActivityFeed myFeed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            100L, TEST_USER_ID))
                    .thenReturn(Optional.of(myFeed));

            String visibility = feedQueryService.getFeedVisibilityByExecutionId(100L, TEST_USER_ID);

            assertThat(visibility).isEqualTo("PUBLIC");
            verify(activityFeedRepository)
                    .findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(100L, TEST_USER_ID);
        }

        @Test
        @DisplayName("같은 executionId 라도 내 피드가 없으면(타인 피드만 존재) null 을 반환한다")
        void getFeedVisibilityByExecutionId_othersFeedOnly_returnsNull() {
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            100L, TEST_USER_ID))
                    .thenReturn(Optional.empty());

            String visibility = feedQueryService.getFeedVisibilityByExecutionId(100L, TEST_USER_ID);

            assertThat(visibility).isNull();
        }

        @Test
        @DisplayName("findExecutionIdsWithFeed 는 userId 를 Repository 까지 전달한다")
        void findExecutionIdsWithFeed_passesUserIdToRepository() {
            when(activityFeedRepository.findExistingExecutionIdsByExecutionIdIn(
                            List.of(1L, 2L), TEST_USER_ID))
                    .thenReturn(List.of(1L));

            java.util.Set<Long> result =
                    feedQueryService.findExecutionIdsWithFeed(List.of(1L, 2L), TEST_USER_ID);

            assertThat(result).containsExactly(1L);
            verify(activityFeedRepository)
                    .findExistingExecutionIdsByExecutionIdIn(List.of(1L, 2L), TEST_USER_ID);
        }

        @Test
        @DisplayName("findExecutionIdsWithFeed 는 빈 입력이면 Repository 호출 없이 빈 Set 을 반환한다")
        void findExecutionIdsWithFeed_emptyInput_returnsEmptySet() {
            java.util.Set<Long> result =
                    feedQueryService.findExecutionIdsWithFeed(List.of(), TEST_USER_ID);

            assertThat(result).isEmpty();
            verify(activityFeedRepository, never())
                    .findExistingExecutionIdsByExecutionIdIn(anyList(), any());
        }

        @Test
        @DisplayName("findExecutionIdsWithFeed 는 null 입력이면 Repository 호출 없이 빈 Set 을 반환한다")
        void findExecutionIdsWithFeed_nullInput_returnsEmptySet() {
            java.util.Set<Long> result =
                    feedQueryService.findExecutionIdsWithFeed(null, TEST_USER_ID);

            assertThat(result).isEmpty();
            verify(activityFeedRepository, never())
                    .findExistingExecutionIdsByExecutionIdIn(any(), any());
        }
    }

    @Nested
    @DisplayName("분기 보강 테스트")
    class BranchCoverageTest {

        private UserTitleDto titleDto(
                String userId, String name, String nameEn, TitlePosition position) {
            return new UserTitleDto(
                    1L,
                    userId,
                    1L,
                    name,
                    nameEn,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    TitleRarity.COMMON,
                    position,
                    "#FFFFFF",
                    null,
                    true,
                    position,
                    java.time.LocalDateTime.now());
        }

        private FeedComment rootComment(ActivityFeed feed, Long id, String userId) {
            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(userId)
                            .userNickname("nick-" + userId)
                            .content("댓글")
                            .isDeleted(false)
                            .isEdited(false)
                            .build();
            setId(comment, id);
            return comment;
        }

        private FeedComment replyComment(
                ActivityFeed feed, Long id, String userId, FeedComment parent) {
            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(userId)
                            .userNickname("nick-" + userId)
                            .parent(parent)
                            .content("대댓글")
                            .isDeleted(false)
                            .isEdited(false)
                            .build();
            setId(comment, id);
            return comment;
        }

        // ---------- resolveExcludedUserIds ----------

        @Test
        @DisplayName("LUT-367: 차단 목록이 null이면 센티널(__none__)로 조회한다")
        void getPublicFeeds_nullBlockedList_usesSentinel() {
            when(userQueryFacadeService.getBlockedUserIds(TEST_USER_ID)).thenReturn(null);
            when(activityFeedRepository.findAccessibleFeeds(
                            eq(TEST_USER_ID),
                            any(),
                            any(),
                            eq(List.of("__none__")),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            assertThat(result.getContent()).isEmpty();
        }

        @Test
        @DisplayName("LUT-367: 차단 목록이 비어 있으면 센티널(__none__)로 조회한다")
        void getPublicFeeds_emptyBlockedList_usesSentinel() {
            when(userQueryFacadeService.getBlockedUserIds(TEST_USER_ID)).thenReturn(List.of());
            when(activityFeedRepository.findAccessibleFeeds(
                            eq(TEST_USER_ID),
                            any(),
                            any(),
                            eq(List.of("__none__")),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            assertThat(result.getContent()).isEmpty();
        }

        @Test
        @DisplayName("LUT-367: 차단 목록이 있으면 그대로 제외 조건으로 전달한다")
        void getPublicFeeds_blockedList_passedThrough() {
            when(userQueryFacadeService.getBlockedUserIds(TEST_USER_ID))
                    .thenReturn(List.of("blocked-1"));
            when(activityFeedRepository.findAccessibleFeeds(
                            eq(TEST_USER_ID),
                            any(),
                            any(),
                            eq(List.of("blocked-1")),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10);

            assertThat(result.getContent()).isEmpty();
        }

        // ---------- getPublicFeedsByCategory ----------

        @Test
        @DisplayName("Featured 피드 중 비공개 피드는 제외된다")
        void getPublicFeedsByCategory_nonPublicFeatured_excluded() {
            Long categoryId = 1L;
            ActivityFeed privateFeatured = createTestFeed(1L, OTHER_USER_ID);
            privateFeatured.setVisibility(FeedVisibility.PRIVATE);
            ActivityFeed publicFeatured = createTestFeed(2L, OTHER_USER_ID);

            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId))
                    .thenReturn(List.of(1L, 2L));
            when(activityFeedRepository.findByIdIn(List.of(1L, 2L)))
                    .thenReturn(List.of(privateFeatured, publicFeatured));
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(categoryId, TEST_USER_ID, 0, 10);

            assertThat(result.getContent())
                    .extracting(ActivityFeedResponse::getId)
                    .containsExactly(2L);
        }

        @Test
        @DisplayName("Featured ID가 중복되어도 한 번만 추가된다")
        void getPublicFeedsByCategory_duplicateFeaturedIds_addedOnce() {
            Long categoryId = 1L;
            ActivityFeed featured = createTestFeed(1L, OTHER_USER_ID);

            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId))
                    .thenReturn(List.of(1L, 1L));
            // LUT-548: Featured ID 는 조회 전에 중복 제거되므로 [1] 로 한 번만 조회된다
            when(activityFeedRepository.findByIdIn(List.of(1L))).thenReturn(List.of(featured));
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(categoryId, TEST_USER_ID, 0, 10);

            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("좋아요한 카테고리 피드는 likedByMe=true로 매핑된다")
        void getPublicFeedsByCategory_likedFeed_markedLiked() {
            Long categoryId = 1L;
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);

            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId))
                    .thenReturn(Collections.emptyList());
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(List.of(1L));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(categoryId, TEST_USER_ID, 0, 10);

            assertThat(result.getContent().get(0).isLikedByMe()).isTrue();
        }

        // ---------- getUserFeeds ----------

        @Test
        @DisplayName("LUT-367: 차단한 유저의 피드 탭은 빈 페이지를 반환한다")
        void getUserFeeds_blockedTarget_returnsEmptyPage() {
            when(userQueryFacadeService.getBlockedUserIds(TEST_USER_ID))
                    .thenReturn(List.of(OTHER_USER_ID));

            Page<ActivityFeedResponse> result =
                    feedQueryService.getUserFeeds(OTHER_USER_ID, TEST_USER_ID, 0, 10);

            assertThat(result.getContent()).isEmpty();
            verify(activityFeedRepository, never())
                    .findAccessibleFeedsByUserId(any(), any(), any(), any(), any(Pageable.class));
        }

        // ---------- getComments ----------

        @Test
        @DisplayName("루트 댓글이 없으면 빈 페이지를 즉시 반환한다")
        void getComments_noRoots_returnsEmptyPage() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(1L), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(1L, TEST_USER_ID, 0, 10);

            assertThat(result.getContent()).isEmpty();
            verify(feedCommentRepository, never()).findRepliesByParentIds(anyList());
        }

        @Test
        @DisplayName("비로그인 댓글 조회는 좋아요 여부 조회 없이 센티널로 조회한다")
        void getComments_nullUser_skipsLikedLookup() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment root = rootComment(feed, 10L, OTHER_USER_ID);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(1L), eq(List.of("__none__")), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(root)));

            Page<FeedCommentResponse> result = feedQueryService.getComments(1L, null, 0, 10);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsLiked()).isFalse();
            assertThat(result.getContent().get(0).getIsMyComment()).isFalse();
            verify(feedCommentLikeRepository, never()).findLikedCommentIds(any(), anyList());
        }

        @Test
        @DisplayName("LUT-367: 차단한 유저의 대댓글은 트리에서 제외된다")
        void getComments_blockedReplyAuthor_excluded() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment root = rootComment(feed, 10L, OTHER_USER_ID);
            FeedComment blockedReply = replyComment(feed, 11L, "blocked-user", root);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(userQueryFacadeService.getBlockedUserIds(TEST_USER_ID))
                    .thenReturn(List.of("blocked-user"));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(1L), eq(List.of("blocked-user")), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(root)));
            when(feedCommentRepository.findRepliesByParentIds(List.of(10L)))
                    .thenReturn(List.of(blockedReply));

            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(1L, TEST_USER_ID, 0, 10);

            assertThat(result.getContent().get(0).getReplies()).isEmpty();
        }

        @Test
        @DisplayName("삭제된 대댓글은 활성 대댓글 수에서 제외되어 부모가 수정 가능하다")
        void getComments_deletedReply_parentStaysEditable() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment root = rootComment(feed, 10L, TEST_USER_ID);
            FeedComment deletedReply = replyComment(feed, 11L, OTHER_USER_ID, root);
            deletedReply.setIsDeleted(true);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(1L), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(root)));
            when(feedCommentRepository.findRepliesByParentIds(List.of(10L)))
                    .thenReturn(List.of(deletedReply));

            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(1L, TEST_USER_ID, 0, 10);

            FeedCommentResponse parent = result.getContent().get(0);
            assertThat(parent.getIsEditable()).isTrue();
            assertThat(parent.getReplies()).hasSize(1);
            assertThat(parent.getReplies().get(0).getIsDeleted()).isTrue();
            assertThat(parent.getReplies().get(0).getIsEditable()).isFalse();
        }

        @Test
        @DisplayName("내가 쓴 대댓글은 항상 수정 가능하다")
        void getComments_myReply_editable() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment root = rootComment(feed, 10L, OTHER_USER_ID);
            FeedComment myReply = replyComment(feed, 11L, TEST_USER_ID, root);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(1L), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(root)));
            when(feedCommentRepository.findRepliesByParentIds(List.of(10L)))
                    .thenReturn(List.of(myReply));

            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(1L, TEST_USER_ID, 0, 10);

            FeedCommentResponse reply = result.getContent().get(0).getReplies().get(0);
            assertThat(reply.getIsMyComment()).isTrue();
            assertThat(reply.getIsEditable()).isTrue();
        }

        @Test
        @DisplayName("LUT-422: 삭제된 댓글은 장착 칭호가 있어도 칭호·아이템을 노출하지 않는다")
        void getComments_deletedRootWithTitles_hidesTitles() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment deletedRoot = rootComment(feed, 10L, TEST_USER_ID);
            deletedRoot.setIsDeleted(true);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(1L), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(deletedRoot)));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    List.of(
                                            titleDto(
                                                    TEST_USER_ID,
                                                    "용감한",
                                                    "Brave",
                                                    TitlePosition.LEFT))));
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(anyList()))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    List.of(
                                            new EquippedItemRarityDto(
                                                    "EFFECT", TitleRarity.RARE))));

            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(1L, TEST_USER_ID, 0, 10);

            FeedCommentResponse response = result.getContent().get(0);
            assertThat(response.getIsDeleted()).isTrue();
            assertThat(response.getUserLeftTitle()).isNull();
            assertThat(response.getEquippedItemRarities()).isEmpty();
            assertThat(response.getIsEditable()).isFalse();
        }

        @Test
        @DisplayName("LUT-422: 칭호 목록이 null·빈 값인 유저는 칭호 맵에서 제외된다")
        void getComments_nullOrEmptyTitleLists_skipped() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment root1 = rootComment(feed, 10L, TEST_USER_ID);
            FeedComment root2 = rootComment(feed, 11L, OTHER_USER_ID);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(1L), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(root1, root2)));
            Map<String, List<UserTitleDto>> titles = new HashMap<>();
            titles.put(TEST_USER_ID, null);
            titles.put(OTHER_USER_ID, List.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(anyList()))
                    .thenReturn(titles);

            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(1L, TEST_USER_ID, 0, 10);

            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getContent().get(0).getUserLeftTitle()).isNull();
            assertThat(result.getContent().get(1).getUserLeftTitle()).isNull();
        }

        // ---------- getFeed / translateFeed ----------

        @Test
        @DisplayName("비기본 언어(ja)로 피드 상세를 조회하면 번역 서비스를 호출한다")
        void getFeed_nonDefaultLocale_callsTranslation() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(translationService.translateContent(any(), eq(1L), any(), any(), any(), eq("ja")))
                    .thenReturn(
                            io.pinkspider.global.translation.dto.TranslationInfo.notTranslated(
                                    "en"));

            ActivityFeedResponse result = feedQueryService.getFeed(1L, null, "ja");

            assertThat(result).isNotNull();
            verify(translationService)
                    .translateContent(any(), eq(1L), any(), any(), any(), eq("ja"));
        }

        @Test
        @DisplayName("LUT-892: 영어(en)로 피드 상세를 조회해도 원문 언어와 함께 번역을 요청한다")
        void getFeed_englishReader_callsTranslationWithSourceLocale() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            feed.setSourceLocale("ko");
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));

            feedQueryService.getFeed(1L, null, "en");

            verify(translationService)
                    .translateContent(
                            eq(io.pinkspider.global.translation.enums.ContentType.FEED),
                            eq(1L),
                            eq(feed.getTitle()),
                            eq(feed.getDescription()),
                            eq("ko"),
                            eq("en"));
        }

        // ---------- localizeUserTitles / enrichAuthorLiveInfo ----------

        @Test
        @DisplayName("Accept-Language가 공백이면 칭호 다국어 변환을 건너뛴다")
        void getPublicFeeds_blankLocale_skipsLocalization() {
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setUserTitle("용감한 전사");
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "   ");

            assertThat(result.getContent().get(0).getUserTitle()).isEqualTo("용감한 전사");
            verify(gamificationQueryFacadeService, never()).getEquippedTitlesByUserIds(anyList());
        }

        @Test
        @DisplayName("작성자 ID가 없는 피드만 있으면 칭호·아이템·구독 조회를 모두 건너뛴다")
        void getPublicFeeds_nullAuthorIds_skipsAuthorEnrichment() {
            ActivityFeed feed =
                    ActivityFeed.builder()
                            .userId(null)
                            .activityType(ActivityType.MISSION_COMPLETED)
                            .visibility(FeedVisibility.PUBLIC)
                            .likeCount(0)
                            .commentCount(0)
                            .build();
            setId(feed, 1L);
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            Page<ActivityFeedResponse> result = feedQueryService.getPublicFeeds(null, 0, 10, "en");

            assertThat(result.getContent()).hasSize(1);
            verify(gamificationQueryFacadeService, never()).getEquippedTitlesByUserIds(anyList());
            verify(gamificationQueryFacadeService, never())
                    .getEquippedItemRaritiesByUserIds(anyList());
            verify(gamificationQueryFacadeService, never()).getSubscribedUserIds(anyList());
        }

        @Test
        @DisplayName("장착 칭호 목록이 null인 유저는 스냅샷을 유지한다")
        void getPublicFeeds_nullEquippedList_keepsSnapshot() {
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setUserTitle("용감한 전사");
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
            Map<String, List<UserTitleDto>> titles = new HashMap<>();
            titles.put(TEST_USER_ID, null);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(titles);

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "en");

            assertThat(result.getContent().get(0).getUserTitle()).isEqualTo("용감한 전사");
        }

        @Test
        @DisplayName("장착 칭호에 좌/우 위치가 없어 조합명이 null이면 스냅샷을 유지한다")
        void getPublicFeeds_noPositionedTitle_keepsSnapshot() {
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setUserTitle("용감한 전사");
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    List.of(titleDto(TEST_USER_ID, "용감한", "Brave", null))));

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "en");

            assertThat(result.getContent().get(0).getUserTitle()).isEqualTo("용감한 전사");
        }

        @Test
        @DisplayName("비로그인 카테고리 피드 조회는 myFeed=false로 매핑된다")
        void getPublicFeedsByCategory_nullUser_notMyFeed() {
            Long categoryId = 1L;
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            when(adminInternalFeignClient.getFeaturedFeedIds(categoryId))
                    .thenReturn(Collections.emptyList());
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(List.of(categoryId)),
                            any(),
                            any(),
                            any(),
                            anyList(),
                            any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategory(categoryId, null, 0, 10);

            assertThat(result.getContent().get(0).isMyFeed()).isFalse();
            assertThat(result.getContent().get(0).isLikedByMe()).isFalse();
        }

        @Test
        @DisplayName("내 최상위 댓글에 활성 대댓글이 있으면 수정 불가하다")
        void getComments_myRootWithActiveReply_notEditable() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment myRoot = rootComment(feed, 10L, TEST_USER_ID);
            FeedComment reply = replyComment(feed, 11L, OTHER_USER_ID, myRoot);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findRootCommentsByFeedIdExcluding(
                            eq(1L), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(myRoot)));
            when(feedCommentRepository.findRepliesByParentIds(List.of(10L)))
                    .thenReturn(List.of(reply));

            Page<FeedCommentResponse> result =
                    feedQueryService.getComments(1L, TEST_USER_ID, 0, 10);

            FeedCommentResponse root = result.getContent().get(0);
            assertThat(root.getIsMyComment()).isTrue();
            assertThat(root.getIsEditable()).isFalse();
        }

        @Test
        @DisplayName("장착 칭호 목록이 비어 있는 유저는 스냅샷을 유지한다")
        void getPublicFeeds_emptyEquippedList_keepsSnapshot() {
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setUserTitle("용감한 전사");
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(Map.of(TEST_USER_ID, List.of()));

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "en");

            assertThat(result.getContent().get(0).getUserTitle()).isEqualTo("용감한 전사");
        }

        @Test
        @DisplayName("장착 칭호 조합명이 공백이면 스냅샷을 유지한다")
        void getPublicFeeds_blankCombinedName_keepsSnapshot() {
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setUserTitle("용감한 전사");
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    List.of(
                                            titleDto(
                                                    TEST_USER_ID,
                                                    "   ",
                                                    null,
                                                    TitlePosition.LEFT))));

            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeeds(TEST_USER_ID, 0, 10, "en");

            assertThat(result.getContent().get(0).getUserTitle()).isEqualTo("용감한 전사");
        }
    }

    @Nested
    @DisplayName("LUT-548: 복수 카테고리 공개 피드 조회")
    class GetPublicFeedsByCategoriesTest {

        @Test
        @DisplayName("선택 카테고리들을 IN 조건으로 한 번에 조회하고 Featured 는 카테고리 순서대로 합친다")
        void getPublicFeedsByCategories_unionFeaturedAcrossCategories() {
            // given
            List<Long> categoryIds = List.of(1L, 2L);
            ActivityFeed featuredA = createTestFeed(11L, TEST_USER_ID);
            ActivityFeed featuredB = createTestFeed(22L, OTHER_USER_ID);
            ActivityFeed normal = createTestFeed(33L, OTHER_USER_ID);

            when(adminInternalFeignClient.getFeaturedFeedIds(1L)).thenReturn(List.of(11L, 22L));
            when(adminInternalFeignClient.getFeaturedFeedIds(2L)).thenReturn(List.of(22L));
            when(activityFeedRepository.findByIdIn(List.of(11L, 22L)))
                    .thenReturn(List.of(featuredA, featuredB));
            when(activityFeedRepository.findAccessibleFeedsByCategoryIds(
                            eq(categoryIds), any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(normal)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategories(
                            categoryIds, TEST_USER_ID, 0, 10, null);

            // then — featured 11, 22(중복 1회) + 일반 33
            assertThat(result.getContent())
                    .extracting(ActivityFeedResponse::getId)
                    .containsExactly(11L, 22L, 33L);
        }

        @Test
        @DisplayName("빈 카테고리 목록은 전체 공개 피드 조회로 폴백한다")
        void getPublicFeedsByCategories_empty_fallsBackToAll() {
            // given
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findAccessibleFeeds(
                            any(), any(), any(), anyList(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(feed)));
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getPublicFeedsByCategories(
                            List.of(), TEST_USER_ID, 0, 10, null);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(adminInternalFeignClient, never()).getFeaturedFeedIds(any());
        }
    }

    @Nested
    @DisplayName("LUT-560: 미션 카테고리명(mission_category_name) enrich 테스트")
    class MissionCategoryNameEnrichTest {

        private ActivityFeed createMissionFeed(Long id, Long categoryId) {
            ActivityFeed feed =
                    ActivityFeed.builder()
                            .userId(TEST_USER_ID)
                            .userNickname("테스트유저")
                            .userLevel(5)
                            .activityType(ActivityType.MISSION_COMPLETED)
                            .title("미션 피드 " + id)
                            .visibility(FeedVisibility.PUBLIC)
                            .categoryId(categoryId)
                            .likeCount(0)
                            .commentCount(0)
                            .build();
            setId(feed, id);
            return feed;
        }

        private io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse
                category(long id, String name, String nameEn, String nameJa) {
            return io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse
                    .builder()
                    .id(id)
                    .name(name)
                    .nameEn(nameEn)
                    .nameJa(nameJa)
                    .build();
        }

        private void stubListEnrich(Page<ActivityFeed> feedPage) {
            when(activityFeedRepository.findPublicFeedsByUserId(
                            eq(TEST_USER_ID), any(Pageable.class)))
                    .thenReturn(feedPage);
            when(feedLikeRepository.findLikedFeedIds(eq(TEST_USER_ID), anyList()))
                    .thenReturn(Collections.emptyList());
            when(reportService.isUnderReviewBatch(any(), anyList()))
                    .thenReturn(Collections.emptyMap());
        }

        @Test
        @DisplayName(
                "목록: 페이지의 category_id 를 중복 제거해 1회 조회하고 Accept-Language 로 번역된 이름을 채운다 — 비미션 피드는"
                        + " null")
        void list_enrichesTranslatedNames_onceForDistinctIds() {
            // given
            ActivityFeed workout1 = createMissionFeed(1L, 1L);
            ActivityFeed workout2 = createMissionFeed(2L, 1L);
            ActivityFeed achievement = createMissionFeed(3L, null);
            stubListEnrich(new PageImpl<>(List.of(workout1, workout2, achievement)));
            when(missionCategoryService.getCategoriesByIds(List.of(1L)))
                    .thenReturn(List.of(category(1L, "운동", "Workout", "運動")));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.MINE, TEST_USER_ID, 0, 10, "en");

            // then
            assertThat(result.getContent())
                    .extracting(ActivityFeedResponse::getMissionCategoryName)
                    .containsExactly("Workout", "Workout", null);
            verify(missionCategoryService).getCategoriesByIds(List.of(1L));
        }

        @Test
        @DisplayName("목록: 미션 피드가 하나도 없으면 카테고리 조회를 하지 않는다")
        void list_noCategoryIds_skipsLookup() {
            // given
            stubListEnrich(new PageImpl<>(List.of(createMissionFeed(1L, null))));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.MINE, TEST_USER_ID, 0, 10, "en");

            // then
            assertThat(result.getContent().get(0).getMissionCategoryName()).isNull();
            verify(missionCategoryService, never()).getCategoriesByIds(anyList());
        }

        @Test
        @DisplayName("목록: 카테고리 조회가 실패해도 피드 응답은 유지되고 이름만 비운다 (표시 부가 정보)")
        void list_lookupFails_keepsFeedsWithoutName() {
            // given
            stubListEnrich(new PageImpl<>(List.of(createMissionFeed(1L, 1L))));
            when(missionCategoryService.getCategoriesByIds(anyList()))
                    .thenThrow(new RuntimeException("meta db down"));

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.MINE, TEST_USER_ID, 0, 10, "en");

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getMissionCategoryName()).isNull();
        }

        @Test
        @DisplayName("목록: 메타에 없는 category_id 는 null 로 둔다")
        void list_unknownCategoryId_isNull() {
            // given
            stubListEnrich(new PageImpl<>(List.of(createMissionFeed(1L, 999L))));
            when(missionCategoryService.getCategoriesByIds(List.of(999L))).thenReturn(List.of());

            // when
            Page<ActivityFeedResponse> result =
                    feedQueryService.getFilteredFeeds(
                            FeedSearchType.MINE, TEST_USER_ID, 0, 10, "ko");

            // then
            assertThat(result.getContent().get(0).getMissionCategoryName()).isNull();
        }

        @Test
        @DisplayName("상세: Accept-Language=ja 면 일본어 이름, 없는 언어는 한국어 기본값")
        void detail_translatedByAcceptLanguage() {
            // given
            ActivityFeed feed = createMissionFeed(7L, 2L);
            when(activityFeedRepository.findById(7L)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(7L, TEST_USER_ID)).thenReturn(false);
            when(missionCategoryService.getCategoriesByIds(List.of(2L)))
                    .thenReturn(List.of(category(2L, "공부", "Study", "勉強")));

            // when
            ActivityFeedResponse ja = feedQueryService.getFeed(7L, TEST_USER_ID, "ja");
            ActivityFeedResponse ar = feedQueryService.getFeed(7L, TEST_USER_ID, "ar");

            // then
            assertThat(ja.getMissionCategoryName()).isEqualTo("勉強");
            assertThat(ar.getMissionCategoryName()).isEqualTo("공부");
        }

        @Test
        @DisplayName("상세: 비미션 피드(category_id null)는 조회 없이 null")
        void detail_nonMissionFeed_isNull() {
            // given
            ActivityFeed feed = createMissionFeed(8L, null);
            when(activityFeedRepository.findById(8L)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.existsByFeedIdAndUserId(8L, TEST_USER_ID)).thenReturn(false);

            // when
            ActivityFeedResponse result = feedQueryService.getFeed(8L, TEST_USER_ID, "ko");

            // then
            assertThat(result.getMissionCategoryName()).isNull();
            verify(missionCategoryService, never()).getCategoriesByIds(anyList());
        }
    }
}
