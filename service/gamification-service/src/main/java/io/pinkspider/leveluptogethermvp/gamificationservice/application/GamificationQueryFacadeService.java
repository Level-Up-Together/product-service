package io.pinkspider.leveluptogethermvp.gamificationservice.application;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.global.enums.LikeTargetType;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.DailyRewardDto;
import io.pinkspider.global.facade.dto.DetailedTitleInfoDto;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.GivenLikeBackfillItem;
import io.pinkspider.global.facade.dto.GivenLikeProgressDto;
import io.pinkspider.global.facade.dto.PracticeStreakDto;
import io.pinkspider.global.facade.dto.SeasonDto;
import io.pinkspider.global.facade.dto.SeasonMvpDataDto;
import io.pinkspider.global.facade.dto.SeasonMvpGuildDto;
import io.pinkspider.global.facade.dto.SeasonMvpPlayerDto;
import io.pinkspider.global.facade.dto.SeasonMyRankingDto;
import io.pinkspider.global.facade.dto.SeasonRankRewardDto;
import io.pinkspider.global.facade.dto.TitleChangeResultDto;
import io.pinkspider.global.facade.dto.TitleInfoDto;
import io.pinkspider.global.facade.dto.UserAchievementDto;
import io.pinkspider.global.facade.dto.UserExperienceDto;
import io.pinkspider.global.facade.dto.UserItemDto;
import io.pinkspider.global.facade.dto.UserStatsDto;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application.AchievementService;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application.TitleService;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application.TitleService.DetailedTitleInfo;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application.TitleService.TitleChangeResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application.TitleService.TitleInfo;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.UserAchievementResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.attendance.application.AttendanceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Title;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserTitle;
import io.pinkspider.leveluptogethermvp.gamificationservice.event.infrastructure.EventRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.domain.dto.UserExperienceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.season.api.dto.SeasonMvpData;
import io.pinkspider.leveluptogethermvp.gamificationservice.season.application.SeasonRankingService;
import io.pinkspider.leveluptogethermvp.gamificationservice.season.domain.dto.SeasonMyRankingResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.season.domain.entity.Season;
import io.pinkspider.leveluptogethermvp.gamificationservice.season.domain.entity.SeasonRankReward;
import io.pinkspider.leveluptogethermvp.gamificationservice.season.infrastructure.SeasonRankRewardRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.application.UserItemService;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.LikeGivenService;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.UserStatsService;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application.SubscriptionService;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 외부 서비스용 게임화 Facade gamificationservice 외부에서 gamification_db에 직접 접근하지 않고 이 서비스를 통해 접근한다. */
@Service
@Slf4j
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class GamificationQueryFacadeService implements GamificationQueryFacade {

    private final TitleService titleService;
    private final UserItemService userItemService;
    private final UserExperienceService userExperienceService;
    private final UserStatsService userStatsService;
    private final AchievementService achievementService;
    private final AttendanceService attendanceService;
    private final SeasonRankingService seasonRankingService;
    private final SeasonRankRewardRepository seasonRankRewardRepository;
    private final ShopItemRepository shopItemRepository;
    private final DiamondService diamondService;
    private final MissionCategoryService missionCategoryService;
    private final SubscriptionService subscriptionService;
    private final EventRepository eventRepository;
    private final LikeGivenService likeGivenService;

    public GamificationQueryFacadeService(
            TitleService titleService,
            UserItemService userItemService,
            UserExperienceService userExperienceService,
            UserStatsService userStatsService,
            AchievementService achievementService,
            AttendanceService attendanceService,
            @Lazy SeasonRankingService seasonRankingService,
            SeasonRankRewardRepository seasonRankRewardRepository,
            ShopItemRepository shopItemRepository,
            DiamondService diamondService,
            MissionCategoryService missionCategoryService,
            SubscriptionService subscriptionService,
            EventRepository eventRepository,
            LikeGivenService likeGivenService) {
        this.titleService = titleService;
        this.userItemService = userItemService;
        this.userExperienceService = userExperienceService;
        this.userStatsService = userStatsService;
        this.achievementService = achievementService;
        this.attendanceService = attendanceService;
        this.seasonRankingService = seasonRankingService;
        this.seasonRankRewardRepository = seasonRankRewardRepository;
        this.shopItemRepository = shopItemRepository;
        this.diamondService = diamondService;
        this.missionCategoryService = missionCategoryService;
        this.subscriptionService = subscriptionService;
        this.eventRepository = eventRepository;
        this.likeGivenService = likeGivenService;
    }

    // ========== 레벨 조회 ==========

    @Override
    public int getUserLevel(String userId) {
        return userExperienceService.getUserLevel(userId);
    }

    @Override
    public Map<String, Integer> getUserLevelMap(List<String> userIds) {
        return userExperienceService.getUserLevelMap(userIds);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceDto getOrCreateUserExperience(String userId) {
        UserExperience ue = userExperienceService.getOrCreateUserExperience(userId);
        return toExperienceDto(ue);
    }

    @Override
    public List<Object[]> findTopExpGainersByPeriod(
            LocalDateTime start, LocalDateTime end, Pageable pageable) {
        return userExperienceService.findTopExpGainersByPeriod(start, end, pageable);
    }

    @Override
    public List<Object[]> findTopExpGainersByCategoryAndPeriod(
            String categoryName, LocalDateTime start, LocalDateTime end, Pageable pageable) {
        return userExperienceService.findTopExpGainersByCategoryAndPeriod(
                categoryName, start, end, pageable);
    }

    @Override
    public Map<LocalDate, Long> getDailyExpSummary(
            String userId, LocalDateTime startUtc, LocalDateTime endUtc, String timezone) {
        return userExperienceService.getDailyExpSummary(userId, startUtc, endUtc, timezone);
    }

    @Override
    public List<DailyRewardDto> getDailyRewardSummary(
            String userId, LocalDateTime startUtc, LocalDateTime endUtc, String timezone) {
        return userExperienceService.getDailyRewardSummary(userId, startUtc, endUtc, timezone);
    }

    // ========== 칭호 조회 ==========

    @Override
    public TitleInfoDto getCombinedEquippedTitleInfo(String userId) {
        TitleInfo info = titleService.getCombinedEquippedTitleInfo(userId);
        return new TitleInfoDto(info.name(), info.rarity(), info.colorCode());
    }

    @Override
    public DetailedTitleInfoDto getDetailedEquippedTitleInfo(String userId) {
        DetailedTitleInfo info = titleService.getDetailedEquippedTitleInfo(userId);
        return new DetailedTitleInfoDto(
                info.combinedName(), info.highestRarity(),
                info.leftTitle(), info.leftRarity(),
                info.rightTitle(), info.rightRarity());
    }

    @Override
    public Map<String, String> getEquippedLeftTitleNameMap(List<String> userIds) {
        return titleService.getEquippedLeftTitleNameMap(userIds);
    }

    @Override
    public List<UserTitleDto> getEquippedTitlesByUserId(String userId) {
        return titleService.getEquippedTitleEntitiesByUserId(userId).stream()
                .map(this::toTitleDto)
                .toList();
    }

    @Override
    public Map<String, List<UserTitleDto>> getEquippedTitlesByUserIds(List<String> userIds) {
        return titleService.getEquippedTitleEntitiesByUserIds(userIds).entrySet().stream()
                .collect(
                        Collectors.toMap(
                                Map.Entry::getKey,
                                e -> e.getValue().stream().map(this::toTitleDto).toList()));
    }

    @Override
    public List<UserTitleDto> getUserTitlesWithTitleInfo(String userId) {
        return titleService.getUserTitleEntitiesWithTitle(userId).stream()
                .map(this::toTitleDto)
                .toList();
    }

    @Override
    public long countUserTitles(String userId) {
        return titleService.countUserTitles(userId);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public TitleChangeResultDto changeTitles(
            String userId, Long leftUserTitleId, Long rightUserTitleId) {
        TitleChangeResult result =
                titleService.changeTitles(userId, leftUserTitleId, rightUserTitleId);
        return new TitleChangeResultDto(
                toTitleDto(result.leftTitle()), toTitleDto(result.rightTitle()));
    }

    // ========== 칭호 부여 ==========

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void grantAndEquipDefaultTitles(String userId) {
        titleService.grantAndEquipDefaultTitles(userId);
    }

    // ========== 아이템 조회 (LUT-296) ==========

    @Override
    public List<UserItemDto> getEquippedItemsByUserId(String userId) {
        return userItemService.getEquippedItemEntities(userId).stream()
                .map(this::toUserItemDto)
                .toList();
    }

    @Override
    public Map<String, List<EquippedItemRarityDto>> getEquippedItemRaritiesByUserIds(
            List<String> userIds) {
        return userItemService.getEquippedItemRarityMap(userIds);
    }

    private UserItemDto toUserItemDto(
            io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.UserItem
                    userItem) {
        var item = userItem.getShopItem();
        return new UserItemDto(
                userItem.getId(),
                userItem.getUserId(),
                item.getId(),
                item.getName(),
                item.getNameEn(),
                item.getNameAr(),
                item.getNameJa(),
                item.getNameZh(),
                item.getDescription(),
                item.getDescriptionEn(),
                item.getDescriptionAr(),
                item.getDescriptionJa(),
                item.getDescriptionZh(),
                item.getItemType() != null ? item.getItemType().name() : null,
                item.getRarity(),
                item.getImageUrl(),
                item.getImagePosition() != null ? item.getImagePosition().name() : null,
                item.getEffectCode(),
                userItem.getIsEquipped(),
                userItem.getAcquiredAt());
    }

    // ========== 스탯 조회 ==========

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserStatsDto getOrCreateUserStats(String userId) {
        UserStats us = userStatsService.getOrCreateUserStats(userId);
        return toStatsDto(us);
    }

    @Override
    public Double calculateRankingPercentile(long rankingPoints) {
        return userStatsService.calculateRankingPercentile(rankingPoints);
    }

    /** LUT-454: 구독 권한 보유 여부 — 미션 통계 API 의 무료/구독 응답 범위 게이팅용 */
    @Override
    public boolean isSubscriptionEntitled(String userId) {
        return subscriptionService.isEntitled(userId);
    }

    /** LUT-455: 구독 권한 보유 유저 ID 배치 조회 — 피드 작성자 is_subscriber 뱃지용 */
    @Override
    public java.util.Set<String> getSubscribedUserIds(List<String> userIds) {
        return subscriptionService.getEntitledUserIds(userIds);
    }

    // ========== 출석 조회 ==========

    @Override
    public long countAttendanceDays(String userId) {
        return attendanceService.countAttendanceDays(userId);
    }

    @Override
    public java.util.Set<String> findUserIdsAttendedSince(
            Collection<String> userIds, LocalDateTime since) {
        return attendanceService.findUserIdsAttendedSince(userIds, since);
    }

    @Override
    public int getCurrentAttendanceStreak(String userId) {
        return attendanceService.getCurrentStreak(userId);
    }

    // ========== 업적 조회 ==========

    @Override
    public List<UserAchievementDto> getUserAchievements(String userId) {
        return achievementService.getUserAchievements(userId).stream()
                .map(this::toAchievementDto)
                .toList();
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public boolean syncUserAchievements(String userId) {
        return achievementService.syncUserAchievements(userId);
    }

    // ========== 경험치 WRITE (Saga step용) ==========

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceDto addExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName) {
        UserExperienceResponse resp =
                userExperienceService.addExperience(
                        userId,
                        expAmount,
                        sourceType,
                        sourceId,
                        description,
                        categoryId,
                        categoryName);
        return toExperienceResponseDto(resp);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceDto cancelExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName) {
        return toExperienceResponseDto(
                userExperienceService.cancelExperience(
                        userId,
                        expAmount,
                        sourceType,
                        sourceId,
                        description,
                        categoryId,
                        categoryName));
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceDto subtractExperience(
            String userId,
            int expAmount,
            int expDeducted,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName) {
        return toExperienceResponseDto(
                userExperienceService.subtractExperience(
                        userId,
                        expAmount,
                        expDeducted,
                        sourceType,
                        sourceId,
                        description,
                        categoryId,
                        categoryName));
    }

    // 클래스가 읽기 전용 트랜잭션이라, 값을 바꾸는 아래 세 메서드에는 쓰기 트랜잭션을 따로 선언한다(빠지면 오류 없이 저장되지 않는다).
    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceDto addExperienceOnce(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName,
            String idempotencyKey) {
        return toExperienceResponseDto(
                userExperienceService.addExperienceOnce(
                        userId,
                        expAmount,
                        sourceType,
                        sourceId,
                        description,
                        categoryId,
                        categoryName,
                        idempotencyKey));
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public boolean revertExperienceGrant(
            String userId, String idempotencyKey, String description, Long categoryId) {
        return userExperienceService.revertExperienceGrant(
                userId, idempotencyKey, description, categoryId);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceDto cancelExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName,
            String grantIdempotencyKey) {
        return toExperienceResponseDto(
                userExperienceService.cancelExperience(
                        userId,
                        expAmount,
                        sourceType,
                        sourceId,
                        description,
                        categoryId,
                        categoryName,
                        grantIdempotencyKey));
    }

    @Override
    public int sumExperienceBySource(
            String userId,
            ExpSourceType sourceType,
            Long sourceId,
            java.time.LocalDateTime fromUtc,
            java.time.LocalDateTime toUtcExclusive) {
        return userExperienceService.sumExperienceBySource(
                userId, sourceType, sourceId, fromUtc, toUtcExclusive);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserExperienceDto subtractExperience(
            String userId,
            int expAmount,
            ExpSourceType sourceType,
            Long sourceId,
            String description,
            Long categoryId,
            String categoryName) {
        UserExperienceResponse resp =
                userExperienceService.subtractExperience(
                        userId,
                        expAmount,
                        sourceType,
                        sourceId,
                        description,
                        categoryId,
                        categoryName);
        return toExperienceResponseDto(resp);
    }

    // ========== 다이아 WRITE (Saga step용) ==========

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public boolean awardMissionBookDiamond(String userId, Long templateId, String missionTitle) {
        return diamondService.awardMissionBookDiamond(userId, templateId, missionTitle);
    }

    // ========== 통계 WRITE (Saga step용) ==========

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void recordMissionCompletion(String userId, boolean isGuildMission) {
        userStatsService.recordMissionCompletion(userId, isGuildMission);
    }

    // LUT-923: 아래 세 메서드는 user_stats 를 바꾼다 — 쓰기 트랜잭션을 여기서 선언해야 한다. 빠지면 이 클래스의 읽기 전용
    // 트랜잭션이 먼저 열리고 안쪽 서비스의 쓰기 선언은 거기에 합류만 해서, 바꾼 값이 flush 되지 않고 조용히 사라진다.
    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void recordMissionPractice(String userId, java.time.LocalDateTime completedAtUtc) {
        userStatsService.recordMissionPractice(userId, completedAtUtc);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void undoMissionPractice(String userId, java.time.LocalDateTime completedAtUtc) {
        userStatsService.undoMissionPractice(userId, completedAtUtc);
    }

    /** 조회지만 쓴다 — 마지막 실천일이 없는 유저는 완료 이력으로 다시 세어 저장한다 */
    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public PracticeStreakDto getPracticeStreak(String userId) {
        return userStatsService.getPracticeStreak(userId);
    }

    @Override
    public List<LocalDate> findPracticeShieldDates(String userId, LocalDate from, LocalDate to) {
        return userStatsService.findPracticeShieldDates(userId, from, to);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void undoMissionCompletion(String userId, boolean isGuildMission) {
        userStatsService.undoMissionCompletion(userId, isGuildMission);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void recordMissionFullCompletion(String userId, int durationDays) {
        userStatsService.recordMissionFullCompletion(userId, durationDays);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void undoMissionFullCompletion(String userId) {
        userStatsService.undoMissionFullCompletion(userId);
    }

    // ========== 업적 체크 (Saga step용) ==========

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void checkAchievementsByDataSource(String userId, String dataSource) {
        achievementService.checkAchievementsByDataSource(userId, dataSource);
    }

    // ========== 좋아요 주기 (LUT-890) ==========

    // 클래스 기본이 readOnly 트랜잭션이라 쓰는 메서드는 쓰기 트랜잭션을 따로 건다 (readOnly 에 참여하면 INSERT·UPDATE 가 거절된다)

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public GivenLikeProgressDto recordLikeGiven(
            String userId, LikeTargetType targetType, Long targetId) {
        return likeGivenService.record(userId, targetType, targetId);
    }

    @Override
    public GivenLikeProgressDto getGivenLikeProgress(String userId) {
        return likeGivenService.getProgress(userId);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public int backfillGivenLikes(LikeTargetType targetType, List<GivenLikeBackfillItem> likes) {
        return likeGivenService.backfill(targetType, likes);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager")
    public int syncGivenLikeTotals(Collection<String> userIds) {
        return likeGivenService.syncTotals(userIds);
    }

    // ========== 시즌 조회 ==========

    @Override
    public Optional<SeasonMvpDataDto> getSeasonMvpData(String locale) {
        return seasonRankingService.getSeasonMvpData(locale).map(this::toSeasonMvpDataDto);
    }

    @Override
    public Optional<SeasonDto> getSeasonById(Long seasonId) {
        return seasonRankingService.getSeasonById(seasonId).map(this::toSeasonDto);
    }

    @Override
    public Optional<SeasonDto> getCurrentSeason() {
        return seasonRankingService
                .getCurrentSeason()
                .map(
                        r ->
                                new SeasonDto(
                                        r.id(),
                                        r.title(),
                                        r.description(),
                                        r.startAt(),
                                        r.endAt(),
                                        r.rewardTitleId(),
                                        r.rewardTitleName(),
                                        r.status() != null ? r.status().name() : null,
                                        r.statusName()));
    }

    @Override
    public List<SeasonRankRewardDto> getSeasonRankRewards(Long seasonId) {
        var rewards = seasonRankRewardRepository.findBySeasonIdOrderBySortOrder(seasonId);

        // LUT-374: 보상 아이템 정보 배치 로드 (N+1 방지). 아이템 미지정 보상은 item=null.
        List<Long> itemIds =
                rewards.stream()
                        .map(r -> r.getItemId())
                        .filter(java.util.Objects::nonNull)
                        .distinct()
                        .toList();
        Map<Long, ShopItem> itemById =
                itemIds.isEmpty()
                        ? Map.of()
                        : shopItemRepository.findAllById(itemIds).stream()
                                .collect(Collectors.toMap(ShopItem::getId, item -> item));

        // LUT-420: 칭호명 로케일 변형용 칭호 배치 로드 — 삭제된 칭호는 스냅샷(titleName, ko)만 내려간다.
        List<Long> titleIds =
                rewards.stream()
                        .map(r -> r.getTitleId())
                        .filter(java.util.Objects::nonNull)
                        .distinct()
                        .toList();
        Map<Long, Title> titleById = titleService.getTitleEntitiesByIds(titleIds);

        // LUT-414: 카테고리형 보상의 로케일 변형(카테고리명/랭킹타입)용 카테고리 배치 로드.
        // 조회 실패는 한글 스냅샷 폴백 — display 필드가 시즌 화면 렌더를 막지 않게 한다.
        Map<Long, MissionCategoryResponse> categoryById = new java.util.HashMap<>();
        rewards.stream()
                .map(r -> r.getCategoryId())
                .filter(java.util.Objects::nonNull)
                .distinct()
                .forEach(
                        categoryId -> {
                            try {
                                categoryById.put(
                                        categoryId, missionCategoryService.getCategory(categoryId));
                            } catch (Exception e) {
                                log.warn("시즌 보상 카테고리 조회 실패 (한글 스냅샷 폴백): categoryId={}", categoryId);
                            }
                        });

        return rewards.stream()
                .map(
                        r -> {
                            MissionCategoryResponse category =
                                    r.getCategoryId() == null
                                            ? null
                                            : categoryById.get(r.getCategoryId());
                            String categoryNameEn = category != null ? category.getNameEn() : null;
                            String categoryNameAr = category != null ? category.getNameAr() : null;
                            String categoryNameJa = category != null ? category.getNameJa() : null;
                            String categoryNameZh = category != null ? category.getNameZh() : null;
                            return new SeasonRankRewardDto(
                                    r.getId(),
                                    r.getSeason().getId(),
                                    r.getRankStart(),
                                    r.getRankEnd(),
                                    r.getRankRangeDisplay(),
                                    r.getRankRangeDisplayEn(),
                                    r.getRankRangeDisplayAr(),
                                    r.getRankRangeDisplayJa(),
                                    r.getRankRangeDisplayZh(),
                                    r.getCategoryId(),
                                    r.getCategoryName(),
                                    categoryNameEn,
                                    categoryNameAr,
                                    categoryNameJa,
                                    categoryNameZh,
                                    r.getRankingTypeDisplay(),
                                    rankingTypeDisplayLocalized(r, categoryNameEn, "Overall"),
                                    rankingTypeDisplayLocalized(r, categoryNameAr, "الإجمالي"),
                                    rankingTypeDisplayLocalized(r, categoryNameJa, "総合"),
                                    rankingTypeDisplayLocalized(r, categoryNameZh, "综合"),
                                    r.getTitleId(),
                                    r.getTitleName(),
                                    // LUT-420: 칭호명 로케일 변형 (칭호 미존재 시 null → FE 가 titleName(ko) 폴백)
                                    r.getTitleId() != null && titleById.containsKey(r.getTitleId())
                                            ? titleById.get(r.getTitleId()).getNameEn()
                                            : null,
                                    r.getTitleId() != null && titleById.containsKey(r.getTitleId())
                                            ? titleById.get(r.getTitleId()).getNameAr()
                                            : null,
                                    r.getTitleId() != null && titleById.containsKey(r.getTitleId())
                                            ? titleById.get(r.getTitleId()).getNameJa()
                                            : null,
                                    r.getTitleId() != null && titleById.containsKey(r.getTitleId())
                                            ? titleById.get(r.getTitleId()).getNameZh()
                                            : null,
                                    r.getTitleRarity(),
                                    r.getSortOrder(),
                                    r.getIsActive(),
                                    // Map.of() 불변 맵은 get(null) 에서 NPE — itemId 미지정 보상은 선분기
                                    toSeasonRewardItemDto(
                                            r.getItemId() == null
                                                    ? null
                                                    : itemById.get(r.getItemId())));
                        })
                .toList();
    }

    /** LUT-414: 랭킹 타입 로케일 표기 — 전체 랭킹은 로케일별 "전체" 라벨, 카테고리 랭킹은 해당 로케일 카테고리명(미등록 언어는 한글 스냅샷 폴백). */
    private String rankingTypeDisplayLocalized(
            SeasonRankReward reward, String localizedCategoryName, String overallLabel) {
        if (reward.getCategoryId() == null) {
            return overallLabel;
        }
        return localizedCategoryName != null && !localizedCategoryName.isBlank()
                ? localizedCategoryName
                : reward.getCategoryName();
    }

    private io.pinkspider.global.facade.dto.SeasonRewardItemDto toSeasonRewardItemDto(
            ShopItem item) {
        if (item == null) {
            return null;
        }
        return new io.pinkspider.global.facade.dto.SeasonRewardItemDto(
                item.getId(),
                item.getName(),
                item.getNameEn(),
                item.getNameAr(),
                item.getNameJa(),
                item.getNameZh(),
                item.getDescription(),
                item.getDescriptionEn(),
                item.getDescriptionAr(),
                item.getDescriptionJa(),
                item.getDescriptionZh(),
                item.getRarity() != null ? item.getRarity().name() : null,
                item.getImageUrl());
    }

    @Override
    public List<SeasonMvpPlayerDto> getSeasonPlayerRankings(
            Long seasonId, String categoryName, int limit, String locale) {
        Season season = seasonRankingService.getSeasonById(seasonId).orElse(null);
        if (season == null) {
            return List.of();
        }
        return seasonRankingService
                .getSeasonPlayerRankings(season, categoryName, limit, locale)
                .stream()
                .map(
                        p ->
                                new SeasonMvpPlayerDto(
                                        p.userId(),
                                        p.nickname(),
                                        p.profileImageUrl(),
                                        p.level(),
                                        p.title(),
                                        p.titleRarity(),
                                        p.leftTitle(),
                                        p.leftTitleRarity(),
                                        p.rightTitle(),
                                        p.rightTitleRarity(),
                                        p.seasonExp(),
                                        p.rank(),
                                        p.equippedItemRarities() != null
                                                ? p.equippedItemRarities()
                                                : List.of(),
                                        p.countryCode()))
                .toList();
    }

    @Override
    public List<SeasonMvpGuildDto> getSeasonGuildRankings(Long seasonId, int limit) {
        Season season = seasonRankingService.getSeasonById(seasonId).orElse(null);
        if (season == null) {
            return List.of();
        }
        return seasonRankingService.getSeasonGuildRankings(season, limit).stream()
                .map(
                        g ->
                                new SeasonMvpGuildDto(
                                        g.guildId(),
                                        g.name(),
                                        g.imageUrl(),
                                        g.level(),
                                        g.memberCount(),
                                        g.seasonExp(),
                                        g.rank()))
                .toList();
    }

    @Override
    public SeasonMyRankingDto getMySeasonRanking(Long seasonId, String userId) {
        Season season = seasonRankingService.getSeasonById(seasonId).orElse(null);
        if (season == null) {
            return SeasonMyRankingDto.empty();
        }
        SeasonMyRankingResponse r = seasonRankingService.getMySeasonRanking(season, userId);
        return new SeasonMyRankingDto(
                r.playerRank(),
                r.playerSeasonExp(),
                r.guildRank(),
                r.guildSeasonExp(),
                r.guildId(),
                r.guildName());
    }

    @Override
    public void evictAllSeasonCaches() {
        seasonRankingService.evictAllSeasonCaches();
    }

    // ========== 링크 대상 확인 (LUT-733) ==========

    @Override
    public java.util.Set<Long> findOnSaleShopItemIds(java.util.Collection<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return java.util.Set.of();
        }
        return new java.util.HashSet<>(shopItemRepository.findOnSaleIdsByIdIn(itemIds));
    }

    @Override
    public java.util.Set<Long> findExistingEventIds(java.util.Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return java.util.Set.of();
        }
        return new java.util.HashSet<>(eventRepository.findIdsByIdIn(eventIds));
    }

    // ========== 변환 유틸리티 ==========

    private UserExperienceDto toExperienceDto(UserExperience ue) {
        return new UserExperienceDto(
                ue.getId(),
                ue.getUserId(),
                ue.getCurrentLevel(),
                ue.getCurrentExp(),
                ue.getTotalExp(),
                null,
                null,
                null,
                0,
                ue.getExpDebt() == null ? 0 : ue.getExpDebt());
    }

    private UserExperienceDto toExperienceResponseDto(UserExperienceResponse resp) {
        return new UserExperienceDto(
                resp.getId(),
                resp.getUserId(),
                resp.getCurrentLevel(),
                resp.getCurrentExp(),
                resp.getTotalExp(),
                resp.getNextLevelRequiredExp(),
                resp.getExpToNextLevel(),
                resp.getProgressToNextLevel(),
                resp.getExpDeducted() == null ? 0 : resp.getExpDeducted(),
                resp.getExpDebt() == null ? 0 : resp.getExpDebt());
    }

    private UserTitleDto toTitleDto(UserTitle ut) {
        Title t = ut.getTitle();
        return new UserTitleDto(
                ut.getId(),
                ut.getUserId(),
                t.getId(),
                t.getName(),
                t.getNameEn(),
                t.getNameAr(),
                t.getNameJa(),
                t.getNameZh(),
                t.getDescription(),
                t.getDescriptionEn(),
                t.getDescriptionAr(),
                t.getDescriptionJa(),
                t.getDescriptionZh(),
                t.getRarity(),
                t.getPositionType(),
                t.getColorCode(),
                t.getIconUrl(),
                ut.getIsEquipped(),
                ut.getEquippedPosition(),
                ut.getAcquiredAt());
    }

    private UserStatsDto toStatsDto(UserStats us) {
        return new UserStatsDto(
                us.getId(),
                us.getUserId(),
                us.getTotalMissionCompletions(),
                us.getTotalMissionFullCompletions(),
                us.getTotalGuildMissionCompletions(),
                us.getCurrentStreak(),
                us.getMaxStreak(),
                us.getLastActivityDate(),
                us.getTotalAchievementsCompleted(),
                us.getTotalTitlesAcquired(),
                us.getRankingPoints(),
                us.getMaxCompletedMissionDuration(),
                us.getTotalLikesReceived(),
                us.getFriendCount());
    }

    private UserAchievementDto toAchievementDto(UserAchievementResponse resp) {
        return new UserAchievementDto(
                resp.getId(),
                resp.getAchievementId(),
                resp.getName(),
                resp.getDescription(),
                resp.getCategoryCode(),
                resp.getMissionCategoryId(),
                resp.getMissionCategoryName(),
                resp.getIconUrl(),
                resp.getCurrentCount(),
                resp.getRequiredCount(),
                resp.getProgressPercent(),
                resp.getIsCompleted(),
                resp.getCompletedAt(),
                resp.getIsRewardClaimed(),
                resp.getRewardExp(),
                resp.getRewardTitleId());
    }

    private SeasonDto toSeasonDto(Season season) {
        String status = season.getStatus() != null ? season.getStatus().name() : null;
        String statusName = season.getStatus() != null ? season.getStatus().getDescription() : null;
        return new SeasonDto(
                season.getId(),
                season.getTitle(),
                season.getDescription(),
                season.getStartAt(),
                season.getEndAt(),
                season.getRewardTitleId(),
                season.getRewardTitleName(),
                status,
                statusName);
    }

    private SeasonMvpDataDto toSeasonMvpDataDto(SeasonMvpData data) {
        SeasonDto season =
                new SeasonDto(
                        data.currentSeason().id(),
                        data.currentSeason().title(),
                        data.currentSeason().description(),
                        data.currentSeason().startAt(),
                        data.currentSeason().endAt(),
                        data.currentSeason().rewardTitleId(),
                        data.currentSeason().rewardTitleName(),
                        data.currentSeason().status() != null
                                ? data.currentSeason().status().name()
                                : null,
                        data.currentSeason().statusName());

        List<SeasonMvpPlayerDto> players =
                data.seasonMvpPlayers().stream()
                        .map(
                                p ->
                                        new SeasonMvpPlayerDto(
                                                p.userId(),
                                                p.nickname(),
                                                p.profileImageUrl(),
                                                p.level(),
                                                p.title(),
                                                p.titleRarity(),
                                                p.leftTitle(),
                                                p.leftTitleRarity(),
                                                p.rightTitle(),
                                                p.rightTitleRarity(),
                                                p.seasonExp(),
                                                p.rank(),
                                                p.equippedItemRarities() != null
                                                        ? p.equippedItemRarities()
                                                        : List.of(),
                                                p.countryCode()))
                        .toList();

        List<SeasonMvpGuildDto> guilds =
                data.seasonMvpGuilds().stream()
                        .map(
                                g ->
                                        new SeasonMvpGuildDto(
                                                g.guildId(),
                                                g.name(),
                                                g.imageUrl(),
                                                g.level(),
                                                g.memberCount(),
                                                g.seasonExp(),
                                                g.rank()))
                        .toList();

        return new SeasonMvpDataDto(season, players, guilds);
    }
}
