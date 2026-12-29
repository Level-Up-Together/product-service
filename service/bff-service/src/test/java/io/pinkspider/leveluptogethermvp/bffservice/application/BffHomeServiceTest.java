package io.pinkspider.leveluptogethermvp.bffservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.SeasonDto;
import io.pinkspider.global.facade.dto.SeasonMvpDataDto;
import io.pinkspider.global.facade.dto.SeasonMvpGuildDto;
import io.pinkspider.global.facade.dto.SeasonMvpPlayerDto;
import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.BffSeasonPlayerResponse;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.HomeDataResponse;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.HomeMvpDataResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.ActivityFeedResponse;
import io.pinkspider.leveluptogethermvp.feedservice.application.FeedQueryService;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.ActivityType;
import io.pinkspider.leveluptogethermvp.feedservice.domain.enums.FeedVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildQueryService;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import io.pinkspider.leveluptogethermvp.noticeservice.api.dto.NoticeResponse;
import io.pinkspider.leveluptogethermvp.noticeservice.application.NoticeService;
import io.pinkspider.leveluptogethermvp.userservice.home.api.dto.MvpGuildResponse;
import io.pinkspider.leveluptogethermvp.userservice.home.api.dto.TodayPlayerResponse;
import io.pinkspider.leveluptogethermvp.userservice.home.application.HomeService;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class BffHomeServiceTest {

    @Mock private FeedQueryService feedQueryService;

    @Mock private HomeService homeService;

    @Mock private MissionCategoryService missionCategoryService;

    @Mock private GuildQueryService guildQueryService;

    @Mock private NoticeService noticeService;

    @Mock private GamificationQueryFacade gamificationQueryFacade;

    @Mock
    private io.pinkspider.leveluptogethermvp.gamificationservice.event.application.EventService
            eventService;

    @Mock
    private io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application
                    .AchievementService
            achievementService;

    // 테스트용 동기 Executor - CompletableFuture가 즉시 실행되도록 함
    private final Executor directExecutor = Runnable::run;

    private BffHomeService bffHomeService;

    private String testUserId;
    private ActivityFeedResponse testFeedResponse;
    private TodayPlayerResponse testPlayerResponse;
    private MvpGuildResponse testMvpGuildResponse;
    private MissionCategoryResponse testCategoryResponse;
    private GuildResponse testGuildResponse;
    private NoticeResponse testNoticeResponse;
    private SeasonDto testSeasonDto;
    private SeasonMvpPlayerDto testSeasonMvpPlayerDto;
    private SeasonMvpGuildDto testSeasonMvpGuildDto;
    private SeasonMvpDataDto testSeasonMvpData;

    @BeforeEach
    void setUp() {
        // BffHomeService 수동 생성 (Executor 주입을 위해)
        bffHomeService =
                new BffHomeService(
                        feedQueryService,
                        homeService,
                        missionCategoryService,
                        guildQueryService,
                        noticeService,
                        eventService,
                        gamificationQueryFacade,
                        achievementService,
                        directExecutor);

        testUserId = "test-user-id";

        testFeedResponse =
                ActivityFeedResponse.builder()
                        .id(1L)
                        .userId(testUserId)
                        .userNickname("테스터")
                        .activityType(ActivityType.MISSION_COMPLETED)
                        .activityTypeDisplayName("미션 완료")
                        .category("MISSION")
                        .title("미션 완료!")
                        .description("테스트 미션을 완료했습니다.")
                        .visibility(FeedVisibility.PUBLIC)
                        .likeCount(5)
                        .commentCount(2)
                        .likedByMe(false)
                        .createdAt(LocalDateTime.now())
                        .build();

        testPlayerResponse =
                TodayPlayerResponse.builder()
                        .userId(testUserId)
                        .nickname("테스터")
                        .profileImageUrl("https://example.com/profile.jpg")
                        .level(5)
                        .title("초보 모험가")
                        .earnedExp(100L)
                        .rank(1)
                        .build();

        testMvpGuildResponse =
                MvpGuildResponse.builder()
                        .guildId(1L)
                        .name("MVP 길드")
                        .imageUrl("https://example.com/guild.jpg")
                        .level(5)
                        .memberCount(10)
                        .earnedExp(5000L)
                        .rank(1)
                        .build();

        testCategoryResponse =
                MissionCategoryResponse.builder()
                        .id(1L)
                        .name("자기계발")
                        .icon("📚")
                        .isActive(true)
                        .build();

        testGuildResponse =
                GuildResponse.builder()
                        .id(1L)
                        .name("테스트 길드")
                        .description("테스트 길드 설명")
                        .visibility(GuildVisibility.PUBLIC)
                        .masterId(testUserId)
                        .maxMembers(50)
                        .currentMemberCount(10)
                        .currentLevel(1)
                        .currentExp(100)
                        .totalExp(100)
                        .categoryId(1L)
                        .categoryName("자기계발")
                        .categoryIcon("📚")
                        .createdAt(LocalDateTime.now())
                        .build();

        testNoticeResponse =
                NoticeResponse.builder()
                        .id(1L)
                        .title("시스템 공지")
                        .content("테스트 공지 내용입니다.")
                        .isActive(true)
                        .createdAt(LocalDateTime.now())
                        .build();

        testSeasonDto =
                new SeasonDto(
                        1L,
                        "2024 윈터 시즌",
                        "겨울 시즌 이벤트입니다.",
                        LocalDateTime.now().minusDays(7),
                        LocalDateTime.now().plusDays(7),
                        1L,
                        "윈터 마스터",
                        "ACTIVE",
                        "진행중");

        testSeasonMvpPlayerDto =
                new SeasonMvpPlayerDto(
                        testUserId,
                        "테스터",
                        "https://example.com/profile.jpg",
                        5,
                        "초보 모험가",
                        null,
                        null,
                        null,
                        null,
                        null,
                        1000L,
                        1,
                        List.of());

        testSeasonMvpGuildDto =
                new SeasonMvpGuildDto(
                        1L, "테스트 길드", "https://example.com/guild.jpg", 3, 10, 5000L, 1);

        testSeasonMvpData =
                new SeasonMvpDataDto(
                        testSeasonDto,
                        List.of(testSeasonMvpPlayerDto),
                        List.of(testSeasonMvpGuildDto));
    }

    @Nested
    @DisplayName("홈 데이터 조회 테스트")
    class GetHomeDataTest {

        @Test
        @DisplayName("모든 데이터를 정상적으로 조회한다")
        void getHomeData_success() {
            // given
            Page<ActivityFeedResponse> feedPage =
                    new PageImpl<>(List.of(testFeedResponse), PageRequest.of(0, 20), 1);
            Page<GuildResponse> guildPage =
                    new PageImpl<>(List.of(testGuildResponse), PageRequest.of(0, 5), 1);

            when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuilds(any(), any(), any())).thenReturn(guildPage);
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when - categoryId = null (전체 조회)
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, null, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getFeeds().getContent()).hasSize(1);
            assertThat(response.getCategories()).hasSize(1);
            assertThat(response.getMyGuilds()).hasSize(1);
            assertThat(response.getPublicGuilds().getContent()).hasSize(1);
            assertThat(response.getNotices()).hasSize(1);
        }

        @Test
        @DisplayName("카테고리별 필터링 데이터를 정상적으로 조회한다")
        void getHomeData_withCategoryFilter_success() {
            // given
            Long categoryId = 1L;
            Page<ActivityFeedResponse> feedPage =
                    new PageImpl<>(List.of(testFeedResponse), PageRequest.of(0, 20), 1);

            when(feedQueryService.getPublicFeedsByCategory(
                            eq(categoryId), anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuildsByCategory(anyString(), eq(categoryId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, categoryId, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getFeeds().getContent()).hasSize(1);
            assertThat(response.getCategories()).hasSize(1);
            assertThat(response.getMyGuilds()).hasSize(1);
            assertThat(response.getPublicGuilds().getContent()).hasSize(1);
            assertThat(response.getNotices()).hasSize(1);
        }

        @Test
        @DisplayName("LUT-548: 카테고리 2개 이상이면 복수 카테고리 피드 조회 + 전체 공개 길드로 분기한다")
        void getHomeData_withMultipleCategories() {
            // given
            List<Long> categoryIds = List.of(1L, 2L);
            Page<ActivityFeedResponse> feedPage =
                    new PageImpl<>(List.of(testFeedResponse), PageRequest.of(0, 20), 1);
            Page<GuildResponse> guildPage =
                    new PageImpl<>(List.of(testGuildResponse), PageRequest.of(0, 5), 1);

            when(feedQueryService.getPublicFeedsByCategories(
                            eq(categoryIds), anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuilds(any(), any(), any())).thenReturn(guildPage);
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, categoryIds, null, 0, 20, 5, "en", null);

            // then
            assertThat(response.getFeeds().getContent()).hasSize(1);
            assertThat(response.getPublicGuilds().getContent()).hasSize(1);
            verify(feedQueryService)
                    .getPublicFeedsByCategories(
                            eq(categoryIds), eq(testUserId), eq(0), eq(20), eq("en"));
            verify(guildQueryService, never()).getPublicGuildsByCategory(any(), any(), any());
        }

        @Test
        @DisplayName("LUT-548: 카테고리 목록이 1개면 기존 단일 카테고리 경로(카테고리별 길드 포함)를 탄다")
        void getHomeData_singleCategoryList_usesLegacyPath() {
            // given
            Page<ActivityFeedResponse> feedPage =
                    new PageImpl<>(List.of(testFeedResponse), PageRequest.of(0, 20), 1);
            when(feedQueryService.getPublicFeedsByCategory(
                            eq(1L), anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuildsByCategory(anyString(), eq(1L), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, List.of(1L), null, 0, 20, 5, null, null);

            // then
            assertThat(response.getFeeds().getContent()).hasSize(1);
            assertThat(response.getPublicGuilds().getContent()).hasSize(1);
        }

        @Test
        @DisplayName("LUT-548: resolveCategoryIds — 복수 우선, null 원소·중복 제거, 없으면 단일 폴백")
        void resolveCategoryIds_rules() {
            assertThat(
                            BffHomeService.resolveCategoryIds(
                                    java.util.Arrays.asList(2L, null, 2L, 1L), 9L))
                    .containsExactly(2L, 1L);
            assertThat(BffHomeService.resolveCategoryIds(List.of(), 9L)).containsExactly(9L);
            assertThat(BffHomeService.resolveCategoryIds(null, null)).isEmpty();
        }

        @Test
        @DisplayName("LUT-273: 전체/카테고리 피드 조회에 locale이 전달된다 (유저 칭호 다국어 치환)")
        void getHomeData_passesLocaleToFeedQueries() {
            // given
            Page<ActivityFeedResponse> feedPage =
                    new PageImpl<>(List.of(testFeedResponse), PageRequest.of(0, 20), 1);
            when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(feedQueryService.getPublicFeedsByCategory(
                            eq(1L), anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuilds(any(), any(), any()))
                    .thenReturn(new PageImpl<>(List.of(testGuildResponse)));
            when(guildQueryService.getPublicGuildsByCategory(anyString(), eq(1L), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when — 전체 피드 + 카테고리 피드 각각 en locale로 호출
            bffHomeService.getHomeData(testUserId, (Long) null, null, 0, 20, 5, "en", null);
            bffHomeService.getHomeData(testUserId, 1L, null, 0, 20, 5, "en", null);

            // then — locale이 feed 조회까지 전달되어야 localizeUserTitles가 동작한다
            verify(feedQueryService).getPublicFeeds(anyString(), anyInt(), anyInt(), eq("en"));
            verify(feedQueryService)
                    .getPublicFeedsByCategory(eq(1L), anyString(), anyInt(), anyInt(), eq("en"));
        }

        @Test
        @DisplayName("LUT-895: 섹션을 다른 스레드에서 조회해도 이 요청의 기기·브라우저 언어(X-Content-Language)로 번역한다")
        void getHomeData_propagatesContentLanguageToWorkers() {
            java.util.concurrent.ExecutorService pool =
                    java.util.concurrent.Executors.newFixedThreadPool(4);
            try {
                BffHomeService threaded =
                        new BffHomeService(
                                feedQueryService,
                                homeService,
                                missionCategoryService,
                                guildQueryService,
                                noticeService,
                                eventService,
                                gamificationQueryFacade,
                                achievementService,
                                pool);
                java.util.concurrent.atomic.AtomicReference<String> feedTarget =
                        new java.util.concurrent.atomic.AtomicReference<>();
                java.util.concurrent.atomic.AtomicReference<String> guildTarget =
                        new java.util.concurrent.atomic.AtomicReference<>();
                Page<ActivityFeedResponse> feedPage =
                        new PageImpl<>(List.of(testFeedResponse), PageRequest.of(0, 20), 1);
                when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                        .thenAnswer(
                                inv -> {
                                    feedTarget.set(ContentLocaleContextHolder.targetLocale("en"));
                                    return feedPage;
                                });
                when(missionCategoryService.getActiveCategories())
                        .thenReturn(List.of(testCategoryResponse));
                when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                        .thenAnswer(
                                inv -> {
                                    guildTarget.set(ContentLocaleContextHolder.targetLocale("en"));
                                    return List.of(testGuildResponse);
                                });
                when(guildQueryService.getPublicGuilds(any(), any(), any()))
                        .thenReturn(new PageImpl<>(List.of(testGuildResponse)));
                when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

                ContentLocaleContextHolder.setFromHeader("zh-Hant-HK");
                try {
                    threaded.getHomeData(testUserId, (Long) null, null, 0, 20, 5, "en", null);
                } finally {
                    ContentLocaleContextHolder.reset();
                }

                assertThat(feedTarget.get()).isEqualTo("zh-TW");
                assertThat(guildTarget.get()).isEqualTo("zh-TW");
            } finally {
                pool.shutdownNow();
            }
        }

        @Test
        @DisplayName("카테고리별 공개 길드 조회 실패 시 빈 목록 반환")
        void getHomeData_withCategory_publicGuildsFetchFailed() {
            // given
            Long categoryId = 1L;
            Page<ActivityFeedResponse> feedPage = new PageImpl<>(List.of(testFeedResponse));

            when(feedQueryService.getPublicFeedsByCategory(
                            eq(categoryId), anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuildsByCategory(anyString(), eq(categoryId), any()))
                    .thenThrow(new RuntimeException("길드 조회 실패"));
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, categoryId, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getPublicGuilds().getContent()).isEmpty();
            assertThat(response.getMyGuilds()).hasSize(1);
        }

        @Test
        @DisplayName("피드 조회 실패 시 빈 목록 반환")
        void getHomeData_feedsFetchFailed() {
            // given
            Page<GuildResponse> guildPage = new PageImpl<>(Collections.emptyList());

            when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                    .thenThrow(new RuntimeException("피드 조회 실패"));
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuilds(any(), any(), any())).thenReturn(guildPage);
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, null, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getFeeds().getContent()).isEmpty();
            // 다른 데이터는 정상 조회
            assertThat(response.getCategories()).hasSize(1);
        }

        @Test
        @DisplayName("카테고리 조회 실패 시 빈 목록 반환")
        void getHomeData_categoriesFetchFailed() {
            // given
            Page<ActivityFeedResponse> feedPage = new PageImpl<>(List.of(testFeedResponse));
            Page<GuildResponse> guildPage = new PageImpl<>(Collections.emptyList());

            when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenThrow(new RuntimeException("카테고리 조회 실패"));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuilds(any(), any(), any())).thenReturn(guildPage);
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, null, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getCategories()).isEmpty();
            // 다른 데이터는 정상 조회
            assertThat(response.getFeeds().getContent()).hasSize(1);
        }

        @Test
        @DisplayName("내 길드 조회 실패 시 빈 목록 반환")
        void getHomeData_myGuildsFetchFailed() {
            // given
            Page<ActivityFeedResponse> feedPage = new PageImpl<>(List.of(testFeedResponse));
            Page<GuildResponse> guildPage = new PageImpl<>(List.of(testGuildResponse));

            when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenThrow(new RuntimeException("내 길드 조회 실패"));
            when(guildQueryService.getPublicGuilds(any(), any(), any())).thenReturn(guildPage);
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, null, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getMyGuilds()).isEmpty();
            // 공개 길드는 정상 조회
            assertThat(response.getPublicGuilds().getContent()).hasSize(1);
        }

        @Test
        @DisplayName("공개 길드 조회 실패 시 빈 목록 반환")
        void getHomeData_publicGuildsFetchFailed() {
            // given
            Page<ActivityFeedResponse> feedPage = new PageImpl<>(List.of(testFeedResponse));

            when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuilds(any(), any(), any()))
                    .thenThrow(new RuntimeException("공개 길드 조회 실패"));
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, null, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getPublicGuilds().getContent()).isEmpty();
            // 내 길드는 정상 조회
            assertThat(response.getMyGuilds()).hasSize(1);
        }

        @Test
        @DisplayName("공지사항 조회 실패 시 빈 목록 반환")
        void getHomeData_noticesFetchFailed() {
            // given
            Page<ActivityFeedResponse> feedPage = new PageImpl<>(List.of(testFeedResponse));
            Page<GuildResponse> guildPage = new PageImpl<>(List.of(testGuildResponse));

            when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(List.of(testGuildResponse));
            when(guildQueryService.getPublicGuilds(any(), any(), any())).thenReturn(guildPage);
            when(noticeService.getActiveNotices()).thenThrow(new RuntimeException("공지사항 조회 실패"));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, null, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getNotices()).isEmpty();
            // 다른 데이터는 정상 조회
            assertThat(response.getFeeds().getContent()).hasSize(1);
        }

        @Test
        @DisplayName("길드에 가입되지 않은 사용자의 홈 데이터를 조회한다")
        void getHomeData_noGuild() {
            // given
            Page<ActivityFeedResponse> feedPage = new PageImpl<>(List.of(testFeedResponse));
            Page<GuildResponse> guildPage = new PageImpl<>(List.of(testGuildResponse));

            when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories())
                    .thenReturn(List.of(testCategoryResponse));
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(Collections.emptyList());
            when(guildQueryService.getPublicGuilds(any(), any(), any())).thenReturn(guildPage);
            when(noticeService.getActiveNotices()).thenReturn(List.of(testNoticeResponse));

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, null, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getMyGuilds()).isEmpty();
            assertThat(response.getPublicGuilds().getContent()).hasSize(1);
        }

        @Test
        @DisplayName("피드가 있는 경우 정상적으로 조회된다")
        void getHomeData_withFeeds() {
            // given
            Page<ActivityFeedResponse> feedPage =
                    new PageImpl<>(List.of(testFeedResponse), PageRequest.of(0, 20), 1);
            Page<GuildResponse> guildPage = new PageImpl<>(Collections.emptyList());

            when(feedQueryService.getPublicFeeds(anyString(), anyInt(), anyInt(), any()))
                    .thenReturn(feedPage);
            when(missionCategoryService.getActiveCategories()).thenReturn(Collections.emptyList());
            when(guildQueryService.getMyGuilds(eq(testUserId), any()))
                    .thenReturn(Collections.emptyList());
            when(guildQueryService.getPublicGuilds(any(), any(), any())).thenReturn(guildPage);
            when(noticeService.getActiveNotices()).thenReturn(Collections.emptyList());

            // when
            HomeDataResponse response =
                    bffHomeService.getHomeData(testUserId, null, 0, 20, 5, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getFeeds()).isNotNull();
            assertThat(response.getFeeds().getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("홈 MVP 데이터 조회 테스트 (QA-222)")
    class GetHomeMvpDataTest {

        @Test
        @DisplayName("MVP 데이터를 정상적으로 조회한다")
        void getHomeMvpData_success() {
            // given
            when(homeService.getTodayPlayers(any(), any())).thenReturn(List.of(testPlayerResponse));
            when(homeService.getMvpGuilds(any())).thenReturn(List.of(testMvpGuildResponse));
            when(gamificationQueryFacade.getSeasonMvpData(any()))
                    .thenReturn(Optional.of(testSeasonMvpData));

            // when - categoryId = null (전체 조회)
            HomeMvpDataResponse response = bffHomeService.getHomeMvpData(null, null, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getRankings()).hasSize(1);
            assertThat(response.getRankings().get(0).getUserId()).isEqualTo(testUserId);
            assertThat(response.getMvpGuilds()).hasSize(1);
            assertThat(response.getMvpGuilds().get(0).getGuildId()).isEqualTo(1L);
            // 시즌 데이터 검증
            assertThat(response.getCurrentSeason()).isNotNull();
            assertThat(response.getCurrentSeason().title()).isEqualTo("2024 윈터 시즌");
            assertThat(response.getSeasonMvpPlayers()).hasSize(1);
            assertThat(response.getSeasonMvpPlayers().get(0).seasonExp()).isEqualTo(1000L);
            assertThat(response.getSeasonMvpGuilds()).hasSize(1);
            assertThat(response.getSeasonMvpGuilds().get(0).seasonExp()).isEqualTo(5000L);
        }

        @Test
        @DisplayName("카테고리별 MVP 데이터를 정상적으로 조회한다")
        void getHomeMvpData_withCategoryFilter_success() {
            // given
            Long categoryId = 1L;
            when(homeService.getTodayPlayersByCategory(eq(categoryId), any(), any()))
                    .thenReturn(List.of(testPlayerResponse));
            when(homeService.getMvpGuilds(any())).thenReturn(List.of(testMvpGuildResponse));
            when(gamificationQueryFacade.getSeasonMvpData(any())).thenReturn(Optional.empty());

            // when
            HomeMvpDataResponse response = bffHomeService.getHomeMvpData(categoryId, null, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getRankings()).hasSize(1);
            assertThat(response.getMvpGuilds()).hasSize(1);
        }

        @Test
        @DisplayName("랭킹 조회 실패 시 빈 목록 반환")
        void getHomeMvpData_rankingsFetchFailed() {
            // given
            when(homeService.getTodayPlayers(any(), any()))
                    .thenThrow(new RuntimeException("랭킹 조회 실패"));
            when(homeService.getMvpGuilds(any())).thenReturn(List.of(testMvpGuildResponse));
            when(gamificationQueryFacade.getSeasonMvpData(any())).thenReturn(Optional.empty());

            // when
            HomeMvpDataResponse response = bffHomeService.getHomeMvpData(null, null, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getRankings()).isEmpty();
            // 다른 데이터는 정상 조회
            assertThat(response.getMvpGuilds()).hasSize(1);
        }

        @Test
        @DisplayName("MVP 길드 조회 실패 시 빈 목록 반환")
        void getHomeMvpData_mvpGuildsFetchFailed() {
            // given
            when(homeService.getTodayPlayers(any(), any())).thenReturn(List.of(testPlayerResponse));
            when(homeService.getMvpGuilds(any())).thenThrow(new RuntimeException("MVP 길드 조회 실패"));
            when(gamificationQueryFacade.getSeasonMvpData(any())).thenReturn(Optional.empty());

            // when
            HomeMvpDataResponse response = bffHomeService.getHomeMvpData(null, null, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getMvpGuilds()).isEmpty();
            // 다른 데이터는 정상 조회
            assertThat(response.getRankings()).hasSize(1);
        }

        /** LUT-1037: 시즌 MVP 플레이어 두 명(testUserId · other-user)이 든 MVP 조회 준비 */
        private void givenSeasonWithTwoPlayers() {
            SeasonMvpPlayerDto other =
                    new SeasonMvpPlayerDto(
                            "other-user",
                            "다른유저",
                            null,
                            3,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            500L,
                            2,
                            List.of(),
                            "JP");
            when(homeService.getTodayPlayers(any(), any())).thenReturn(List.of(testPlayerResponse));
            when(homeService.getMvpGuilds(any())).thenReturn(List.of(testMvpGuildResponse));
            when(gamificationQueryFacade.getSeasonMvpData(any()))
                    .thenReturn(
                            Optional.of(
                                    new SeasonMvpDataDto(
                                            testSeasonDto,
                                            List.of(testSeasonMvpPlayerDto, other),
                                            List.of(testSeasonMvpGuildDto))));
        }

        @Test
        @DisplayName("LUT-1037: 시즌 MVP 플레이어가 구독자면 is_subscriber true, 아니면 false — 구독 조회는 한 번")
        void getHomeMvpData_seasonPlayers_setsIsSubscriber_withSingleBatchLookup() {
            // given
            givenSeasonWithTwoPlayers();
            when(gamificationQueryFacade.getSubscribedUserIds(List.of(testUserId, "other-user")))
                    .thenReturn(java.util.Set.of(testUserId));

            // when
            HomeMvpDataResponse response = bffHomeService.getHomeMvpData(null, null, null);

            // then
            assertThat(response.getSeasonMvpPlayers())
                    .extracting(BffSeasonPlayerResponse::userId)
                    .containsExactly(testUserId, "other-user");
            assertThat(response.getSeasonMvpPlayers())
                    .extracting(BffSeasonPlayerResponse::subscriber)
                    .containsExactly(true, false);
            // 파사드 DTO 의 나머지 값은 그대로 옮긴다
            BffSeasonPlayerResponse second = response.getSeasonMvpPlayers().get(1);
            assertThat(second.nickname()).isEqualTo("다른유저");
            assertThat(second.seasonExp()).isEqualTo(500L);
            assertThat(second.rank()).isEqualTo(2);
            assertThat(second.countryCode()).isEqualTo("JP");
            // 유저마다 부르지 않는다
            verify(gamificationQueryFacade, times(1))
                    .getSubscribedUserIds(List.of(testUserId, "other-user"));
            verify(gamificationQueryFacade, never()).isSubscriptionEntitled(anyString());
        }

        @Test
        @DisplayName("LUT-1037: 구독 조회가 실패해도 시즌 MVP 는 정상 반환되고 false 다")
        void getHomeMvpData_subscriberLookupFails_keepsFalse() {
            // given
            givenSeasonWithTwoPlayers();
            when(gamificationQueryFacade.getSubscribedUserIds(any()))
                    .thenThrow(new RuntimeException("gamification down"));

            // when
            HomeMvpDataResponse response = bffHomeService.getHomeMvpData(null, null, null);

            // then
            assertThat(response.getSeasonMvpPlayers()).hasSize(2);
            assertThat(response.getSeasonMvpPlayers())
                    .extracting(BffSeasonPlayerResponse::subscriber)
                    .containsExactly(false, false);
            assertThat(response.getCurrentSeason()).isNotNull();
            assertThat(response.getRankings()).hasSize(1);
        }

        @Test
        @DisplayName("LUT-1037: 활성 시즌이 없으면 구독 조회를 하지 않는다")
        void getHomeMvpData_noActiveSeason_skipsSubscriberLookup() {
            // given
            when(homeService.getTodayPlayers(any(), any())).thenReturn(List.of(testPlayerResponse));
            when(homeService.getMvpGuilds(any())).thenReturn(List.of(testMvpGuildResponse));
            when(gamificationQueryFacade.getSeasonMvpData(any())).thenReturn(Optional.empty());

            // when
            HomeMvpDataResponse response = bffHomeService.getHomeMvpData(null, null, null);

            // then
            assertThat(response.getSeasonMvpPlayers()).isEmpty();
            verify(gamificationQueryFacade, never()).getSubscribedUserIds(any());
        }

        @Test
        @DisplayName("활성 시즌이 없을 때 시즌 관련 데이터는 null 또는 빈 목록이다")
        void getHomeMvpData_noActiveSeason_nullSeasonData() {
            // given
            when(homeService.getTodayPlayers(any(), any())).thenReturn(List.of(testPlayerResponse));
            when(homeService.getMvpGuilds(any())).thenReturn(List.of(testMvpGuildResponse));
            when(gamificationQueryFacade.getSeasonMvpData(any())).thenReturn(Optional.empty());

            // when
            HomeMvpDataResponse response = bffHomeService.getHomeMvpData(null, null, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getCurrentSeason()).isNull();
            assertThat(response.getSeasonMvpPlayers()).isEmpty();
            assertThat(response.getSeasonMvpGuilds()).isEmpty();
            // 다른 데이터는 정상 조회
            assertThat(response.getRankings()).hasSize(1);
        }

        @Test
        @DisplayName("시즌 데이터 조회 실패 시 빈 데이터 반환")
        void getHomeMvpData_seasonFetchFailed_emptySeasonData() {
            // given
            when(homeService.getTodayPlayers(any(), any())).thenReturn(List.of(testPlayerResponse));
            when(homeService.getMvpGuilds(any())).thenReturn(List.of(testMvpGuildResponse));
            when(gamificationQueryFacade.getSeasonMvpData(any()))
                    .thenThrow(new RuntimeException("시즌 데이터 조회 실패"));

            // when
            HomeMvpDataResponse response = bffHomeService.getHomeMvpData(null, null, null);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getCurrentSeason()).isNull();
            assertThat(response.getSeasonMvpPlayers()).isEmpty();
            assertThat(response.getSeasonMvpGuilds()).isEmpty();
            // 다른 데이터는 정상 조회
            assertThat(response.getRankings()).hasSize(1);
        }
    }
}
