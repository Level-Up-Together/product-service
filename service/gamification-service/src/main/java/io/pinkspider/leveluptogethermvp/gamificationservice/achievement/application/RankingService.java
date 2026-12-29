package io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application;

import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.MissionQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.GuildMembershipInfo;
import io.pinkspider.global.facade.dto.InProgressMissionDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.LevelRankingResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.RankingResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserTitle;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.ExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserTitleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.application.UserItemService;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application.SubscriptionService;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RankingService {

    private final UserStatsRepository userStatsRepository;
    private final UserTitleRepository userTitleRepository;
    private final UserExperienceRepository userExperienceRepository;
    private final UserQueryFacade userQueryFacadeService;
    private final ExperienceHistoryRepository experienceHistoryRepository;
    // LUT-275: 랭킹 목록의 "현재 진행중인 미션" 표시용
    private final MissionQueryFacade missionQueryFacade;
    private final MissionTitleTranslationSource missionTitleTranslationSource;
    private final MissionCategoryService missionCategoryService;
    // LUT-424: 랭킹 썸네일의 장착 아이템 등급 표식용
    private final UserItemService userItemService;
    // LUT-848: 진행중 미션 공개범위(길드공개) 판정용
    private final GuildQueryFacade guildQueryFacade;
    // LUT-1037: 랭킹 썸네일의 구독자 테두리용 (같은 서비스 — 피드·프로필과 같은 구독 권한 판정)
    private final SubscriptionService subscriptionService;

    // 종합 랭킹 (랭킹 포인트 기준)
    public Page<RankingResponse> getOverallRanking(Pageable pageable) {
        return getOverallRanking(pageable, null);
    }

    public Page<RankingResponse> getOverallRanking(Pageable pageable, String locale) {
        Page<UserStats> statsPage = userStatsRepository.findAllByOrderByRankingPointsDesc(pageable);
        return convertToRankingResponse(statsPage, pageable, locale);
    }

    // 미션 완료 랭킹
    public Page<RankingResponse> getMissionCompletionRanking(Pageable pageable) {
        return getMissionCompletionRanking(pageable, null);
    }

    public Page<RankingResponse> getMissionCompletionRanking(Pageable pageable, String locale) {
        Page<UserStats> statsPage =
                userStatsRepository.findAllByOrderByTotalMissionCompletionsDesc(pageable);
        return convertToRankingResponse(statsPage, pageable, locale);
    }

    // 연속 활동 랭킹
    public Page<RankingResponse> getStreakRanking(Pageable pageable) {
        return getStreakRanking(pageable, null);
    }

    public Page<RankingResponse> getStreakRanking(Pageable pageable, String locale) {
        Page<UserStats> statsPage = userStatsRepository.findAllByOrderByMaxStreakDesc(pageable);
        return convertToRankingResponse(statsPage, pageable, locale);
    }

    // 업적 달성 랭킹
    public Page<RankingResponse> getAchievementRanking(Pageable pageable) {
        return getAchievementRanking(pageable, null);
    }

    public Page<RankingResponse> getAchievementRanking(Pageable pageable, String locale) {
        Page<UserStats> statsPage =
                userStatsRepository.findAllByOrderByTotalAchievementsCompletedDesc(pageable);
        return convertToRankingResponse(statsPage, pageable, locale);
    }

    // 내 랭킹 조회
    public RankingResponse getMyRanking(String userId) {
        return getMyRanking(userId, null);
    }

    public RankingResponse getMyRanking(String userId, String locale) {
        UserStats stats = userStatsRepository.findByUserId(userId).orElse(null);

        if (stats == null) {
            return RankingResponse.builder()
                    .rank(0L)
                    .userId(userId)
                    .rankingPoints(0L)
                    .totalMissionCompletions(0)
                    .maxStreak(0)
                    .totalAchievementsCompleted(0)
                    .build();
        }

        Long rank = userStatsRepository.findUserRank(userId);

        // 유저 추가 정보 조회
        Integer userLevel =
                userExperienceRepository
                        .findByUserId(userId)
                        .map(exp -> exp.getCurrentLevel())
                        .orElse(1);

        TitleInfo titleInfo = getCombinedEquippedTitleInfo(userId, locale);

        RankingResponse response =
                RankingResponse.from(
                        stats,
                        rank,
                        null,
                        userLevel,
                        titleInfo.name(),
                        titleInfo.rarity(),
                        titleInfo.colorCode(),
                        titleInfo.leftTitle(),
                        titleInfo.leftRarity(),
                        titleInfo.rightTitle(),
                        titleInfo.rightRarity());
        enrichRankingItemRarities(List.of(response));
        return response;
    }

    // 주변 랭킹 조회 (내 위아래 N명)
    public List<RankingResponse> getNearbyRanking(String userId, int range) {
        Long myRank = userStatsRepository.findUserRank(userId);
        if (myRank == null || myRank == 0) {
            return List.of();
        }

        int startRank = Math.max(1, myRank.intValue() - range);
        int size = range * 2 + 1;

        Page<UserStats> statsPage =
                userStatsRepository.findAllByOrderByRankingPointsDesc(
                        Pageable.ofSize(size).withPage((startRank - 1) / size));

        List<RankingResponse> result = new ArrayList<>();
        long currentRank = startRank;
        for (UserStats stats : statsPage.getContent()) {
            result.add(RankingResponse.from(stats, currentRank++));
        }

        return result;
    }

    private Page<RankingResponse> convertToRankingResponse(
            Page<UserStats> statsPage, Pageable pageable, String locale) {
        // 탈퇴 사용자 필터링
        List<String> userIds =
                statsPage.getContent().stream()
                        .map(UserStats::getUserId)
                        .collect(Collectors.toList());
        Set<String> activeUserIds = new HashSet<>(userQueryFacadeService.getActiveUserIds(userIds));

        // LUT-426: 레벨·칭호는 페이지 단위 배치 조회 (행 단위 N+1 제거)
        Map<String, UserExperience> expMap = loadUserExperienceMap(userIds);
        Map<String, List<UserTitle>> titleMap = loadEquippedTitleMap(userIds);

        List<RankingResponse> responses = new ArrayList<>();
        long startRank = pageable.getOffset() + 1;

        for (UserStats stats : statsPage.getContent()) {
            if (!activeUserIds.contains(stats.getUserId())) {
                continue;
            }

            UserExperience exp = expMap.get(stats.getUserId());
            Integer userLevel = exp != null ? exp.getCurrentLevel() : 1;

            // 장착된 칭호 조합 (LEFT + RIGHT 조합 및 등급)
            TitleInfo titleInfo = buildTitleInfoFromList(titleMap.get(stats.getUserId()), locale);

            responses.add(
                    RankingResponse.from(
                            stats,
                            startRank++,
                            null,
                            userLevel,
                            titleInfo.name(),
                            titleInfo.rarity(),
                            titleInfo.colorCode(),
                            titleInfo.leftTitle(),
                            titleInfo.leftRarity(),
                            titleInfo.rightTitle(),
                            titleInfo.rightRarity()));
        }

        enrichRankingItemRarities(responses);
        return new PageImpl<>(responses, pageable, statsPage.getTotalElements());
    }

    /** 내 레벨 랭킹 조회 (레벨 기준, 동일 레벨 시 총 경험치 기준) */
    public LevelRankingResponse getMyLevelRanking(String userId) {
        return getMyLevelRanking(userId, null);
    }

    public LevelRankingResponse getMyLevelRanking(String userId, String locale) {
        // 활성 사용자만 대상으로 랭킹 계산
        List<String> allUserIds =
                userExperienceRepository.findAll().stream()
                        .map(UserExperience::getUserId)
                        .collect(Collectors.toList());
        List<String> activeUserIds = userQueryFacadeService.getActiveUserIds(allUserIds);
        long totalUsers = activeUserIds.size();

        // 사용자 정보 조회 (닉네임, 프로필 이미지)
        UserProfileInfo profile = userQueryFacadeService.getUserProfile(userId);
        String nickname = profile.nickname();
        String profileImageUrl = profile.picture();

        // 장착된 칭호 조회 (이름, 등급, 색상 코드)
        TitleInfo titleInfo = getCombinedEquippedTitleInfo(userId, locale);

        UserExperience userExp = userExperienceRepository.findByUserId(userId).orElse(null);

        LevelRankingResponse response;
        if (userExp == null) {
            response =
                    LevelRankingResponse.defaultResponse(
                            userId,
                            totalUsers,
                            nickname,
                            profileImageUrl,
                            titleInfo.name(),
                            titleInfo.rarity(),
                            titleInfo.colorCode(),
                            titleInfo.leftTitle(),
                            titleInfo.leftRarity(),
                            titleInfo.rightTitle(),
                            titleInfo.rightRarity());
        } else {
            long rank =
                    userExperienceRepository.calculateLevelRankAmongActiveUsers(
                            userExp.getCurrentLevel(), userExp.getTotalExp(), activeUserIds);

            response =
                    LevelRankingResponse.from(
                            userExp,
                            rank,
                            totalUsers,
                            nickname,
                            profileImageUrl,
                            titleInfo.name(),
                            titleInfo.rarity(),
                            titleInfo.colorCode(),
                            titleInfo.leftTitle(),
                            titleInfo.leftRarity(),
                            titleInfo.rightTitle(),
                            titleInfo.rightRarity());
        }
        response.setCountryCode(profile.countryCode());
        enrichThumbnailInfo(List.of(response));
        return response;
    }

    /** 전체 레벨 랭킹 조회 (레벨 내림차순, 동일 레벨 시 총 경험치 내림차순) */
    public Page<LevelRankingResponse> getLevelRanking(Pageable pageable) {
        return getLevelRanking(pageable, null);
    }

    public Page<LevelRankingResponse> getLevelRanking(Pageable pageable, String locale) {
        return getLevelRanking(pageable, locale, null);
    }

    public Page<LevelRankingResponse> getLevelRanking(
            Pageable pageable, String locale, String viewerUserId) {
        // QA-206: 목록 순위를 내 랭킹(getMyLevelRanking: COUNT(나보다 위)+1)과 동일한 의미로 맞춘다.
        // 전체를 정렬해 로드 → 탈퇴자 제외 → 동점 공동순위(RANK) 부여 → 활성 기준 페이징.
        List<UserExperience> sorted =
                userExperienceRepository.findAllByOrderByCurrentLevelDescTotalExpDesc();

        List<String> allUserIds =
                sorted.stream().map(UserExperience::getUserId).collect(Collectors.toList());
        Set<String> activeUserIds =
                new HashSet<>(userQueryFacadeService.getActiveUserIds(allUserIds));

        List<UserExperience> active =
                sorted.stream()
                        .filter(exp -> activeUserIds.contains(exp.getUserId()))
                        .collect(Collectors.toList());
        long totalUsers = active.size();

        // 동점 공동순위: 직전 항목과 (레벨, 총경험치)가 동일하면 같은 순위
        long[] ranks =
                assignCompetitionRanks(
                        active.size(),
                        i ->
                                Objects.equals(
                                                active.get(i).getCurrentLevel(),
                                                active.get(i - 1).getCurrentLevel())
                                        && Objects.equals(
                                                active.get(i).getTotalExp(),
                                                active.get(i - 1).getTotalExp()));

        // 활성 유저 기준 페이지 슬라이스 (탈퇴자에 의한 offset 오염 방지)
        int from = (int) Math.min(pageable.getOffset(), active.size());
        int to = (int) Math.min((long) from + pageable.getPageSize(), (long) active.size());
        List<UserExperience> slice = active.subList(from, to);

        List<String> sliceIds =
                slice.stream().map(UserExperience::getUserId).collect(Collectors.toList());
        Map<String, UserProfileInfo> profileMap = userQueryFacadeService.getUserProfiles(sliceIds);
        Map<String, List<UserTitle>> titleMap = loadEquippedTitleMap(sliceIds);

        List<LevelRankingResponse> responses = new ArrayList<>();
        for (int i = 0; i < slice.size(); i++) {
            UserExperience exp = slice.get(i);
            UserProfileInfo profile = profileMap.get(exp.getUserId());
            String nickname = profile != null ? profile.nickname() : null;
            String profileImageUrl = profile != null ? profile.picture() : null;
            TitleInfo titleInfo = buildTitleInfoFromList(titleMap.get(exp.getUserId()), locale);

            LevelRankingResponse response =
                    LevelRankingResponse.from(
                            exp,
                            ranks[from + i],
                            totalUsers,
                            nickname,
                            profileImageUrl,
                            titleInfo.name(),
                            titleInfo.rarity(),
                            titleInfo.colorCode(),
                            titleInfo.leftTitle(),
                            titleInfo.leftRarity(),
                            titleInfo.rightTitle(),
                            titleInfo.rightRarity());
            // LUT-904: 공개 국가(국기 표시를 켠 유저만)
            response.setCountryCode(profile != null ? profile.countryCode() : null);
            responses.add(response);
        }

        enrichThumbnailInfo(responses);
        enrichInProgressMissions(responses, viewerUserId, locale);
        return new PageImpl<>(responses, pageable, totalUsers);
    }

    /**
     * QA-206: 정렬된 목록에 동점 공동순위(경쟁 순위)를 부여한다. 동점은 같은 순위를 갖고 다음 그룹은 그룹 시작 위치(1-based)로 점프한다 — 내 랭킹의
     * {@code COUNT(나보다 위)+1}과 동일한 의미.
     */
    private static long[] assignCompetitionRanks(int size, IntPredicate tiedWithPrevious) {
        long[] ranks = new long[size];
        long rank = 0;
        for (int i = 0; i < size; i++) {
            if (i == 0 || !tiedWithPrevious.test(i)) {
                rank = i + 1L;
            }
            ranks[i] = rank;
        }
        return ranks;
    }

    /** 카테고리별 레벨 랭킹 조회 (해당 카테고리 미션에서 획득한 경험치 기준) */
    public Page<LevelRankingResponse> getLevelRankingByCategory(
            String category, Pageable pageable) {
        return getLevelRankingByCategory(category, pageable, null);
    }

    public Page<LevelRankingResponse> getLevelRankingByCategory(
            String category, Pageable pageable, String locale) {
        return getLevelRankingByCategory(category, pageable, locale, null);
    }

    public Page<LevelRankingResponse> getLevelRankingByCategory(
            String category, Pageable pageable, String locale, String viewerUserId) {
        log.info("카테고리별 레벨 랭킹 조회 요청: category={}", category);

        // 카테고리별 전체 사용자 수
        long totalUsersInCategory = experienceHistoryRepository.countUsersByCategory(category);

        if (totalUsersInCategory == 0) {
            log.info("해당 카테고리에 경험치 기록이 없습니다: category={}", category);
            return Page.empty(pageable);
        }

        // QA-206: 카테고리 목록도 내 랭킹과 동일 기준으로 — 전체 로드 → 탈퇴자 제외 → 동점 공동순위.
        List<Object[]> activeRows = activeCategoryRanking(category);
        long totalUsers = activeRows.size();

        long[] ranks =
                assignCompetitionRanks(
                        activeRows.size(),
                        i ->
                                categoryExpOf(activeRows.get(i))
                                        == categoryExpOf(activeRows.get(i - 1)));

        int from = (int) Math.min(pageable.getOffset(), activeRows.size());
        int to = (int) Math.min((long) from + pageable.getPageSize(), (long) activeRows.size());
        List<Object[]> slice = activeRows.subList(from, to);

        List<String> sliceIds =
                slice.stream().map(row -> (String) row[0]).collect(Collectors.toList());
        Map<String, UserProfileInfo> profileMap = userQueryFacadeService.getUserProfiles(sliceIds);
        Map<String, UserExperience> expMap = loadUserExperienceMap(sliceIds);
        Map<String, List<UserTitle>> titleMap = loadEquippedTitleMap(sliceIds);

        List<LevelRankingResponse> responses = new ArrayList<>();
        for (int i = 0; i < slice.size(); i++) {
            String userId = (String) slice.get(i)[0];
            long categoryExp = categoryExpOf(slice.get(i));
            long rank = ranks[from + i];

            UserProfileInfo profile = profileMap.get(userId);
            UserExperience userExp = expMap.get(userId);
            TitleInfo titleInfo = buildTitleInfoFromList(titleMap.get(userId), locale);

            responses.add(
                    LevelRankingResponse.builder()
                            .rank(rank)
                            .userId(userId)
                            .nickname(profile != null ? profile.nickname() : null)
                            .profileImageUrl(profile != null ? profile.picture() : null)
                            .countryCode(profile != null ? profile.countryCode() : null)
                            .equippedTitle(titleInfo.name())
                            .equippedTitleRarity(titleInfo.rarity())
                            .equippedTitleColorCode(titleInfo.colorCode())
                            .leftTitle(titleInfo.leftTitle())
                            .leftTitleRarity(titleInfo.leftRarity())
                            .rightTitle(titleInfo.rightTitle())
                            .rightTitleRarity(titleInfo.rightRarity())
                            .currentLevel(userExp != null ? userExp.getCurrentLevel() : 1)
                            .currentExp(userExp != null ? userExp.getCurrentExp() : 0)
                            .totalExp((int) categoryExp) // 카테고리 내 총 경험치
                            .totalUsers(totalUsers)
                            .percentile(calculatePercentile(rank, totalUsers))
                            .build());
        }

        enrichThumbnailInfo(responses);
        enrichInProgressMissions(responses, viewerUserId, locale);
        return new PageImpl<>(responses, pageable, totalUsers);
    }

    /**
     * LUT-297: 실시간 랭킹 — 진행중 미션이 있는 유저를 오래 진행한 순(started_at 오름차순)으로 조회한다. 순위는 경과시간 순번이며, 미션 공개범위
     * 마스킹은 LUT-275 목록 규칙과 동일하다.
     */
    public Page<LevelRankingResponse> getRealtimeRanking(
            Pageable pageable, String locale, String viewerUserId) {
        Map<String, InProgressMissionDto> missions =
                missionQueryFacade.findAllInProgressMissions(locale);
        if (missions.isEmpty()) {
            return Page.empty(pageable);
        }
        Set<String> activeUserIds =
                new HashSet<>(
                        userQueryFacadeService.getActiveUserIds(
                                new ArrayList<>(missions.keySet())));

        List<Map.Entry<String, InProgressMissionDto>> sorted =
                missions.entrySet().stream()
                        .filter(e -> activeUserIds.contains(e.getKey()))
                        .sorted(
                                Comparator.comparing(
                                        e -> e.getValue().startedAt(),
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                        .collect(Collectors.toList());
        long totalUsers = sorted.size();

        int from = (int) Math.min(pageable.getOffset(), sorted.size());
        int to = (int) Math.min((long) from + pageable.getPageSize(), (long) sorted.size());
        List<Map.Entry<String, InProgressMissionDto>> slice = sorted.subList(from, to);

        List<String> sliceIds = slice.stream().map(Map.Entry::getKey).collect(Collectors.toList());
        Map<String, UserProfileInfo> profileMap = userQueryFacadeService.getUserProfiles(sliceIds);
        Map<String, UserExperience> expMap = loadUserExperienceMap(sliceIds);
        Map<String, List<UserTitle>> titleMap = loadEquippedTitleMap(sliceIds);
        MissionViewer viewer = new MissionViewer(viewerUserId);

        List<LevelRankingResponse> responses = new ArrayList<>();
        for (int i = 0; i < slice.size(); i++) {
            String userId = slice.get(i).getKey();
            long rank = from + i + 1L;
            UserProfileInfo profile = profileMap.get(userId);
            UserExperience userExp = expMap.get(userId);
            TitleInfo titleInfo = buildTitleInfoFromList(titleMap.get(userId), locale);

            LevelRankingResponse response =
                    LevelRankingResponse.builder()
                            .rank(rank)
                            .userId(userId)
                            .nickname(profile != null ? profile.nickname() : null)
                            .profileImageUrl(profile != null ? profile.picture() : null)
                            .countryCode(profile != null ? profile.countryCode() : null)
                            .equippedTitle(titleInfo.name())
                            .equippedTitleRarity(titleInfo.rarity())
                            .equippedTitleColorCode(titleInfo.colorCode())
                            .leftTitle(titleInfo.leftTitle())
                            .leftTitleRarity(titleInfo.leftRarity())
                            .rightTitle(titleInfo.rightTitle())
                            .rightTitleRarity(titleInfo.rightRarity())
                            .currentLevel(userExp != null ? userExp.getCurrentLevel() : 1)
                            .currentExp(userExp != null ? userExp.getCurrentExp() : 0)
                            .totalExp(userExp != null ? userExp.getTotalExp() : 0)
                            .totalUsers(totalUsers)
                            .percentile(calculatePercentile(rank, totalUsers))
                            .build();
            response.setInProgressMission(
                    toInProgressMissionInfo(slice.get(i).getValue(), userId, viewer, locale));
            responses.add(response);
        }
        translateInProgressMissionTitles(responses, viewerUserId, locale);
        enrichThumbnailInfo(responses);
        return new PageImpl<>(responses, pageable, totalUsers);
    }

    /** LUT-297: 주간 레벨 랭킹 — 이번주(타임존 기준 월요일 시작) 획득 경험치 순 */
    public Page<LevelRankingResponse> getWeeklyLevelRanking(
            Pageable pageable, String locale, String viewerUserId, String timezone) {
        ZoneId zone = resolveZone(timezone);
        LocalDate weekStart = LocalDate.now(zone).with(DayOfWeek.MONDAY);
        return getPeriodLevelRanking(
                toUtc(weekStart, zone),
                toUtc(weekStart.plusWeeks(1), zone),
                pageable,
                locale,
                viewerUserId);
    }

    /** LUT-297: 월간 레벨 랭킹 — 이번달(타임존 기준 1일 시작) 획득 경험치 순 */
    public Page<LevelRankingResponse> getMonthlyLevelRanking(
            Pageable pageable, String locale, String viewerUserId, String timezone) {
        ZoneId zone = resolveZone(timezone);
        LocalDate monthStart = LocalDate.now(zone).withDayOfMonth(1);
        return getPeriodLevelRanking(
                toUtc(monthStart, zone),
                toUtc(monthStart.plusMonths(1), zone),
                pageable,
                locale,
                viewerUserId);
    }

    /**
     * LUT-833: 친구 랭킹 — 나 + 수락된 친구만 모아 기간 획득 경험치 순으로 줄 세운다. 기간은 이번 주(기본, 주간 탭과 같은 기준) 또는 이번 달.
     *
     * <ul>
     *   <li>내가 차단한 유저와 탈퇴한 유저는 뺀다
     *   <li>그 기간에 얻은 경험치가 없는 친구도 0 으로 목록에 든다(전체 주간 랭킹과 다르다 — 친구는 다 보여야 한다)
     *   <li>순위는 친구 안에서의 순위다(동점은 같은 순위). 같은 점수끼리는 유저 ID 순으로 놓아 순서가 흔들리지 않게 한다
     *   <li>보여 줄 친구가 한 명도 없으면 빈 목록 — 나 혼자만 든 목록은 주지 않는다(화면이 빈 상태 안내를 보여 준다)
     * </ul>
     *
     * @param monthly true 면 이번 달, 아니면 이번 주
     */
    public Page<LevelRankingResponse> getFriendsLevelRanking(
            String userId, boolean monthly, Pageable pageable, String locale, String timezone) {
        Set<String> blocked = new HashSet<>(userQueryFacadeService.getBlockedUserIds(userId));
        List<String> friendIds =
                userQueryFacadeService.getFriendIds(userId).stream()
                        .filter(id -> !id.equals(userId) && !blocked.contains(id))
                        .distinct()
                        .collect(Collectors.toList());
        if (friendIds.isEmpty()) {
            return Page.empty(pageable);
        }
        Set<String> activeFriends =
                new HashSet<>(userQueryFacadeService.getActiveUserIds(friendIds));
        List<String> members =
                friendIds.stream().filter(activeFriends::contains).collect(Collectors.toList());
        if (members.isEmpty()) {
            return Page.empty(pageable);
        }
        members.add(userId);

        ZoneId zone = resolveZone(timezone);
        LocalDate start =
                monthly
                        ? LocalDate.now(zone).withDayOfMonth(1)
                        : LocalDate.now(zone).with(DayOfWeek.MONDAY);
        LocalDate end = monthly ? start.plusMonths(1) : start.plusWeeks(1);
        Map<String, Long> expByUser = new HashMap<>();
        for (Object[] row :
                experienceHistoryRepository.findUserExpByPeriodAndUserIdIn(
                        members, toUtc(start, zone), toUtc(end, zone))) {
            expByUser.put((String) row[0], categoryExpOf(row));
        }
        List<Object[]> ranked =
                members.stream()
                        .map(id -> new Object[] {id, expByUser.getOrDefault(id, 0L)})
                        .sorted(
                                Comparator.comparingLong((Object[] row) -> (Long) row[1])
                                        .reversed()
                                        .thenComparing(row -> (String) row[0]))
                        .collect(Collectors.toList());
        return toPeriodRankingPage(ranked, pageable, locale, userId);
    }

    /** LUT-316: 주간 내 랭킹 — 주간 목록(getWeeklyLevelRanking)과 동일 기준의 내 순위 */
    public LevelRankingResponse getMyWeeklyLevelRanking(
            String userId, String locale, String timezone) {
        ZoneId zone = resolveZone(timezone);
        LocalDate weekStart = LocalDate.now(zone).with(DayOfWeek.MONDAY);
        return getMyPeriodLevelRanking(
                userId, toUtc(weekStart, zone), toUtc(weekStart.plusWeeks(1), zone), locale);
    }

    /** LUT-316: 월간 내 랭킹 — 월간 목록(getMonthlyLevelRanking)과 동일 기준의 내 순위 */
    public LevelRankingResponse getMyMonthlyLevelRanking(
            String userId, String locale, String timezone) {
        ZoneId zone = resolveZone(timezone);
        LocalDate monthStart = LocalDate.now(zone).withDayOfMonth(1);
        return getMyPeriodLevelRanking(
                userId, toUtc(monthStart, zone), toUtc(monthStart.plusMonths(1), zone), locale);
    }

    /**
     * LUT-316: 기간 획득 경험치 기준 내 랭킹. 목록(getPeriodLevelRanking)과 동일 모수(활성 유저)와 공동순위 규칙(COUNT(나보다 위)+1)을
     * 적용하고, 기간 내 기록이 없으면 카테고리 내 랭킹(QA-206)과 동일하게 최하위(전체 활성 + 1)로 표기한다.
     */
    private LevelRankingResponse getMyPeriodLevelRanking(
            String userId, LocalDateTime startUtc, LocalDateTime endUtc, String locale) {
        UserProfileInfo profile = userQueryFacadeService.getUserProfile(userId);
        TitleInfo titleInfo = getCombinedEquippedTitleInfo(userId, locale);
        UserExperience userExp = userExperienceRepository.findByUserId(userId).orElse(null);

        List<Object[]> allRows =
                experienceHistoryRepository.findUserExpRankingByPeriod(startUtc, endUtc);
        Set<String> activeUserIds =
                new HashSet<>(
                        userQueryFacadeService.getActiveUserIds(
                                allRows.stream()
                                        .map(row -> (String) row[0])
                                        .collect(Collectors.toList())));
        List<Object[]> active =
                allRows.stream()
                        .filter(row -> activeUserIds.contains((String) row[0]))
                        .collect(Collectors.toList());
        long totalUsers = active.size();

        Long myPeriodExp =
                active.stream()
                        .filter(row -> userId.equals((String) row[0]))
                        .map(RankingService::categoryExpOf)
                        .findFirst()
                        .orElse(null);

        long rank =
                myPeriodExp == null
                        ? totalUsers + 1
                        : active.stream().filter(row -> categoryExpOf(row) > myPeriodExp).count()
                                + 1;

        LevelRankingResponse response =
                LevelRankingResponse.builder()
                        .rank(rank)
                        .userId(userId)
                        .nickname(profile != null ? profile.nickname() : null)
                        .profileImageUrl(profile != null ? profile.picture() : null)
                        .countryCode(profile != null ? profile.countryCode() : null)
                        .equippedTitle(titleInfo.name())
                        .equippedTitleRarity(titleInfo.rarity())
                        .equippedTitleColorCode(titleInfo.colorCode())
                        .leftTitle(titleInfo.leftTitle())
                        .leftTitleRarity(titleInfo.leftRarity())
                        .rightTitle(titleInfo.rightTitle())
                        .rightTitleRarity(titleInfo.rightRarity())
                        .currentLevel(userExp != null ? userExp.getCurrentLevel() : 1)
                        .currentExp(userExp != null ? userExp.getCurrentExp() : 0)
                        .totalExp(userExp != null ? userExp.getTotalExp() : 0)
                        .periodExp(myPeriodExp != null ? myPeriodExp : 0L)
                        .totalUsers(totalUsers)
                        .percentile(
                                myPeriodExp == null ? 100.0 : calculatePercentile(rank, totalUsers))
                        .build();
        enrichThumbnailInfo(List.of(response));
        return response;
    }

    /**
     * LUT-297: 기간 획득 경험치 랭킹 공통 로직. QA-206 공동순위 규칙(활성 유저만, 동점 동일 순위)을 준용하며 period_exp 에 정렬 기준(기간 획득
     * 경험치), total_exp 에 우측 표기용 누적 총 경험치를 담는다.
     */
    private Page<LevelRankingResponse> getPeriodLevelRanking(
            LocalDateTime startUtc,
            LocalDateTime endUtc,
            Pageable pageable,
            String locale,
            String viewerUserId) {
        List<Object[]> allRows =
                experienceHistoryRepository.findUserExpRankingByPeriod(startUtc, endUtc);
        if (allRows.isEmpty()) {
            return Page.empty(pageable);
        }
        Set<String> activeUserIds =
                new HashSet<>(
                        userQueryFacadeService.getActiveUserIds(
                                allRows.stream()
                                        .map(row -> (String) row[0])
                                        .collect(Collectors.toList())));
        List<Object[]> active =
                allRows.stream()
                        .filter(row -> activeUserIds.contains((String) row[0]))
                        .collect(Collectors.toList());
        return toPeriodRankingPage(active, pageable, locale, viewerUserId);
    }

    /**
     * 기간 경험치 순으로 줄 세운 유저 목록({@code [userId, 기간 경험치]}, 내림차순)을 랭킹 페이지로 만든다 — 공동순위(동점 동일 순위) · 프로필 ·
     * 칭호 · 장착 아이템 · 진행 중 미션. 전체 기간 랭킹(LUT-297)과 친구 랭킹(LUT-833)이 같이 쓴다.
     */
    private Page<LevelRankingResponse> toPeriodRankingPage(
            List<Object[]> active, Pageable pageable, String locale, String viewerUserId) {
        long totalUsers = active.size();

        long[] ranks =
                assignCompetitionRanks(
                        active.size(),
                        i -> categoryExpOf(active.get(i)) == categoryExpOf(active.get(i - 1)));

        int from = (int) Math.min(pageable.getOffset(), active.size());
        int to = (int) Math.min((long) from + pageable.getPageSize(), (long) active.size());
        List<Object[]> slice = active.subList(from, to);

        List<String> sliceIds =
                slice.stream().map(row -> (String) row[0]).collect(Collectors.toList());
        Map<String, UserProfileInfo> profileMap = userQueryFacadeService.getUserProfiles(sliceIds);
        Map<String, UserExperience> expMap = loadUserExperienceMap(sliceIds);
        Map<String, List<UserTitle>> titleMap = loadEquippedTitleMap(sliceIds);

        List<LevelRankingResponse> responses = new ArrayList<>();
        for (int i = 0; i < slice.size(); i++) {
            String userId = (String) slice.get(i)[0];
            long periodExp = categoryExpOf(slice.get(i));
            long rank = ranks[from + i];

            UserProfileInfo profile = profileMap.get(userId);
            UserExperience userExp = expMap.get(userId);
            TitleInfo titleInfo = buildTitleInfoFromList(titleMap.get(userId), locale);

            responses.add(
                    LevelRankingResponse.builder()
                            .rank(rank)
                            .userId(userId)
                            .nickname(profile != null ? profile.nickname() : null)
                            .profileImageUrl(profile != null ? profile.picture() : null)
                            .countryCode(profile != null ? profile.countryCode() : null)
                            .equippedTitle(titleInfo.name())
                            .equippedTitleRarity(titleInfo.rarity())
                            .equippedTitleColorCode(titleInfo.colorCode())
                            .leftTitle(titleInfo.leftTitle())
                            .leftTitleRarity(titleInfo.leftRarity())
                            .rightTitle(titleInfo.rightTitle())
                            .rightTitleRarity(titleInfo.rightRarity())
                            .currentLevel(userExp != null ? userExp.getCurrentLevel() : 1)
                            .currentExp(userExp != null ? userExp.getCurrentExp() : 0)
                            .totalExp(userExp != null ? userExp.getTotalExp() : 0)
                            .periodExp(periodExp)
                            .totalUsers(totalUsers)
                            .percentile(calculatePercentile(rank, totalUsers))
                            .build());
        }
        enrichThumbnailInfo(responses);
        enrichInProgressMissions(responses, viewerUserId, locale);
        return new PageImpl<>(responses, pageable, totalUsers);
    }

    /**
     * LUT-424: 랭킹 응답에 장착 아이템 타입·희귀도를 일괄 주입한다 (단일 IN 쿼리). 썸네일 표식용 데코 데이터라 조회 실패 시 빈
     * 배열(@Builder.Default)을 유지하고 랭킹 응답은 살린다.
     */
    private <T> void enrichEquippedItemRarities(
            List<T> responses,
            Function<T, String> userIdExtractor,
            BiConsumer<T, List<EquippedItemRarityDto>> setter) {
        if (responses == null || responses.isEmpty()) {
            return;
        }
        try {
            List<String> userIds =
                    responses.stream()
                            .map(userIdExtractor)
                            .filter(Objects::nonNull)
                            .distinct()
                            .collect(Collectors.toList());
            Map<String, List<EquippedItemRarityDto>> rarityMap =
                    userItemService.getEquippedItemRarityMap(userIds);
            for (T response : responses) {
                String userId = userIdExtractor.apply(response);
                setter.accept(response, rarityMap.getOrDefault(userId, List.of()));
            }
        } catch (Exception e) {
            log.warn("장착 아이템 희귀도 조회 실패 - 빈 배열 유지: {}", e.getMessage());
        }
    }

    /**
     * 레벨 랭킹 응답의 썸네일 표시 정보를 유저 목록으로 한 번에 채운다 — LUT-424 장착 아이템 등급 + LUT-1037 구독자 여부. {@code
     * LevelRankingResponse} 를 만드는 모든 경로(목록·실시간·기간·친구·내 랭킹)가 이 메서드를 거친다.
     */
    private void enrichThumbnailInfo(List<LevelRankingResponse> responses) {
        enrichEquippedItemRarities(
                responses,
                LevelRankingResponse::getUserId,
                LevelRankingResponse::setEquippedItemRarities);
        enrichSubscribers(responses);
    }

    /**
     * LUT-1037: 랭킹 응답에 구독자 여부를 일괄 주입한다 (단일 IN 쿼리, 피드·프로필과 같은 판정 — 활성·체험·유예 기간). 썸네일 테두리용 데코 데이터라 조회
     * 실패 시 false(@Builder.Default)를 유지하고 랭킹 응답은 살린다.
     */
    private void enrichSubscribers(List<LevelRankingResponse> responses) {
        if (responses.isEmpty()) {
            return;
        }
        try {
            List<String> userIds =
                    responses.stream()
                            .map(LevelRankingResponse::getUserId)
                            .filter(Objects::nonNull)
                            .distinct()
                            .collect(Collectors.toList());
            Set<String> subscribedIds = subscriptionService.getEntitledUserIds(userIds);
            for (LevelRankingResponse response : responses) {
                response.setIsSubscriber(subscribedIds.contains(response.getUserId()));
            }
        } catch (Exception e) {
            log.warn("구독자 여부 조회 실패 - false 유지: {}", e.getMessage());
        }
    }

    private void enrichRankingItemRarities(List<RankingResponse> responses) {
        enrichEquippedItemRarities(
                responses, RankingResponse::getUserId, RankingResponse::setEquippedItemRarities);
    }

    /** 잘못된 타임존 문자열은 기본값(Asia/Seoul)으로 폴백 — 무인증 공개 API의 클라이언트 헤더 방어 */
    private static ZoneId resolveZone(String timezone) {
        try {
            return ZoneId.of(timezone != null ? timezone : "Asia/Seoul");
        } catch (Exception e) {
            return ZoneId.of("Asia/Seoul");
        }
    }

    /** 타임존 기준 날짜의 자정을 UTC LocalDateTime 으로 변환 (created_at 은 UTC 저장) */
    private static LocalDateTime toUtc(LocalDate date, ZoneId zone) {
        return date.atStartOfDay(zone).withZoneSameInstant(ZoneId.of("UTC")).toLocalDateTime();
    }

    /**
     * LUT-275: 랭킹 목록에 각 유저의 실시간 진행중 미션을 채운다.
     *
     * <p>공개범위는 프로필(LUT-257)과 같은 규칙으로 판정하고({@link MissionViewer}, LUT-848), 보는 사람에게 비노출이면 미션 정보를
     * null 마스킹 + is_visible=false 로 내린다 (프론트는 공개범위별 가림 문구를 그린다). 조회 실패 시 필드 없이 기존 응답을 유지한다.
     */
    private void enrichInProgressMissions(
            List<LevelRankingResponse> responses, String viewerUserId, String locale) {
        if (responses == null || responses.isEmpty()) {
            return;
        }
        try {
            List<String> userIds =
                    responses.stream()
                            .map(LevelRankingResponse::getUserId)
                            .filter(Objects::nonNull)
                            .collect(Collectors.toList());
            Map<String, InProgressMissionDto> missions =
                    missionQueryFacade.findInProgressMissions(userIds, locale);
            MissionViewer viewer = new MissionViewer(viewerUserId);
            for (LevelRankingResponse response : responses) {
                InProgressMissionDto m = missions.get(response.getUserId());
                if (m == null) {
                    continue;
                }
                response.setInProgressMission(
                        toInProgressMissionInfo(m, response.getUserId(), viewer, locale));
            }
        } catch (Exception e) {
            log.warn("랭킹 진행중 미션 조회 실패 - 필드 생략: {}", e.getMessage());
            return;
        }
        translateInProgressMissionTitles(responses, viewerUserId, locale);
    }

    /**
     * LUT-946: 진행 중 미션 이름을 읽는 사람 언어로 — 보는 사람에게 보이는 미션만 목록 한 번에 번역한다(캘린더 블록과 같은 규칙, 미션 서비스가 판단).
     * 실패하면 원문(필드 없음).
     */
    private void translateInProgressMissionTitles(
            List<LevelRankingResponse> responses, String viewerUserId, String locale) {
        List<LevelRankingResponse.InProgressMissionInfo> visible =
                responses.stream()
                        .map(LevelRankingResponse::getInProgressMission)
                        .filter(
                                m ->
                                        m != null
                                                && Boolean.TRUE.equals(m.getIsVisible())
                                                && m.getMissionId() != null)
                        .toList();
        if (visible.isEmpty()) {
            return;
        }
        try {
            Map<Long, TranslationInfo> translations =
                    missionTitleTranslationSource.translateTitles(
                            visible.stream()
                                    .map(LevelRankingResponse.InProgressMissionInfo::getMissionId)
                                    .collect(Collectors.toSet()),
                            viewerUserId,
                            locale);
            for (LevelRankingResponse.InProgressMissionInfo m : visible) {
                TranslationInfo translation = translations.get(m.getMissionId());
                if (translation != null) {
                    m.setTranslation(translation);
                }
            }
        } catch (Exception e) {
            log.warn("랭킹 진행 중 미션 이름 번역 실패 — 원문으로: {}", e.getMessage());
        }
    }

    /** LUT-275/LUT-297 공통: 보는 사람 기준 공개범위 마스킹(LUT-848)을 적용한 진행중 미션 정보 생성 */
    private LevelRankingResponse.InProgressMissionInfo toInProgressMissionInfo(
            InProgressMissionDto m, String ownerUserId, MissionViewer viewer, String locale) {
        boolean visible = viewer.canSee(m.visibility(), ownerUserId);
        return LevelRankingResponse.InProgressMissionInfo.builder()
                .missionId(visible ? m.missionId() : null)
                .categoryId(visible ? m.categoryId() : null)
                .categoryName(
                        visible
                                ? localizeMissionCategoryName(
                                        m.categoryId(), m.categoryName(), locale)
                                : null)
                .title(visible ? m.title() : null)
                .visibility(m.visibility())
                .isVisible(visible)
                .startedAt(m.startedAt())
                .build();
    }

    /**
     * LUT-848: 랭킹 진행중 미션의 공개범위 판정 — 프로필(LUT-257)·주간 캘린더와 같은 규칙. PUBLIC=전원, FRIENDS_ONLY=친구,
     * GUILD_ONLY=같은 길드, FRIENDS_AND_GUILD=친구∪길드, PRIVATE=본인만, 비로그인=PUBLIC 만.
     *
     * <p>예전엔 PUBLIC·본인만 보여 친구에게도 "친구가 되면 볼 수 있어요" 가 떴다. 보는 사람의 친구·같은 길드 유저는 목록 한 번에 한 번씩만, 그 공개범위
     * 미션이 있을 때만 모으고(유저마다 조회하지 않는다), 조회에 실패하면 가린다(fail-closed).
     */
    private final class MissionViewer {

        private final String userId;
        private Set<String> friendIds;
        private Set<String> guildmateIds;

        private MissionViewer(String userId) {
            this.userId = userId;
        }

        private boolean canSee(String visibility, String ownerUserId) {
            if ("PUBLIC".equals(visibility)) {
                return true;
            }
            if (userId == null) {
                return false;
            }
            if (userId.equals(ownerUserId)) {
                return true;
            }
            boolean friendAllowed =
                    "FRIENDS_ONLY".equals(visibility) || "FRIENDS_AND_GUILD".equals(visibility);
            if (friendAllowed && friendIds().contains(ownerUserId)) {
                return true;
            }
            boolean guildAllowed =
                    "GUILD_ONLY".equals(visibility) || "FRIENDS_AND_GUILD".equals(visibility);
            return guildAllowed && guildmateIds().contains(ownerUserId);
        }

        private Set<String> friendIds() {
            if (friendIds == null) {
                try {
                    friendIds = new HashSet<>(userQueryFacadeService.getFriendIds(userId));
                } catch (Exception e) {
                    log.warn("랭킹 진행중 미션 친구 관계 조회 실패 - 비노출 처리: {}", e.getMessage());
                    friendIds = Set.of();
                }
            }
            return friendIds;
        }

        /** 보는 사람과 같은 길드에 하나라도 속한 활동 멤버 */
        private Set<String> guildmateIds() {
            if (guildmateIds == null) {
                try {
                    Set<String> ids = new HashSet<>();
                    for (GuildMembershipInfo membership :
                            guildQueryFacade.getUserGuildMemberships(userId)) {
                        ids.addAll(guildQueryFacade.getActiveMemberUserIds(membership.guildId()));
                    }
                    guildmateIds = ids;
                } catch (Exception e) {
                    log.warn("랭킹 진행중 미션 길드 관계 조회 실패 - 비노출 처리: {}", e.getMessage());
                    guildmateIds = Set.of();
                }
            }
            return guildmateIds;
        }
    }

    private String localizeMissionCategoryName(
            Long categoryId, String fallbackName, String locale) {
        if (categoryId == null || locale == null) {
            return fallbackName;
        }
        try {
            var category = missionCategoryService.getCategory(categoryId);
            return category != null ? category.getLocalizedName(locale) : fallbackName;
        } catch (Exception e) {
            return fallbackName;
        }
    }

    /**
     * QA-206: 카테고리별 내 랭킹 (목록과 동일 기준 — 활성 유저 중 공동순위). 카테고리를 선택하면 목록은 카테고리 순위인데 내 랭킹은 전체였던 불일치를 해소한다.
     */
    public LevelRankingResponse getMyLevelRankingByCategory(String userId, String category) {
        return getMyLevelRankingByCategory(userId, category, null);
    }

    public LevelRankingResponse getMyLevelRankingByCategory(
            String userId, String category, String locale) {
        UserProfileInfo profile = userQueryFacadeService.getUserProfile(userId);
        TitleInfo titleInfo = getCombinedEquippedTitleInfo(userId, locale);
        UserExperience userExp = userExperienceRepository.findByUserId(userId).orElse(null);

        List<Object[]> activeRows = activeCategoryRanking(category);
        long totalUsers = activeRows.size();

        Long myCategoryExp =
                activeRows.stream()
                        .filter(row -> userId.equals((String) row[0]))
                        .map(RankingService::categoryExpOf)
                        .findFirst()
                        .orElse(null);

        // 해당 카테고리 경험치 기록이 없으면 최하위(전체 활성 + 1)로 표기
        long rank =
                myCategoryExp == null
                        ? totalUsers + 1
                        : activeRows.stream()
                                        .filter(row -> categoryExpOf(row) > myCategoryExp)
                                        .count()
                                + 1;

        LevelRankingResponse response =
                LevelRankingResponse.builder()
                        .rank(rank)
                        .userId(userId)
                        .nickname(profile != null ? profile.nickname() : null)
                        .profileImageUrl(profile != null ? profile.picture() : null)
                        .countryCode(profile != null ? profile.countryCode() : null)
                        .equippedTitle(titleInfo.name())
                        .equippedTitleRarity(titleInfo.rarity())
                        .equippedTitleColorCode(titleInfo.colorCode())
                        .leftTitle(titleInfo.leftTitle())
                        .leftTitleRarity(titleInfo.leftRarity())
                        .rightTitle(titleInfo.rightTitle())
                        .rightTitleRarity(titleInfo.rightRarity())
                        .currentLevel(userExp != null ? userExp.getCurrentLevel() : 1)
                        .currentExp(userExp != null ? userExp.getCurrentExp() : 0)
                        .totalExp(myCategoryExp != null ? myCategoryExp.intValue() : 0)
                        .totalUsers(totalUsers)
                        .percentile(
                                myCategoryExp == null
                                        ? 100.0
                                        : calculatePercentile(rank, totalUsers))
                        .build();
        enrichThumbnailInfo(List.of(response));
        return response;
    }

    /** 카테고리 랭킹 행 {userId, categoryExp} 에서 카테고리 경험치를 추출한다. */
    private static long categoryExpOf(Object[] row) {
        return ((Number) row[1]).longValue();
    }

    /** 활성 유저만, 카테고리 경험치 내림차순으로 정렬된 {userId, categoryExp} 목록. */
    private List<Object[]> activeCategoryRanking(String category) {
        List<Object[]> allRows =
                experienceHistoryRepository
                        .findUserExpRankingByCategory(category, Pageable.unpaged())
                        .getContent();
        Set<String> activeUserIds =
                new HashSet<>(
                        userQueryFacadeService.getActiveUserIds(
                                allRows.stream()
                                        .map(row -> (String) row[0])
                                        .collect(Collectors.toList())));
        return allRows.stream()
                .filter(row -> activeUserIds.contains((String) row[0]))
                .collect(Collectors.toList());
    }

    private double calculatePercentile(long rank, long totalUsers) {
        if (totalUsers == 0) return 100.0;
        return Math.round((double) rank / totalUsers * 1000) / 10.0;
    }

    /** 칭호 정보 (이름, 등급, 색상 코드, 좌/우 개별 정보)를 담는 레코드 */
    public record TitleInfo(
            String name,
            TitleRarity rarity,
            String colorCode,
            String leftTitle,
            TitleRarity leftRarity,
            String rightTitle,
            TitleRarity rightRarity) {}

    /** 사용자의 장착된 칭호 조합 정보 조회 (LEFT + RIGHT) 예: "용감한 전사", 최고 등급, 색상 코드 */
    private TitleInfo getCombinedEquippedTitleInfo(String userId) {
        return getCombinedEquippedTitleInfo(userId, null);
    }

    /** LUT-255: locale에 맞는 칭호명으로 조합 */
    private TitleInfo getCombinedEquippedTitleInfo(String userId, String locale) {
        return buildTitleInfoFromList(
                userTitleRepository.findEquippedTitlesByUserId(userId), locale);
    }

    /** LUT-426: 유저별 장착 칭호 배치 조회 — 랭킹 목록의 행 단위 칭호 쿼리(N+1) 제거용 */
    private Map<String, List<UserTitle>> loadEquippedTitleMap(List<String> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return userTitleRepository.findEquippedTitlesByUserIdIn(userIds).stream()
                .collect(Collectors.groupingBy(UserTitle::getUserId));
    }

    /** LUT-426: 유저별 경험치 배치 조회 — 랭킹 목록의 행 단위 레벨 쿼리(N+1) 제거용 */
    private Map<String, UserExperience> loadUserExperienceMap(List<String> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return userExperienceRepository.findByUserIdIn(userIds).stream()
                .collect(Collectors.toMap(UserExperience::getUserId, exp -> exp));
    }

    /** LUT-426: 미리 조회한 장착 칭호 목록으로 조합 정보 생성 (배치 경로 공용) */
    private TitleInfo buildTitleInfoFromList(List<UserTitle> equippedTitles, String locale) {
        if (equippedTitles == null || equippedTitles.isEmpty()) {
            return new TitleInfo(null, null, null, null, null, null, null);
        }

        UserTitle leftUserTitle =
                equippedTitles.stream()
                        .filter(ut -> ut.getEquippedPosition() == TitlePosition.LEFT)
                        .findFirst()
                        .orElse(null);

        UserTitle rightUserTitle =
                equippedTitles.stream()
                        .filter(ut -> ut.getEquippedPosition() == TitlePosition.RIGHT)
                        .findFirst()
                        .orElse(null);

        String leftTitle =
                leftUserTitle != null ? leftUserTitle.getTitle().getLocalizedName(locale) : null;
        String rightTitle =
                rightUserTitle != null ? rightUserTitle.getTitle().getLocalizedName(locale) : null;

        // 조합된 칭호 이름
        String combinedTitle;
        if (leftTitle == null && rightTitle == null) {
            combinedTitle = null;
        } else if (leftTitle == null) {
            combinedTitle = rightTitle;
        } else if (rightTitle == null) {
            combinedTitle = leftTitle;
        } else {
            combinedTitle = leftTitle + " " + rightTitle;
        }

        // 좌/우 개별 등급
        TitleRarity leftRarity =
                leftUserTitle != null ? leftUserTitle.getTitle().getRarity() : null;
        TitleRarity rightRarity =
                rightUserTitle != null ? rightUserTitle.getTitle().getRarity() : null;
        TitleRarity highestRarity = getHighestRarity(leftRarity, rightRarity);

        // 가장 높은 등급의 색상 코드 선택
        String colorCode = null;
        if (highestRarity != null) {
            if (leftRarity == highestRarity && leftUserTitle != null) {
                colorCode = leftUserTitle.getTitle().getColorCode();
            } else if (rightUserTitle != null) {
                colorCode = rightUserTitle.getTitle().getColorCode();
            }
        }

        return new TitleInfo(
                combinedTitle,
                highestRarity,
                colorCode,
                leftTitle,
                leftRarity,
                rightTitle,
                rightRarity);
    }

    /** 기존 호환용 - 칭호 이름만 조회 */
    private String getCombinedEquippedTitleName(String userId) {
        return getCombinedEquippedTitleInfo(userId).name();
    }

    /** 두 등급 중 더 높은 등급 반환 */
    private TitleRarity getHighestRarity(TitleRarity r1, TitleRarity r2) {
        if (r1 == null) return r2;
        if (r2 == null) return r1;
        return r1.ordinal() > r2.ordinal() ? r1 : r2;
    }
}
