package io.pinkspider.leveluptogethermvp.userservice.home.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.BannerType;
import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.GuildWithMemberCount;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.feign.admin.AdminBannerDto;
import io.pinkspider.global.feign.admin.AdminInternalFeignClient;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import io.pinkspider.leveluptogethermvp.userservice.home.api.dto.HomeBannerResponse;
import io.pinkspider.leveluptogethermvp.userservice.home.api.dto.MvpGuildResponse;
import io.pinkspider.leveluptogethermvp.userservice.home.api.dto.TodayPlayerResponse;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HomeServiceTest {

    @Mock private AdminInternalFeignClient adminInternalFeignClient;

    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    @Mock private UserRepository userRepository;

    @Mock private MissionCategoryService missionCategoryService;

    @Mock private GuildQueryFacade guildQueryFacadeService;

    @InjectMocks private HomeService homeService;

    private String testUserId;
    private Users testUser;
    private Long testCategoryId;
    private MissionCategoryResponse testCategoryResponse;

    @BeforeEach
    void setUp() {
        testUserId = "test-user-id";
        testCategoryId = 1L;

        testUser =
                Users.builder().nickname("테스터").picture("https://example.com/profile.jpg").build();
        setId(testUser, testUserId);

        testCategoryResponse =
                MissionCategoryResponse.builder()
                        .id(testCategoryId)
                        .name("운동")
                        .icon("💪")
                        .isActive(true)
                        .build();
    }

    @Nested
    @DisplayName("오늘의 플레이어 조회 테스트")
    class GetTodayPlayersTest {

        @Test
        @DisplayName("경험치 상위 5명을 정상적으로 조회한다")
        void getTodayPlayers_success() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);
            testUser.updateCountry("KR", true); // LUT-905

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            // 배치 조회 방식으로 변경
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getUserId()).isEqualTo(testUserId);
            assertThat(result.get(0).getNickname()).isEqualTo("테스터");
            assertThat(result.get(0).getLevel()).isEqualTo(5);
            assertThat(result.get(0).getRank()).isEqualTo(1);
            assertThat(result.get(0).getCountryCode()).isEqualTo("KR"); // LUT-905: 공개 국가
        }

        @Test
        @DisplayName("장착 아이템 타입·희귀도를 함께 내려준다 (LUT-424)")
        void getTodayPlayers_returnsEquippedItemRarities() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(testUserId)))
                    .thenReturn(
                            Map.of(
                                    testUserId,
                                    List.of(
                                            new EquippedItemRarityDto("HEAD", TitleRarity.EPIC),
                                            new EquippedItemRarityDto("BASIC", TitleRarity.RARE))));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getEquippedItemRarities()).hasSize(2);
            assertThat(result.get(0).getEquippedItemRarities().get(0).itemType()).isEqualTo("HEAD");
            assertThat(result.get(0).getEquippedItemRarities().get(0).rarity())
                    .isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("장착 아이템이 없는 유저는 빈 배열로 내려준다 (LUT-424)")
        void getTodayPlayers_noEquippedItems_returnsEmptyList() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getEquippedItemRarities()).isEmpty();
        }

        @Test
        @DisplayName("아이템 희귀도 조회 실패 시에도 플레이어 응답은 유지된다 (LUT-424)")
        void getTodayPlayers_itemRarityFetchFailure_keepsResponse() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(testUserId)))
                    .thenThrow(new RuntimeException("gamification_db down"));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getEquippedItemRarities()).isEmpty();
        }

        @Test
        @DisplayName("탈퇴 회원은 건너뛰고 다음 순위로 5명을 채운다 — 후보는 2배로 조회 (LUT-703)")
        void getTodayPlayers_excludesWithdrawnAndFillsFive() {
            // given: 6명 중 2위가 탈퇴 회원
            List<String> ids = List.of("u1", "u2", "u3", "u4", "u5", "u6");
            List<Object[]> topGainers = new ArrayList<>();
            long exp = 600;
            for (String id : ids) {
                topGainers.add(new Object[] {id, exp--});
            }
            List<Users> users = new ArrayList<>();
            for (String id : ids) {
                Users u = Users.builder().nickname("n-" + id).build();
                org.springframework.test.util.ReflectionTestUtils.setField(u, "id", id);
                if (id.equals("u2")) {
                    org.springframework.test.util.ReflectionTestUtils.setField(
                            u,
                            "status",
                            io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums
                                    .UserStatus.WITHDRAWN);
                }
                users.add(u);
            }
            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(
                            any(),
                            any(),
                            eq(org.springframework.data.domain.PageRequest.of(0, 10))))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(ids)).thenReturn(users);
            when(gamificationQueryFacadeService.getUserLevelMap(ids)).thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(ids))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then: u2 제외, u1·u3·u4·u5·u6 가 1~5위
            assertThat(result).hasSize(5);
            assertThat(result.stream().map(TodayPlayerResponse::getUserId))
                    .containsExactly("u1", "u3", "u4", "u5", "u6");
            assertThat(result.get(1).getRank()).isEqualTo(2);
        }

        @Test
        @DisplayName("경험치 획득자가 없으면 빈 목록을 반환한다")
        void getTodayPlayers_emptyList() {
            // given
            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(Collections.emptyList());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("LEFT/RIGHT 칭호를 개별 희귀도와 함께 반환한다")
        void getTodayPlayers_returnsLeftRightTitlesWithIndividualRarity() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            // LEFT 칭호 DTO (RARE 등급)
            UserTitleDto leftUserTitle =
                    new UserTitleDto(
                            1L,
                            testUserId,
                            1L,
                            "용감한",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.RARE,
                            TitlePosition.LEFT,
                            null,
                            null,
                            true,
                            TitlePosition.LEFT,
                            null);

            // RIGHT 칭호 DTO (LEGENDARY 등급)
            UserTitleDto rightUserTitle =
                    new UserTitleDto(
                            2L,
                            testUserId,
                            2L,
                            "전사",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.LEGENDARY,
                            TitlePosition.RIGHT,
                            null,
                            null,
                            true,
                            TitlePosition.RIGHT,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(leftUserTitle, rightUserTitle)));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            TodayPlayerResponse player = result.get(0);

            // 개별 칭호 정보 검증
            assertThat(player.getLeftTitle()).isEqualTo("용감한");
            assertThat(player.getLeftTitleRarity()).isEqualTo(TitleRarity.RARE);
            assertThat(player.getRightTitle()).isEqualTo("전사");
            assertThat(player.getRightTitleRarity()).isEqualTo(TitleRarity.LEGENDARY);

            // 합쳐진 칭호와 가장 높은 등급 (기존 호환성)
            assertThat(player.getTitle()).isEqualTo("용감한 전사");
            assertThat(player.getTitleRarity()).isEqualTo(TitleRarity.LEGENDARY);
        }

        @Test
        @DisplayName("LEFT 칭호만 있을 때 정상적으로 반환한다")
        void getTodayPlayers_returnsLeftTitleOnly() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            UserTitleDto leftUserTitle =
                    new UserTitleDto(
                            1L,
                            testUserId,
                            1L,
                            "빠른",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.EPIC,
                            TitlePosition.LEFT,
                            null,
                            null,
                            true,
                            TitlePosition.LEFT,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(leftUserTitle)));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            TodayPlayerResponse player = result.get(0);

            assertThat(player.getLeftTitle()).isEqualTo("빠른");
            assertThat(player.getLeftTitleRarity()).isEqualTo(TitleRarity.EPIC);
            assertThat(player.getRightTitle()).isNull();
            assertThat(player.getRightTitleRarity()).isNull();
            assertThat(player.getTitle()).isEqualTo("빠른");
            assertThat(player.getTitleRarity()).isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("전체 MVP 조회 시 모든 카테고리의 경험치가 합산된 결과를 반환한다")
        void getTodayPlayers_aggregatesAllCategories() {
            // given
            // Repository는 categoryName IS NOT NULL인 모든 경험치를 합산해서 반환
            String user1 = "user-1";
            String user2 = "user-2";

            // user1의 총 합산 경험치 500 (운동 200 + 독서 200 + 기타 100)
            // user2의 총 합산 경험치 300 (기타 300 - 출석/업적 보상)
            Object[] row1 = {user1, 500L};
            Object[] row2 = {user2, 300L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);
            topGainers.add(row2);

            Users user1Entity =
                    Users.builder().nickname("플레이어1").picture("https://example.com/1.jpg").build();
            setId(user1Entity, user1);

            Users user2Entity =
                    Users.builder().nickname("플레이어2").picture("https://example.com/2.jpg").build();
            setId(user2Entity, user2);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(user1, user2)))
                    .thenReturn(List.of(user1Entity, user2Entity));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(user1, user2)))
                    .thenReturn(Map.of(user1, 10, user2, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(user1, user2)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(2);

            // 1등: user1 (500 경험치 - 모든 카테고리 합산)
            assertThat(result.get(0).getUserId()).isEqualTo(user1);
            assertThat(result.get(0).getEarnedExp()).isEqualTo(500L);
            assertThat(result.get(0).getRank()).isEqualTo(1);

            // 2등: user2 (300 경험치 - 기타 카테고리만 있어도 MVP에 포함)
            assertThat(result.get(1).getUserId()).isEqualTo(user2);
            assertThat(result.get(1).getEarnedExp()).isEqualTo(300L);
            assertThat(result.get(1).getRank()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("LUT-1037 구독자 여부(is_subscriber) 테스트")
    class SubscriberFlagTest {

        private Users user(String id, boolean withdrawn) {
            Users u = Users.builder().nickname("n-" + id).build();
            setId(u, id);
            if (withdrawn) {
                org.springframework.test.util.ReflectionTestUtils.setField(
                        u,
                        "status",
                        io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums
                                .UserStatus.WITHDRAWN);
            }
            return u;
        }

        /** 오늘 경험치 순 u1 · u2(탈퇴) · u3 — 화면에는 u1 · u3 만 나간다 */
        private void givenTodayPlayers() {
            List<String> ids = List.of("u1", "u2", "u3");
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(new Object[] {"u1", 300L});
            topGainers.add(new Object[] {"u2", 200L});
            topGainers.add(new Object[] {"u3", 100L});
            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(ids))
                    .thenReturn(List.of(user("u1", false), user("u2", true), user("u3", false)));
            when(gamificationQueryFacadeService.getUserLevelMap(ids)).thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(ids))
                    .thenReturn(Map.of());
        }

        @Test
        @DisplayName("오늘의 MVP: 구독자는 true, 아니면 false — 구독 조회는 화면에 나가는 유저로 한 번")
        void getTodayPlayers_setsIsSubscriber_withSingleBatchLookup() {
            // given
            givenTodayPlayers();
            when(gamificationQueryFacadeService.getSubscribedUserIds(List.of("u1", "u3")))
                    .thenReturn(java.util.Set.of("u3"));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result)
                    .extracting(TodayPlayerResponse::getUserId)
                    .containsExactly("u1", "u3");
            assertThat(result)
                    .extracting(TodayPlayerResponse::getIsSubscriber)
                    .containsExactly(false, true);
            // 유저마다 부르지 않는다
            verify(gamificationQueryFacadeService, times(1))
                    .getSubscribedUserIds(List.of("u1", "u3"));
            verify(gamificationQueryFacadeService, never()).isSubscriptionEntitled(any());
        }

        @Test
        @DisplayName("오늘의 MVP: 구독 조회가 실패해도 목록은 정상 반환되고 false 다")
        void getTodayPlayers_subscriberLookupFails_keepsFalse() {
            // given
            givenTodayPlayers();
            when(gamificationQueryFacadeService.getSubscribedUserIds(List.of("u1", "u3")))
                    .thenThrow(new RuntimeException("gamification_db down"));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(2);
            assertThat(result)
                    .extracting(TodayPlayerResponse::getIsSubscriber)
                    .containsExactly(false, false);
            assertThat(result.get(1).getRank()).isEqualTo(2);
        }

        @Test
        @DisplayName("카테고리 MVP: 추천 유저와 자동 선정 유저를 합친 목록으로 구독 조회를 한 번만 한다")
        void getTodayPlayersByCategory_setsIsSubscriber_withSingleBatchLookup() {
            // given - 추천(featured) 1명 + 자동 선정 1명 (후보는 두 번에 나눠 붙는다)
            String featuredUserId = "featured-user-id";
            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(List.of(featuredUserId));
            when(userRepository.findAllById(List.of(featuredUserId)))
                    .thenReturn(List.of(user(featuredUserId, false)));
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenReturn(testCategoryResponse);
            List<Object[]> autoGainers = new ArrayList<>();
            autoGainers.add(new Object[] {testUserId, 100L});
            when(gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                            eq("운동"), any(), any(), any()))
                    .thenReturn(autoGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getSubscribedUserIds(
                            List.of(featuredUserId, testUserId)))
                    .thenReturn(java.util.Set.of(featuredUserId));

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId);

            // then
            assertThat(result)
                    .extracting(TodayPlayerResponse::getUserId)
                    .containsExactly(featuredUserId, testUserId);
            assertThat(result)
                    .extracting(TodayPlayerResponse::getIsSubscriber)
                    .containsExactly(true, false);
            verify(gamificationQueryFacadeService, times(1)).getSubscribedUserIds(anyList());
        }

        @Test
        @DisplayName("목록이 비면 구독 조회를 하지 않는다")
        void emptyList_skipsSubscriberLookup() {
            // given
            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(Collections.emptyList());
            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(Collections.emptyList());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenThrow(new RuntimeException("category not found"));

            // when
            List<TodayPlayerResponse> all = homeService.getTodayPlayers();
            List<TodayPlayerResponse> byCategory =
                    homeService.getTodayPlayersByCategory(testCategoryId);

            // then
            assertThat(all).isEmpty();
            assertThat(byCategory).isEmpty();
            verify(gamificationQueryFacadeService, never()).getSubscribedUserIds(anyList());
        }
    }

    @Nested
    @DisplayName("카테고리별 오늘의 플레이어 조회 테스트")
    class GetTodayPlayersByCategoryTest {

        @Test
        @DisplayName("Featured Player 우선 표시 후 자동 선정 플레이어를 조회한다")
        void getTodayPlayersByCategory_hybridSelection() {
            // given
            String featuredUserId = "featured-user-id";
            Users featuredUser =
                    Users.builder()
                            .nickname("추천 플레이어")
                            .picture("https://example.com/featured.jpg")
                            .build();
            setId(featuredUser, featuredUserId);
            featuredUser.updateCountry("JP", true); // LUT-905

            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(List.of(featuredUserId));
            when(userRepository.findAllById(List.of(featuredUserId)))
                    .thenReturn(List.of(featuredUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(featuredUserId)))
                    .thenReturn(Map.of(featuredUserId, 10));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(featuredUserId)))
                    .thenReturn(Map.of());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenReturn(testCategoryResponse);

            // 자동 선정용 (Featured Player로 이미 5명 미만)
            Object[] row1 = {testUserId, 100L};
            List<Object[]> autoGainers = new ArrayList<>();
            autoGainers.add(row1);
            when(gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                            eq("운동"), any(), any(), any()))
                    .thenReturn(autoGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId);

            // then
            assertThat(result).hasSize(2);
            // Featured Player가 먼저
            assertThat(result.get(0).getUserId()).isEqualTo(featuredUserId);
            assertThat(result.get(0).getRank()).isEqualTo(1);
            assertThat(result.get(0).getCountryCode()).isEqualTo("JP"); // LUT-905
            assertThat(result.get(1).getCountryCode()).isNull(); // 국기 안 켬
            // 자동 선정이 그 다음
            assertThat(result.get(1).getUserId()).isEqualTo(testUserId);
            assertThat(result.get(1).getRank()).isEqualTo(2);
        }

        @Test
        @DisplayName("Featured Player가 없으면 자동 선정만 조회한다")
        void getTodayPlayersByCategory_onlyAutoSelection() {
            // given
            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(Collections.emptyList());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenReturn(testCategoryResponse);

            Object[] row1 = {testUserId, 100L};
            List<Object[]> autoGainers = new ArrayList<>();
            autoGainers.add(row1);
            when(gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                            eq("운동"), any(), any(), any()))
                    .thenReturn(autoGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getUserId()).isEqualTo(testUserId);
        }

        @Test
        @DisplayName("중복된 사용자는 제외된다")
        void getTodayPlayersByCategory_noDuplicates() {
            // given
            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(List.of(testUserId));
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenReturn(testCategoryResponse);

            // 자동 선정에도 동일한 사용자
            Object[] row1 = {testUserId, 100L};
            List<Object[]> autoGainers = new ArrayList<>();
            autoGainers.add(row1);
            when(gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                            eq("운동"), any(), any(), any()))
                    .thenReturn(autoGainers);

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId);

            // then
            assertThat(result).hasSize(1); // 중복 제거됨
            assertThat(result.get(0).getUserId()).isEqualTo(testUserId);
        }

        @Test
        @DisplayName("카테고리가 없으면 빈 목록을 반환한다")
        void getTodayPlayersByCategory_categoryNotFound() {
            // given
            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(Collections.emptyList());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenThrow(
                            new io.pinkspider.global.exception.CustomException(
                                    "NOT_FOUND", "카테고리를 찾을 수 없습니다."));

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId);

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("최대 5명까지만 반환한다")
        void getTodayPlayersByCategory_maxFivePlayers() {
            // given
            // 6명의 Featured Player 생성
            List<String> manyFeaturedUserIds = new java.util.ArrayList<>();
            List<Users> manyFeaturedUsers = new java.util.ArrayList<>();
            for (int i = 1; i <= 6; i++) {
                String userId = "user-" + i;
                manyFeaturedUserIds.add(userId);

                Users user =
                        Users.builder()
                                .nickname("사용자 " + i)
                                .picture("https://example.com/" + i + ".jpg")
                                .build();
                setId(user, userId);
                manyFeaturedUsers.add(user);
            }

            lenient().when(userRepository.findAllById(any())).thenReturn(manyFeaturedUsers);
            lenient()
                    .when(gamificationQueryFacadeService.getUserLevelMap(any()))
                    .thenReturn(Map.of());
            lenient()
                    .when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(any()))
                    .thenReturn(Map.of());

            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(manyFeaturedUserIds);

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId);

            // then
            assertThat(result).hasSize(5); // 최대 5명
        }
    }

    @Nested
    @DisplayName("배너 조회 테스트")
    class GetBannersTest {

        private AdminBannerDto createTestBannerDto(Long id, String title, BannerType type) {
            return new AdminBannerDto(
                    id,
                    type.name(),
                    title,
                    "테스트 설명",
                    "https://example.com/banner.jpg",
                    null,
                    null,
                    null,
                    1,
                    true,
                    LocalDateTime.now(),
                    LocalDateTime.now().plusDays(7),
                    LocalDateTime.now(),
                    LocalDateTime.now());
        }

        @Test
        @DisplayName("활성 배너 목록을 조회한다")
        void getActiveBanners_success() {
            // given
            AdminBannerDto banner1 = createTestBannerDto(1L, "배너1", BannerType.NOTICE);
            AdminBannerDto banner2 = createTestBannerDto(2L, "배너2", BannerType.EVENT);

            when(adminInternalFeignClient.getActiveBanners()).thenReturn(List.of(banner1, banner2));

            // when
            List<HomeBannerResponse> result = homeService.getActiveBanners();

            // then
            assertThat(result).hasSize(2);
            assertThat(result.get(0).getTitle()).isEqualTo("배너1");
        }

        @Test
        @DisplayName("특정 유형의 배너만 조회한다")
        void getActiveBannersByType_success() {
            // given
            AdminBannerDto eventBanner = createTestBannerDto(1L, "이벤트배너", BannerType.EVENT);

            when(adminInternalFeignClient.getBannersByType("EVENT"))
                    .thenReturn(List.of(eventBanner));

            // when
            List<HomeBannerResponse> result = homeService.getActiveBannersByType(BannerType.EVENT);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTitle()).isEqualTo("이벤트배너");
        }
    }

    @Nested
    @DisplayName("MVP 길드 조회 테스트")
    class GetMvpGuildsTest {

        @Test
        @DisplayName("MVP 길드 목록을 조회한다")
        void getMvpGuilds_success() {
            // given
            Long guildId = 1L;

            Object[] row1 = {guildId, 500L};
            List<Object[]> topGuilds = new ArrayList<>();
            topGuilds.add(row1);

            GuildWithMemberCount guildWithCount =
                    new GuildWithMemberCount(
                            guildId, "테스트길드", "https://example.com/guild.jpg", 5, 10);

            when(guildQueryFacadeService.getTopExpGuildsByPeriod(any(), any(), any()))
                    .thenReturn(topGuilds);
            when(guildQueryFacadeService.getGuildsWithMemberCounts(List.of(guildId)))
                    .thenReturn(List.of(guildWithCount));

            // when
            List<MvpGuildResponse> result = homeService.getMvpGuilds();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("테스트길드");
            assertThat(result.get(0).getEarnedExp()).isEqualTo(500L);
            assertThat(result.get(0).getRank()).isEqualTo(1);
        }

        @Test
        @DisplayName("경험치 획득 길드가 없으면 빈 목록을 반환한다")
        void getMvpGuilds_empty() {
            // given
            when(guildQueryFacadeService.getTopExpGuildsByPeriod(any(), any(), any()))
                    .thenReturn(List.of());

            // when
            List<MvpGuildResponse> result = homeService.getMvpGuilds();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("비활성 길드는 제외된다")
        void getMvpGuilds_skipInactiveGuilds() {
            // given
            Long guildId = 1L;
            Object[] row1 = {guildId, 500L};
            List<Object[]> topGuilds = new ArrayList<>();
            topGuilds.add(row1);

            when(guildQueryFacadeService.getTopExpGuildsByPeriod(any(), any(), any()))
                    .thenReturn(topGuilds);
            when(guildQueryFacadeService.getGuildsWithMemberCounts(List.of(guildId)))
                    .thenReturn(Collections.emptyList()); // 비활성 길드

            // when
            List<MvpGuildResponse> result = homeService.getMvpGuilds();

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("다국어 지원 테스트")
    class MultilingualTest {

        @Test
        @DisplayName("영어로 오늘의 플레이어를 조회한다")
        void getTodayPlayers_withEnglishLocale() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            UserTitleDto leftUserTitle =
                    new UserTitleDto(
                            1L,
                            testUserId,
                            1L,
                            "용감한",
                            "Brave",
                            "شجاع",
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.RARE,
                            TitlePosition.LEFT,
                            null,
                            null,
                            true,
                            TitlePosition.LEFT,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(leftUserTitle)));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers("en");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getLeftTitle()).isEqualTo("Brave");
        }

        @Test
        @DisplayName("아랍어로 카테고리별 플레이어를 조회한다")
        void getTodayPlayersByCategory_withArabicLocale() {
            // given
            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(Collections.emptyList());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenReturn(testCategoryResponse);

            Object[] row1 = {testUserId, 100L};
            List<Object[]> autoGainers = new ArrayList<>();
            autoGainers.add(row1);

            UserTitleDto rightUserTitle =
                    new UserTitleDto(
                            2L,
                            testUserId,
                            2L,
                            "전사",
                            "Warrior",
                            "محارب",
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.LEGENDARY,
                            TitlePosition.RIGHT,
                            null,
                            null,
                            true,
                            TitlePosition.RIGHT,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                            eq("운동"), any(), any(), any()))
                    .thenReturn(autoGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(rightUserTitle)));

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId, "ar");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getRightTitle()).isEqualTo("محارب");
        }
    }

    @Nested
    @DisplayName("buildTitleInfoFromList 분기 테스트")
    class BuildTitleInfoFromListTest {

        @Test
        @DisplayName("RIGHT 칭호만 있을 때 combinedTitle이 rightTitle과 같다")
        void getTodayPlayers_rightTitleOnly() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            UserTitleDto rightUserTitle =
                    new UserTitleDto(
                            2L,
                            testUserId,
                            2L,
                            "전사",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.EPIC,
                            TitlePosition.RIGHT,
                            null,
                            null,
                            true,
                            TitlePosition.RIGHT,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(rightUserTitle)));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            TodayPlayerResponse player = result.get(0);
            assertThat(player.getRightTitle()).isEqualTo("전사");
            assertThat(player.getLeftTitle()).isNull();
            assertThat(player.getTitle()).isEqualTo("전사");
            assertThat(player.getTitleRarity()).isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("LEFT/RIGHT 칭호에서 LEFT rarity가 더 높으면 LEFT 색상 코드가 사용된다")
        void getTodayPlayers_leftRarityHigher_usesLeftColorCode() {
            // given
            Object[] row1 = {testUserId, 200L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            UserTitleDto leftUserTitle =
                    new UserTitleDto(
                            1L,
                            testUserId,
                            1L,
                            "전설의",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.LEGENDARY,
                            TitlePosition.LEFT,
                            "#FF0000",
                            null,
                            true,
                            TitlePosition.LEFT,
                            null);

            UserTitleDto rightUserTitle =
                    new UserTitleDto(
                            2L,
                            testUserId,
                            2L,
                            "전사",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.COMMON,
                            TitlePosition.RIGHT,
                            "#00FF00",
                            null,
                            true,
                            TitlePosition.RIGHT,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 10));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(leftUserTitle, rightUserTitle)));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTitleRarity()).isEqualTo(TitleRarity.LEGENDARY);
            assertThat(result.get(0).getTitleColorCode()).isEqualTo("#FF0000");
        }

        @Test
        @DisplayName("LEFT/RIGHT 칭호에서 RIGHT rarity가 더 높으면 RIGHT 색상 코드가 사용된다")
        void getTodayPlayers_rightRarityHigher_usesRightColorCode() {
            // given
            Object[] row1 = {testUserId, 200L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            UserTitleDto leftUserTitle =
                    new UserTitleDto(
                            1L,
                            testUserId,
                            1L,
                            "용감한",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.COMMON,
                            TitlePosition.LEFT,
                            "#AAAAAA",
                            null,
                            true,
                            TitlePosition.LEFT,
                            null);

            UserTitleDto rightUserTitle =
                    new UserTitleDto(
                            2L,
                            testUserId,
                            2L,
                            "용의 심장",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.LEGENDARY,
                            TitlePosition.RIGHT,
                            "#FFD700",
                            null,
                            true,
                            TitlePosition.RIGHT,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 15));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(leftUserTitle, rightUserTitle)));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTitleRarity()).isEqualTo(TitleRarity.LEGENDARY);
            assertThat(result.get(0).getTitleColorCode()).isEqualTo("#FFD700");
        }

        @Test
        @DisplayName("칭호 목록이 null일 때 빈 TitleInfo를 반환한다")
        void getTodayPlayers_titlesNull_emptyTitleInfo() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            // titleMap에 testUserId 없음 → null
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTitle()).isNull();
            assertThat(result.get(0).getTitleRarity()).isNull();
            assertThat(result.get(0).getLeftTitle()).isNull();
            assertThat(result.get(0).getRightTitle()).isNull();
        }

        @Test
        @DisplayName("칭호 중 LEFT도 RIGHT도 아닌 포지션은 무시된다")
        void getTodayPlayers_noLeftOrRightPosition_titleInfoEmpty() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            // BOTH 포지션 등 LEFT/RIGHT 아닌 경우
            UserTitleDto otherTitle =
                    new UserTitleDto(
                            1L,
                            testUserId,
                            1L,
                            "기타칭호",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.RARE,
                            null, // equippedPosition = null
                            null,
                            null,
                            true,
                            null,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(otherTitle)));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getLeftTitle()).isNull();
            assertThat(result.get(0).getRightTitle()).isNull();
        }
    }

    @Nested
    @DisplayName("getMvpGuilds timezone 지원 테스트")
    class GetMvpGuildsTimezoneTest {

        @Test
        @DisplayName("timezone 지정 시 해당 타임존 기준으로 MVP 길드를 조회한다")
        void getMvpGuilds_withTimezone() {
            // given
            Long guildId = 1L;
            Object[] row1 = {guildId, 300L};
            List<Object[]> topGuilds = new ArrayList<>();
            topGuilds.add(row1);

            io.pinkspider.global.facade.dto.GuildWithMemberCount guildWithCount =
                    new io.pinkspider.global.facade.dto.GuildWithMemberCount(
                            guildId, "글로벌길드", "https://example.com/guild.jpg", 3, 20);

            when(guildQueryFacadeService.getTopExpGuildsByPeriod(any(), any(), any()))
                    .thenReturn(topGuilds);
            when(guildQueryFacadeService.getGuildsWithMemberCounts(List.of(guildId)))
                    .thenReturn(List.of(guildWithCount));

            // when
            List<io.pinkspider.leveluptogethermvp.userservice.home.api.dto.MvpGuildResponse>
                    result = homeService.getMvpGuilds("America/New_York");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("글로벌길드");
            assertThat(result.get(0).getEarnedExp()).isEqualTo(300L);
        }

        @Test
        @DisplayName("timezone이 null이면 기본 Asia/Seoul을 사용한다")
        void getMvpGuilds_timezoneNull_usesDefault() {
            // given
            Long guildId = 2L;
            Object[] row1 = {guildId, 500L};
            List<Object[]> topGuilds = new ArrayList<>();
            topGuilds.add(row1);

            io.pinkspider.global.facade.dto.GuildWithMemberCount guildWithCount =
                    new io.pinkspider.global.facade.dto.GuildWithMemberCount(
                            guildId, "서울길드", null, 7, 30);

            when(guildQueryFacadeService.getTopExpGuildsByPeriod(any(), any(), any()))
                    .thenReturn(topGuilds);
            when(guildQueryFacadeService.getGuildsWithMemberCounts(List.of(guildId)))
                    .thenReturn(List.of(guildWithCount));

            // when
            List<io.pinkspider.leveluptogethermvp.userservice.home.api.dto.MvpGuildResponse>
                    result = homeService.getMvpGuilds((String) null);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("서울길드");
        }
    }

    @Nested
    @DisplayName("getTodayPlayersByCategory 추가 분기 테스트")
    class GetTodayPlayersByCategoryExtraTest {

        @Test
        @DisplayName("timezone 지정 시 카테고리별 플레이어를 조회한다")
        void getTodayPlayersByCategory_withTimezone() {
            // given
            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(Collections.emptyList());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenReturn(testCategoryResponse);

            Object[] row1 = {testUserId, 100L};
            List<Object[]> autoGainers = new ArrayList<>();
            autoGainers.add(row1);
            when(gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                            eq("운동"), any(), any(), any()))
                    .thenReturn(autoGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(
                            testCategoryId, "ko", "America/Los_Angeles");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getUserId()).isEqualTo(testUserId);
        }

        @Test
        @DisplayName("자동 선정 플레이어가 5명을 채울 때 결과가 제한된다")
        void getTodayPlayersByCategory_autoFillsToMax() {
            // given
            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(Collections.emptyList());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenReturn(testCategoryResponse);

            // 6명의 자동 선정 데이터
            List<Object[]> autoGainers = new ArrayList<>();
            List<Users> autoUsers = new java.util.ArrayList<>();
            for (int i = 1; i <= 6; i++) {
                String uid = "auto-user-" + i;
                autoGainers.add(new Object[] {uid, (long) (100 * i)});

                Users u = Users.builder().nickname("자동" + i).build();
                setId(u, uid);
                autoUsers.add(u);
            }
            lenient().when(userRepository.findAllById(any())).thenReturn(autoUsers);
            lenient()
                    .when(gamificationQueryFacadeService.getUserLevelMap(any()))
                    .thenReturn(Map.of());
            lenient()
                    .when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(any()))
                    .thenReturn(Map.of());

            when(gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                            eq("운동"), any(), any(), any()))
                    .thenReturn(autoGainers);

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId);

            // then
            assertThat(result.size()).isLessThanOrEqualTo(5);
        }
    }

    @Nested
    @DisplayName("getTodayPlayers userMap 미포함 사용자 처리 테스트")
    class TodayPlayersUserNotInMapTest {

        @Test
        @DisplayName("userMap에 없는 사용자는 결과에서 스킵된다")
        void getTodayPlayers_userNotInMap_skipped() {
            // given
            String unknownUserId = "unknown-user-id";
            Object[] row1 = {unknownUserId, 500L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            // userMap에 unknownUserId 없음
            when(userRepository.findAllById(List.of(unknownUserId))).thenReturn(List.of());
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(unknownUserId)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(unknownUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("levelMap에 없는 사용자는 기본 레벨 1로 처리된다")
        void getTodayPlayers_userNotInLevelMap_usesDefaultLevel() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            // levelMap에 없음 → getOrDefault(userId, 1)
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getLevel()).isEqualTo(1);
        }

        @Test
        @DisplayName("타임존 지정 시 해당 타임존 기준으로 오늘의 플레이어를 조회한다")
        void getTodayPlayers_withTimezone() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayers("en", "America/New_York");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getUserId()).isEqualTo(testUserId);
        }
    }

    @Nested
    @DisplayName("사용자 조회 실패 시 처리 테스트")
    class UserNotFoundTest {

        @Test
        @DisplayName("사용자를 찾을 수 없으면 해당 플레이어를 스킵한다")
        void getTodayPlayersByCategory_userNotFound_skip() {
            // given
            String missingUserId = "missing-user-id";

            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(List.of(missingUserId));
            when(userRepository.findAllById(List.of(missingUserId))).thenReturn(List.of());
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(missingUserId)))
                    .thenReturn(Map.of());
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(missingUserId)))
                    .thenReturn(Map.of());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenReturn(testCategoryResponse);

            Object[] row1 = {testUserId, 100L};
            List<Object[]> autoGainers = new ArrayList<>();
            autoGainers.add(row1);
            when(gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                            eq("운동"), any(), any(), any()))
                    .thenReturn(autoGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId);

            // then
            assertThat(result).hasSize(1); // missing user는 스킵됨
            assertThat(result.get(0).getUserId()).isEqualTo(testUserId);
        }
    }

    @Nested
    @DisplayName("getActiveBanners 빈 목록 테스트")
    class GetActiveBannersEmptyTest {

        @Test
        @DisplayName("활성 배너가 없으면 빈 목록을 반환한다")
        void getActiveBanners_empty() {
            // given
            when(adminInternalFeignClient.getActiveBanners()).thenReturn(Collections.emptyList());

            // when
            java.util.List<
                            io.pinkspider.leveluptogethermvp.userservice.home.api.dto
                                    .HomeBannerResponse>
                    result = homeService.getActiveBanners();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("특정 타입 배너가 없으면 빈 목록을 반환한다")
        void getActiveBannersByType_empty() {
            // given
            when(adminInternalFeignClient.getBannersByType("NOTICE"))
                    .thenReturn(Collections.emptyList());

            // when
            java.util.List<
                            io.pinkspider.leveluptogethermvp.userservice.home.api.dto
                                    .HomeBannerResponse>
                    result =
                            homeService.getActiveBannersByType(
                                    io.pinkspider.global.enums.BannerType.NOTICE);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("getTodayPlayers locale overload 테스트")
    class GetTodayPlayersLocaleOverloadTest {

        @Test
        @DisplayName("locale 파라미터로 오늘의 플레이어를 조회한다")
        void getTodayPlayers_localeOverload_success() {
            // given
            Object[] row1 = {testUserId, 200L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 7));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers("ko");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getUserId()).isEqualTo(testUserId);
            assertThat(result.get(0).getLevel()).isEqualTo(7);
        }

        @Test
        @DisplayName("locale이 null일 때도 정상 조회한다")
        void getTodayPlayers_localeNull_success() {
            // given
            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(Collections.emptyList());

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers((String) null);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("getTodayPlayersByCategory locale overload 테스트")
    class GetTodayPlayersByCategoryLocaleOverloadTest {

        @Test
        @DisplayName("locale만 지정하여 카테고리별 플레이어를 조회한다")
        void getTodayPlayersByCategory_localeOnly_success() {
            // given
            when(adminInternalFeignClient.getFeaturedPlayerUserIds(testCategoryId))
                    .thenReturn(Collections.emptyList());
            when(missionCategoryService.getCategory(testCategoryId))
                    .thenReturn(testCategoryResponse);

            Object[] row1 = {testUserId, 50L};
            List<Object[]> autoGainers = new ArrayList<>();
            autoGainers.add(row1);
            when(gamificationQueryFacadeService.findTopExpGainersByCategoryAndPeriod(
                            eq("운동"), any(), any(), any()))
                    .thenReturn(autoGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 3));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of());

            // when
            List<TodayPlayerResponse> result =
                    homeService.getTodayPlayersByCategory(testCategoryId, "en");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getUserId()).isEqualTo(testUserId);
        }
    }

    @Nested
    @DisplayName("getMvpGuilds 기본값 테스트")
    class GetMvpGuildsDefaultTest {

        @Test
        @DisplayName("getMvpGuilds() 기본 메서드는 timezone null로 위임한다")
        void getMvpGuilds_noArg_delegatesWithNullTimezone() {
            // given
            when(guildQueryFacadeService.getTopExpGuildsByPeriod(any(), any(), any()))
                    .thenReturn(Collections.emptyList());

            // when
            List<io.pinkspider.leveluptogethermvp.userservice.home.api.dto.MvpGuildResponse>
                    result = homeService.getMvpGuilds();

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("MVP 길드 조회 시 guildMap에 없는 길드는 스킵된다")
        void getMvpGuilds_guildNotInMap_skipped() {
            // given
            Long guildId = 1L;
            Long missingGuildId = 2L;
            Object[] row1 = {guildId, 500L};
            Object[] row2 = {missingGuildId, 300L};
            List<Object[]> topGuilds = new ArrayList<>();
            topGuilds.add(row1);
            topGuilds.add(row2);

            io.pinkspider.global.facade.dto.GuildWithMemberCount guildWithCount =
                    new io.pinkspider.global.facade.dto.GuildWithMemberCount(
                            guildId, "존재길드", null, 5, 20);

            when(guildQueryFacadeService.getTopExpGuildsByPeriod(any(), any(), any()))
                    .thenReturn(topGuilds);
            when(guildQueryFacadeService.getGuildsWithMemberCounts(any()))
                    .thenReturn(List.of(guildWithCount));

            // when
            List<io.pinkspider.leveluptogethermvp.userservice.home.api.dto.MvpGuildResponse>
                    result = homeService.getMvpGuilds();

            // then
            assertThat(result).hasSize(1); // missingGuildId는 스킵
            assertThat(result.get(0).getName()).isEqualTo("존재길드");
        }
    }

    @Nested
    @DisplayName("getHighestRarity 분기 테스트")
    class GetHighestRarityTest {

        @Test
        @DisplayName("LEFT rarity가 null이면 RIGHT rarity를 반환한다")
        void buildTitleInfo_leftRarityNull_returnsRightRarity() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            UserTitleDto rightTitle =
                    new UserTitleDto(
                            2L,
                            testUserId,
                            2L,
                            "수호자",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.EPIC,
                            TitlePosition.RIGHT,
                            "#0000FF",
                            null,
                            true,
                            TitlePosition.RIGHT,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(rightTitle)));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTitleRarity()).isEqualTo(TitleRarity.EPIC);
            assertThat(result.get(0).getTitleColorCode()).isEqualTo("#0000FF");
            assertThat(result.get(0).getLeftTitle()).isNull();
        }

        @Test
        @DisplayName("LEFT/RIGHT rarity가 동일하면 LEFT 색상 코드를 사용한다 (leftRarity == highestRarity)")
        void buildTitleInfo_equalRarity_usesLeftColorCode() {
            // given
            Object[] row1 = {testUserId, 100L};
            List<Object[]> topGainers = new ArrayList<>();
            topGainers.add(row1);

            UserTitleDto leftTitle =
                    new UserTitleDto(
                            1L,
                            testUserId,
                            1L,
                            "빠른",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.EPIC,
                            TitlePosition.LEFT,
                            "#AA0000",
                            null,
                            true,
                            TitlePosition.LEFT,
                            null);
            UserTitleDto rightTitle =
                    new UserTitleDto(
                            2L,
                            testUserId,
                            2L,
                            "사냥꾼",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            TitleRarity.EPIC,
                            TitlePosition.RIGHT,
                            "#00AA00",
                            null,
                            true,
                            TitlePosition.RIGHT,
                            null);

            when(gamificationQueryFacadeService.findTopExpGainersByPeriod(any(), any(), any()))
                    .thenReturn(topGainers);
            when(userRepository.findAllById(List.of(testUserId))).thenReturn(List.of(testUser));
            when(gamificationQueryFacadeService.getUserLevelMap(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, 5));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(List.of(testUserId)))
                    .thenReturn(Map.of(testUserId, List.of(leftTitle, rightTitle)));

            // when
            List<TodayPlayerResponse> result = homeService.getTodayPlayers();

            // then
            assertThat(result).hasSize(1);
            // 동일 등급이면 leftRarity == highestRarity 분기 → LEFT 색상 코드
            assertThat(result.get(0).getTitleRarity()).isEqualTo(TitleRarity.EPIC);
            assertThat(result.get(0).getTitleColorCode()).isEqualTo("#AA0000");
        }
    }
}
