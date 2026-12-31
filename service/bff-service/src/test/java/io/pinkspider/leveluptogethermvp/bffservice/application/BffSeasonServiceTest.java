package io.pinkspider.leveluptogethermvp.bffservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.SeasonDto;
import io.pinkspider.global.facade.dto.SeasonMvpGuildDto;
import io.pinkspider.global.facade.dto.SeasonMvpPlayerDto;
import io.pinkspider.global.facade.dto.SeasonMyRankingDto;
import io.pinkspider.global.facade.dto.SeasonRankRewardDto;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.BffSeasonPlayerResponse;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.SeasonDetailResponse;
import io.pinkspider.leveluptogethermvp.bffservice.api.exception.SeasonNotFoundException;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BffSeasonServiceTest {

    @Mock private GamificationQueryFacade gamificationQueryFacade;

    @Mock private MissionCategoryService missionCategoryService;

    @InjectMocks private BffSeasonService bffSeasonService;

    private String testUserId;
    private SeasonDto testSeasonDto;
    private SeasonRankRewardDto testRankRewardDto;
    private SeasonMvpPlayerDto testPlayerRanking;
    private SeasonMvpGuildDto testGuildRanking;
    private SeasonMyRankingDto testMyRanking;
    private MissionCategoryResponse testCategory;

    @BeforeEach
    void setUp() {
        testUserId = "test-user-id";

        testSeasonDto =
                new SeasonDto(
                        1L,
                        "2025 윈터 시즌",
                        "겨울 시즌 이벤트입니다.",
                        LocalDateTime.of(2025, 1, 1, 0, 0),
                        LocalDateTime.of(2025, 3, 31, 23, 59),
                        100L,
                        "윈터 챔피언",
                        "ACTIVE",
                        "진행중");

        testRankRewardDto =
                new SeasonRankRewardDto(
                        1L,
                        1L,
                        1,
                        1,
                        "1위",
                        "Rank 1",
                        "المركز 1",
                        "1位",
                        null,
                        null,
                        null,
                        null,
                        null,
                        "전체 랭킹",
                        "Overall",
                        "الإجمالي",
                        "総合",
                        101L,
                        "골드 챔피언",
                        "Gold Champion",
                        "بطل ذهبي",
                        "ゴールドチャンピオン",
                        "LEGENDARY",
                        1,
                        true,
                        new io.pinkspider.global.facade.dto.SeasonRewardItemDto(
                                11L,
                                "황금 날개",
                                "Golden Wings",
                                "أجنحة ذهبية",
                                "黄金の翼",
                                "시즌 한정 보상",
                                "Season reward",
                                "مكافأة موسمية",
                                "シーズン報酬",
                                "LEGENDARY",
                                "https://example.com/item.png"));

        testPlayerRanking =
                new SeasonMvpPlayerDto(
                        "user-1",
                        "플레이어1",
                        "https://example.com/profile.jpg",
                        15,
                        "모험가",
                        TitleRarity.RARE,
                        null,
                        null,
                        null,
                        null,
                        10000L,
                        1,
                        List.of(
                                new io.pinkspider.global.facade.dto.EquippedItemRarityDto(
                                        "HEAD", TitleRarity.EPIC)));

        testGuildRanking =
                new SeasonMvpGuildDto(
                        1L, "테스트 길드", "https://example.com/guild.jpg", 10, 25, 50000L, 1);

        testMyRanking = new SeasonMyRankingDto(5, 8500L, 3, 45000L, 1L, "테스트 길드");

        testCategory =
                MissionCategoryResponse.builder()
                        .id(1L)
                        .name("운동")
                        .nameEn("Exercise")
                        .icon("\uD83C\uDFC3")
                        .isActive(true)
                        .build();
    }

    @Nested
    @DisplayName("시즌 상세 데이터 조회 테스트")
    class GetSeasonDetailTest {

        @Test
        @DisplayName("시즌 상세 데이터를 조회한다")
        void getSeasonDetail_success() {
            // given
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonRankRewards(1L))
                    .thenReturn(List.of(testRankRewardDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(List.of(testPlayerRanking));
            when(gamificationQueryFacade.getSeasonGuildRankings(anyLong(), anyInt()))
                    .thenReturn(List.of(testGuildRanking));
            when(gamificationQueryFacade.getMySeasonRanking(anyLong(), anyString()))
                    .thenReturn(testMyRanking);
            when(missionCategoryService.getActiveCategories()).thenReturn(List.of(testCategory));

            // when
            SeasonDetailResponse response =
                    bffSeasonService.getSeasonDetail(1L, testUserId, null, "ko");

            // then
            assertThat(response).isNotNull();
            assertThat(response.season()).isNotNull();
            assertThat(response.season().id()).isEqualTo(1L);
            assertThat(response.season().title()).isEqualTo("2025 윈터 시즌");
            assertThat(response.rankRewards()).hasSize(1);
            assertThat(response.playerRankings()).hasSize(1);
            assertThat(response.guildRankings()).hasSize(1);
            assertThat(response.myRanking()).isNotNull();
            assertThat(response.myRanking().playerRank()).isEqualTo(5);
            assertThat(response.categories()).hasSize(1);
        }

        @Test
        @DisplayName("카테고리명을 지정하여 시즌 상세 데이터를 조회한다")
        void getSeasonDetail_withCategory_success() {
            // given
            String categoryName = "운동";
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonRankRewards(1L))
                    .thenReturn(List.of(testRankRewardDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(List.of(testPlayerRanking));
            when(gamificationQueryFacade.getSeasonGuildRankings(anyLong(), anyInt()))
                    .thenReturn(List.of(testGuildRanking));
            when(gamificationQueryFacade.getMySeasonRanking(anyLong(), anyString()))
                    .thenReturn(testMyRanking);
            when(missionCategoryService.getActiveCategories()).thenReturn(List.of(testCategory));

            // when
            SeasonDetailResponse response =
                    bffSeasonService.getSeasonDetail(1L, testUserId, categoryName, "ko");

            // then
            assertThat(response).isNotNull();
            assertThat(response.season()).isNotNull();
        }

        @Test
        @DisplayName("존재하지 않는 시즌 조회 시 예외를 던진다")
        void getSeasonDetail_seasonNotFound_throwsException() {
            // given
            when(gamificationQueryFacade.getSeasonById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> bffSeasonService.getSeasonDetail(999L, testUserId, null, "ko"))
                    .isInstanceOfSatisfying(
                            SeasonNotFoundException.class,
                            e -> assertThat(e.getCode()).isEqualTo("SEASON_NOT_FOUND"))
                    .hasMessageContaining("error.season.not_found");
        }

        @Test
        @DisplayName("LUT-804: 비로그인(userId null)이면 내 랭킹을 조회하지 않고 빈 값으로 준다")
        void getSeasonDetail_anonymous_emptyMyRanking() {
            // given
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonRankRewards(1L))
                    .thenReturn(List.of(testRankRewardDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(List.of(testPlayerRanking));
            when(gamificationQueryFacade.getSeasonGuildRankings(anyLong(), anyInt()))
                    .thenReturn(List.of(testGuildRanking));
            when(missionCategoryService.getActiveCategories()).thenReturn(List.of(testCategory));

            // when
            SeasonDetailResponse response = bffSeasonService.getSeasonDetail(1L, null, null, "ko");

            // then — 랭킹·보상은 로그인 유저와 같고, 내 랭킹만 빈 값(필드는 그대로 있다)
            assertThat(response.playerRankings()).hasSize(1);
            assertThat(response.rankRewards()).hasSize(1);
            assertThat(response.myRanking()).isEqualTo(SeasonMyRankingDto.empty());
            verify(gamificationQueryFacade, never()).getMySeasonRanking(anyLong(), any());
        }

        @Test
        @DisplayName("보상 조회 실패 시 빈 목록을 반환한다")
        void getSeasonDetail_rewardsFetchFailed_returnsEmptyList() {
            // given
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonRankRewards(1L))
                    .thenThrow(new RuntimeException("DB 오류"));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(List.of(testPlayerRanking));
            when(gamificationQueryFacade.getSeasonGuildRankings(anyLong(), anyInt()))
                    .thenReturn(List.of(testGuildRanking));
            when(gamificationQueryFacade.getMySeasonRanking(anyLong(), anyString()))
                    .thenReturn(testMyRanking);
            when(missionCategoryService.getActiveCategories()).thenReturn(List.of(testCategory));

            // when
            SeasonDetailResponse response =
                    bffSeasonService.getSeasonDetail(1L, testUserId, null, "ko");

            // then
            assertThat(response).isNotNull();
            assertThat(response.rankRewards()).isEmpty();
        }

        @Test
        @DisplayName("플레이어 랭킹 조회 실패 시 빈 목록을 반환한다")
        void getSeasonDetail_playerRankingsFetchFailed_returnsEmptyList() {
            // given
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonRankRewards(1L))
                    .thenReturn(List.of(testRankRewardDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenThrow(new RuntimeException("DB 오류"));
            when(gamificationQueryFacade.getSeasonGuildRankings(anyLong(), anyInt()))
                    .thenReturn(List.of(testGuildRanking));
            when(gamificationQueryFacade.getMySeasonRanking(anyLong(), anyString()))
                    .thenReturn(testMyRanking);
            when(missionCategoryService.getActiveCategories()).thenReturn(List.of(testCategory));

            // when
            SeasonDetailResponse response =
                    bffSeasonService.getSeasonDetail(1L, testUserId, null, "ko");

            // then
            assertThat(response).isNotNull();
            assertThat(response.playerRankings()).isEmpty();
        }

        @Test
        @DisplayName("길드 랭킹 조회 실패 시 빈 목록을 반환한다")
        void getSeasonDetail_guildRankingsFetchFailed_returnsEmptyList() {
            // given
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonRankRewards(1L))
                    .thenReturn(List.of(testRankRewardDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(List.of(testPlayerRanking));
            when(gamificationQueryFacade.getSeasonGuildRankings(anyLong(), anyInt()))
                    .thenThrow(new RuntimeException("DB 오류"));
            when(gamificationQueryFacade.getMySeasonRanking(anyLong(), anyString()))
                    .thenReturn(testMyRanking);
            when(missionCategoryService.getActiveCategories()).thenReturn(List.of(testCategory));

            // when
            SeasonDetailResponse response =
                    bffSeasonService.getSeasonDetail(1L, testUserId, null, "ko");

            // then
            assertThat(response).isNotNull();
            assertThat(response.guildRankings()).isEmpty();
        }

        @Test
        @DisplayName("내 랭킹 조회 실패 시 빈 랭킹 정보를 반환한다")
        void getSeasonDetail_myRankingFetchFailed_returnsEmptyRanking() {
            // given
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonRankRewards(1L))
                    .thenReturn(List.of(testRankRewardDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(List.of(testPlayerRanking));
            when(gamificationQueryFacade.getSeasonGuildRankings(anyLong(), anyInt()))
                    .thenReturn(List.of(testGuildRanking));
            when(gamificationQueryFacade.getMySeasonRanking(anyLong(), anyString()))
                    .thenThrow(new RuntimeException("DB 오류"));
            when(missionCategoryService.getActiveCategories()).thenReturn(List.of(testCategory));

            // when
            SeasonDetailResponse response =
                    bffSeasonService.getSeasonDetail(1L, testUserId, null, "ko");

            // then
            assertThat(response).isNotNull();
            assertThat(response.myRanking()).isNotNull();
            assertThat(response.myRanking().playerRank()).isNull();
        }

        @Test
        @DisplayName("카테고리 조회 실패 시 빈 목록을 반환한다")
        void getSeasonDetail_categoriesFetchFailed_returnsEmptyList() {
            // given
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonRankRewards(1L))
                    .thenReturn(List.of(testRankRewardDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(List.of(testPlayerRanking));
            when(gamificationQueryFacade.getSeasonGuildRankings(anyLong(), anyInt()))
                    .thenReturn(List.of(testGuildRanking));
            when(gamificationQueryFacade.getMySeasonRanking(anyLong(), anyString()))
                    .thenReturn(testMyRanking);
            when(missionCategoryService.getActiveCategories())
                    .thenThrow(new RuntimeException("DB 오류"));

            // when
            SeasonDetailResponse response =
                    bffSeasonService.getSeasonDetail(1L, testUserId, null, "ko");

            // then
            assertThat(response).isNotNull();
            assertThat(response.categories()).isEmpty();
        }
    }

    @Nested
    @DisplayName("현재 활성 시즌 상세 데이터 조회 테스트")
    class GetCurrentSeasonDetailTest {

        @Test
        @DisplayName("현재 활성 시즌 상세 데이터를 조회한다")
        void getCurrentSeasonDetail_success() {
            // given
            when(gamificationQueryFacade.getCurrentSeason()).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonRankRewards(1L))
                    .thenReturn(List.of(testRankRewardDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(List.of(testPlayerRanking));
            when(gamificationQueryFacade.getSeasonGuildRankings(anyLong(), anyInt()))
                    .thenReturn(List.of(testGuildRanking));
            when(gamificationQueryFacade.getMySeasonRanking(anyLong(), anyString()))
                    .thenReturn(testMyRanking);
            when(missionCategoryService.getActiveCategories()).thenReturn(List.of(testCategory));

            // when
            SeasonDetailResponse response =
                    bffSeasonService.getCurrentSeasonDetail(testUserId, null, "ko");

            // then
            assertThat(response).isNotNull();
            assertThat(response.season()).isNotNull();
            assertThat(response.season().id()).isEqualTo(1L);
        }

        @Test
        @DisplayName("활성 시즌이 없는 경우 예외를 던진다")
        void getCurrentSeasonDetail_noActiveSeason_throwsException() {
            // given
            when(gamificationQueryFacade.getCurrentSeason()).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(
                            () -> bffSeasonService.getCurrentSeasonDetail(testUserId, null, "ko"))
                    .isInstanceOfSatisfying(
                            SeasonNotFoundException.class,
                            e -> assertThat(e.getCode()).isEqualTo("NO_ACTIVE_SEASON"))
                    .hasMessageContaining("error.season.no_active");
        }
    }

    @Nested
    @DisplayName("SeasonMyRankingDto 테스트")
    class SeasonMyRankingDtoTest {

        @Test
        @DisplayName("빈 랭킹 정보를 생성한다")
        void empty_createsEmptyRanking() {
            // when
            SeasonMyRankingDto emptyRanking = SeasonMyRankingDto.empty();

            // then
            assertThat(emptyRanking).isNotNull();
            assertThat(emptyRanking.playerRank()).isNull();
            assertThat(emptyRanking.playerSeasonExp()).isEqualTo(0L);
            assertThat(emptyRanking.guildRank()).isNull();
            assertThat(emptyRanking.guildSeasonExp()).isNull();
            assertThat(emptyRanking.guildId()).isNull();
            assertThat(emptyRanking.guildName()).isNull();
        }

        @Test
        @DisplayName("랭킹 정보를 생성한다")
        void constructor_createsRanking() {
            // when
            SeasonMyRankingDto ranking =
                    new SeasonMyRankingDto(1, 10000L, 2, 50000L, 100L, "최강 길드");

            // then
            assertThat(ranking.playerRank()).isEqualTo(1);
            assertThat(ranking.playerSeasonExp()).isEqualTo(10000L);
            assertThat(ranking.guildRank()).isEqualTo(2);
            assertThat(ranking.guildSeasonExp()).isEqualTo(50000L);
            assertThat(ranking.guildId()).isEqualTo(100L);
            assertThat(ranking.guildName()).isEqualTo("최강 길드");
        }
    }

    @Nested
    @DisplayName("LUT-1037 시즌 랭킹 플레이어 구독자 여부(is_subscriber) 테스트")
    class PlayerSubscriberTest {

        private SeasonMvpPlayerDto player(String userId, int rank) {
            return new SeasonMvpPlayerDto(
                    userId,
                    "닉-" + userId,
                    null,
                    10,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    1000L,
                    rank,
                    List.of(),
                    "KR");
        }

        private void givenPlayers(List<SeasonMvpPlayerDto> players) {
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(players);
        }

        @Test
        @DisplayName("구독자는 true, 아니면 false — 구독 조회는 랭킹 유저 전체로 한 번이고 나머지 값은 그대로 옮긴다")
        void getSeasonDetail_setsIsSubscriber_withSingleBatchLookup() {
            // given
            givenPlayers(List.of(player("user-1", 1), player("user-2", 2)));
            when(gamificationQueryFacade.getSubscribedUserIds(List.of("user-1", "user-2")))
                    .thenReturn(java.util.Set.of("user-2"));

            // when
            SeasonDetailResponse response = bffSeasonService.getSeasonDetail(1L, null, null, "ko");

            // then
            assertThat(response.playerRankings())
                    .extracting(BffSeasonPlayerResponse::userId)
                    .containsExactly("user-1", "user-2");
            assertThat(response.playerRankings())
                    .extracting(BffSeasonPlayerResponse::subscriber)
                    .containsExactly(false, true);
            BffSeasonPlayerResponse second = response.playerRankings().get(1);
            assertThat(second.nickname()).isEqualTo("닉-user-2");
            assertThat(second.rank()).isEqualTo(2);
            assertThat(second.seasonExp()).isEqualTo(1000L);
            assertThat(second.countryCode()).isEqualTo("KR");
            // 유저마다 부르지 않는다
            verify(gamificationQueryFacade, times(1))
                    .getSubscribedUserIds(List.of("user-1", "user-2"));
            verify(gamificationQueryFacade, never()).isSubscriptionEntitled(anyString());
        }

        @Test
        @DisplayName("구독 조회가 실패해도 랭킹은 정상 반환되고 false 다")
        void getSeasonDetail_subscriberLookupFails_keepsFalse() {
            // given
            givenPlayers(List.of(player("user-1", 1), player("user-2", 2)));
            when(gamificationQueryFacade.getSubscribedUserIds(any()))
                    .thenThrow(new RuntimeException("gamification down"));

            // when
            SeasonDetailResponse response = bffSeasonService.getSeasonDetail(1L, null, null, "ko");

            // then
            assertThat(response.playerRankings()).hasSize(2);
            assertThat(response.playerRankings())
                    .extracting(BffSeasonPlayerResponse::subscriber)
                    .containsExactly(false, false);
        }

        @Test
        @DisplayName("랭킹이 비었거나 랭킹 조회가 실패하면 구독 조회를 하지 않는다")
        void getSeasonDetail_noPlayers_skipsSubscriberLookup() {
            // given - 첫 조회는 빈 랭킹, 두 번째 조회는 랭킹 조회 실패
            when(gamificationQueryFacade.getSeasonById(1L)).thenReturn(Optional.of(testSeasonDto));
            when(gamificationQueryFacade.getSeasonPlayerRankings(anyLong(), any(), anyInt(), any()))
                    .thenReturn(List.of())
                    .thenThrow(new RuntimeException("DB 오류"));

            // when
            SeasonDetailResponse empty = bffSeasonService.getSeasonDetail(1L, null, null, "ko");
            SeasonDetailResponse failed = bffSeasonService.getSeasonDetail(1L, null, null, "ko");

            // then
            assertThat(empty.playerRankings()).isEmpty();
            assertThat(failed.playerRankings()).isEmpty();
            verify(gamificationQueryFacade, never()).getSubscribedUserIds(any());
        }
    }

    @Nested
    @DisplayName("SeasonDetailResponse 테스트")
    class SeasonDetailResponseTest {

        @Test
        @DisplayName("시즌 상세 응답을 생성한다")
        void of_createsResponse() {
            // given
            SeasonDto seasonDto =
                    new SeasonDto(
                            1L,
                            "테스트 시즌",
                            "설명",
                            LocalDateTime.now(),
                            LocalDateTime.now().plusMonths(3),
                            100L,
                            "보상 칭호",
                            "ACTIVE",
                            "진행중");

            // when
            SeasonDetailResponse response =
                    SeasonDetailResponse.of(
                            seasonDto,
                            Collections.emptyList(),
                            List.of(BffSeasonPlayerResponse.of(testPlayerRanking, false)),
                            List.of(testGuildRanking),
                            testMyRanking,
                            List.of(testCategory));

            // then
            assertThat(response).isNotNull();
            assertThat(response.season()).isEqualTo(seasonDto);
            assertThat(response.rankRewards()).isEmpty();
            assertThat(response.playerRankings()).hasSize(1);
            assertThat(response.guildRankings()).hasSize(1);
            assertThat(response.myRanking()).isEqualTo(testMyRanking);
            assertThat(response.categories()).hasSize(1);
        }
    }
}
