package io.pinkspider.leveluptogethermvp.missionservice.application;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.DailyRewardDto;
import io.pinkspider.global.facade.dto.GuildMembershipInfo;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.feedservice.application.FeedQueryService;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import io.pinkspider.leveluptogethermvp.missionservice.application.strategy.MissionExecutionStrategyResolver;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionExecutionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MonthlyCalendarResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MonthlyCalendarResponse.DailyMission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MonthlyCalendarResponse.DailyReward;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.WeeklyCalendarResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.WeeklyCalendarResponse.CalendarMission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstanceImage;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecutionImage;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.DailyMissionInstanceImageRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.DailyMissionInstanceRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionExecutionImageRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionExecutionRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionParticipantRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "missionTransactionManager", readOnly = true)
public class MissionExecutionQueryService {

    private final MissionExecutionRepository executionRepository;
    private final MissionParticipantRepository participantRepository;
    private final DailyMissionInstanceRepository dailyMissionInstanceRepository;
    private final MissionExecutionImageRepository executionImageRepository;
    private final DailyMissionInstanceImageRepository instanceImageRepository;
    private final MissionExecutionStrategyResolver strategyResolver;
    private final FeedQueryService feedQueryService;
    private final GamificationQueryFacade gamificationQueryFacade;
    private final MissionRepository missionRepository;
    private final MissionCategoryService missionCategoryService;
    // LUT-320: 타 유저 주간 캘린더의 공개범위 마스킹 판정용 (친구/길드 관계)
    private final UserQueryFacade userQueryFacade;
    private final GuildQueryFacade guildQueryFacade;
    // LUT-914: 캘린더 블록의 미션 이름 번역 (다른 사람이 만든 미션)
    private final MissionTranslator missionTranslator;

    public List<MissionExecutionResponse> getExecutionsByParticipant(Long participantId) {
        return toResponsesWithImages(executionRepository.findByParticipantId(participantId));
    }

    public List<MissionExecutionResponse> getExecutionsByMissionAndUser(
            Long missionId, String userId) {
        MissionParticipant participant =
                participantRepository
                        .findByMissionIdAndUserId(missionId, userId)
                        .orElseThrow(() -> new IllegalArgumentException("미션 참여 정보를 찾을 수 없습니다."));

        return toResponsesWithImages(executionRepository.findByParticipantId(participant.getId()));
    }

