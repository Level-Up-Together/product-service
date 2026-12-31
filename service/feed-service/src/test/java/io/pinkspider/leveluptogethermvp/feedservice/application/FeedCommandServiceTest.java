package io.pinkspider.leveluptogethermvp.feedservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.LikeTargetType;
import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.event.FeedCommentDeletedEvent;
import io.pinkspider.global.event.FeedCommentLikedEvent;
import io.pinkspider.global.event.FeedCommentReplyEvent;
import io.pinkspider.global.event.FeedLikedEvent;
import io.pinkspider.global.event.FeedUnlikedEvent;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.DetailedTitleInfoDto;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.GivenLikeProgressDto;
import io.pinkspider.global.facade.dto.TitleInfoDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.ActivityFeedResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.CreateFeedRequest;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentLikeResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentRequest;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentUpdateRequest;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedLikeResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.GivenLikeResponse;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FeedCommandServiceTest {

    @Mock private ActivityFeedRepository activityFeedRepository;

    @Mock
    private io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedImageRepository
            activityFeedImageRepository;

    @Mock private FeedLikeRepository feedLikeRepository;

    @Mock private FeedCommentRepository feedCommentRepository;

    @Mock private FeedCommentLikeRepository feedCommentLikeRepository;

    @Mock private UserQueryFacade userQueryFacadeService;

    @Mock private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    @Mock private FeedAccessChecker feedAccessChecker;

    @InjectMocks private FeedCommandService feedCommandService;

    private static final String TEST_USER_ID = "test-user-123";
    private static final String OTHER_USER_ID = "other-user-456";
    private static final DetailedTitleInfoDto EMPTY_DETAILED_TITLE =
            new DetailedTitleInfoDto(null, null, null, null, null, null);

    private CreateFeedRequest createTestFeedRequest() {
        CreateFeedRequest request = new CreateFeedRequest();
        TestReflectionUtils.setField(request, "activityType", ActivityType.MISSION_SHARED);
        TestReflectionUtils.setField(request, "title", "테스트 피드");
        TestReflectionUtils.setField(request, "description", "테스트 설명");
        return request;
    }

    private FeedCommentRequest createTestCommentRequest(String content) {
        FeedCommentRequest request = new FeedCommentRequest();
        TestReflectionUtils.setField(request, "content", content);
        return request;
    }

    private FeedCommentRequest createTestReplyRequest(String content, Long parentId) {
        FeedCommentRequest request = new FeedCommentRequest();
        TestReflectionUtils.setField(request, "content", content);
        TestReflectionUtils.setField(request, "parentId", parentId);
        return request;
    }

    /** LUT-428: 작성/수정 응답 채움 검증용 장착 칭호 DTO */
    private UserTitleDto equippedTitleDto(
            String userId, String name, String nameEn, TitleRarity rarity, TitlePosition position) {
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

    private FeedCommentUpdateRequest createTestUpdateRequest(String content) {
        FeedCommentUpdateRequest request = new FeedCommentUpdateRequest();
        TestReflectionUtils.setField(request, "content", content);
        return request;
    }

    private FeedComment createTestComment(
            Long id, ActivityFeed feed, String userId, FeedComment parent) {
        FeedComment comment =
                FeedComment.builder()
                        .feed(feed)
                        .userId(userId)
                        .userNickname("nickname-" + userId)
                        .content("기존 댓글")
                        .parent(parent)
                        .isDeleted(false)
                        .isEdited(false)
                        .build();
        setId(comment, id);
        return comment;
    }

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
    @DisplayName("createActivityFeed 테스트")
    class CreateActivityFeedTest {

        @Test
        @DisplayName("시스템 활동 피드를 생성한다")
        void createActivityFeed_success() {
            // given
            ActivityFeed savedFeed = createTestFeed(1L, TEST_USER_ID);
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(savedFeed);

            // when
            ActivityFeed result =
                    feedCommandService.createActivityFeed(
                            TEST_USER_ID,
                            "테스트유저",
                            "https://example.com/profile.jpg",
                            5,
                            "테스트칭호",
                            TitleRarity.RARE,
                            "#FFFFFF",
                            ActivityType.MISSION_COMPLETED,
                            "미션 완료",
                            "설명",
                            "MISSION",
                            1L,
                            "테스트미션",
                            FeedVisibility.PUBLIC,
                            null,
                            null,
                            null);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(1L);
            verify(activityFeedRepository).save(any(ActivityFeed.class));
        }
    }

    @Nested
    @DisplayName("createFeed 테스트")
    class CreateFeedTest {

        @Test
        @DisplayName("사용자가 직접 피드를 생성한다")
        void createFeed_success() {
            // given
            ActivityFeed savedFeed = createTestFeed(1L, TEST_USER_ID);
            CreateFeedRequest request = createTestFeedRequest();

            when(userQueryFacadeService.userExistsById(TEST_USER_ID)).thenReturn(true);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(
                                    TEST_USER_ID,
                                    "테스트유저",
                                    "https://example.com/profile.jpg",
                                    5,
                                    null,
                                    null,
                                    null));
            when(gamificationQueryFacadeService.getCombinedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(new TitleInfoDto("초보 모험가", TitleRarity.COMMON, "#FFFFFF"));
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(savedFeed);

            // when
            ActivityFeedResponse result = feedCommandService.createFeed(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            verify(userQueryFacadeService).userExistsById(TEST_USER_ID);
            verify(activityFeedRepository).save(any(ActivityFeed.class));
        }

        @Test
        @DisplayName("존재하지 않는 사용자가 피드 생성 시 예외 발생")
        void createFeed_userNotFound() {
            // given
            CreateFeedRequest request = createTestFeedRequest();

            when(userQueryFacadeService.userExistsById(TEST_USER_ID)).thenReturn(false);

            // when & then
            assertThatThrownBy(() -> feedCommandService.createFeed(TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.user.not_found");
        }
    }

    @Nested
    @DisplayName("toggleLike 테스트")
    class ToggleLikeTest {

        @Test
        @DisplayName("좋아요를 추가한다")
        void toggleLike_addLike() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.findByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(feedLikeRepository.save(any(FeedLike.class))).thenAnswer(i -> i.getArgument(0));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            FeedLikeResponse result = feedCommandService.toggleLike(feedId, TEST_USER_ID);

            // then
            assertThat(result.isLiked()).isTrue();
            assertThat(result.likeCount()).isEqualTo(1);
            // LUT-890: 파사드가 진행도를 주지 않으면(null) given_like 도 null
            assertThat(result.givenLike()).isNull();
            verify(feedLikeRepository).save(any(FeedLike.class));
            verify(eventPublisher).publishEvent(any(FeedLikedEvent.class));
        }

        @Test
        @DisplayName("좋아요를 취소한다")
        void toggleLike_removeLike() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            feed.incrementLikeCount(); // 이미 좋아요 상태
            FeedLike existingLike = FeedLike.builder().feed(feed).userId(TEST_USER_ID).build();

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.findByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(Optional.of(existingLike));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            FeedLikeResponse result = feedCommandService.toggleLike(feedId, TEST_USER_ID);

            // then
            assertThat(result.isLiked()).isFalse();
            verify(feedLikeRepository).delete(existingLike);
            verify(eventPublisher).publishEvent(any(FeedUnlikedEvent.class));
        }

        @Test
        @DisplayName("자신의 피드에 좋아요하면 예외 발생")
        void toggleLike_ownFeed_throwsException() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));

            // when & then
            assertThatThrownBy(() -> feedCommandService.toggleLike(feedId, TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.self_like");
            // LUT-890: 내 피드는 좋아요 자체가 거절되므로 좋아요 주기에도 닿지 않는다
            verify(gamificationQueryFacadeService, never())
                    .recordLikeGiven(anyString(), any(), anyLong());
        }

        @Test
        @DisplayName("LUT-890: 좋아요를 켜면 좋아요 행을 저장한 뒤 좋아요 주기에 반영하고 진행도를 싣는다")
        void toggleLike_add_recordsGivenLike() {
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.findByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(gamificationQueryFacadeService.recordLikeGiven(
                            TEST_USER_ID, LikeTargetType.FEED, feedId))
                    .thenReturn(new GivenLikeProgressDto(true, 47, 50, 3, false));

            FeedLikeResponse result = feedCommandService.toggleLike(feedId, TEST_USER_ID);

            assertThat(result.isLiked()).isTrue();
            assertThat(result.givenLike()).isEqualTo(new GivenLikeResponse(true, 47, 50, 3, false));
            InOrder order = inOrder(feedLikeRepository, gamificationQueryFacadeService);
            order.verify(feedLikeRepository).save(any(FeedLike.class));
            order.verify(gamificationQueryFacadeService)
                    .recordLikeGiven(TEST_USER_ID, LikeTargetType.FEED, feedId);
            verify(gamificationQueryFacadeService, never()).getGivenLikeProgress(anyString());
        }

        @Test
        @DisplayName("LUT-890: 이번 좋아요로 한 단계를 달성했으면 achieved=true 를 그대로 싣는다")
        void toggleLike_add_achievedStep() {
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.findByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(gamificationQueryFacadeService.recordLikeGiven(
                            TEST_USER_ID, LikeTargetType.FEED, feedId))
                    .thenReturn(new GivenLikeProgressDto(true, 10, 50, 40, true));

            FeedLikeResponse result = feedCommandService.toggleLike(feedId, TEST_USER_ID);

            assertThat(result.givenLike()).isEqualTo(new GivenLikeResponse(true, 10, 50, 40, true));
        }

        @Test
        @DisplayName("LUT-890: 좋아요를 취소하면 세지 않고(기록·수 그대로) 지금 진행도만 싣는다")
        void toggleLike_remove_onlyReadsProgress() {
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            feed.incrementLikeCount();
            FeedLike existingLike = FeedLike.builder().feed(feed).userId(TEST_USER_ID).build();
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.findByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(Optional.of(existingLike));
            when(gamificationQueryFacadeService.getGivenLikeProgress(TEST_USER_ID))
                    .thenReturn(new GivenLikeProgressDto(false, 47, 50, 3, false));

            FeedLikeResponse result = feedCommandService.toggleLike(feedId, TEST_USER_ID);

            assertThat(result.isLiked()).isFalse();
            assertThat(result.givenLike())
                    .isEqualTo(new GivenLikeResponse(false, 47, 50, 3, false));
            verify(gamificationQueryFacadeService, never())
                    .recordLikeGiven(anyString(), any(), anyLong());
        }

        @Test
        @DisplayName("LUT-890: 좋아요 주기 반영이 실패해도 좋아요는 성공하고 given_like 는 null")
        void toggleLike_gamificationFails_likeStillSucceeds() {
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.findByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(gamificationQueryFacadeService.recordLikeGiven(
                            TEST_USER_ID, LikeTargetType.FEED, feedId))
                    .thenThrow(new IllegalStateException("gamification_db down"));

            FeedLikeResponse result = feedCommandService.toggleLike(feedId, TEST_USER_ID);

            assertThat(result.isLiked()).isTrue();
            assertThat(result.likeCount()).isEqualTo(1);
            assertThat(result.givenLike()).isNull();
            verify(feedLikeRepository).save(any(FeedLike.class));
            verify(eventPublisher).publishEvent(any(FeedLikedEvent.class));
        }

        @Test
        @DisplayName("LUT-890: 취소 때 진행도 조회가 실패해도 취소는 성공하고 given_like 는 null")
        void toggleLike_remove_progressFails_unlikeStillSucceeds() {
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            feed.incrementLikeCount();
            FeedLike existingLike = FeedLike.builder().feed(feed).userId(TEST_USER_ID).build();
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedLikeRepository.findByFeedIdAndUserId(feedId, TEST_USER_ID))
                    .thenReturn(Optional.of(existingLike));
            when(gamificationQueryFacadeService.getGivenLikeProgress(TEST_USER_ID))
                    .thenThrow(new IllegalStateException("gamification_db down"));

            FeedLikeResponse result = feedCommandService.toggleLike(feedId, TEST_USER_ID);

            assertThat(result.isLiked()).isFalse();
            assertThat(result.givenLike()).isNull();
            verify(feedLikeRepository).delete(existingLike);
        }
    }

    @Nested
    @DisplayName("addComment 테스트")
    class AddCommentTest {

        @Test
        @DisplayName("댓글을 추가한다")
        void addComment_success() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            UserProfileInfo userProfile =
                    new UserProfileInfo(
                            TEST_USER_ID,
                            "테스트유저",
                            "https://example.com/profile.jpg",
                            5,
                            null,
                            null,
                            null);
            FeedCommentRequest request = createTestCommentRequest("테스트 댓글");

            FeedComment savedComment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname(userProfile.nickname())
                            .userLevel(userProfile.level())
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(savedComment, 1L);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(userProfile);
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(savedComment);
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            FeedCommentResponse result =
                    feedCommandService.addComment(feedId, TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            assertThat(feed.getCommentCount()).isEqualTo(1);
            verify(feedCommentRepository).save(any(FeedComment.class));
        }

        @Test
        @DisplayName("작성 응답에 작성자 칭호·장착 아이템 희귀도·is_editable이 채워진다 (LUT-428)")
        void addComment_fillsAuthorDisplayInfo() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            UserProfileInfo userProfile =
                    new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null);
            FeedCommentRequest request = createTestCommentRequest("테스트 댓글");

            FeedComment savedComment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname(userProfile.nickname())
                            .userLevel(userProfile.level())
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(savedComment, 1L);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(userProfile);
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(savedComment);
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(
                            List.of(
                                    equippedTitleDto(
                                            TEST_USER_ID,
                                            "강인한",
                                            "Strong",
                                            TitleRarity.UNCOMMON,
                                            TitlePosition.LEFT),
                                    equippedTitleDto(
                                            TEST_USER_ID,
                                            "정복자",
                                            "Conqueror",
                                            TitleRarity.MYTHIC,
                                            TitlePosition.RIGHT)));
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(TEST_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    List.of(new EquippedItemRarityDto("HEAD", TitleRarity.EPIC))));

            // when
            FeedCommentResponse result =
                    feedCommandService.addComment(feedId, TEST_USER_ID, request, "ko");

            // then — 목록 조회(getComments)와 동일한 작성자 표시 정보
            assertThat(result.getUserNickname()).isEqualTo("테스트유저");
            assertThat(result.getUserLeftTitle()).isEqualTo("강인한");
            assertThat(result.getUserLeftTitleRarity()).isEqualTo(TitleRarity.UNCOMMON);
            assertThat(result.getUserRightTitle()).isEqualTo("정복자");
            assertThat(result.getUserRightTitleRarity()).isEqualTo(TitleRarity.MYTHIC);
            assertThat(result.getEquippedItemRarities()).hasSize(1);
            assertThat(result.getEquippedItemRarities().get(0).itemType()).isEqualTo("HEAD");
            assertThat(result.getIsMyComment()).isTrue();
            assertThat(result.getIsEditable()).isTrue();
        }

        @Test
        @DisplayName("칭호/아이템 조회가 실패해도 댓글 작성 응답은 유지된다 (LUT-428)")
        void addComment_displayInfoFailure_keepsResponse() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            UserProfileInfo userProfile =
                    new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null);
            FeedCommentRequest request = createTestCommentRequest("테스트 댓글");

            FeedComment savedComment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname(userProfile.nickname())
                            .userLevel(userProfile.level())
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(savedComment, 1L);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(userProfile);
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(savedComment);
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenThrow(new RuntimeException("facade down"));
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(TEST_USER_ID)))
                    .thenThrow(new RuntimeException("facade down"));

            // when
            FeedCommentResponse result =
                    feedCommandService.addComment(feedId, TEST_USER_ID, request, "ko");

            // then — 댓글 작성은 성공, 표시 정보만 미포함
            assertThat(result).isNotNull();
            assertThat(result.getUserLeftTitle()).isNull();
            assertThat(result.getEquippedItemRarities()).isEmpty();
            assertThat(result.getIsEditable()).isTrue();
        }

        /** LUT-1037: 댓글 작성에 필요한 협력 객체를 준비하고 작성 요청을 돌려준다 */
        private FeedCommentRequest stubAddComment(Long feedId) {
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            UserProfileInfo userProfile =
                    new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null);
            FeedComment savedComment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname(userProfile.nickname())
                            .userLevel(userProfile.level())
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(savedComment, 1L);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(userProfile);
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(savedComment);
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);
            return createTestCommentRequest("테스트 댓글");
        }

        @Test
        @DisplayName("작성 응답: 작성자가 구독자면 is_subscriber true — 구독 조회는 작성자 한 명으로 한 번 (LUT-1037)")
        void addComment_subscriberAuthor_isSubscriberTrue() {
            // given
            FeedCommentRequest request = stubAddComment(1L);
            when(gamificationQueryFacadeService.getSubscribedUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(java.util.Set.of(TEST_USER_ID));

            // when
            FeedCommentResponse result =
                    feedCommandService.addComment(1L, TEST_USER_ID, request, "ko");

            // then
            assertThat(result.getIsSubscriber()).isTrue();
            verify(gamificationQueryFacadeService).getSubscribedUserIds(List.of(TEST_USER_ID));
            verify(gamificationQueryFacadeService, never()).isSubscriptionEntitled(anyString());
        }

        @Test
        @DisplayName("작성 응답: 작성자가 구독자가 아니면 is_subscriber false (LUT-1037)")
        void addComment_nonSubscriberAuthor_isSubscriberFalse() {
            // given
            FeedCommentRequest request = stubAddComment(1L);
            when(gamificationQueryFacadeService.getSubscribedUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(java.util.Set.of());

            // when
            FeedCommentResponse result =
                    feedCommandService.addComment(1L, TEST_USER_ID, request, "ko");

            // then
            assertThat(result.getIsSubscriber()).isFalse();
        }

        @Test
        @DisplayName("작성 응답: 구독 조회가 실패해도 댓글 작성 응답은 유지되고 false 다 (LUT-1037)")
        void addComment_subscriberLookupFails_keepsResponse() {
            // given
            FeedCommentRequest request = stubAddComment(1L);
            when(gamificationQueryFacadeService.getSubscribedUserIds(List.of(TEST_USER_ID)))
                    .thenThrow(new RuntimeException("facade down"));

            // when
            FeedCommentResponse result =
                    feedCommandService.addComment(1L, TEST_USER_ID, request, "ko");

            // then
            assertThat(result).isNotNull();
            assertThat(result.getUserNickname()).isEqualTo("테스트유저");
            assertThat(result.getIsSubscriber()).isFalse();
            assertThat(result.getIsEditable()).isTrue();
        }

        @Test
        @DisplayName("존재하지 않는 피드에 댓글 추가 시 예외 발생")
        void addComment_feedNotFound() {
            // given
            FeedCommentRequest request = createTestCommentRequest("테스트 댓글");

            when(activityFeedRepository.findById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> feedCommandService.addComment(999L, TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.not_found");
        }

        @Test
        @DisplayName("대댓글 추가 시 FeedCommentReplyEvent 발행")
        void addReply_publishesReplyEvent() {
            // given
            Long feedId = 1L;
            Long parentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment parent = createTestComment(parentId, feed, OTHER_USER_ID, null);
            FeedCommentRequest request = createTestReplyRequest("대댓글", parentId);

            UserProfileInfo userProfile =
                    new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findById(parentId)).thenReturn(Optional.of(parent));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(userProfile);
            when(feedCommentRepository.findReplyAuthorsByParentId(parentId))
                    .thenReturn(java.util.List.of());
            when(feedCommentRepository.save(any(FeedComment.class)))
                    .thenAnswer(
                            inv -> {
                                FeedComment c = inv.getArgument(0);
                                setId(c, 100L);
                                return c;
                            });
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            feedCommandService.addComment(feedId, TEST_USER_ID, request);

            // then — 대댓글이므로 FeedCommentEvent 대신 FeedCommentReplyEvent 발행
            verify(eventPublisher).publishEvent(any(FeedCommentReplyEvent.class));
            // QA-150: 대댓글도 feed.commentCount 에 +1 되어야 한다
            assertThat(feed.getCommentCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("대댓글에 다시 대댓글 시 1-depth 제한 예외 발생")
        void addReply_replyToReply_throwsException() {
            // given
            Long feedId = 1L;
            Long rootId = 10L;
            Long replyId = 11L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment root = createTestComment(rootId, feed, OTHER_USER_ID, null);
            FeedComment reply = createTestComment(replyId, feed, TEST_USER_ID, root); // 대댓글
            FeedCommentRequest request = createTestReplyRequest("재대댓글", replyId);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findById(replyId)).thenReturn(Optional.of(reply));

            // when & then
            assertThatThrownBy(() -> feedCommandService.addComment(feedId, TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.reply_depth_exceeded");
        }

        @Test
        @DisplayName("부모 댓글이 다른 피드 소속이면 wrong_feed 예외")
        void addReply_parentFromDifferentFeed_throwsException() {
            // given
            Long feedId = 1L;
            Long otherFeedId = 2L;
            Long parentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            ActivityFeed otherFeed = createTestFeed(otherFeedId, OTHER_USER_ID);
            FeedComment parent = createTestComment(parentId, otherFeed, OTHER_USER_ID, null);
            FeedCommentRequest request = createTestReplyRequest("잘못된 대댓글", parentId);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findById(parentId)).thenReturn(Optional.of(parent));

            // when & then
            assertThatThrownBy(() -> feedCommandService.addComment(feedId, TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.wrong_feed");
        }
    }

    @Nested
    @DisplayName("updateComment 테스트")
    class UpdateCommentTest {

        @Test
        @DisplayName("본인 댓글을 수정하면 isEdited=true가 된다")
        void updateComment_success() {
            // given
            Long feedId = 1L;
            Long commentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null);
            FeedCommentUpdateRequest request = createTestUpdateRequest("수정된 댓글");

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.countActiveRepliesByParentId(commentId)).thenReturn(0);
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);

            // when
            feedCommandService.updateComment(feedId, commentId, TEST_USER_ID, request);

            // then
            assertThat(comment.getIsEdited()).isTrue();
            assertThat(comment.getContent()).isEqualTo("수정된 댓글");
            // LUT-947: 고친 댓글의 옛 번역문을 지운다
            verify(eventPublisher)
                    .publishEvent(
                            TranslationInvalidatedEvent.of(ContentType.FEED_COMMENT, commentId));
        }

        @Test
        @DisplayName("수정 응답에 작성자 칭호·장착 아이템 희귀도·is_editable이 채워진다 (LUT-428)")
        void updateComment_fillsAuthorDisplayInfo() {
            // given
            Long feedId = 1L;
            Long commentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null);
            FeedCommentUpdateRequest request = createTestUpdateRequest("수정된 댓글");

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.countActiveRepliesByParentId(commentId)).thenReturn(0);
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(
                            List.of(
                                    equippedTitleDto(
                                            TEST_USER_ID,
                                            "강인한",
                                            "Strong",
                                            TitleRarity.UNCOMMON,
                                            TitlePosition.LEFT)));
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(TEST_USER_ID)))
                    .thenReturn(
                            Map.of(
                                    TEST_USER_ID,
                                    List.of(
                                            new EquippedItemRarityDto(
                                                    "EFFECT", TitleRarity.RARE))));

            // when
            FeedCommentResponse result =
                    feedCommandService.updateComment(
                            feedId, commentId, TEST_USER_ID, request, "en");

            // then — locale(en) 반영 칭호 + 아이템 희귀도 + 수정 가능
            assertThat(result.getUserLeftTitle()).isEqualTo("Strong");
            assertThat(result.getUserLeftTitleRarity()).isEqualTo(TitleRarity.UNCOMMON);
            assertThat(result.getEquippedItemRarities()).hasSize(1);
            assertThat(result.getEquippedItemRarities().get(0).rarity())
                    .isEqualTo(TitleRarity.RARE);
            assertThat(result.getIsMyComment()).isTrue();
            assertThat(result.getIsEditable()).isTrue();
        }

        /** LUT-1037: 댓글 수정에 필요한 협력 객체를 준비한다 */
        private void stubUpdateComment(Long feedId, Long commentId) {
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null);
            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.countActiveRepliesByParentId(commentId)).thenReturn(0);
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);
        }

        @Test
        @DisplayName("수정 응답: 작성자가 구독자면 is_subscriber true — 구독 조회는 한 번 (LUT-1037)")
        void updateComment_subscriberAuthor_isSubscriberTrue() {
            // given
            stubUpdateComment(1L, 10L);
            when(gamificationQueryFacadeService.getSubscribedUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(java.util.Set.of(TEST_USER_ID));

            // when
            FeedCommentResponse result =
                    feedCommandService.updateComment(
                            1L, 10L, TEST_USER_ID, createTestUpdateRequest("수정된 댓글"), "ko");

            // then
            assertThat(result.getIsSubscriber()).isTrue();
            verify(gamificationQueryFacadeService).getSubscribedUserIds(List.of(TEST_USER_ID));
        }

        @Test
        @DisplayName("수정 응답: 구독자가 아니거나 구독 조회가 실패하면 is_subscriber false (LUT-1037)")
        void updateComment_nonSubscriberOrLookupFails_isSubscriberFalse() {
            // given - 첫 수정은 비구독자, 두 번째 수정은 조회 실패
            stubUpdateComment(1L, 10L);
            when(gamificationQueryFacadeService.getSubscribedUserIds(List.of(TEST_USER_ID)))
                    .thenReturn(java.util.Set.of())
                    .thenThrow(new RuntimeException("facade down"));

            // when
            FeedCommentResponse nonSubscriber =
                    feedCommandService.updateComment(
                            1L, 10L, TEST_USER_ID, createTestUpdateRequest("수정된 댓글"), "ko");
            FeedCommentResponse lookupFailed =
                    feedCommandService.updateComment(
                            1L, 10L, TEST_USER_ID, createTestUpdateRequest("다시 수정"), "ko");

            // then
            assertThat(nonSubscriber.getIsSubscriber()).isFalse();
            assertThat(lookupFailed.getIsSubscriber()).isFalse();
            assertThat(lookupFailed.getContent()).isEqualTo("다시 수정");
        }

        @Test
        @DisplayName("다른 사용자가 수정 시도 시 예외 발생")
        void updateComment_notOwner_throwsException() {
            // given
            Long feedId = 1L;
            Long commentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, OTHER_USER_ID, null);
            FeedCommentUpdateRequest request = createTestUpdateRequest("악의 수정");

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));

            // when & then
            assertThatThrownBy(
                            () ->
                                    feedCommandService.updateComment(
                                            feedId, commentId, TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.not_owner");
        }

        @Test
        @DisplayName("대댓글이 달린 댓글 수정 시 예외 발생")
        void updateComment_hasReplies_throwsException() {
            // given
            Long feedId = 1L;
            Long commentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null);
            FeedCommentUpdateRequest request = createTestUpdateRequest("수정 시도");

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.countActiveRepliesByParentId(commentId)).thenReturn(2);

            // when & then
            assertThatThrownBy(
                            () ->
                                    feedCommandService.updateComment(
                                            feedId, commentId, TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.has_replies_uneditable");
        }

        @Test
        @DisplayName("삭제된 댓글 수정 시 예외 발생")
        void updateComment_deleted_throwsException() {
            // given
            Long feedId = 1L;
            Long commentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null);
            comment.setIsDeleted(true);
            FeedCommentUpdateRequest request = createTestUpdateRequest("수정 시도");

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));

            // when & then
            assertThatThrownBy(
                            () ->
                                    feedCommandService.updateComment(
                                            feedId, commentId, TEST_USER_ID, request))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.deleted");
        }
    }

    @Nested
    @DisplayName("toggleCommentLike 테스트")
    class ToggleCommentLikeTest {

        @Test
        @DisplayName("좋아요를 신규로 누르면 이벤트 발행 + 카운트 증가")
        void toggleCommentLike_add_publishesEvent() {
            // given
            Long feedId = 1L;
            Long commentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, OTHER_USER_ID, null);
            UserProfileInfo likerProfile =
                    new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null);

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentLikeRepository.findByCommentIdAndUserId(commentId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(likerProfile);
            when(feedCommentLikeRepository.countByCommentId(commentId)).thenReturn(1);

            // when
            FeedCommentLikeResponse result =
                    feedCommandService.toggleCommentLike(feedId, commentId, TEST_USER_ID);

            // then
            assertThat(result.isLiked()).isTrue();
            assertThat(result.getLikeCount()).isEqualTo(1);
            verify(feedCommentLikeRepository).save(any(FeedCommentLike.class));
            verify(eventPublisher).publishEvent(any(FeedCommentLikedEvent.class));
        }

        @Test
        @DisplayName("이미 누른 상태에서 토글하면 취소 + 이벤트 없음")
        void toggleCommentLike_remove_noEvent() {
            // given
            Long feedId = 1L;
            Long commentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, OTHER_USER_ID, null);
            FeedCommentLike existing =
                    FeedCommentLike.builder().comment(comment).userId(TEST_USER_ID).build();

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentLikeRepository.findByCommentIdAndUserId(commentId, TEST_USER_ID))
                    .thenReturn(Optional.of(existing));
            when(feedCommentLikeRepository.countByCommentId(commentId)).thenReturn(0);

            // when
            FeedCommentLikeResponse result =
                    feedCommandService.toggleCommentLike(feedId, commentId, TEST_USER_ID);

            // then
            assertThat(result.isLiked()).isFalse();
            verify(feedCommentLikeRepository).delete(existing);
            verify(eventPublisher, never()).publishEvent(any(FeedCommentLikedEvent.class));
        }

        @Test
        @DisplayName("본인 댓글에 좋아요 시 알림 이벤트 발행하지 않음")
        void toggleCommentLike_selfLike_noEvent() {
            // given
            Long feedId = 1L;
            Long commentId = 10L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null); // 본인 댓글

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentLikeRepository.findByCommentIdAndUserId(commentId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(feedCommentLikeRepository.countByCommentId(commentId)).thenReturn(1);

            // when
            FeedCommentLikeResponse result =
                    feedCommandService.toggleCommentLike(feedId, commentId, TEST_USER_ID);

            // then
            assertThat(result.isLiked()).isTrue();
            verify(feedCommentLikeRepository).save(any(FeedCommentLike.class));
            verify(eventPublisher, never()).publishEvent(any(FeedCommentLikedEvent.class));
        }

        private FeedComment stubComment(Long feedId, Long commentId, String authorId) {
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, authorId, null);
            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            return comment;
        }

        @Test
        @DisplayName("LUT-890: 남의 댓글에 좋아요를 켜면 좋아요 행을 저장한 뒤 좋아요 주기에 반영한다")
        void toggleCommentLike_add_recordsGivenLike() {
            Long feedId = 1L;
            Long commentId = 10L;
            stubComment(feedId, commentId, OTHER_USER_ID);
            when(feedCommentLikeRepository.findByCommentIdAndUserId(commentId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null));
            when(feedCommentLikeRepository.countByCommentId(commentId)).thenReturn(1);
            when(gamificationQueryFacadeService.recordLikeGiven(
                            TEST_USER_ID, LikeTargetType.COMMENT, commentId))
                    .thenReturn(new GivenLikeProgressDto(true, 3, null, null, false));

            FeedCommentLikeResponse result =
                    feedCommandService.toggleCommentLike(feedId, commentId, TEST_USER_ID);

            assertThat(result.isLiked()).isTrue();
            assertThat(result.getGivenLike())
                    .isEqualTo(new GivenLikeResponse(true, 3, null, null, false));
            InOrder order = inOrder(feedCommentLikeRepository, gamificationQueryFacadeService);
            order.verify(feedCommentLikeRepository).save(any(FeedCommentLike.class));
            order.verify(gamificationQueryFacadeService)
                    .recordLikeGiven(TEST_USER_ID, LikeTargetType.COMMENT, commentId);
        }

        @Test
        @DisplayName("LUT-890: 내 댓글에 누른 좋아요는 세지 않는다 — 기록하지 않고 진행도만(counted=false)")
        void toggleCommentLike_ownComment_notCounted() {
            Long feedId = 1L;
            Long commentId = 10L;
            stubComment(feedId, commentId, TEST_USER_ID);
            when(feedCommentLikeRepository.findByCommentIdAndUserId(commentId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(feedCommentLikeRepository.countByCommentId(commentId)).thenReturn(1);
            when(gamificationQueryFacadeService.getGivenLikeProgress(TEST_USER_ID))
                    .thenReturn(new GivenLikeProgressDto(false, 7, 10, 3, false));

            FeedCommentLikeResponse result =
                    feedCommandService.toggleCommentLike(feedId, commentId, TEST_USER_ID);

            assertThat(result.isLiked()).isTrue();
            assertThat(result.getGivenLike())
                    .isEqualTo(new GivenLikeResponse(false, 7, 10, 3, false));
            verify(gamificationQueryFacadeService, never())
                    .recordLikeGiven(anyString(), any(), anyLong());
        }

        @Test
        @DisplayName("LUT-890: 댓글 좋아요를 취소하면 세지 않고 진행도만 싣는다")
        void toggleCommentLike_remove_onlyReadsProgress() {
            Long feedId = 1L;
            Long commentId = 10L;
            FeedComment comment = stubComment(feedId, commentId, OTHER_USER_ID);
            when(feedCommentLikeRepository.findByCommentIdAndUserId(commentId, TEST_USER_ID))
                    .thenReturn(
                            Optional.of(
                                    FeedCommentLike.builder()
                                            .comment(comment)
                                            .userId(TEST_USER_ID)
                                            .build()));
            when(feedCommentLikeRepository.countByCommentId(commentId)).thenReturn(0);
            when(gamificationQueryFacadeService.getGivenLikeProgress(TEST_USER_ID))
                    .thenReturn(new GivenLikeProgressDto(false, 3, null, null, false));

            FeedCommentLikeResponse result =
                    feedCommandService.toggleCommentLike(feedId, commentId, TEST_USER_ID);

            assertThat(result.isLiked()).isFalse();
            assertThat(result.getGivenLike())
                    .isEqualTo(new GivenLikeResponse(false, 3, null, null, false));
            verify(gamificationQueryFacadeService, never())
                    .recordLikeGiven(anyString(), any(), anyLong());
        }

        @Test
        @DisplayName("LUT-890: 좋아요 주기 반영이 실패해도 댓글 좋아요는 성공하고 given_like 는 null")
        void toggleCommentLike_gamificationFails_likeStillSucceeds() {
            Long feedId = 1L;
            Long commentId = 10L;
            stubComment(feedId, commentId, OTHER_USER_ID);
            when(feedCommentLikeRepository.findByCommentIdAndUserId(commentId, TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null));
            when(feedCommentLikeRepository.countByCommentId(commentId)).thenReturn(1);
            when(gamificationQueryFacadeService.recordLikeGiven(
                            TEST_USER_ID, LikeTargetType.COMMENT, commentId))
                    .thenThrow(new IllegalStateException("gamification_db down"));

            FeedCommentLikeResponse result =
                    feedCommandService.toggleCommentLike(feedId, commentId, TEST_USER_ID);

            assertThat(result.isLiked()).isTrue();
            assertThat(result.getLikeCount()).isEqualTo(1);
            assertThat(result.getGivenLike()).isNull();
            verify(feedCommentLikeRepository).save(any(FeedCommentLike.class));
            verify(eventPublisher).publishEvent(any(FeedCommentLikedEvent.class));
        }
    }

    @Nested
    @DisplayName("deleteComment 테스트")
    class DeleteCommentTest {

        @Test
        @DisplayName("QA-150: 댓글을 삭제해도 feed.commentCount 는 감소하지 않는다 (삭제 포함 카운트)")
        void deleteComment_success() {
            // given
            Long feedId = 1L;
            Long commentId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            feed.incrementCommentCount();

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(comment, commentId);

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);

            // when
            feedCommandService.deleteComment(feedId, commentId, TEST_USER_ID);

            // then
            assertThat(comment.getIsDeleted()).isTrue();
            assertThat(feed.getCommentCount()).isEqualTo(1);
            // LUT-947: 지운 댓글의 번역문을 지운다
            verify(eventPublisher)
                    .publishEvent(
                            TranslationInvalidatedEvent.of(ContentType.FEED_COMMENT, commentId));
        }

        @Test
        @DisplayName("다른 사용자의 댓글 삭제 시 예외 발생")
        void deleteComment_notOwner_throwsException() {
            // given
            Long feedId = 1L;
            Long commentId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(OTHER_USER_ID) // 다른 사용자의 댓글
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(comment, commentId);

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));

            // when & then
            assertThatThrownBy(
                            () -> feedCommandService.deleteComment(feedId, commentId, TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.not_owner");
        }

        @Test
        @DisplayName("잘못된 피드의 댓글 삭제 시 예외 발생")
        void deleteComment_wrongFeed_throwsException() {
            // given
            Long feedId = 1L;
            Long wrongFeedId = 999L;
            Long commentId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(comment, commentId);

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));

            // when & then
            assertThatThrownBy(
                            () ->
                                    feedCommandService.deleteComment(
                                            wrongFeedId, commentId, TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.wrong_feed");
        }

        @Test
        @DisplayName("LUT-418: 타인 피드의 최상위 댓글 삭제 시 카운터 감소 이벤트를 발행한다")
        void deleteComment_publishesDeletedEvent() {
            // given
            Long feedId = 1L;
            Long commentId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null);

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);

            // when
            feedCommandService.deleteComment(feedId, commentId, TEST_USER_ID);

            // then
            ArgumentCaptor<FeedCommentDeletedEvent> captor =
                    ArgumentCaptor.forClass(FeedCommentDeletedEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().userId()).isEqualTo(TEST_USER_ID);
            assertThat(captor.getValue().feedOwnerId()).isEqualTo(OTHER_USER_ID);
            assertThat(captor.getValue().feedId()).isEqualTo(feedId);
        }

        @Test
        @DisplayName("LUT-418: 대댓글 삭제 시에는 카운터 감소 이벤트를 발행하지 않는다 (작성 시에도 미집계)")
        void deleteComment_reply_noDeletedEvent() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment parent = createTestComment(1L, feed, OTHER_USER_ID, null);
            FeedComment reply = createTestComment(2L, feed, TEST_USER_ID, parent);

            when(feedCommentRepository.findById(2L)).thenReturn(Optional.of(reply));
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(reply);

            // when
            feedCommandService.deleteComment(feedId, 2L, TEST_USER_ID);

            // then
            verify(eventPublisher, never()).publishEvent(any(FeedCommentDeletedEvent.class));
        }

        @Test
        @DisplayName("LUT-418: 본인 피드에 단 본인 댓글 삭제 시 이벤트를 발행하지 않는다 (작성 시에도 미집계)")
        void deleteComment_selfFeed_noDeletedEvent() {
            // given
            Long feedId = 1L;
            Long commentId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null);

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);

            // when
            feedCommandService.deleteComment(feedId, commentId, TEST_USER_ID);

            // then
            verify(eventPublisher, never()).publishEvent(any(FeedCommentDeletedEvent.class));
        }
    }

    @Nested
    @DisplayName("deleteCommentByAdmin 테스트 (LUT-418)")
    class DeleteCommentByAdminEventTest {

        @Test
        @DisplayName("어드민 삭제도 타인 피드 최상위 댓글이면 카운터 감소 이벤트를 발행한다")
        void deleteCommentByAdmin_publishesDeletedEvent() {
            // given
            Long feedId = 1L;
            Long commentId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null);

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);

            // when
            feedCommandService.deleteCommentByAdmin(commentId, "신고 처리");

            // then
            verify(eventPublisher).publishEvent(any(FeedCommentDeletedEvent.class));
            verify(eventPublisher)
                    .publishEvent(
                            TranslationInvalidatedEvent.of(ContentType.FEED_COMMENT, commentId));
        }

        @Test
        @DisplayName("이미 삭제된 댓글을 다시 삭제해도 이벤트를 중복 발행하지 않는다")
        void deleteCommentByAdmin_alreadyDeleted_noDuplicateEvent() {
            // given
            Long feedId = 1L;
            Long commentId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            FeedComment comment = createTestComment(commentId, feed, TEST_USER_ID, null);
            comment.delete(); // 이미 삭제된 상태

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);

            // when
            feedCommandService.deleteCommentByAdmin(commentId, "신고 처리");

            // then
            verify(eventPublisher, never()).publishEvent(any(FeedCommentDeletedEvent.class));
        }
    }

    @Nested
    @DisplayName("deleteFeed 테스트")
    class DeleteFeedTest {

        @Test
        @DisplayName("피드를 삭제한다")
        void deleteFeed_success() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findIdsByFeedId(feedId)).thenReturn(List.of(5L, 6L));

            // when
            feedCommandService.deleteFeed(feedId, TEST_USER_ID);

            // then
            verify(activityFeedRepository).delete(feed);
            // LUT-947: 피드와 (DB 가 함께 지우는) 댓글의 번역문을 지운다
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.FEED, feedId));
            verify(eventPublisher)
                    .publishEvent(
                            TranslationInvalidatedEvent.of(
                                    ContentType.FEED_COMMENT, List.of(5L, 6L)));
        }

        @Test
        @DisplayName("다른 사용자의 피드 삭제 시 예외 발생")
        void deleteFeed_notOwner_throwsException() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));

            // when & then
            assertThatThrownBy(() -> feedCommandService.deleteFeed(feedId, TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.not_owner");
        }
    }

    @Nested
    @DisplayName("deleteFeedsByReferenceId 테스트")
    class DeleteFeedsByReferenceIdTest {

        @Test
        @DisplayName("referenceId로 피드를 삭제한다")
        void deleteFeedsByReferenceId_success() {
            // given
            Long referenceId = 1L;
            String referenceType = "MISSION";

            when(activityFeedRepository.deleteByReferenceIdAndReferenceType(
                            referenceId, referenceType))
                    .thenReturn(3);

            // when
            int deletedCount =
                    feedCommandService.deleteFeedsByReferenceId(referenceId, referenceType);

            // then
            assertThat(deletedCount).isEqualTo(3);
        }
    }

    @Nested
    @DisplayName("deleteFeedsByMissionId 테스트")
    class DeleteFeedsByMissionIdTest {

        @Test
        @DisplayName("missionId로 피드를 삭제한다")
        void deleteFeedsByMissionId_success() {
            // given
            Long missionId = 1L;

            when(activityFeedRepository.deleteByMissionId(missionId)).thenReturn(5);

            // when
            int deletedCount = feedCommandService.deleteFeedsByMissionId(missionId);

            // then
            assertThat(deletedCount).isEqualTo(5);
        }
    }

    @Nested
    @DisplayName("createMissionSharedFeed 테스트")
    class CreateMissionSharedFeedTest {

        @Test
        @DisplayName("미션 공유 피드를 생성한다")
        void createMissionSharedFeed_success() {
            // given
            ActivityFeed savedFeed =
                    ActivityFeed.builder()
                            .userId(TEST_USER_ID)
                            .activityType(ActivityType.MISSION_SHARED)
                            .visibility(FeedVisibility.PUBLIC)
                            .likeCount(0)
                            .commentCount(0)
                            .build();
            setId(savedFeed, 1L);

            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(savedFeed);
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);

            // when
            ActivityFeed result =
                    feedCommandService.createMissionSharedFeed(
                            TEST_USER_ID,
                            "테스트유저",
                            "https://example.com/profile.jpg",
                            5,
                            "테스트칭호",
                            TitleRarity.RARE,
                            "#FFFFFF",
                            1L,
                            2L,
                            "테스트미션",
                            "미션 설명",
                            1L,
                            "노트 내용",
                            "https://example.com/image.jpg",
                            30,
                            100);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(1L);
            verify(activityFeedRepository).save(any(ActivityFeed.class));
        }
    }

    @Nested
    @DisplayName("deleteFeedById 테스트")
    class DeleteFeedByIdTest {

        @Test
        @DisplayName("ID로 피드를 삭제한다")
        void deleteFeedById_success() {
            // given
            Long feedId = 1L;

            // when
            feedCommandService.deleteFeedById(feedId);

            // then
            verify(activityFeedRepository).deleteById(feedId);
            // LUT-947: 댓글이 없으면 피드 번역문만 지운다
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.FEED, feedId));
            verify(eventPublisher, times(1)).publishEvent(any(TranslationInvalidatedEvent.class));
        }
    }

    @Nested
    @DisplayName("updateFeedImageUrl 테스트")
    class UpdateFeedImageUrlTest {

        @Test
        @DisplayName("피드 이미지 URL을 업데이트한다")
        void updateFeedImageUrl_success() {
            // given
            Long feedId = 1L;
            String newImageUrl = "https://example.com/new-image.jpg";
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            feedCommandService.updateFeedImageUrl(feedId, newImageUrl);

            // then
            assertThat(feed.getImageUrl()).isEqualTo(newImageUrl);
            verify(activityFeedRepository).save(feed);
        }

        @Test
        @DisplayName("존재하지 않는 피드는 업데이트하지 않는다")
        void updateFeedImageUrl_feedNotFound_doesNothing() {
            // given
            Long feedId = 999L;
            String newImageUrl = "https://example.com/new-image.jpg";

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.empty());

            // when
            feedCommandService.updateFeedImageUrl(feedId, newImageUrl);

            // then
            verify(activityFeedRepository, never()).save(any(ActivityFeed.class));
        }
    }

    @Nested
    @DisplayName("자신의 피드 댓글 이벤트 테스트")
    class CommentEventTest {

        @Test
        @DisplayName("자신의 글에 자신이 댓글을 달면 이벤트가 발행되지 않는다")
        void addComment_selfComment_noEvent() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID); // 작성자가 본인
            UserProfileInfo userProfile =
                    new UserProfileInfo(
                            TEST_USER_ID,
                            "테스트유저",
                            "https://example.com/profile.jpg",
                            5,
                            null,
                            null,
                            null);
            FeedCommentRequest request = createTestCommentRequest("테스트 댓글");

            FeedComment savedComment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(TEST_USER_ID)
                            .userNickname(userProfile.nickname())
                            .userLevel(userProfile.level())
                            .content("테스트 댓글")
                            .isDeleted(false)
                            .build();
            setId(savedComment, 1L);

            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID)).thenReturn(userProfile);
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(savedComment);
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            feedCommandService.addComment(feedId, TEST_USER_ID, request);

            // then
            verify(eventPublisher, never()).publishEvent(any());
        }
    }

    @Nested
    @DisplayName("updateFeedVisibility 테스트")
    class UpdateFeedVisibilityTest {

        @Test
        @DisplayName("피드 공개범위를 변경한다")
        void updateFeedVisibility_success() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, TEST_USER_ID);
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            ActivityFeedResponse result =
                    feedCommandService.updateFeedVisibility(
                            feedId, TEST_USER_ID, FeedVisibility.PRIVATE);

            // then
            assertThat(result).isNotNull();
            assertThat(feed.getVisibility()).isEqualTo(FeedVisibility.PRIVATE);
            verify(activityFeedRepository).save(feed);
        }

        @Test
        @DisplayName("존재하지 않는 피드의 공개범위 변경 시 예외 발생")
        void updateFeedVisibility_feedNotFound_throwsException() {
            // given
            when(activityFeedRepository.findById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(
                            () ->
                                    feedCommandService.updateFeedVisibility(
                                            999L, TEST_USER_ID, FeedVisibility.PRIVATE))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.not_found");
        }

        @Test
        @DisplayName("다른 사용자의 피드 공개범위 변경 시 예외 발생")
        void updateFeedVisibility_notOwner_throwsException() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));

            // when & then
            assertThatThrownBy(
                            () ->
                                    feedCommandService.updateFeedVisibility(
                                            feedId, TEST_USER_ID, FeedVisibility.PRIVATE))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.not_owner");
        }
    }

    @Nested
    @DisplayName("deleteFeedByExecutionId 테스트")
    class DeleteFeedByExecutionIdTest {

        @Test
        @DisplayName("executionId에 해당하는 피드를 삭제한다")
        void deleteFeedByExecutionId_success() {
            // given
            Long executionId = 10L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.of(feed));

            // when
            feedCommandService.deleteFeedByExecutionId(executionId, TEST_USER_ID);

            // then
            verify(activityFeedRepository).delete(feed);
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.FEED, 1L));
        }

        @Test
        @DisplayName("executionId에 해당하는 피드가 없으면 삭제하지 않는다")
        void deleteFeedByExecutionId_notFound_doesNothing() {
            // given
            Long executionId = 999L;
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.empty());

            // when
            feedCommandService.deleteFeedByExecutionId(executionId, TEST_USER_ID);

            // then
            verify(activityFeedRepository, never()).delete(any(ActivityFeed.class));
        }
    }

    @Nested
    @DisplayName("updateFeedImageUrlByExecutionId 테스트")
    class UpdateFeedImageUrlByExecutionIdTest {

        @Test
        @DisplayName("executionId로 피드 이미지 URL을 업데이트한다")
        void updateFeedImageUrlByExecutionId_success() {
            // given
            Long executionId = 10L;
            String newImageUrl = "https://example.com/updated.jpg";
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            feedCommandService.updateFeedImageUrlByExecutionId(
                    executionId, TEST_USER_ID, newImageUrl);

            // then
            assertThat(feed.getImageUrl()).isEqualTo(newImageUrl);
            verify(activityFeedRepository).save(feed);
        }

        @Test
        @DisplayName("LUT-380: 조회는 userId 스코프 finder만 사용한다 (execution/instance ID 충돌 방어)")
        void updateFeedImagesByExecutionId_scopedByUser() {
            // given — MissionExecution.id 와 DailyMissionInstance.id 는 별도 시퀀스라 값이
            // 충돌할 수 있다. executionId 단독 조회는 나중에 생성된 타인의 피드를 갱신하고
            // 내 피드는 미갱신되는(홈 피드 이미지 미반영) 원인이었다.
            Long executionId = 10L;
            ActivityFeed myFeed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.of(myFeed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(myFeed);

            // when
            feedCommandService.updateFeedImagesByExecutionId(
                    executionId, TEST_USER_ID, List.of("https://x.com/new.jpg"));

            // then
            assertThat(myFeed.getImageUrl()).isEqualTo("https://x.com/new.jpg");
            verify(activityFeedRepository)
                    .findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(executionId, TEST_USER_ID);
            verify(activityFeedRepository, never())
                    .findFirstByExecutionIdOrderByCreatedAtDesc(any());
        }

        @Test
        @DisplayName("LUT-385: 이미지 교체는 기존 child rows 삭제 후 신규 저장 순서로 실행된다")
        void updateFeedImagesByExecutionId_deleteBeforeInsert() {
            // given — 재등록으로 이미지가 2장이 된 상태의 동기화
            Long executionId = 10L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            feedCommandService.updateFeedImagesByExecutionId(
                    executionId,
                    TEST_USER_ID,
                    List.of("https://x.com/a.jpg", "https://x.com/b.jpg"));

            // then — 삭제가 신규 저장보다 먼저여야 한다. 실제 flush 순서 보장은
            // ActivityFeedImageRepository.deleteByFeedId 의 벌크 @Query가 담당한다
            // (ActivityFeedImageRepositoryContractTest 가드 참조).
            org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(activityFeedImageRepository);
            inOrder.verify(activityFeedImageRepository).deleteByFeedId(1L);
            inOrder.verify(activityFeedImageRepository, org.mockito.Mockito.times(2))
                    .save(
                            any(
                                    io.pinkspider.leveluptogethermvp.feedservice.domain.entity
                                            .ActivityFeedImage.class));
            assertThat(feed.getImageUrl()).isEqualTo("https://x.com/a.jpg");
        }

        @Test
        @DisplayName("executionId에 해당하는 피드가 없으면 업데이트하지 않는다")
        void updateFeedImageUrlByExecutionId_notFound_doesNothing() {
            // given
            Long executionId = 999L;
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.empty());

            // when
            feedCommandService.updateFeedImageUrlByExecutionId(
                    executionId, TEST_USER_ID, "https://x.com/img.jpg");

            // then
            verify(activityFeedRepository, never()).save(any(ActivityFeed.class));
        }
    }

    @Nested
    @DisplayName("updateFeedDescriptionByExecutionId 테스트")
    class UpdateFeedDescriptionByExecutionIdTest {

        @Test
        @DisplayName("executionId로 피드 description을 업데이트한다")
        void updateFeedDescriptionByExecutionId_success() {
            // given
            Long executionId = 10L;
            String newDescription = "업데이트된 노트";
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            feedCommandService.updateFeedDescriptionByExecutionId(
                    executionId, TEST_USER_ID, newDescription);

            // then
            assertThat(feed.getDescription()).isEqualTo(newDescription);
            verify(activityFeedRepository).save(feed);
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.FEED, 1L));
        }

        @Test
        @DisplayName("executionId에 해당하는 피드가 없으면 업데이트하지 않는다")
        void updateFeedDescriptionByExecutionId_notFound_doesNothing() {
            // given
            Long executionId = 999L;
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.empty());

            // when
            feedCommandService.updateFeedDescriptionByExecutionId(executionId, TEST_USER_ID, "노트");

            // then
            verify(activityFeedRepository, never()).save(any(ActivityFeed.class));
        }

        @Test
        @DisplayName("description이 null이어도 업데이트한다")
        void updateFeedDescriptionByExecutionId_nullDescription_success() {
            // given
            Long executionId = 10L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            feedCommandService.updateFeedDescriptionByExecutionId(executionId, TEST_USER_ID, null);

            // then
            assertThat(feed.getDescription()).isNull();
            verify(activityFeedRepository).save(feed);
        }
    }

    @Nested
    @DisplayName("updateFeedContentByExecutionId 테스트")
    class UpdateFeedContentByExecutionIdTest {

        @Test
        @DisplayName("executionId로 피드 content를 업데이트하고 피드를 반환한다")
        void updateFeedContentByExecutionId_success() {
            // given
            Long executionId = 10L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            ActivityFeed result =
                    feedCommandService.updateFeedContentByExecutionId(
                            executionId,
                            TEST_USER_ID,
                            "새 설명",
                            "https://example.com/img.jpg",
                            FeedVisibility.FRIENDS,
                            null,
                            null);

            // then
            assertThat(result).isNotNull();
            assertThat(feed.getDescription()).isEqualTo("새 설명");
            assertThat(feed.getImageUrl()).isEqualTo("https://example.com/img.jpg");
            assertThat(feed.getVisibility()).isEqualTo(FeedVisibility.FRIENDS);
            // QA-168 후속: visibility != GUILD 일 때 guild_id 는 null 로 리셋
            assertThat(feed.getGuildId()).isNull();
            verify(activityFeedRepository).save(feed);
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.FEED, 1L));
        }

        @Test
        @DisplayName("QA-168: visibility=GUILD 로 업데이트 시 guildId/guildName 도 set 된다")
        void updateFeedContentByExecutionId_guildVisibility_setsGuildInfo() {
            // given
            Long executionId = 10L;
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            // when
            feedCommandService.updateFeedContentByExecutionId(
                    executionId, TEST_USER_ID, "설명", null, FeedVisibility.GUILD, 7L, "독서길드");

            // then
            assertThat(feed.getVisibility()).isEqualTo(FeedVisibility.GUILD);
            assertThat(feed.getGuildId()).isEqualTo(7L);
            assertThat(feed.getGuildName()).isEqualTo("독서길드");
        }

        @Test
        @DisplayName("executionId에 해당하는 피드가 없으면 null을 반환한다")
        void updateFeedContentByExecutionId_notFound_returnsNull() {
            // given
            Long executionId = 999L;
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            executionId, TEST_USER_ID))
                    .thenReturn(Optional.empty());

            // when
            ActivityFeed result =
                    feedCommandService.updateFeedContentByExecutionId(
                            executionId,
                            TEST_USER_ID,
                            "설명",
                            null,
                            FeedVisibility.PUBLIC,
                            null,
                            null);

            // then
            assertThat(result).isNull();
        }
    }

    @Nested
    @DisplayName("updateFeedTitles 테스트")
    class UpdateFeedTitlesTest {

        @Test
        @DisplayName("사용자의 모든 피드 칭호 정보를 업데이트한다")
        void updateFeedTitles_success() {
            // given
            DetailedTitleInfoDto detailedTitle =
                    new DetailedTitleInfoDto(
                            "용감한",
                            io.pinkspider.global.enums.TitleRarity.RARE,
                            "전사",
                            io.pinkspider.global.enums.TitleRarity.EPIC,
                            null,
                            null);
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(detailedTitle);
            when(activityFeedRepository.updateUserTitleByUserId(
                            eq(TEST_USER_ID), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(3);

            // when
            int result =
                    feedCommandService.updateFeedTitles(
                            TEST_USER_ID, "용감한 전사", TitleRarity.EPIC, "#00FF00");

            // then
            assertThat(result).isEqualTo(3);
            verify(activityFeedRepository)
                    .updateUserTitleByUserId(
                            eq(TEST_USER_ID), any(), any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("칭호 정보 조회 실패 시 빈 DetailedTitleInfoDto로 업데이트한다")
        void updateFeedTitles_titleInfoFetchFails_usesEmpty() {
            // given
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenThrow(new RuntimeException("Feign 오류"));
            when(activityFeedRepository.updateUserTitleByUserId(
                            eq(TEST_USER_ID), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(2);

            // when
            int result = feedCommandService.updateFeedTitles(TEST_USER_ID, null, null, null);

            // then
            assertThat(result).isEqualTo(2);
            verify(activityFeedRepository)
                    .updateUserTitleByUserId(
                            eq(TEST_USER_ID), any(), any(), any(), any(), any(), any(), any());
        }
    }

    @Nested
    @DisplayName("deleteFeedByAdmin 테스트")
    class DeleteFeedByAdminTest {

        @Test
        @DisplayName("어드민이 피드를 삭제한다")
        void deleteFeedByAdmin_success() {
            // given
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));

            // when
            feedCommandService.deleteFeedByAdmin(feedId, "부적절한 콘텐츠", "admin@test.com");

            // then
            verify(activityFeedRepository).delete(feed);
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.FEED, feedId));
        }

        @Test
        @DisplayName("존재하지 않는 피드를 어드민 삭제 시 예외 발생")
        void deleteFeedByAdmin_notFound_throwsException() {
            // given
            when(activityFeedRepository.findById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> feedCommandService.deleteFeedByAdmin(999L, "사유", "admin"))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.not_found");
        }
    }

    @Nested
    @DisplayName("deleteCommentByAdmin 테스트")
    class DeleteCommentByAdminTest {

        @Test
        @DisplayName("QA-150: 어드민이 댓글을 강제 삭제해도 feed.commentCount 는 감소하지 않는다")
        void deleteCommentByAdmin_success() {
            // given
            Long commentId = 1L;
            Long feedId = 1L;
            ActivityFeed feed = createTestFeed(feedId, OTHER_USER_ID);
            feed.incrementCommentCount();

            FeedComment comment =
                    FeedComment.builder()
                            .feed(feed)
                            .userId(OTHER_USER_ID)
                            .content("부적절한 댓글")
                            .isDeleted(false)
                            .build();
            setId(comment, commentId);

            when(feedCommentRepository.findById(commentId)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);

            // when
            feedCommandService.deleteCommentByAdmin(commentId, "신고 처리");

            // then
            assertThat(comment.getIsDeleted()).isTrue();
            assertThat(feed.getCommentCount()).isEqualTo(1);
            verify(feedCommentRepository).save(comment);
        }

        @Test
        @DisplayName("존재하지 않는 댓글을 어드민 삭제 시 예외 발생")
        void deleteCommentByAdmin_notFound_throwsException() {
            // given
            when(feedCommentRepository.findById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> feedCommandService.deleteCommentByAdmin(999L, "사유"))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.not_found");
        }
    }

    @Nested
    @DisplayName("toggleLike 추가 예외 케이스 테스트")
    class ToggleLikeExtraTest {

        @Test
        @DisplayName("존재하지 않는 피드에 좋아요 시 예외 발생")
        void toggleLike_feedNotFound_throwsException() {
            // given
            when(activityFeedRepository.findById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> feedCommandService.toggleLike(999L, TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.not_found");
        }
    }

    @Nested
    @DisplayName("createFeed visibility 기본값 테스트")
    class CreateFeedVisibilityDefaultTest {

        @Test
        @DisplayName("visibility가 null이면 기본값 PUBLIC으로 생성된다")
        void createFeed_nullVisibility_defaultsToPublic() {
            // given
            ActivityFeed savedFeed = createTestFeed(1L, TEST_USER_ID);
            CreateFeedRequest request = createTestFeedRequest();
            // visibility 필드 세팅하지 않음(null 유지)

            when(userQueryFacadeService.userExistsById(TEST_USER_ID)).thenReturn(true);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(
                                    TEST_USER_ID,
                                    "테스트유저",
                                    "https://example.com/profile.jpg",
                                    5,
                                    null,
                                    null,
                                    null));
            when(gamificationQueryFacadeService.getCombinedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(new TitleInfoDto("칭호", TitleRarity.COMMON, "#FFFFFF"));
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(savedFeed);

            // when
            ActivityFeedResponse result = feedCommandService.createFeed(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            verify(activityFeedRepository).save(any(ActivityFeed.class));
        }
    }

    @Nested
    @DisplayName("createMissionSharedFeed visibility overload 테스트")
    class CreateMissionSharedFeedVisibilityTest {

        @Test
        @DisplayName("visibility 파라미터를 명시하여 미션 공유 피드를 생성한다")
        void createMissionSharedFeed_withVisibility_success() {
            // given
            ActivityFeed savedFeed =
                    ActivityFeed.builder()
                            .userId(TEST_USER_ID)
                            .activityType(ActivityType.MISSION_SHARED)
                            .visibility(FeedVisibility.FRIENDS)
                            .likeCount(0)
                            .commentCount(0)
                            .build();
            setId(savedFeed, 2L);

            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(savedFeed);
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);

            // when
            ActivityFeed result =
                    feedCommandService.createMissionSharedFeed(
                            TEST_USER_ID,
                            "테스트유저",
                            "https://example.com/profile.jpg",
                            5,
                            null,
                            null,
                            null,
                            1L,
                            2L,
                            "미션 제목",
                            "미션 설명",
                            1L,
                            "노트",
                            null,
                            60,
                            50,
                            FeedVisibility.FRIENDS);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(2L);
            verify(activityFeedRepository).save(any(ActivityFeed.class));
        }
    }

    @Nested
    @DisplayName("분기 보강 테스트")
    class BranchCoverageTest {

        @Test
        @DisplayName("createActivityFeed: userLevel이 null이면 1로 저장한다")
        void createActivityFeed_nullLevel_defaultsToOne() {
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);
            when(activityFeedRepository.save(any(ActivityFeed.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            ActivityFeed result =
                    feedCommandService.createActivityFeed(
                            TEST_USER_ID,
                            "닉",
                            null,
                            null,
                            null,
                            null,
                            null,
                            ActivityType.MISSION_COMPLETED,
                            "제목",
                            "설명",
                            "MISSION",
                            1L,
                            "미션",
                            FeedVisibility.PUBLIC,
                            null,
                            null,
                            null);

            assertThat(result.getUserLevel()).isEqualTo(1);
        }

        @Test
        @DisplayName("createMissionSharedFeed: userLevel이 null이면 1로 저장한다")
        void createMissionSharedFeed_nullLevel_defaultsToOne() {
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);
            when(activityFeedRepository.save(any(ActivityFeed.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            ActivityFeed result =
                    feedCommandService.createMissionSharedFeed(
                            TEST_USER_ID,
                            "닉",
                            null,
                            null,
                            null,
                            null,
                            null,
                            1L,
                            2L,
                            "미션 제목",
                            "미션 설명",
                            1L,
                            "노트",
                            null,
                            60,
                            50,
                            FeedVisibility.PUBLIC,
                            null,
                            null);

            assertThat(result.getUserLevel()).isEqualTo(1);
        }

        @Test
        @DisplayName("createFeed: visibility가 실제 null이면 PUBLIC으로 대체한다")
        void createFeed_explicitNullVisibility_defaultsToPublic() {
            CreateFeedRequest request = createTestFeedRequest();
            TestReflectionUtils.setField(request, "visibility", null);
            when(userQueryFacadeService.userExistsById(TEST_USER_ID)).thenReturn(true);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null));
            when(gamificationQueryFacadeService.getCombinedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(new TitleInfoDto("칭호", TitleRarity.COMMON, "#FFFFFF"));
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);
            when(activityFeedRepository.save(any(ActivityFeed.class)))
                    .thenAnswer(
                            inv -> {
                                ActivityFeed f = inv.getArgument(0);
                                setId(f, 1L);
                                return f;
                            });

            ActivityFeedResponse result = feedCommandService.createFeed(TEST_USER_ID, request);

            assertThat(result.getVisibility()).isEqualTo(FeedVisibility.PUBLIC);
        }

        @Test
        @DisplayName("updateComment: 다른 피드의 댓글이면 wrong_feed 예외")
        void updateComment_wrongFeed_throws() {
            ActivityFeed otherFeed = createTestFeed(2L, OTHER_USER_ID);
            FeedComment comment = createTestComment(10L, otherFeed, TEST_USER_ID, null);
            when(feedCommentRepository.findById(10L)).thenReturn(Optional.of(comment));

            assertThatThrownBy(
                            () ->
                                    feedCommandService.updateComment(
                                            1L, 10L, TEST_USER_ID, createTestUpdateRequest("x")))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.wrong_feed");
        }

        @Test
        @DisplayName("updateComment: 대댓글은 답글 수 조회 없이 수정 가능하다")
        void updateComment_reply_skipsReplyCountCheck() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment root = createTestComment(10L, feed, OTHER_USER_ID, null);
            FeedComment reply = createTestComment(11L, feed, TEST_USER_ID, root);
            when(feedCommentRepository.findById(11L)).thenReturn(Optional.of(reply));
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(reply);

            FeedCommentResponse result =
                    feedCommandService.updateComment(
                            1L, 11L, TEST_USER_ID, createTestUpdateRequest("수정"));

            assertThat(result.getIsEditable()).isTrue();
            verify(feedCommentRepository, never()).countActiveRepliesByParentId(any());
        }

        @Test
        @DisplayName("updateComment: 장착 칭호 조회가 null을 주면 칭호를 비운 채 응답한다")
        void updateComment_nullEquippedTitles_leavesTitlesEmpty() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment comment = createTestComment(10L, feed, TEST_USER_ID, null);
            when(feedCommentRepository.findById(10L)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.countActiveRepliesByParentId(10L)).thenReturn(0);
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(null);

            FeedCommentResponse result =
                    feedCommandService.updateComment(
                            1L, 10L, TEST_USER_ID, createTestUpdateRequest("수정"));

            assertThat(result.getUserLeftTitle()).isNull();
            assertThat(result.getUserRightTitle()).isNull();
        }

        @Test
        @DisplayName("toggleCommentLike: 다른 피드의 댓글이면 wrong_feed 예외")
        void toggleCommentLike_wrongFeed_throws() {
            ActivityFeed otherFeed = createTestFeed(2L, OTHER_USER_ID);
            FeedComment comment = createTestComment(10L, otherFeed, OTHER_USER_ID, null);
            when(feedCommentRepository.findById(10L)).thenReturn(Optional.of(comment));

            assertThatThrownBy(() -> feedCommandService.toggleCommentLike(1L, 10L, TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.wrong_feed");
        }

        @Test
        @DisplayName("toggleCommentLike: 삭제된 댓글이면 deleted 예외")
        void toggleCommentLike_deleted_throws() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment comment = createTestComment(10L, feed, OTHER_USER_ID, null);
            comment.setIsDeleted(true);
            when(feedCommentRepository.findById(10L)).thenReturn(Optional.of(comment));

            assertThatThrownBy(() -> feedCommandService.toggleCommentLike(1L, 10L, TEST_USER_ID))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.feed.comment.deleted");
        }

        private void stubReplyCreation(Long feedId, ActivityFeed feed, FeedComment parent) {
            when(activityFeedRepository.findById(feedId)).thenReturn(Optional.of(feed));
            when(feedCommentRepository.findById(parent.getId())).thenReturn(Optional.of(parent));
            when(feedCommentRepository.save(any(FeedComment.class)))
                    .thenAnswer(
                            inv -> {
                                FeedComment c = inv.getArgument(0);
                                setId(c, 100L);
                                return c;
                            });
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);
        }

        @Test
        @DisplayName("대댓글: 스레드 참여자에서 작성자 본인과 부모 작성자는 제외된다")
        void addReply_filtersReplierAndParentAuthorFromThread() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment parent = createTestComment(10L, feed, OTHER_USER_ID, null);
            stubReplyCreation(1L, feed, parent);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null));
            when(feedCommentRepository.findReplyAuthorsByParentId(10L))
                    .thenReturn(List.of(TEST_USER_ID, OTHER_USER_ID, "third-user"));

            feedCommandService.addComment(1L, TEST_USER_ID, createTestReplyRequest("대댓글", 10L));

            ArgumentCaptor<FeedCommentReplyEvent> captor =
                    ArgumentCaptor.forClass(FeedCommentReplyEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().parentCommentAuthorId()).isEqualTo(OTHER_USER_ID);
            assertThat(captor.getValue().threadParticipants()).containsExactly("third-user");
        }

        @Test
        @DisplayName("대댓글: 부모 작성자가 본인이고 다른 참여자도 없으면 이벤트를 발행하지 않는다")
        void addReply_selfParentNoParticipants_noEvent() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment parent = createTestComment(10L, feed, TEST_USER_ID, null);
            stubReplyCreation(1L, feed, parent);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null));
            when(feedCommentRepository.findReplyAuthorsByParentId(10L))
                    .thenReturn(List.of(TEST_USER_ID));

            feedCommandService.addComment(1L, TEST_USER_ID, createTestReplyRequest("대댓글", 10L));

            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("대댓글: 부모 작성자가 본인이어도 다른 참여자가 있으면 부모 작성자 null로 발행한다")
        void addReply_selfParentWithParticipants_publishesWithNullParent() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment parent = createTestComment(10L, feed, TEST_USER_ID, null);
            stubReplyCreation(1L, feed, parent);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(
                            new UserProfileInfo(TEST_USER_ID, "테스트유저", null, 5, null, null, null));
            when(feedCommentRepository.findReplyAuthorsByParentId(10L))
                    .thenReturn(List.of("third-user"));

            feedCommandService.addComment(1L, TEST_USER_ID, createTestReplyRequest("대댓글", 10L));

            ArgumentCaptor<FeedCommentReplyEvent> captor =
                    ArgumentCaptor.forClass(FeedCommentReplyEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().parentCommentAuthorId()).isNull();
            assertThat(captor.getValue().threadParticipants()).containsExactly("third-user");
        }

        @Test
        @DisplayName("deleteComment: 이미 삭제된 댓글을 다시 삭제하면 이벤트를 발행하지 않는다")
        void deleteComment_alreadyDeleted_noEvent() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            FeedComment comment = createTestComment(10L, feed, TEST_USER_ID, null);
            comment.setIsDeleted(true);
            when(feedCommentRepository.findById(10L)).thenReturn(Optional.of(comment));
            when(feedCommentRepository.save(any(FeedComment.class))).thenReturn(comment);

            feedCommandService.deleteComment(1L, 10L, TEST_USER_ID);

            verify(eventPublisher, never()).publishEvent(any(FeedCommentDeletedEvent.class));
        }

        @Test
        @DisplayName("updateFeedImageUrlByExecutionId: imageUrl이 null이면 이미지를 모두 비운다")
        void updateFeedImageUrlByExecutionId_null_clearsImages() {
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setImageUrl("https://x.com/old.jpg");
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            10L, TEST_USER_ID))
                    .thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            feedCommandService.updateFeedImageUrlByExecutionId(10L, TEST_USER_ID, null);

            assertThat(feed.getImageUrl()).isNull();
            verify(activityFeedImageRepository).deleteByFeedId(1L);
            verify(activityFeedImageRepository, never())
                    .save(
                            any(
                                    io.pinkspider.leveluptogethermvp.feedservice.domain.entity
                                            .ActivityFeedImage.class));
        }

        @Test
        @DisplayName("updateFeedImagesByExecutionId: imageUrls가 null이면 빈 목록으로 처리한다")
        void updateFeedImagesByExecutionId_nullList_clearsImages() {
            ActivityFeed feed = createTestFeed(1L, TEST_USER_ID);
            feed.setImageUrl("https://x.com/old.jpg");
            when(activityFeedRepository.findFirstByExecutionIdAndUserIdOrderByCreatedAtDesc(
                            10L, TEST_USER_ID))
                    .thenReturn(Optional.of(feed));
            when(activityFeedRepository.save(any(ActivityFeed.class))).thenReturn(feed);

            feedCommandService.updateFeedImagesByExecutionId(10L, TEST_USER_ID, null);

            assertThat(feed.getImageUrl()).isNull();
            verify(activityFeedImageRepository).deleteByFeedId(1L);
        }
    }

    @Nested
    @DisplayName("LUT-904: 작성자 공개 국가 스냅샷")
    class AuthorCountrySnapshotTest {

        private UserProfileInfo profileWithCountry(String countryCode) {
            return new UserProfileInfo(
                    TEST_USER_ID, "테스트유저", "pic", 5, null, null, null, countryCode);
        }

        @Test
        @DisplayName("직접 만든 피드는 프로필의 공개 국가를 스냅샷으로 남기고 응답 country_code 로 내린다")
        void createFeed_snapshotsCountry() {
            when(userQueryFacadeService.userExistsById(TEST_USER_ID)).thenReturn(true);
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(profileWithCountry("KR"));
            when(gamificationQueryFacadeService.getCombinedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(new TitleInfoDto(null, null, null));
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);
            when(activityFeedRepository.save(any(ActivityFeed.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            ActivityFeedResponse result =
                    feedCommandService.createFeed(TEST_USER_ID, createTestFeedRequest());

            ArgumentCaptor<ActivityFeed> captor = ArgumentCaptor.forClass(ActivityFeed.class);
            verify(activityFeedRepository).save(captor.capture());
            assertThat(captor.getValue().getUserCountryCode()).isEqualTo("KR");
            assertThat(result.getCountryCode()).isEqualTo("KR");
        }

        @Test
        @DisplayName("댓글은 프로필의 공개 국가를 스냅샷으로 남긴다 — 숨긴 작성자는 null")
        void addComment_snapshotsCountry() {
            ActivityFeed feed = createTestFeed(1L, OTHER_USER_ID);
            when(activityFeedRepository.findById(1L)).thenReturn(Optional.of(feed));
            when(userQueryFacadeService.getUserProfile(TEST_USER_ID))
                    .thenReturn(profileWithCountry("JP"), profileWithCountry(null));
            when(feedCommentRepository.save(any(FeedComment.class)))
                    .thenAnswer(
                            inv -> {
                                FeedComment c = inv.getArgument(0);
                                setId(c, 10L);
                                return c;
                            });

            FeedCommentResponse shown =
                    feedCommandService.addComment(
                            1L, TEST_USER_ID, createTestCommentRequest("보이는 국기"));
            FeedCommentResponse hidden =
                    feedCommandService.addComment(
                            1L, TEST_USER_ID, createTestCommentRequest("숨긴 국기"));

            assertThat(shown.getCountryCode()).isEqualTo("JP");
            assertThat(hidden.getCountryCode()).isNull();
        }

        @Test
        @DisplayName("시스템 활동 피드·미션 공유 피드는 공개 국가만 따로 읽어 남긴다")
        void systemFeeds_readPublicCountry() {
            when(userQueryFacadeService.getPublicCountryCode(TEST_USER_ID)).thenReturn("SA");
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);
            when(activityFeedRepository.save(any(ActivityFeed.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            ActivityFeed activity =
                    feedCommandService.createActivityFeed(
                            TEST_USER_ID,
                            "테스트유저",
                            null,
                            5,
                            null,
                            null,
                            null,
                            ActivityType.MISSION_COMPLETED,
                            "미션 완료",
                            null,
                            null,
                            null,
                            null,
                            FeedVisibility.PUBLIC,
                            null,
                            null,
                            null);
            ActivityFeed shared =
                    feedCommandService.createMissionSharedFeed(
                            TEST_USER_ID,
                            "테스트유저",
                            null,
                            5,
                            null,
                            null,
                            null,
                            1L,
                            2L,
                            "미션",
                            null,
                            null,
                            null,
                            null,
                            10,
                            10);

            assertThat(activity.getUserCountryCode()).isEqualTo("SA");
            assertThat(shared.getUserCountryCode()).isEqualTo("SA");
            assertThat(ActivityFeedResponse.from(shared).getCountryCode()).isEqualTo("SA");
        }

        @Test
        @DisplayName("공개 국가 조회가 실패해도 피드는 국기 없이 만든다")
        void systemFeed_countryLookupFails_createsWithoutFlag() {
            when(userQueryFacadeService.getPublicCountryCode(TEST_USER_ID))
                    .thenThrow(new RuntimeException("user db down"));
            when(gamificationQueryFacadeService.getDetailedEquippedTitleInfo(TEST_USER_ID))
                    .thenReturn(EMPTY_DETAILED_TITLE);
            when(activityFeedRepository.save(any(ActivityFeed.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            ActivityFeed shared =
                    feedCommandService.createMissionSharedFeed(
                            TEST_USER_ID,
                            "테스트유저",
                            null,
                            5,
                            null,
                            null,
                            null,
                            1L,
                            2L,
                            "미션",
                            null,
                            null,
                            null,
                            null,
                            10,
                            10);

            assertThat(shared).isNotNull();
            assertThat(shared.getUserCountryCode()).isNull();
        }
    }
}
