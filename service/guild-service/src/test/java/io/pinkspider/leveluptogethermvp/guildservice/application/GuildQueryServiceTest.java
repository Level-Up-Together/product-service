package io.pinkspider.leveluptogethermvp.guildservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.ReportTargetType;
import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.feign.admin.AdminInternalFeignClient;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildMemberResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.domain.policy.GuildOrderKey;
import io.pinkspider.leveluptogethermvp.guildservice.domain.policy.GuildRecentActivity;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildJoinRequestRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.supportservice.report.application.ReportService;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class GuildQueryServiceTest {

    @Mock private GuildRepository guildRepository;

    @Mock private GuildMemberRepository guildMemberRepository;

    @Mock private GuildJoinRequestRepository joinRequestRepository;

    @Mock private AdminInternalFeignClient adminInternalFeignClient;

    @Mock private UserQueryFacade userQueryFacadeService;

    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    @Mock private ReportService reportService;

    @Mock private GuildHelper guildHelper;

    @Mock private GuildTranslator guildTranslator;

    @InjectMocks private GuildQueryService guildQueryService;

    private String testUserId;
    private String testMasterId;
    private Guild testGuild;
    private GuildMember testMasterMember;
    private Long testCategoryId;

    @BeforeEach
    void setUp() {
        testUserId = "test-user-id";
        testMasterId = "test-master-id";
        testCategoryId = 1L;

        testGuild =
                Guild.builder()
                        .name("테스트 길드")
                        .description("테스트 길드 설명")
                        .visibility(GuildVisibility.PUBLIC)
                        .joinType(GuildJoinType.APPROVAL_REQUIRED)
                        .masterId(testMasterId)
                        .maxMembers(50)
                        .categoryId(testCategoryId)
                        .build();
        setId(testGuild, 1L);

        testMasterMember =
                GuildMember.builder()
                        .guild(testGuild)
                        .userId(testMasterId)
                        .role(GuildMemberRole.MASTER)
                        .status(GuildMemberStatus.ACTIVE)
                        .joinedAt(LocalDateTime.now())
                        .build();

        // Default stub for guildHelper.buildGuildResponseWithCategory
        lenient()
                .when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                .thenAnswer(
                        inv -> {
                            Guild g = inv.getArgument(0);
                            int mc = inv.getArgument(1);
                            return GuildResponse.from(g, mc, null, null);
                        });
        // LUT-255: locale 오버로드 stub (locale null 포함)
        lenient()
                .when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt(), any()))
                .thenAnswer(
                        inv -> {
                            Guild g = inv.getArgument(0);
                            int mc = inv.getArgument(1);
                            return GuildResponse.from(g, mc, null, null);
                        });
    }

    @Nested
    @DisplayName("LUT-483: 길드 랭킹 조회")
    class GetGuildRankingTest {

        @Test
        @DisplayName("포인트 정렬 쿼리 결과를 그대로 응답한다 (포인트 필드 포함)")
        void getGuildRanking_returnsServerSortedPage() {
            testGuild.addPoint(120);
            org.springframework.data.domain.Page<Guild> page =
                    new org.springframework.data.domain.PageImpl<>(
                            java.util.List.of(testGuild),
                            org.springframework.data.domain.PageRequest.of(0, 20),
                            1);
            when(guildRepository.findGuildRanking(
                            any(org.springframework.data.domain.Pageable.class)))
                    .thenReturn(page);
            when(reportService.isUnderReviewBatch(any(), any())).thenReturn(java.util.Map.of());
            when(guildMemberRepository.countActiveMembersByGuildIds(any()))
                    .thenReturn(java.util.List.of());

            org.springframework.data.domain.Page<GuildResponse> result =
                    guildQueryService.getGuildRanking(
                            testUserId,
                            org.springframework.data.domain.PageRequest.of(0, 20),
                            null);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getTotalPoint()).isEqualTo(120);
            verify(guildRepository)
                    .findGuildRanking(any(org.springframework.data.domain.Pageable.class));
        }
    }

    @Nested
    @DisplayName("카테고리별 공개 길드 조회 테스트")
    class GetPublicGuildsByCategoryTest {

        @Test
        @DisplayName("Featured 길드 우선 표시 후 자동 선정 길드를 조회한다")
        void getPublicGuildsByCategory_hybridSelection() {
            // given
            Long guildId = 1L;
            Long featuredGuildId = 2L;
            Guild featuredGuild =
                    Guild.builder()
                            .name("추천 길드")
                            .description("추천 길드 설명")
                            .visibility(GuildVisibility.PUBLIC)
                            .masterId("featured-master")
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(featuredGuild, featuredGuildId);

            when(adminInternalFeignClient.getFeaturedGuildIds(testCategoryId))
                    .thenReturn(List.of(featuredGuildId));
            when(guildRepository.findByIdAndIsActiveTrue(featuredGuildId))
                    .thenReturn(Optional.of(featuredGuild));

            // 자동 선정 길드
            when(guildRepository.findPublicGuildsByCategoryOrderByMemberCount(
                            eq(testCategoryId), any()))
                    .thenReturn(List.of(testGuild));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(
                            List.of(
                                    new Object[] {featuredGuildId, 10L},
                                    new Object[] {guildId, 5L}));

            // when
            List<GuildResponse> result =
                    guildQueryService.getPublicGuildsByCategory(testUserId, testCategoryId);

            // then
            assertThat(result).hasSize(2);
            // Featured 길드가 먼저
            assertThat(result.get(0).getId()).isEqualTo(featuredGuildId);
            assertThat(result.get(0).getName()).isEqualTo("추천 길드");
            // 자동 선정 길드가 그 다음
            assertThat(result.get(1).getId()).isEqualTo(guildId);
        }

        @Test
        @DisplayName("Featured 길드가 없으면 자동 선정만 조회한다")
        void getPublicGuildsByCategory_onlyAutoSelection() {
            // given
            when(adminInternalFeignClient.getFeaturedGuildIds(testCategoryId))
                    .thenReturn(Collections.emptyList());
            when(guildRepository.findPublicGuildsByCategoryOrderByMemberCount(
                            eq(testCategoryId), any()))
                    .thenReturn(List.of(testGuild));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 10L}));

            // when
            List<GuildResponse> result =
                    guildQueryService.getPublicGuildsByCategory(testUserId, testCategoryId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getId()).isEqualTo(1L);
            assertThat(result.get(0).getName()).isEqualTo("테스트 길드");
        }

        @Test
        @DisplayName("중복된 길드는 제외된다")
        void getPublicGuildsByCategory_noDuplicates() {
            // given
            Long guildId = 1L;

            when(adminInternalFeignClient.getFeaturedGuildIds(testCategoryId))
                    .thenReturn(List.of(guildId));
            when(guildRepository.findByIdAndIsActiveTrue(guildId))
                    .thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {guildId, 10L}));

            // 자동 선정에도 동일한 길드
            when(guildRepository.findPublicGuildsByCategoryOrderByMemberCount(
                            eq(testCategoryId), any()))
                    .thenReturn(List.of(testGuild));

            // when
            List<GuildResponse> result =
                    guildQueryService.getPublicGuildsByCategory(testUserId, testCategoryId);

            // then
            assertThat(result).hasSize(1); // 중복 제거됨
            assertThat(result.get(0).getId()).isEqualTo(guildId);
        }

        @Test
        @DisplayName("카테고리가 null이면 빈 목록을 반환한다")
        void getPublicGuildsByCategory_nullCategory() {
            // given
            when(adminInternalFeignClient.getFeaturedGuildIds(null))
                    .thenReturn(Collections.emptyList());
            when(guildRepository.findPublicGuildsByCategoryOrderByMemberCount(eq(null), any()))
                    .thenReturn(Collections.emptyList());

            // when
            List<GuildResponse> result =
                    guildQueryService.getPublicGuildsByCategory(testUserId, null);

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("최대 5개까지만 반환한다")
        void getPublicGuildsByCategory_maxFiveGuilds() {
            // given
            List<Long> manyFeaturedGuildIds = new java.util.ArrayList<>();
            List<Object[]> countRows = new java.util.ArrayList<>();
            for (int i = 1; i <= 6; i++) {
                Long guildId = (long) (i + 10); // 11, 12, 13, ...
                manyFeaturedGuildIds.add(guildId);
                countRows.add(new Object[] {guildId, 5L});

                Guild guild =
                        Guild.builder()
                                .name("길드 " + i)
                                .description("설명 " + i)
                                .visibility(GuildVisibility.PUBLIC)
                                .masterId("master-" + i)
                                .maxMembers(50)
                                .categoryId(testCategoryId)
                                .build();
                setId(guild, guildId);

                lenient()
                        .when(guildRepository.findByIdAndIsActiveTrue(guildId))
                        .thenReturn(Optional.of(guild));
            }

            when(adminInternalFeignClient.getFeaturedGuildIds(testCategoryId))
                    .thenReturn(manyFeaturedGuildIds);
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(countRows);

            // when
            List<GuildResponse> result =
                    guildQueryService.getPublicGuildsByCategory(testUserId, testCategoryId);

            // then
            assertThat(result).hasSize(5); // 최대 5개
        }
    }

    @Nested
    @DisplayName("길드 조회 테스트")
    class GetGuildTest {

        @Test
        @DisplayName("공개 길드를 조회한다")
        void getGuild_publicGuild_success() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(5L);

            when(reportService.isUnderReview(ReportTargetType.GUILD, "1")).thenReturn(false);

            // when
            GuildResponse response = guildQueryService.getGuild(1L, testUserId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getName()).isEqualTo("테스트 길드");
            assertThat(response.getIsUnderReview()).isFalse();
            verify(reportService).isUnderReview(ReportTargetType.GUILD, "1");
        }

        @Test
        @DisplayName("비공개 길드에 멤버가 아닌 사용자가 접근하면 예외가 발생한다")
        void getGuild_privateGuild_notMember_throwsException() {
            // given
            Guild privateGuild =
                    Guild.builder()
                            .name("비공개 길드")
                            .description("설명")
                            .visibility(GuildVisibility.PRIVATE)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(privateGuild, 2L);

            when(guildHelper.findActiveGuildById(2L)).thenReturn(privateGuild);
            when(guildMemberRepository.isActiveMember(2L, testUserId)).thenReturn(false);

            // when & then
            assertThatThrownBy(() -> guildQueryService.getGuild(2L, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("비공개 길드에 접근할 수 없습니다.");
        }

        @Test
        @DisplayName("존재하지 않는 길드 조회 시 예외가 발생한다")
        void getGuild_notFound_throwsException() {
            // given
            when(guildHelper.findActiveGuildById(999L))
                    .thenThrow(new IllegalArgumentException("길드를 찾을 수 없습니다: 999"));

            // when & then
            assertThatThrownBy(() -> guildQueryService.getGuild(999L, testUserId))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("공개 길드 목록 조회 테스트")
    class GetPublicGuildsTest {

        @Test
        @DisplayName("공개 길드 목록을 조회한다")
        void getPublicGuilds_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            when(guildRepository.findPublicGuilds(any(Pageable.class)))
                    .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(testGuild)));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 10L}));

            // when
            org.springframework.data.domain.Page<GuildResponse> result =
                    guildQueryService.getPublicGuilds(testUserId, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getName()).isEqualTo("테스트 길드");
        }
    }

    @Nested
    @DisplayName("길드 검색 테스트")
    class SearchGuildsTest {

        @Test
        @DisplayName("키워드로 길드를 검색한다")
        void searchGuilds_success() {
            // given
            String keyword = "테스트";
            Pageable pageable = PageRequest.of(0, 10);
            when(guildRepository.searchPublicGuilds(eq(keyword), any(Pageable.class)))
                    .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(testGuild)));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 10L}));

            // when
            org.springframework.data.domain.Page<GuildResponse> result =
                    guildQueryService.searchGuilds(testUserId, keyword, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getName()).isEqualTo("테스트 길드");
        }
    }

    @Nested
    @DisplayName("내 길드 목록 조회 테스트")
    class GetMyGuildsTest {

        @Test
        @DisplayName("내가 속한 길드 목록을 조회한다")
        void getMyGuilds_success() {
            // given
            GuildMember myMembership =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildMemberRepository.findActiveGuildsByUserId(testUserId))
                    .thenReturn(List.of(myMembership));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 5L}));

            // when
            List<GuildResponse> result = guildQueryService.getMyGuilds(testUserId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("테스트 길드");
        }

        @Test
        @DisplayName("LUT-915: 길드 ID 로 이름 번역을 돌려준다 — 지금 길드 이름과 함께, 없는 길드·번역 없는 길드는 뺀다")
        void translateGuildNames_returnsNameWithTranslation() {
            Guild other =
                    Guild.builder().name("朝活クラブ").masterId("master-a").sourceLocale("ja").build();
            setId(other, 12L);
            Guild noTranslation = Guild.builder().name("독서 모임").masterId("master-b").build();
            setId(noTranslation, 30L);
            io.pinkspider.global.translation.dto.TranslationInfo translated =
                    io.pinkspider.global.translation.dto.TranslationInfo.translated(
                            "아침 활동 클럽", null, "ja", "ko");
            when(guildRepository.findAllById(List.of(12L, 30L, 99L)))
                    .thenReturn(List.of(other, noTranslation));
            when(guildTranslator.translateNames(List.of(other, noTranslation), testUserId, "ko"))
                    .thenReturn(java.util.Map.of(12L, translated));

            var result =
                    guildQueryService.translateGuildNames(List.of(12L, 30L, 99L), testUserId, "ko");

            assertThat(result).containsOnlyKeys(12L);
            assertThat(result.get(12L).name()).isEqualTo("朝活クラブ");
            assertThat(result.get(12L).translation()).isSameAs(translated);
        }

        @Test
        @DisplayName("LUT-915: 길드 ID 가 없으면 조회도 번역도 하지 않는다")
        void translateGuildNames_empty() {
            assertThat(guildQueryService.translateGuildNames(List.of(), testUserId, "ko"))
                    .isEmpty();

            org.mockito.Mockito.verifyNoInteractions(guildTranslator);
            org.mockito.Mockito.verify(guildRepository, org.mockito.Mockito.never())
                    .findAllById(org.mockito.ArgumentMatchers.any());
        }

        @Test
        @DisplayName("LUT-877: 내가 가입한 길드 ID 를 가입한 순서 그대로 돌려준다")
        void getJoinedGuildIds_keepsJoinOrder() {
            when(guildMemberRepository.findActiveGuildIdsByUserIdOrderByJoined(testUserId))
                    .thenReturn(List.of(30L, 12L));

            assertThat(guildQueryService.getJoinedGuildIds(testUserId)).containsExactly(30L, 12L);
        }

        @Test
        @DisplayName("가입한 길드가 없으면 빈 목록을 반환한다")
        void getMyGuilds_empty() {
            // given
            when(guildMemberRepository.findActiveGuildsByUserId(testUserId))
                    .thenReturn(Collections.emptyList());

            // when
            List<GuildResponse> result = guildQueryService.getMyGuilds(testUserId);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("길드 홈 목록 — 최근 활동 → 레벨 순서와 활동 여부 (LUT-853)")
    class GuildHomeListTest {

        private Guild guild(long id, String masterId, int level, int point) {
            Guild guild =
                    Guild.builder()
                            .name("길드 " + id)
                            .visibility(GuildVisibility.PUBLIC)
                            .joinType(GuildJoinType.APPROVAL_REQUIRED)
                            .masterId(masterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .currentLevel(level)
                            .totalPoint(point)
                            .build();
            setId(guild, id);
            return guild;
        }

        private GuildMember membership(Guild guild) {
            return GuildMember.builder()
                    .guild(guild)
                    .userId(testUserId)
                    .role(GuildMemberRole.MEMBER)
                    .status(GuildMemberStatus.ACTIVE)
                    .joinedAt(LocalDateTime.now())
                    .build();
        }

        private GuildOrderKey key(Guild guild) {
            return new GuildOrderKey(
                    guild.getId(),
                    guild.getMasterId(),
                    guild.getCurrentLevel(),
                    guild.getTotalPoint());
        }

        @Test
        @DisplayName("나의 길드: 내가 마스터인 길드 → 최근 활동한 길드 → 레벨 순으로 놓고 활동 여부를 채운다")
        void myGuildsForHome_ordersAndFlags() {
            Guild active = guild(1L, "other", 2, 10); // 방금 대화
            Guild mine = guild(2L, testUserId, 1, 0); // 내가 마스터, 활동 없음
            Guild highLevel = guild(3L, "other", 9, 90); // 활동 없음
            Guild mission = guild(4L, "other", 5, 40); // 방금 길드 미션
            when(guildMemberRepository.findActiveGuildsByUserId(testUserId))
                    .thenReturn(
                            List.of(
                                    membership(active),
                                    membership(mine),
                                    membership(highLevel),
                                    membership(mission)));

            List<GuildResponse> result =
                    guildQueryService.getMyGuildsForHome(
                            testUserId, null, new GuildRecentActivity(Set.of(1L), Set.of(4L)));

            assertThat(result).extracting(GuildResponse::getId).containsExactly(2L, 4L, 1L, 3L);
            assertThat(result)
                    .extracting(GuildResponse::getRecentChat)
                    .containsExactly(false, false, true, false);
            assertThat(result)
                    .extracting(GuildResponse::getRecentMission)
                    .containsExactly(false, true, false, false);
        }

        @Test
        @DisplayName("나의 길드: 가입한 길드가 없으면 빈 목록")
        void myGuildsForHome_empty() {
            when(guildMemberRepository.findActiveGuildsByUserId(testUserId))
                    .thenReturn(Collections.emptyList());

            assertThat(
                            guildQueryService.getMyGuildsForHome(
                                    testUserId, null, GuildRecentActivity.none()))
                    .isEmpty();
        }

        @Test
        @DisplayName("추천 길드: 정렬한 뒤 페이지를 나누고, 그 페이지의 길드만 정렬 순서대로 조립한다")
        void recommendedGuilds_sortsThenPages() {
            Guild low = guild(1L, "a", 1, 0);
            Guild high = guild(2L, "a", 8, 70);
            Guild activeLow = guild(3L, "a", 2, 5); // 방금 길드 미션 — 레벨이 낮아도 맨 앞
            Guild mid = guild(4L, "a", 4, 30);
            when(guildRepository.findPublicGuildOrderKeys())
                    .thenReturn(List.of(key(low), key(high), key(activeLow), key(mid)));
            // findAllById 는 순서를 보장하지 않는다 — 뒤집어 돌려준다
            when(guildRepository.findAllById(List.of(3L, 2L))).thenReturn(List.of(high, activeLow));
            when(guildMemberRepository.countActiveMembersByGuildIds(List.of(3L, 2L)))
                    .thenReturn(List.<Object[]>of(new Object[] {3L, 7L}));
            when(joinRequestRepository.findPendingGuildIdsByRequesterIdAndGuildIds(
                            testUserId, List.of(3L, 2L)))
                    .thenReturn(List.of(2L));
            when(reportService.isUnderReviewBatch(ReportTargetType.GUILD, List.of("3", "2")))
                    .thenReturn(Map.of("3", true));

            org.springframework.data.domain.Page<GuildResponse> page =
                    guildQueryService.getRecommendedGuilds(
                            testUserId,
                            PageRequest.of(0, 2),
                            null,
                            new GuildRecentActivity(Set.of(), Set.of(3L)));

            assertThat(page.getTotalElements()).isEqualTo(4);
            assertThat(page.getTotalPages()).isEqualTo(2);
            assertThat(page.getContent()).extracting(GuildResponse::getId).containsExactly(3L, 2L);
            GuildResponse first = page.getContent().get(0);
            assertThat(first.getRecentMission()).isTrue();
            assertThat(first.getRecentChat()).isFalse();
            assertThat(first.getCurrentMemberCount()).isEqualTo(7);
            assertThat(first.getIsUnderReview()).isTrue();
            assertThat(first.getIsPendingJoinRequest()).isFalse();
            GuildResponse second = page.getContent().get(1);
            assertThat(second.getRecentMission()).isFalse();
            assertThat(second.getCurrentMemberCount()).isZero();
            assertThat(second.getIsUnderReview()).isFalse();
            assertThat(second.getIsPendingJoinRequest()).isTrue();
        }

        @Test
        @DisplayName("추천 길드: 다음 페이지는 정렬 순서의 그다음 길드다")
        void recommendedGuilds_secondPage() {
            Guild low = guild(1L, "a", 1, 0);
            Guild high = guild(2L, "a", 8, 70);
            Guild mid = guild(4L, "a", 4, 30);
            when(guildRepository.findPublicGuildOrderKeys())
                    .thenReturn(List.of(key(low), key(high), key(mid)));
            when(guildRepository.findAllById(List.of(1L))).thenReturn(List.of(low));

            org.springframework.data.domain.Page<GuildResponse> page =
                    guildQueryService.getRecommendedGuilds(
                            null, PageRequest.of(1, 2), null, GuildRecentActivity.none());

            assertThat(page.getContent()).extracting(GuildResponse::getId).containsExactly(1L);
            assertThat(page.getTotalElements()).isEqualTo(3);
            // 비로그인 — 가입 신청 대기 조회를 하지 않는다
            verify(joinRequestRepository, never())
                    .findPendingGuildIdsByRequesterIdAndGuildIds(any(), anyList());
        }

        @Test
        @DisplayName("추천 길드: 공개 길드가 없으면 빈 페이지 — 신고·멤버 수 조회를 하지 않는다")
        void recommendedGuilds_empty() {
            when(guildRepository.findPublicGuildOrderKeys()).thenReturn(List.of());

            org.springframework.data.domain.Page<GuildResponse> page =
                    guildQueryService.getRecommendedGuilds(
                            testUserId, PageRequest.of(0, 10), null, GuildRecentActivity.none());

            assertThat(page.getContent()).isEmpty();
            assertThat(page.getTotalElements()).isZero();
            verify(guildRepository, never()).findAllById(anyList());
            verify(reportService, never()).isUnderReviewBatch(any(), anyList());
            verify(guildMemberRepository, never()).countActiveMembersByGuildIds(anyList());
        }

        @Test
        @DisplayName("추천 길드: 페이지 범위를 넘으면 빈 내용, 페이지를 나누지 않으면 전부")
        void recommendedGuilds_outOfRangeAndUnpaged() {
            Guild low = guild(1L, "a", 1, 0);
            Guild high = guild(2L, "a", 8, 70);
            when(guildRepository.findPublicGuildOrderKeys())
                    .thenReturn(List.of(key(low), key(high)));
            when(guildRepository.findAllById(List.of(2L, 1L))).thenReturn(List.of(low, high));

            assertThat(
                            guildQueryService
                                    .getRecommendedGuilds(
                                            null,
                                            PageRequest.of(5, 10),
                                            null,
                                            GuildRecentActivity.none())
                                    .getContent())
                    .isEmpty();
            assertThat(
                            guildQueryService
                                    .getRecommendedGuilds(
                                            null,
                                            Pageable.unpaged(),
                                            null,
                                            GuildRecentActivity.none())
                                    .getContent())
                    .extracting(GuildResponse::getId)
                    .containsExactly(2L, 1L);
        }

        @Test
        @DisplayName("추천 길드: 정렬과 조립 사이에 사라진 길드는 건너뛴다")
        void recommendedGuilds_skipsMissingGuild() {
            Guild low = guild(1L, "a", 1, 0);
            Guild high = guild(2L, "a", 8, 70);
            when(guildRepository.findPublicGuildOrderKeys())
                    .thenReturn(List.of(key(low), key(high)));
            when(guildRepository.findAllById(List.of(2L, 1L))).thenReturn(List.of(low));

            org.springframework.data.domain.Page<GuildResponse> page =
                    guildQueryService.getRecommendedGuilds(
                            null, PageRequest.of(0, 10), null, GuildRecentActivity.none());

            assertThat(page.getContent()).extracting(GuildResponse::getId).containsExactly(1L);
        }
    }

    @Nested
    @DisplayName("길드 멤버 목록 조회 테스트")
    class GetGuildMembersTest {

        @Test
        @DisplayName("길드 멤버 목록을 조회한다")
        void getGuildMembers_success() {
            // given
            GuildMember member =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            lenient().when(guildMemberRepository.isActiveMember(1L, testMasterId)).thenReturn(true);
            when(guildMemberRepository.findActiveMembers(1L))
                    .thenReturn(List.of(testMasterMember, member));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(testMasterId, testUserId));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result).hasSize(2);
        }

        @Test
        @DisplayName("QA-193: 길드 멤버 응답에 UserProfileInfo의 level 값이 반영된다")
        void getGuildMembers_setsUserLevelFromProfile() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            lenient().when(guildMemberRepository.isActiveMember(1L, testMasterId)).thenReturn(true);
            when(guildMemberRepository.findActiveMembers(1L)).thenReturn(List.of(testMasterMember));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(testMasterId));
            UserProfileInfo profile =
                    new UserProfileInfo(testMasterId, "마스터닉네임", "pic.png", 7, null, null, null);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(java.util.Map.of(testMasterId, profile));

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getUserLevel()).isEqualTo(7);
        }

        @Test
        @DisplayName("LUT-904: 길드원 응답에 프로필의 공개 국가(켠 멤버만)가 담긴다")
        void getGuildMembers_setsPublicCountry() {
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            lenient().when(guildMemberRepository.isActiveMember(1L, testMasterId)).thenReturn(true);
            when(guildMemberRepository.findActiveMembers(1L)).thenReturn(List.of(testMasterMember));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(testMasterId));
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(
                            java.util.Map.of(
                                    testMasterId,
                                    new UserProfileInfo(
                                            testMasterId, "마스터", null, 7, null, null, null, "KR")));

            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            assertThat(result.get(0).getCountryCode()).isEqualTo("KR");
        }

        @Test
        @DisplayName("QA-193: profile.level이 null이면 1로 fallback 한다")
        void getGuildMembers_levelNull_fallbackToOne() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            lenient().when(guildMemberRepository.isActiveMember(1L, testMasterId)).thenReturn(true);
            when(guildMemberRepository.findActiveMembers(1L)).thenReturn(List.of(testMasterMember));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(testMasterId));
            UserProfileInfo profile =
                    new UserProfileInfo(testMasterId, "마스터닉네임", "pic.png", null, null, null, null);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(java.util.Map.of(testMasterId, profile));

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getUserLevel()).isEqualTo(1);
        }

        @Test
        @DisplayName("LUT-424: 길드 멤버 응답에 장착 아이템 희귀도가 배치 주입된다")
        void getGuildMembers_setsEquippedItemRarities() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            lenient().when(guildMemberRepository.isActiveMember(1L, testMasterId)).thenReturn(true);
            when(guildMemberRepository.findActiveMembers(1L)).thenReturn(List.of(testMasterMember));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(testMasterId));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(anyList()))
                    .thenReturn(
                            java.util.Map.of(
                                    testMasterId,
                                    List.of(
                                            new EquippedItemRarityDto("HEAD", TitleRarity.EPIC),
                                            new EquippedItemRarityDto(
                                                    "EFFECT", TitleRarity.RARE))));

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getEquippedItemRarities()).hasSize(2);
            assertThat(result.get(0).getEquippedItemRarities().get(0).itemType()).isEqualTo("HEAD");
            assertThat(result.get(0).getEquippedItemRarities().get(0).rarity())
                    .isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("LUT-424: 장착 아이템이 없는 멤버는 빈 배열로 반환된다")
        void getGuildMembers_noEquippedItems_returnsEmptyList() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            lenient().when(guildMemberRepository.isActiveMember(1L, testMasterId)).thenReturn(true);
            when(guildMemberRepository.findActiveMembers(1L)).thenReturn(List.of(testMasterMember));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(testMasterId));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(anyList()))
                    .thenReturn(java.util.Map.of());

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getEquippedItemRarities()).isEmpty();
        }

        @Test
        @DisplayName("LUT-424: 아이템 희귀도 조회 실패 시에도 멤버 목록은 빈 배열로 정상 반환된다")
        void getGuildMembers_itemRarityLookupFails_returnsEmptyList() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            lenient().when(guildMemberRepository.isActiveMember(1L, testMasterId)).thenReturn(true);
            when(guildMemberRepository.findActiveMembers(1L)).thenReturn(List.of(testMasterMember));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(testMasterId));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(anyList()))
                    .thenThrow(new RuntimeException("gamification down"));

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getEquippedItemRarities()).isEmpty();
        }

        /** LUT-1037: 마스터 + 일반 멤버 한 명이 든 멤버 목록 조회 준비 */
        private void givenMasterAndMember() {
            GuildMember member =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findActiveMembers(1L))
                    .thenReturn(List.of(testMasterMember, member));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(testMasterId, testUserId));
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());
        }

        @Test
        @DisplayName("LUT-1037: 구독자인 멤버는 is_subscriber true, 아니면 false — 구독 조회는 멤버 전체로 한 번")
        void getGuildMembers_setsIsSubscriber_withSingleBatchLookup() {
            // given - 마스터가 구독자
            givenMasterAndMember();
            when(gamificationQueryFacadeService.getSubscribedUserIds(
                            List.of(testMasterId, testUserId)))
                    .thenReturn(Set.of(testMasterId));

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result)
                    .extracting(GuildMemberResponse::getUserId)
                    .containsExactly(testMasterId, testUserId);
            assertThat(result)
                    .extracting(GuildMemberResponse::getIsSubscriber)
                    .containsExactly(true, false);
            // 멤버마다 부르지 않는다
            verify(gamificationQueryFacadeService, org.mockito.Mockito.times(1))
                    .getSubscribedUserIds(List.of(testMasterId, testUserId));
            verify(gamificationQueryFacadeService, never()).isSubscriptionEntitled(any());
        }

        @Test
        @DisplayName("LUT-1037: 구독 조회가 실패해도 멤버 목록은 정상 반환되고 false 다")
        void getGuildMembers_subscriberLookupFails_keepsFalse() {
            // given
            givenMasterAndMember();
            when(gamificationQueryFacadeService.getSubscribedUserIds(anyList()))
                    .thenThrow(new RuntimeException("gamification down"));

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result).hasSize(2);
            assertThat(result)
                    .extracting(GuildMemberResponse::getIsSubscriber)
                    .containsExactly(false, false);
        }

        @Test
        @DisplayName("LUT-1037: 활성 멤버가 없으면 구독 조회를 하지 않는다")
        void getGuildMembers_noActiveMembers_skipsSubscriberLookup() {
            // given - 멤버가 모두 탈퇴한 회원
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findActiveMembers(1L)).thenReturn(List.of(testMasterMember));
            when(userQueryFacadeService.getActiveUserIds(anyList())).thenReturn(List.of());
            when(userQueryFacadeService.getUserProfiles(anyList())).thenReturn(java.util.Map.of());

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result).isEmpty();
            verify(gamificationQueryFacadeService, never()).getSubscribedUserIds(anyList());
        }

        @Test
        @DisplayName("비공개 길드의 멤버가 아닌 사용자는 멤버 목록을 조회할 수 없다")
        void getGuildMembers_notMember_throwsException() {
            // given
            Guild privateGuild =
                    Guild.builder()
                            .name("비공개 길드")
                            .description("설명")
                            .visibility(GuildVisibility.PRIVATE)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(privateGuild, 2L);

            when(guildHelper.findActiveGuildById(2L)).thenReturn(privateGuild);
            when(guildMemberRepository.isActiveMember(2L, testUserId)).thenReturn(false);

            // when & then
            assertThatThrownBy(() -> guildQueryService.getGuildMembers(2L, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("비공개 길드의 멤버 목록을 조회할 수 없습니다.");
        }
    }

    @Nested
    @DisplayName("LUT-255 다국어(locale) 조회 테스트")
    class LocalizationTest {

        private UserTitleDto titleDto(TitlePosition position, String ko, String en) {
            return new UserTitleDto(
                    1L,
                    testMasterId,
                    10L,
                    ko,
                    en,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    TitleRarity.RARE,
                    position,
                    null,
                    null,
                    true,
                    position,
                    null);
        }

        private void stubMemberLookups() {
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findActiveMembers(1L)).thenReturn(List.of(testMasterMember));
            when(userQueryFacadeService.getActiveUserIds(anyList()))
                    .thenReturn(List.of(testMasterId));
            UserProfileInfo profile =
                    new UserProfileInfo(testMasterId, "마스터닉네임", "pic.png", 7, null, null, null);
            when(userQueryFacadeService.getUserProfiles(anyList()))
                    .thenReturn(Map.of(testMasterId, profile));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserIds(anyList()))
                    .thenReturn(
                            Map.of(
                                    testMasterId,
                                    List.of(
                                            titleDto(TitlePosition.LEFT, "용감한", "Brave"),
                                            titleDto(TitlePosition.RIGHT, "전사", "Warrior"))));
        }

        @Test
        @DisplayName("locale=en이면 길드 멤버 장착 칭호가 영어로 반환된다")
        void getGuildMembers_localeEn_returnsEnglishTitles() {
            // given
            stubMemberLookups();

            // when
            List<GuildMemberResponse> result =
                    guildQueryService.getGuildMembers(1L, testMasterId, "en");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getEquippedTitleName()).isEqualTo("Brave Warrior");
            assertThat(result.get(0).getLeftTitleName()).isEqualTo("Brave");
            assertThat(result.get(0).getRightTitleName()).isEqualTo("Warrior");
            assertThat(result.get(0).getEquippedTitleRarity()).isEqualTo(TitleRarity.RARE);
        }

        @Test
        @DisplayName("locale이 없으면(기존 시그니처) 장착 칭호가 한국어로 유지된다")
        void getGuildMembers_noLocale_returnsKoreanTitles() {
            // given
            stubMemberLookups();

            // when
            List<GuildMemberResponse> result = guildQueryService.getGuildMembers(1L, testMasterId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getEquippedTitleName()).isEqualTo("용감한 전사");
            assertThat(result.get(0).getLeftTitleName()).isEqualTo("용감한");
            assertThat(result.get(0).getRightTitleName()).isEqualTo("전사");
        }

        @Test
        @DisplayName("길드 상세 조회 시 locale이 카테고리명 조립에 전달된다")
        void getGuild_localePassedToHelper() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(5L);
            when(reportService.isUnderReview(ReportTargetType.GUILD, "1")).thenReturn(false);

            // when
            guildQueryService.getGuild(1L, testUserId, "en");

            // then
            verify(guildHelper)
                    .buildGuildResponseWithCategory(any(Guild.class), anyInt(), eq("en"));
        }

        @Test
        @DisplayName("공개 길드 목록 조회 시 locale이 카테고리명 조립에 전달된다")
        void getPublicGuilds_localePassedToHelper() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            when(guildRepository.findPublicGuilds(any(Pageable.class)))
                    .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(testGuild)));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 10L}));

            // when
            guildQueryService.getPublicGuilds(testUserId, pageable, "en");

            // then
            verify(guildHelper)
                    .buildGuildResponseWithCategory(any(Guild.class), anyInt(), eq("en"));
        }
    }

    @Nested
    @DisplayName("신고 처리중 상태 통합 테스트")
    class IsUnderReviewIntegrationTest {

        @Test
        @DisplayName("길드 상세 조회 시 신고 처리중 상태가 true로 반환된다")
        void getGuild_underReview_true() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(5L);

            when(reportService.isUnderReview(ReportTargetType.GUILD, "1")).thenReturn(true);

            // when
            GuildResponse response = guildQueryService.getGuild(1L, testUserId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getIsUnderReview()).isTrue();
            verify(reportService).isUnderReview(ReportTargetType.GUILD, "1");
        }

        @Test
        @DisplayName("공개 길드 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getPublicGuilds_batchUnderReviewCheck() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            when(guildRepository.findPublicGuilds(any(Pageable.class)))
                    .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(testGuild)));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 10L}));

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.GUILD), anyList()))
                    .thenReturn(underReviewMap);

            // when
            org.springframework.data.domain.Page<GuildResponse> result =
                    guildQueryService.getPublicGuilds(testUserId, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isTrue();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.GUILD), anyList());
        }

        @Test
        @DisplayName("내 길드 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getMyGuilds_batchUnderReviewCheck() {
            // given
            GuildMember myMembership =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildMemberRepository.findActiveGuildsByUserId(testUserId))
                    .thenReturn(List.of(myMembership));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 5L}));

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", false);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.GUILD), anyList()))
                    .thenReturn(underReviewMap);

            // when
            List<GuildResponse> result = guildQueryService.getMyGuilds(testUserId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getIsUnderReview()).isFalse();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.GUILD), anyList());
        }

        @Test
        @DisplayName("길드 검색 시 신고 처리중 상태가 일괄 조회된다")
        void searchGuilds_batchUnderReviewCheck() {
            // given
            String keyword = "테스트";
            Pageable pageable = PageRequest.of(0, 10);
            when(guildRepository.searchPublicGuilds(eq(keyword), any(Pageable.class)))
                    .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(testGuild)));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 10L}));

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.GUILD), anyList()))
                    .thenReturn(underReviewMap);

            // when
            org.springframework.data.domain.Page<GuildResponse> result =
                    guildQueryService.searchGuilds(testUserId, keyword, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isTrue();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.GUILD), anyList());
        }

        @Test
        @DisplayName("카테고리별 공개 길드 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getPublicGuildsByCategory_batchUnderReviewCheck() {
            // given
            when(adminInternalFeignClient.getFeaturedGuildIds(testCategoryId))
                    .thenReturn(Collections.emptyList());
            when(guildRepository.findPublicGuildsByCategoryOrderByMemberCount(
                            eq(testCategoryId), any()))
                    .thenReturn(List.of(testGuild));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 10L}));

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.GUILD), anyList()))
                    .thenReturn(underReviewMap);

            // when
            List<GuildResponse> result =
                    guildQueryService.getPublicGuildsByCategory(testUserId, testCategoryId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getIsUnderReview()).isTrue();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.GUILD), anyList());
        }

        @Test
        @DisplayName("빈 길드 목록 조회 시 신고 상태 일괄 조회가 호출되지 않는다")
        void getMyGuilds_emptyList_noReportServiceCall() {
            // given
            when(guildMemberRepository.findActiveGuildsByUserId(testUserId))
                    .thenReturn(Collections.emptyList());

            // when
            List<GuildResponse> result = guildQueryService.getMyGuilds(testUserId);

            // then
            assertThat(result).isEmpty();
            verify(reportService, never()).isUnderReviewBatch(any(), anyList());
        }
    }

    @Nested
    @DisplayName("LUT-894: 길드 이름·소개 번역을 응답에 싣는다")
    class TranslationTest {

        private GuildMember membership(Guild guild) {
            return GuildMember.builder()
                    .guild(guild)
                    .userId(testUserId)
                    .role(GuildMemberRole.MEMBER)
                    .status(GuildMemberStatus.ACTIVE)
                    .joinedAt(LocalDateTime.now())
                    .build();
        }

        @Test
        @DisplayName("상세: 그 길드·읽는 사람·Accept-Language 로 번역기를 부른다")
        void getGuild() {
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(5L);

            GuildResponse response = guildQueryService.getGuild(1L, testUserId, "ja");

            verify(guildTranslator).apply(List.of(testGuild), List.of(response), testUserId, "ja");
        }

        @Test
        @DisplayName("공개 목록·랭킹·검색: 그 페이지의 길드를 한 번에 번역한다")
        void pagedLists() {
            org.springframework.data.domain.PageImpl<Guild> page =
                    new org.springframework.data.domain.PageImpl<>(List.of(testGuild));
            when(guildRepository.findPublicGuilds(any(Pageable.class))).thenReturn(page);
            when(guildRepository.findGuildRanking(any(Pageable.class))).thenReturn(page);
            when(guildRepository.searchPublicGuilds(eq("러닝"), any(Pageable.class)))
                    .thenReturn(page);
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 3L}));

            org.springframework.data.domain.Page<GuildResponse> publicPage =
                    guildQueryService.getPublicGuilds(null, PageRequest.of(0, 20), "en");
            org.springframework.data.domain.Page<GuildResponse> ranking =
                    guildQueryService.getGuildRanking(testUserId, PageRequest.of(0, 20), "ko");
            org.springframework.data.domain.Page<GuildResponse> search =
                    guildQueryService.searchGuilds(testUserId, "러닝", PageRequest.of(0, 20), "ar");

            verify(guildTranslator).apply(List.of(testGuild), publicPage.getContent(), null, "en");
            verify(guildTranslator)
                    .apply(List.of(testGuild), ranking.getContent(), testUserId, "ko");
            verify(guildTranslator)
                    .apply(List.of(testGuild), search.getContent(), testUserId, "ar");
        }

        @Test
        @DisplayName("내 길드(길드 홈 포함): 가입한 길드를 번역 — 내가 마스터인 길드의 원문 처리는 번역기가 한다")
        void myGuilds() {
            when(guildMemberRepository.findActiveGuildsByUserId(testUserId))
                    .thenReturn(List.of(membership(testGuild)));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 5L}));

            List<GuildResponse> result = guildQueryService.getMyGuilds(testUserId, "en");

            verify(guildTranslator).apply(List.of(testGuild), result, testUserId, "en");
        }

        @Test
        @DisplayName("카테고리별 공개 길드·추천 길드도 번역한다")
        void categoryAndRecommended() {
            when(adminInternalFeignClient.getFeaturedGuildIds(testCategoryId))
                    .thenReturn(List.of());
            when(guildRepository.findPublicGuildsByCategoryOrderByMemberCount(
                            eq(testCategoryId), any(Pageable.class)))
                    .thenReturn(List.of(testGuild));
            when(guildMemberRepository.countActiveMembersByGuildIds(anyList()))
                    .thenReturn(List.<Object[]>of(new Object[] {1L, 5L}));
            when(guildRepository.findPublicGuildOrderKeys())
                    .thenReturn(List.of(new GuildOrderKey(1L, testMasterId, 1, 0)));
            when(guildRepository.findAllById(List.of(1L))).thenReturn(List.of(testGuild));

            List<GuildResponse> byCategory =
                    guildQueryService.getPublicGuildsByCategory(testUserId, testCategoryId, "ja");
            org.springframework.data.domain.Page<GuildResponse> recommended =
                    guildQueryService.getRecommendedGuilds(
                            testUserId,
                            PageRequest.of(0, 10),
                            "ja",
                            new GuildRecentActivity(Set.of(), Set.of()));

            verify(guildTranslator).apply(List.of(testGuild), byCategory, testUserId, "ja");
            verify(guildTranslator)
                    .apply(List.of(testGuild), recommended.getContent(), testUserId, "ja");
        }
    }
}