    public List<MissionExecutionResponse> getExecutionsForMission(Long missionId, String userId) {
        return getExecutionsForMission(missionId, userId, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 미션 수행 기록 목록 조회 */
    public List<MissionExecutionResponse> getExecutionsForMission(
            Long missionId, String userId, String locale) {
        List<MissionExecutionResponse> responses = getExecutionsByMissionAndUser(missionId, userId);
        localizeMissionFields(responses, locale);
        return responses;
    }

    public MissionExecutionResponse getExecutionByDate(
            Long missionId, String userId, LocalDate date) {
        return getExecutionByDate(missionId, userId, date, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 특정 날짜 수행 기록 조회 (미션 상세 기록 화면) */
    public MissionExecutionResponse getExecutionByDate(
            Long missionId, String userId, LocalDate date, String locale) {
        MissionExecutionResponse response =
                strategyResolver
                        .resolve(missionId, userId)
                        .getExecutionByDate(missionId, userId, date);
        if (response != null) {
            localizeMissionFields(List.of(response), locale);
        }
        return response;
    }

    public List<MissionExecutionResponse> getExecutionsByDateRange(
            Long missionId, String userId, LocalDate startDate, LocalDate endDate) {
        return getExecutionsByDateRange(missionId, userId, startDate, endDate, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 기간별 수행 기록 조회 */
    public List<MissionExecutionResponse> getExecutionsByDateRange(
            Long missionId, String userId, LocalDate startDate, LocalDate endDate, String locale) {
        MissionParticipant participant =
                participantRepository
                        .findByMissionIdAndUserId(missionId, userId)
                        .orElseThrow(() -> new IllegalArgumentException("미션 참여 정보를 찾을 수 없습니다."));

        List<MissionExecutionResponse> responses =
                toResponsesWithImages(
                        executionRepository.findByParticipantIdAndExecutionDateBetween(
                                participant.getId(), startDate, endDate));
        localizeMissionFields(responses, locale);
        return responses;
    }

    public double getCompletionRate(Long missionId, String userId) {
        MissionParticipant participant =
                participantRepository
                        .findByMissionIdAndUserId(missionId, userId)
                        .orElseThrow(() -> new IllegalArgumentException("미션 참여 정보를 찾을 수 없습니다."));

        long totalExecutions = executionRepository.findByParticipantId(participant.getId()).size();
        if (totalExecutions == 0) {
            return 0.0;
        }

        long completedExecutions =
                executionRepository.countByParticipantIdAndStatus(
                        participant.getId(), ExecutionStatus.COMPLETED);

        return (double) completedExecutions / totalExecutions * 100;
    }

    /** 사용자의 현재 진행 중인 미션 조회 */
    public MissionExecutionResponse getInProgressExecution(String userId) {
        return getInProgressExecution(userId, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 진행 중 미션 조회 */
    public MissionExecutionResponse getInProgressExecution(String userId, String locale) {
        MissionExecutionResponse response =
                executionRepository
                        .findInProgressByUserId(userId)
                        .map(this::toResponseWithImages)
                        .orElse(null);
        if (response != null) {
            localizeMissionFields(List.of(response), locale);
        }
        return response;
    }

    /** 오늘 실행해야 할 미션 목록 조회 일반 미션(MissionExecution)과 고정 미션(DailyMissionInstance) 모두 포함 */
    @Transactional(transactionManager = "missionTransactionManager")
    public List<MissionExecutionResponse> getTodayExecutions(String userId) {
        return getTodayExecutions(userId, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 오늘 실행 목록 조회 */
    @Transactional(transactionManager = "missionTransactionManager")
    public List<MissionExecutionResponse> getTodayExecutions(String userId, String locale) {
        ZoneId kst = ZoneId.of("Asia/Seoul");
        LocalDate today = LocalDate.now(kst);
        LocalDate yesterday = today.minusDays(1);
        // QA-151: KST 오늘 자정의 UTC LocalDateTime — completedAt(UTC) 와 비교용
        LocalDateTime todayStartUtc =
                today.atStartOfDay(kst).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime tomorrowStartUtc =
                today.plusDays(1)
                        .atStartOfDay(kst)
                        .withZoneSameInstant(ZoneOffset.UTC)
                        .toLocalDateTime();

        // 고정 미션의 오늘 execution 자동 생성 (일반 MissionExecution용)
        ensurePinnedMissionExecutionsForToday(userId, today);

        List<MissionExecutionResponse> responses = new ArrayList<>();

        // 일반 미션 Execution 조회 (오늘 + 전날 IN_PROGRESS + 전날 시작-오늘 종료된 COMPLETED)
        List<MissionExecution> executions =
                executionRepository.findByUserIdAndTodayOrYesterdayInProgress(
                        userId, today, yesterday, todayStartUtc, tomorrowStartUtc);
        List<MissionExecutionResponse> regularExecutions = toResponsesWithImages(executions);
        responses.addAll(regularExecutions);

        // 고정 미션 DailyMissionInstance 조회 (동일 기준)
        List<DailyMissionInstance> dailyInstances =
                dailyMissionInstanceRepository.findByUserIdAndTodayOrYesterdayInProgress(
                        userId, today, yesterday, todayStartUtc, tomorrowStartUtc);
        List<MissionExecutionResponse> instanceResponses =
                toResponsesFromInstancesWithImages(dailyInstances);
        responses.addAll(instanceResponses);

        // QA-152: is_shared_to_feed=true 인데 feed_db 에 매칭 피드가 없는 행은 false 로 보정.
        reconcileSharedToFeedFlag(responses, userId);

        // LUT-915: 남이 만든 미션(길드 미션 등)의 이름 번역 — 제목을 현지화하기 전의 원문 제목으로 짝짓는다
        List<Mission> missions = new ArrayList<>();
        executions.forEach(e -> missions.add(e.getParticipant().getMission()));
        dailyInstances.forEach(i -> missions.add(i.getParticipant().getMission()));
        translateOthersMissionTitles(responses, missions, userId, locale);

        localizeMissionFields(responses, locale);

        log.info(
                "getTodayExecutions: userId={}, regularCount={}, instanceCount={}",
                userId,
                regularExecutions.size(),
                instanceResponses.size());

        return responses;
    }

    /**
     * 오늘 완료된 고정 미션 인스턴스 조회 (오늘 수행 기록용)
     *
     * <p>고정 미션은 하루에 여러 번 수행 가능하므로, 완료된 인스턴스를 별도로 반환합니다. 프론트엔드에서 '오늘 수행 기록' 섹션에 표시하는 데 사용됩니다.
     *
     * @param userId 사용자 ID
     * @return 완료된 고정 미션 인스턴스 목록
     */
    public List<MissionExecutionResponse> getCompletedPinnedInstancesForToday(String userId) {
        return getCompletedPinnedInstancesForToday(userId, null);
    }

    /** LUT-255: locale에 맞는 카테고리명으로 오늘 완료된 고정 미션 인스턴스 조회 */
    public List<MissionExecutionResponse> getCompletedPinnedInstancesForToday(
            String userId, String locale) {
        ZoneId kst = ZoneId.of("Asia/Seoul");
        LocalDate today = LocalDate.now(kst);
        // QA-151: completedAt(UTC) 의 KST 날짜가 오늘인 인스턴스를 조회.
        LocalDateTime todayStartUtc =
                today.atStartOfDay(kst).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime tomorrowStartUtc =
                today.plusDays(1)
                        .atStartOfDay(kst)
                        .withZoneSameInstant(ZoneOffset.UTC)
                        .toLocalDateTime();

        List<DailyMissionInstance> completedInstances =
                dailyMissionInstanceRepository.findCompletedByUserIdAndCompletedDate(
                        userId, todayStartUtc, tomorrowStartUtc);

        List<MissionExecutionResponse> responses =
                toResponsesFromInstancesWithImages(completedInstances);

        // QA-152: 동일 안전망 — feed 가 없는 행은 is_shared_to_feed=false 로 보정.
        reconcileSharedToFeedFlag(responses, userId);

        // LUT-915: 남이 만든 미션(길드 미션 등)의 이름 번역
        translateOthersMissionTitles(
                responses,
                completedInstances.stream().map(i -> i.getParticipant().getMission()).toList(),
                userId,
                locale);

        localizeMissionFields(responses, locale);

        log.info(
                "getCompletedPinnedInstancesForToday: userId={}, count={}",
                userId,
                responses.size());

        return responses;
    }

    /**
     * QA-152 안전망: 응답 빌드 결과 중 is_shared_to_feed=true 로 표시된 행을 모아 feed_db 에 실제 ActivityFeed 가 있는지 한
     * 번에 확인하고, 없는 행은 false 로 보정한다.
     *
     * <p>cross-DB 트랜잭션 분리로 인해 mission_execution 측은 공유 상태인데 ActivityFeed 가 누락된 케이스(QA-152 prod 사례)가
     * 발생할 수 있어 응답 일관성을 보장한다. LUT-381: execution/instance ID 충돌 시 타인 피드를 근거로 오판하지 않도록 userId 로 좁힌다.
     */
    private void reconcileSharedToFeedFlag(
            List<MissionExecutionResponse> responses, String userId) {
        if (responses == null || responses.isEmpty()) {
            return;
        }
        java.util.List<Long> sharedIds =
                responses.stream()
                        .filter(
                                r ->
                                        Boolean.TRUE.equals(r.getIsSharedToFeed())
                                                && r.getId() != null)
                        .map(MissionExecutionResponse::getId)
                        .toList();
        if (sharedIds.isEmpty()) {
            return;
        }
        Set<Long> withFeed = feedQueryService.findExecutionIdsWithFeed(sharedIds, userId);
        for (MissionExecutionResponse r : responses) {
            if (Boolean.TRUE.equals(r.getIsSharedToFeed())
                    && r.getId() != null
                    && !withFeed.contains(r.getId())) {
                r.setIsSharedToFeed(false);
                log.warn(
                        "QA-152: is_shared_to_feed=true 인데 ActivityFeed 미존재 → false 로 보정:"
                                + " executionId={}",
                        r.getId());
            }
        }
    }

    /** MissionExecution 단건을 응답으로 변환 (이미지 포함, QA-139) */
    private MissionExecutionResponse toResponseWithImages(MissionExecution execution) {
        MissionExecutionResponse response = MissionExecutionResponse.from(execution);
        List<String> urls = new ArrayList<>();
        for (MissionExecutionImage img :
                executionImageRepository.findByExecutionIdOrderBySortOrderAsc(execution.getId())) {
            urls.add(img.getImageUrl());
        }
        response.setImageUrls(urls);
        return response;
    }

    /** MissionExecution 목록을 응답으로 변환 (다중 이미지 일괄 enrich, N+1 방지, QA-139) */
    private List<MissionExecutionResponse> toResponsesWithImages(
            List<MissionExecution> executions) {
        if (executions.isEmpty()) {
            return List.of();
        }
        List<Long> ids = executions.stream().map(MissionExecution::getId).toList();
        Map<Long, List<String>> imagesByExecutionId = new HashMap<>();
        for (MissionExecutionImage img :
                executionImageRepository.findByExecutionIdInOrderBySortOrder(ids)) {
            imagesByExecutionId
                    .computeIfAbsent(img.getExecution().getId(), k -> new ArrayList<>())
                    .add(img.getImageUrl());
        }
        return executions.stream()
                .map(
                        execution -> {
                            MissionExecutionResponse response =
                                    MissionExecutionResponse.from(execution);
                            response.setImageUrls(
                                    imagesByExecutionId.getOrDefault(execution.getId(), List.of()));
                            return response;
                        })
                .toList();
    }

    /** DailyMissionInstance 목록을 응답으로 변환 (다중 이미지 일괄 enrich, QA-139) */
    private List<MissionExecutionResponse> toResponsesFromInstancesWithImages(
            List<DailyMissionInstance> instances) {
        if (instances.isEmpty()) {
            return List.of();
        }
        List<Long> ids = instances.stream().map(DailyMissionInstance::getId).toList();
        Map<Long, List<String>> imagesByInstanceId = new HashMap<>();
        for (DailyMissionInstanceImage img :
                instanceImageRepository.findByInstanceIdInOrderBySortOrder(ids)) {
            imagesByInstanceId
                    .computeIfAbsent(img.getInstance().getId(), k -> new ArrayList<>())
                    .add(img.getImageUrl());
        }
        return instances.stream()
                .map(
                        instance -> {
                            MissionExecutionResponse response =
                                    MissionExecutionResponse.fromDailyMissionInstance(instance);
                            response.setImageUrls(
                                    imagesByInstanceId.getOrDefault(instance.getId(), List.of()));
                            return response;
                        })
                .toList();
    }

    /**
     * 월별 캘린더 데이터 조회 해당 월의 완료된 미션 실행 내역과 총 획득 경험치 반환 일반 미션(MissionExecution)과 고정
     * 미션(DailyMissionInstance) 모두 포함
     */
    public MonthlyCalendarResponse getMonthlyCalendarData(
            String userId, int year, int month, String timezone) {
        return getMonthlyCalendarData(userId, year, month, timezone, null);
    }

    /** LUT-370: locale에 맞는 미션명/카테고리명으로 월별 캘린더 조회 */
    public MonthlyCalendarResponse getMonthlyCalendarData(
            String userId, int year, int month, String timezone, String locale) {
        YearMonth yearMonth = YearMonth.of(year, month);
        LocalDate startDate = yearMonth.atDay(1);
        LocalDate endDate = yearMonth.atEndOfMonth();

        // LUT-240: 미션 기록의 날짜 기준을 daily_exp(경험치 이력, 완료 시각 KST)와 일치시킨다.
        // executionDate/instanceDate 로 그룹하면 자정 넘겨 완료된 미션의 exp 와 목록이
        // 다른 날짜에 놓여 "기타 보상"이 부풀려진다. 완료 시각을 사용자 타임존 날짜로 버킷팅.
        ZoneId userZone;
        try {
            userZone = ZoneId.of(timezone != null ? timezone : "Asia/Seoul");
        } catch (Exception e) {
            userZone = ZoneId.of("Asia/Seoul");
        }
        LocalDateTime startUtc =
                yearMonth
                        .atDay(1)
                        .atStartOfDay(userZone)
                        .withZoneSameInstant(ZoneOffset.UTC)
                        .toLocalDateTime();
        LocalDateTime endUtc =
                yearMonth
                        .plusMonths(1)
                        .atDay(1)
                        .atStartOfDay(userZone)
                        .withZoneSameInstant(ZoneOffset.UTC)
                        .toLocalDateTime();

        // 1. 일반 미션 - 완료된 미션 실행 내역 조회 (완료 시각 기준)
        List<MissionExecution> completedExecutions =
                executionRepository.findCompletedByUserIdAndCompletedAtBetween(
                        userId, startUtc, endUtc);

        // 2. 고정 미션 - 완료된 인스턴스 조회 (완료 시각 기준)
        List<DailyMissionInstance> completedInstances =
                dailyMissionInstanceRepository.findCompletedByUserIdAndCompletedAtBetween(
                        userId, startUtc, endUtc);

        // 3. 일별/월별 총 획득 경험치 — QA-217: 경험치 이력 기반으로 출석·업적 보상 등
        //    미션 외 경험치까지 포함해 오늘의 MVP 표기와 일치시킨다.
        //    경험치 이력 조회 실패 시 기존 방식(미션 경험치 합)으로 fallback.
        Map<String, Integer> dailyExp = fetchDailyExpSummary(userId, yearMonth, timezone);
        // LUT-568: 날짜별 보상 행(출석·체크 마일스톤) — 실패 시 빈 맵
        Map<String, List<DailyReward>> dailyRewards =
                fetchDailyRewards(userId, yearMonth, timezone);
        int totalExp;
        if (dailyExp != null) {
            totalExp = dailyExp.values().stream().mapToInt(Integer::intValue).sum();
        } else {
            int regularMissionExp =
                    executionRepository.sumExpEarnedByUserIdAndDateRange(
                            userId, startDate, endDate);
            int pinnedMissionExp =
                    dailyMissionInstanceRepository.sumExpEarnedByUserIdAndDateRange(
                            userId, startDate, endDate);
            totalExp = regularMissionExp + pinnedMissionExp;
        }

        // 4. 날짜별 미션 그룹화
        Map<String, List<DailyMission>> dailyMissions = new HashMap<>();
        // LUT-914: 내 캘린더에 섞이는 남의 미션(길드 마스터가 만든 길드 미션 등)의 이름 번역 대상
        List<TitleTranslationTarget> translationTargets = new ArrayList<>();

        // 4-1. 일반 미션 추가 (완료 시각의 사용자 타임존 날짜로 그룹 — daily_exp 와 동일 기준)
        for (MissionExecution execution : completedExecutions) {
            String dateKey =
                    toUserZoneDateKey(
                            execution.getCompletedAt(), userZone, execution.getExecutionDate());

            Integer durationMinutes = null;
            if (execution.getStartedAt() != null && execution.getCompletedAt() != null) {
                durationMinutes =
                        (int)
                                java.time.Duration.between(
                                                execution.getStartedAt(),
                                                execution.getCompletedAt())
                                        .toMinutes();
            }

            Mission regularMission = execution.getParticipant().getMission();
            DailyMission dailyMission =
                    DailyMission.builder()
                            .missionId(regularMission.getId())
                            .missionTitle(
                                    localizedTitleOrFallback(
                                            regularMission, regularMission.getTitle(), locale))
                            .categoryName(regularMission.getCategoryName())
                            .expEarned(execution.getExpEarned())
                            .durationMinutes(durationMinutes)
                            .startedAt(execution.getStartedAt())
                            .completedAt(execution.getCompletedAt())
                            .missionType(missionTypeOf(regularMission))
                            .executionDate(dateKeyOf(execution.getExecutionDate()))
                            .build();

            dailyMissions.computeIfAbsent(dateKey, k -> new ArrayList<>()).add(dailyMission);
            if (!userId.equals(regularMission.getCreatorId())) {
                translationTargets.add(
                        new TitleTranslationTarget(
                                regularMission,
                                regularMission.getTitle(),
                                dailyMission::setTranslation));
            }
        }

        // 4-2. 고정 미션 추가 (완료 시각의 사용자 타임존 날짜로 그룹 — daily_exp 와 동일 기준)
        for (DailyMissionInstance instance : completedInstances) {
            String dateKey =
                    toUserZoneDateKey(
                            instance.getCompletedAt(), userZone, instance.getInstanceDate());

            Integer durationMinutes = null;
            if (instance.getStartedAt() != null && instance.getCompletedAt() != null) {
                durationMinutes =
                        (int)
                                java.time.Duration.between(
                                                instance.getStartedAt(), instance.getCompletedAt())
                                        .toMinutes();
            }

            Mission pinnedMission = instance.getParticipant().getMission();
            DailyMission dailyMission =
                    DailyMission.builder()
                            .missionId(pinnedMission.getId())
                            .missionTitle(
                                    localizedTitleOrFallback(
                                            pinnedMission, instance.getMissionTitle(), locale))
                            .categoryName(instance.getCategoryName())
                            .expEarned(instance.getExpEarned())
                            .durationMinutes(durationMinutes)
                            .startedAt(instance.getStartedAt())
                            .completedAt(instance.getCompletedAt())
                            .missionType(missionTypeOf(pinnedMission))
                            .executionDate(dateKeyOf(instance.getInstanceDate()))
                            .build();

            dailyMissions.computeIfAbsent(dateKey, k -> new ArrayList<>()).add(dailyMission);
            if (!userId.equals(pinnedMission.getCreatorId())) {
                translationTargets.add(
                        new TitleTranslationTarget(
                                pinnedMission,
                                instance.getMissionTitle(),
                                dailyMission::setTranslation));
            }
        }

        applyTitleTranslations(translationTargets, userId, locale);

        // 4-3. 날짜별 completedAt 오름차순 정렬 (가장 최근 완료가 맨 아래)
        dailyMissions
                .values()
                .forEach(
                        list ->
                                list.sort(
                                        java.util.Comparator.comparing(
                                                DailyMission::getCompletedAt,
                                                java.util.Comparator.nullsFirst(
                                                        java.util.Comparator.naturalOrder()))));

        // 5. 완료된 미션이 있는 날짜 목록
        List<String> completedDates = new ArrayList<>(dailyMissions.keySet());
        completedDates.sort(String::compareTo);

        log.info(
                "월별 캘린더 데이터 조회: userId={}, year={}, month={}, totalExp={}, completedDays={},"
                        + " regularMissions={}, pinnedMissions={}",
                userId,
                year,
                month,
                totalExp,
                completedDates.size(),
                completedExecutions.size(),
                completedInstances.size());

        return MonthlyCalendarResponse.builder()
                .year(year)
                .month(month)
                .totalExp(totalExp)
                .dailyExp(dailyExp != null ? dailyExp : Map.of())
                .dailyRewards(dailyRewards)
                .dailyMissions(dailyMissions)
                .completedDates(completedDates)
                .shieldedDates(findShieldedDates(userId, startDate, endDate))
                .build();
    }

    /** LUT-924: 그 기간에 연속 실천 방어권이 쓰인 날("yyyy-MM-dd") — 조회에 실패해도 캘린더는 그대로 응답한다(빈 목록) */
    private List<String> findShieldedDates(String userId, LocalDate from, LocalDate to) {
        try {
            return gamificationQueryFacade.findPracticeShieldDates(userId, from, to).stream()
                    .map(LocalDate::toString)
                    .toList();
        } catch (Exception e) {
            log.warn("월별 캘린더 — 방어권 사용일 조회 실패: userId={}, error={}", userId, e.getMessage());
            return List.of();
        }
    }

    /**
     * LUT-320: 타 유저 프로필 주간 캘린더 조회. 비로그인(viewerUserId=null) 접근 허용.
     *
     * <p>date 가 속한 주(사용자 타임존 기준 월요일 시작)의 완료 미션을 날짜별로 그룹핑한다. 날짜 버킷팅은 월별 캘린더(LUT-240)와 동일하게 완료 시각 기준.
     * 미션 공개범위에 따라 비노출 미션은 식별 정보(미션명/카테고리/ID)를 null 마스킹하고 is_visible=false 로 내린다 (LUT-257 프로필 진행중
     * 미션과 동일 규칙, 판정 실패 시 비노출 폴백).
     */
    public WeeklyCalendarResponse getWeeklyCalendarData(
            String targetUserId, String viewerUserId, LocalDate date, String timezone) {
        return getWeeklyCalendarData(targetUserId, viewerUserId, date, timezone, null);
    }

    /** LUT-370: locale에 맞는 미션명으로 주간 캘린더 조회 */
    public WeeklyCalendarResponse getWeeklyCalendarData(
            String targetUserId,
            String viewerUserId,
            LocalDate date,
            String timezone,
            String locale) {
        ZoneId userZone;
        try {
            userZone = ZoneId.of(timezone != null ? timezone : "Asia/Seoul");
        } catch (Exception e) {
            userZone = ZoneId.of("Asia/Seoul");
        }
        LocalDate baseDate = date != null ? date : LocalDate.now(userZone);
        LocalDate weekStart = baseDate.with(DayOfWeek.MONDAY);
        LocalDateTime startUtc =
                weekStart
                        .atStartOfDay(userZone)
                        .withZoneSameInstant(ZoneOffset.UTC)
                        .toLocalDateTime();
        LocalDateTime endUtc =
                weekStart
                        .plusWeeks(1)
                        .atStartOfDay(userZone)
                        .withZoneSameInstant(ZoneOffset.UTC)
                        .toLocalDateTime();

        List<MissionExecution> completedExecutions =
                executionRepository.findCompletedByUserIdAndCompletedAtBetween(
                        targetUserId, startUtc, endUtc);
        List<DailyMissionInstance> completedInstances =
                dailyMissionInstanceRepository.findCompletedByUserIdAndCompletedAtBetween(
                        targetUserId, startUtc, endUtc);

        // 관계 판정은 실제로 해당 공개범위 미션이 있을 때만 수행 (비로그인은 항상 스킵)
        boolean isOwner = viewerUserId != null && viewerUserId.equals(targetUserId);
        Set<MissionVisibility> visibilities = new HashSet<>();
        completedExecutions.forEach(e -> visibilities.add(visibilityOf(e.getParticipant())));
        completedInstances.forEach(i -> visibilities.add(visibilityOf(i.getParticipant())));

        boolean needFriend =
                !isOwner
                        && viewerUserId != null
                        && (visibilities.contains(MissionVisibility.FRIENDS_ONLY)
                                || visibilities.contains(MissionVisibility.FRIENDS_AND_GUILD));
        boolean needGuild =
                !isOwner
                        && viewerUserId != null
                        && (visibilities.contains(MissionVisibility.GUILD_ONLY)
                                || visibilities.contains(MissionVisibility.FRIENDS_AND_GUILD));
        boolean isFriend = needFriend && safeAreFriends(viewerUserId, targetUserId);
        boolean sharesGuild = needGuild && safeSharesGuild(viewerUserId, targetUserId);

        Map<String, List<CalendarMission>> dailyMissions = new HashMap<>();
        // LUT-914: 다른 사람의 프로필에서 보이는 미션 이름 번역 대상 (본인 프로필·비노출 미션 제외)
        List<TitleTranslationTarget> translationTargets = new ArrayList<>();
        for (MissionExecution execution : completedExecutions) {
            String dateKey =
                    toUserZoneDateKey(
                            execution.getCompletedAt(), userZone, execution.getExecutionDate());
            MissionVisibility visibility = visibilityOf(execution.getParticipant());
            boolean visible =
                    isMissionVisibleToViewer(
                            visibility, isOwner, viewerUserId, isFriend, sharesGuild);
            Mission mission = execution.getParticipant().getMission();

            CalendarMission calendarMission =
                    CalendarMission.builder()
                            .missionId(visible ? mission.getId() : null)
                            .missionTitle(
                                    visible
                                            ? localizedTitleOrFallback(
                                                    mission, mission.getTitle(), locale)
                                            : null)
                            .categoryName(visible ? mission.getCategoryName() : null)
                            .expEarned(execution.getExpEarned())
                            .durationMinutes(
                                    toDurationMinutes(
                                            execution.getStartedAt(), execution.getCompletedAt()))
                            .startedAt(execution.getStartedAt())
                            .completedAt(execution.getCompletedAt())
                            .visibility(visibility.name())
                            .isVisible(visible)
                            .missionType(visible ? missionTypeOf(mission) : null)
                            .build();
            dailyMissions.computeIfAbsent(dateKey, k -> new ArrayList<>()).add(calendarMission);
            if (visible && !isOwner) {
                translationTargets.add(
                        new TitleTranslationTarget(
                                mission, mission.getTitle(), calendarMission::setTranslation));
            }
        }
        for (DailyMissionInstance instance : completedInstances) {
            String dateKey =
                    toUserZoneDateKey(
                            instance.getCompletedAt(), userZone, instance.getInstanceDate());
            MissionVisibility visibility = visibilityOf(instance.getParticipant());
            boolean visible =
                    isMissionVisibleToViewer(
                            visibility, isOwner, viewerUserId, isFriend, sharesGuild);
            Mission mission = instance.getParticipant().getMission();

            CalendarMission calendarMission =
                    CalendarMission.builder()
                            .missionId(visible ? mission.getId() : null)
                            .missionTitle(
                                    visible
                                            ? localizedTitleOrFallback(
                                                    mission, instance.getMissionTitle(), locale)
                                            : null)
                            .categoryName(visible ? instance.getCategoryName() : null)
                            .expEarned(instance.getExpEarned())
                            .durationMinutes(
                                    toDurationMinutes(
                                            instance.getStartedAt(), instance.getCompletedAt()))
                            .startedAt(instance.getStartedAt())
                            .completedAt(instance.getCompletedAt())
                            .visibility(visibility.name())
                            .isVisible(visible)
                            .missionType(visible ? missionTypeOf(mission) : null)
                            .build();
            dailyMissions.computeIfAbsent(dateKey, k -> new ArrayList<>()).add(calendarMission);
            if (visible && !isOwner) {
                translationTargets.add(
                        new TitleTranslationTarget(
                                mission,
                                instance.getMissionTitle(),
                                calendarMission::setTranslation));
            }
        }
        applyTitleTranslations(translationTargets, viewerUserId, locale);

        dailyMissions
                .values()
                .forEach(
                        list ->
                                list.sort(
                                        java.util.Comparator.comparing(
                                                CalendarMission::getCompletedAt,
                                                java.util.Comparator.nullsFirst(
                                                        java.util.Comparator.naturalOrder()))));
        List<String> completedDates = new ArrayList<>(dailyMissions.keySet());
        completedDates.sort(String::compareTo);

        return WeeklyCalendarResponse.builder()
                .startDate(weekStart.toString())
                .endDate(weekStart.plusDays(6).toString())
                .dailyMissions(dailyMissions)
                .completedDates(completedDates)
                .build();
    }

    /**
     * LUT-914: 캘린더 한 칸의 미션 이름 번역 대상.
     *
     * @param sourceTitle 그 칸이 보여 주는 원문 제목 — 일반 미션은 지금 제목, 고정 미션은 인스턴스에 남은 제목(스냅샷)
     * @param setter 번역을 그 칸에 싣는 함수
     */
    private record TitleTranslationTarget(
            Mission mission, String sourceTitle, Consumer<TranslationInfo> setter) {}

    /**
     * LUT-914: 캘린더 칸들의 미션 이름을 한 번에 번역해 싣는다 (같은 미션은 한 번만, Google 호출은 캐시 미스만 모아 1회). 번역 규칙은 {@link
     * MissionTranslator#translateTitles} — 읽는 사람이 만든 미션·어드민이 그 언어 제목을 채운 미션은 원문.
     *
     * <p>고정 미션의 인스턴스 제목이 지금 제목과 다르면(완료 뒤 이름을 바꿈) 번역을 싣지 않는다 — 번역은 지금 제목으로 만들어져 그 칸의 글과 다른 글이다. 번역이
     * 실패해도 캘린더는 원문으로 응답한다.
     */
    private void applyTitleTranslations(
            List<TitleTranslationTarget> targets, String viewerId, String locale) {
        if (targets.isEmpty()) {
            return;
        }
        try {
            Map<Long, Mission> missions = new LinkedHashMap<>();
            for (TitleTranslationTarget target : targets) {
                missions.putIfAbsent(target.mission().getId(), target.mission());
            }
            Map<Long, TranslationInfo> translations =
                    missionTranslator.translateTitles(missions.values(), viewerId, locale);
            for (TitleTranslationTarget target : targets) {
                TranslationInfo translation = translations.get(target.mission().getId());
                if (translation != null
                        && Objects.equals(target.sourceTitle(), target.mission().getTitle())) {
                    target.setter().accept(translation);
                }
            }
        } catch (Exception e) {
            log.warn("캘린더 미션 이름 번역 실패 - 원문만 응답: {}", e.getMessage());
        }
    }

    /**
     * LUT-915: 수행 목록에서 <b>내가 만들지 않은 미션</b>(길드 마스터가 만든 길드 미션 등)의 이름 번역을 싣는다. 내 미션만 있으면 번역을 부르지 않는다.
     * 응답의 제목이 아직 원문일 때(현지화 전) 불러야 한다 — 고정 미션은 인스턴스에 남은 제목이 지금 제목과 같을 때만 싣는다({@link
     * #applyTitleTranslations}).
     *
     * @param missions 응답을 만든 수행·인스턴스의 미션 (응답과 미션 ID 로 짝짓는다)
     */
    private void translateOthersMissionTitles(
            List<MissionExecutionResponse> responses,
            List<Mission> missions,
            String userId,
            String locale) {
        Map<Long, Mission> others = new HashMap<>();
        for (Mission mission : missions) {
            if (!userId.equals(mission.getCreatorId())) {
                others.putIfAbsent(mission.getId(), mission);
            }
        }
        if (others.isEmpty()) {
            return;
        }
        List<TitleTranslationTarget> targets = new ArrayList<>();
        for (MissionExecutionResponse response : responses) {
            Mission mission = others.get(response.getMissionId());
            if (mission != null) {
                targets.add(
                        new TitleTranslationTarget(
                                mission, response.getMissionTitle(), response::setTranslation));
            }
        }
        applyTitleTranslations(targets, userId, locale);
    }

    /** LUT-434: 미션 유형 문자열 — 값이 없으면(레거시) null (프론트는 기존 색상 유지) */
    private static String missionTypeOf(Mission mission) {
        return mission.getType() != null ? mission.getType().name() : null;
    }

    /** 공개범위 조회 — 값이 없으면(레거시) 안전하게 PRIVATE 취급 */
    private static MissionVisibility visibilityOf(MissionParticipant participant) {
        MissionVisibility visibility = participant.getMission().getVisibility();
        return visibility != null ? visibility : MissionVisibility.PRIVATE;
    }

    private static Integer toDurationMinutes(LocalDateTime startedAt, LocalDateTime completedAt) {
        if (startedAt == null || completedAt == null) {
            return null;
        }
        return (int) java.time.Duration.between(startedAt, completedAt).toMinutes();
    }

    /**
     * LUT-257 프로필 진행중 미션과 동일한 공개범위 판정 규칙. PUBLIC=전원, FRIENDS_ONLY=친구, GUILD_ONLY=같은 길드,
     * FRIENDS_AND_GUILD=친구∪길드, PRIVATE=본인만.
     */
    private static boolean isMissionVisibleToViewer(
            MissionVisibility visibility,
            boolean isOwner,
            String viewerUserId,
            boolean isFriend,
            boolean sharesGuild) {
        if (isOwner || visibility == MissionVisibility.PUBLIC) {
            return true;
        }
        if (viewerUserId == null) {
            return false;
        }
        boolean friendAllowed =
                visibility == MissionVisibility.FRIENDS_ONLY
                        || visibility == MissionVisibility.FRIENDS_AND_GUILD;
        if (friendAllowed && isFriend) {
            return true;
        }
        boolean guildAllowed =
                visibility == MissionVisibility.GUILD_ONLY
                        || visibility == MissionVisibility.FRIENDS_AND_GUILD;
        return guildAllowed && sharesGuild;
    }

    /** 관계 조회 실패 시 비노출 폴백 (마스킹은 fail-closed) */
    private boolean safeAreFriends(String viewerUserId, String targetUserId) {
        try {
            return userQueryFacade.areFriends(viewerUserId, targetUserId);
        } catch (Exception e) {
            log.warn("주간 캘린더 친구 관계 판정 실패 - 비노출 처리: {}", e.getMessage());
            return false;
        }
    }

    /** viewer 와 target 이 같은 길드에 하나라도 소속돼 있는지 (실패 시 비노출 폴백) */
    private boolean safeSharesGuild(String viewerUserId, String targetUserId) {
        try {
            Set<Long> targetGuildIds =
                    guildQueryFacade.getUserGuildMemberships(targetUserId).stream()
                            .map(GuildMembershipInfo::guildId)
                            .collect(Collectors.toSet());
            if (targetGuildIds.isEmpty()) {
                return false;
            }
            return guildQueryFacade.getUserGuildMemberships(viewerUserId).stream()
                    .map(GuildMembershipInfo::guildId)
                    .anyMatch(targetGuildIds::contains);
        } catch (Exception e) {
            log.warn("주간 캘린더 길드 관계 판정 실패 - 비노출 처리: {}", e.getMessage());
            return false;
        }
    }

    /**
     * QA-217: 경험치 이력 기반 일별 획득 경험치 조회 (사용자 타임존 월 경계를 UTC로 변환).
     *
     * @return 날짜("yyyy-MM-dd") → 획득 경험치. 조회 실패 시 null (호출부에서 미션 합으로 fallback)
     */
    /**
     * LUT-240: 완료 시각(UTC 저장)을 사용자 타임존 날짜 키("yyyy-MM-dd")로 변환. completedAt 이 없으면(비정상) fallback 날짜를
     * 사용한다.
     */
    /** LUT-850: 기록의 날짜 키("yyyy-MM-dd") — 시간 수정 API 경로의 executionDate. 없으면(비정상) null */
    private static String dateKeyOf(LocalDate date) {
        return date != null ? date.toString() : null;
    }

    private String toUserZoneDateKey(
            LocalDateTime completedAtUtc, ZoneId userZone, LocalDate fallback) {
        if (completedAtUtc == null) {
            return fallback.toString();
        }
        return completedAtUtc
                .atZone(ZoneOffset.UTC)
                .withZoneSameInstant(userZone)
                .toLocalDate()
                .toString();
    }

    /**
     * LUT-568: 월 범위의 미션 외 보상 행(출석·체크 일일 마일스톤)을 날짜별로 묶는다. 경험치 이력의 EVENT 는 출석 보상에만 쓰이므로 ATTENDANCE 로
     * 노출하고, DAILY_MISSION_MILESTONE 은 sourceId(3/5)를 milestone 으로 복원한다. 조회 실패는 빈 맵 (daily_exp 와 같은
     * 폴백 정책).
     */
    private Map<String, List<DailyReward>> fetchDailyRewards(
            String userId, YearMonth yearMonth, String timezone) {
        try {
            ZoneId userZone;
            try {
                userZone = ZoneId.of(timezone != null ? timezone : "Asia/Seoul");
            } catch (Exception e) {
                userZone = ZoneId.of("Asia/Seoul");
            }
            LocalDateTime startUtc =
                    yearMonth
                            .atDay(1)
                            .atStartOfDay(userZone)
                            .withZoneSameInstant(ZoneOffset.UTC)
                            .toLocalDateTime();
            LocalDateTime endUtc =
                    yearMonth
                            .plusMonths(1)
                            .atDay(1)
                            .atStartOfDay(userZone)
                            .withZoneSameInstant(ZoneOffset.UTC)
                            .toLocalDateTime();

            Map<String, List<DailyReward>> result = new java.util.LinkedHashMap<>();
            for (DailyRewardDto dto :
                    gamificationQueryFacade.getDailyRewardSummary(
                            userId, startUtc, endUtc, userZone.getId())) {
                DailyReward reward = toDailyReward(dto);
                if (reward == null) {
                    continue;
                }
                result.computeIfAbsent(dto.date().toString(), k -> new ArrayList<>()).add(reward);
            }
            return result;
        } catch (Exception e) {
            log.warn("일별 보상 이력 조회 실패, 보상 행 생략: userId={}, error={}", userId, e.getMessage());
            return Map.of();
        }
    }

    private static DailyReward toDailyReward(DailyRewardDto dto) {
        if (dto.sourceType() == null || dto.exp() <= 0) {
            return null;
        }
        return switch (dto.sourceType()) {
            case EVENT ->
                    DailyReward.builder()
                            .type(DailyReward.TYPE_ATTENDANCE)
                            .exp((int) dto.exp())
                            .build();
            case DAILY_MISSION_MILESTONE ->
                    DailyReward.builder()
                            .type(DailyReward.TYPE_DAILY_MISSION_MILESTONE)
                            .exp((int) dto.exp())
                            .milestone(dto.sourceId() != null ? dto.sourceId().intValue() : null)
                            .build();
            default -> null;
        };
    }

    private Map<String, Integer> fetchDailyExpSummary(
            String userId, YearMonth yearMonth, String timezone) {
        try {
            ZoneId userZone;
            try {
                userZone = ZoneId.of(timezone != null ? timezone : "Asia/Seoul");
            } catch (Exception e) {
                userZone = ZoneId.of("Asia/Seoul");
            }

            LocalDateTime startUtc =
                    yearMonth
                            .atDay(1)
                            .atStartOfDay(userZone)
                            .withZoneSameInstant(ZoneOffset.UTC)
                            .toLocalDateTime();
            LocalDateTime endUtc =
                    yearMonth
                            .plusMonths(1)
                            .atDay(1)
                            .atStartOfDay(userZone)
                            .withZoneSameInstant(ZoneOffset.UTC)
                            .toLocalDateTime();

            Map<String, Integer> result = new HashMap<>();
            gamificationQueryFacade
                    .getDailyExpSummary(userId, startUtc, endUtc, userZone.getId())
                    .forEach((date, exp) -> result.put(date.toString(), exp.intValue()));
            return result;
        } catch (Exception e) {
            log.warn("일별 경험치 이력 조회 실패, 미션 경험치 합으로 대체: userId={}, error={}", userId, e.getMessage());
            return null;
        }
    }

    /**
     * 고정 미션(isPinned=true)에 대해 오늘 날짜의 DailyMissionInstance가 없으면 자동 생성 스케줄러가 매일 자동 생성하지만, 스케줄러 실행 전
     * 접근 시를 대비
     */
    private void ensurePinnedMissionExecutionsForToday(String userId, LocalDate today) {
        List<MissionParticipant> pinnedParticipants =
                participantRepository.findPinnedMissionParticipants(userId);

        for (MissionParticipant participant : pinnedParticipants) {
            // 오늘 날짜의 DailyMissionInstance가 있는지 확인
            boolean hasInstance =
                    dailyMissionInstanceRepository.existsByParticipantIdAndInstanceDate(
                            participant.getId(), today);

            if (!hasInstance) {
                // 고정 미션의 오늘 DailyMissionInstance 자동 생성
                DailyMissionInstance instance = DailyMissionInstance.createFrom(participant, today);
                dailyMissionInstanceRepository.saveAndFlush(instance);

                log.info(
                        "고정 미션 오늘 인스턴스 자동 생성: missionId={}, userId={}, date={}",
                        participant.getMission().getId(),
                        userId,
                        today);
            }
        }
    }

    /**
     * LUT-370: locale 번역이 실제로 있을 때만 미션의 번역 제목을, 없으면 fallback(스냅샷/원문)을 반환한다. 번역이 없는 미션(유저 작성)과 ko
     * locale 은 기존 값이 유지되어 완료 이력 스냅샷(LUT-361) 의미가 바뀌지 않는다.
     */
    private String localizedTitleOrFallback(Mission mission, String fallbackTitle, String locale) {
        if (mission == null || locale == null || locale.isBlank()) {
            return fallbackTitle;
        }
        String localized = mission.getLocalizedTitle(locale);
        return localized != null && !localized.equals(mission.getTitle())
                ? localized
                : fallbackTitle;
    }

    /**
     * LUT-255: 수행 기록 응답의 missionCategoryName을 locale에 맞는 카테고리명으로 덮어쓴다. 응답에는 categoryId가 없으므로
     * missionId → 미션의 categoryId → meta 카테고리 순으로 배치 조회한다. locale이 없으면(한국어) denormalized 스냅샷 이름을 그대로
     * 두고, 조회 실패 시에도 fallback 유지.
     *
     * <p>LUT-370: missionTitle 도 함께 다국어 처리한다. 수행/완료 응답은 스냅샷(한국어 원문)만 담고 있어 미션북 미션이 목록(locale 적용)과
     * 달리 한국어로 노출됐다. 미션에 해당 locale 번역이 실제로 있을 때만 덮어쓴다 — 번역이 없으면(유저 작성 미션, ko 등) 스냅샷을 유지해 완료 이력
     * 보존(LUT-361) 의미를 바꾸지 않는다.
     */
    void localizeMissionFields(List<MissionExecutionResponse> responses, String locale) {
        if (locale == null || locale.isBlank() || responses.isEmpty()) {
            return;
        }
        try {
            List<Long> missionIds =
                    responses.stream()
                            .map(MissionExecutionResponse::getMissionId)
                            .filter(Objects::nonNull)
                            .distinct()
                            .toList();
            if (missionIds.isEmpty()) {
                return;
            }
            List<Mission> missions = missionRepository.findAllById(missionIds);

            Map<Long, String> titleByMissionId = new HashMap<>();
            for (Mission mission : missions) {
                String localizedTitle = mission.getLocalizedTitle(locale);
                if (localizedTitle != null && !localizedTitle.equals(mission.getTitle())) {
                    titleByMissionId.put(mission.getId(), localizedTitle);
                }
            }

            Map<Long, Long> categoryIdByMissionId =
                    missions.stream()
                            .filter(m -> m.getCategoryId() != null)
                            .collect(
                                    Collectors.toMap(
                                            Mission::getId, Mission::getCategoryId, (a, b) -> a));
            List<Long> categoryIds = categoryIdByMissionId.values().stream().distinct().toList();
            Map<Long, String> nameByCategoryId =
                    categoryIds.isEmpty()
                            ? Map.of()
                            : missionCategoryService.getCategoriesByIds(categoryIds).stream()
                                    .filter(
                                            c ->
                                                    c.getId() != null
                                                            && c.getLocalizedName(locale) != null)
                                    .collect(
                                            Collectors.toMap(
                                                    MissionCategoryResponse::getId,
                                                    c -> c.getLocalizedName(locale),
                                                    (a, b) -> a));
            responses.forEach(
                    r -> {
                        String localizedTitle =
                                r.getMissionId() != null
                                        ? titleByMissionId.get(r.getMissionId())
                                        : null;
                        // 마스킹된 응답(missionTitle=null)은 건드리지 않는다
                        if (localizedTitle != null && r.getMissionTitle() != null) {
                            r.setMissionTitle(localizedTitle);
                        }
                        Long categoryId =
                                r.getMissionId() != null
                                        ? categoryIdByMissionId.get(r.getMissionId())
                                        : null;
                        String localized =
                                categoryId != null ? nameByCategoryId.get(categoryId) : null;
                        if (localized != null) {
                            r.setMissionCategoryName(localized);
                        }
                    });
        } catch (Exception e) {
            log.warn("수행 기록 다국어 조회 실패: locale={}, error={}", locale, e.getMessage());
        }
    }
}
