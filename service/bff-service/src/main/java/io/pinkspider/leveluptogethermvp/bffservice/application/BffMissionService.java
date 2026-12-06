package io.pinkspider.leveluptogethermvp.bffservice.application;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MissionTodayDataResponse;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildQueryService;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildNameTranslation;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionExecutionQueryService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionService;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionExecutionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/** BFF (Backend for Frontend) 서비스 - 미션 미션 관련 화면에 필요한 여러 데이터를 한 번에 조회합니다. */
@Service
@Slf4j
public class BffMissionService {

    private final MissionService missionService;
    private final MissionExecutionQueryService missionExecutionQueryService;
    private final GuildQueryService guildQueryService;
    private final Executor bffExecutor;

    public BffMissionService(
            MissionService missionService,
            MissionExecutionQueryService missionExecutionQueryService,
            GuildQueryService guildQueryService,
            @Qualifier("bffExecutor") Executor bffExecutor) {
        this.missionService = missionService;
        this.missionExecutionQueryService = missionExecutionQueryService;
        this.guildQueryService = guildQueryService;
        // LUT-915: 섹션을 나눠 조회하는 스레드에서도 이 요청의 기기·브라우저 언어(X-Content-Language)로 번역한다 (LUT-895 규칙)
        this.bffExecutor = ContentLocaleContextHolder.propagating(bffExecutor);
    }

    /**
     * 오늘의 미션 화면에 필요한 모든 데이터를 한 번에 조회합니다.
     *
     * @param userId 현재 로그인한 사용자 ID
     * @return MissionTodayDataResponse 오늘의 미션 데이터
     */
    public MissionTodayDataResponse getTodayMissions(String userId) {
        return getTodayMissions(userId, null);
    }

    /** LUT-255: locale에 맞는 카테고리명/미션명으로 오늘의 미션 데이터 조회 */
    public MissionTodayDataResponse getTodayMissions(String userId, String locale) {
        log.info("BFF getTodayMissions called: userId={}", userId);

        // 병렬로 모든 데이터 조회
        CompletableFuture<List<MissionResponse>> myMissionsFuture =
                CompletableFuture.supplyAsync(
                        () -> {
                            try {
                                return missionService.getMyMissions(userId, locale);
                            } catch (Exception e) {
                                log.error("Failed to fetch my missions", e);
                                return Collections.emptyList();
                            }
                        },
                        bffExecutor);

        CompletableFuture<List<MissionExecutionResponse>> todayExecutionsFuture =
                CompletableFuture.supplyAsync(
                        () -> {
                            try {
                                return missionExecutionQueryService.getTodayExecutions(
                                        userId, locale);
                            } catch (Exception e) {
                                log.error("Failed to fetch today executions", e);
                                return Collections.emptyList();
                            }
                        },
                        bffExecutor);

        CompletableFuture<List<MissionExecutionResponse>> completedPinnedFuture =
                CompletableFuture.supplyAsync(
                        () -> {
                            try {
                                return missionExecutionQueryService
                                        .getCompletedPinnedInstancesForToday(userId, locale);
                            } catch (Exception e) {
                                log.error("Failed to fetch completed pinned instances", e);
                                return Collections.emptyList();
                            }
                        },
                        bffExecutor);

        // LUT-877: 길드별 묶음 순서(가입 순) — 실패하면 빈 목록(화면이 미션 목록 순서로 대신한다)
        CompletableFuture<List<Long>> joinedGuildIdsFuture =
                CompletableFuture.supplyAsync(
                        () -> {
                            try {
                                return guildQueryService.getJoinedGuildIds(userId);
                            } catch (Exception e) {
                                log.error("Failed to fetch joined guild ids", e);
                                return Collections.<Long>emptyList();
                            }
                        },
                        bffExecutor);

        // 모든 결과 취합
        CompletableFuture.allOf(
                        myMissionsFuture,
                        todayExecutionsFuture,
                        completedPinnedFuture,
                        joinedGuildIdsFuture)
                .join();

        List<MissionResponse> myMissions = myMissionsFuture.join();
        List<MissionExecutionResponse> todayExecutions = todayExecutionsFuture.join();
        List<MissionExecutionResponse> completedPinnedInstances = completedPinnedFuture.join();

        // LUT-915: 길드 미션의 길드 이름 번역 (길드 묶음 머리·카드의 길드 이름 태그)
        applyGuildNameTranslations(
                myMissions, todayExecutions, completedPinnedInstances, userId, locale);

        // 통계 계산 (일반 미션 완료 + 고정 미션 완료 횟수)
        int regularCompletedCount =
                (int)
                        todayExecutions.stream()
                                .filter(e -> e.getStatus() == ExecutionStatus.COMPLETED)
                                .count();
        int completedCount = regularCompletedCount + completedPinnedInstances.size();

        int inProgressCount =
                (int)
                        todayExecutions.stream()
                                .filter(e -> e.getStatus() == ExecutionStatus.IN_PROGRESS)
                                .count();

        int pendingCount =
                (int)
                        todayExecutions.stream()
                                .filter(e -> e.getStatus() == ExecutionStatus.PENDING)
                                .count();

        MissionTodayDataResponse response =
                MissionTodayDataResponse.builder()
                        .myMissions(myMissions)
                        .todayExecutions(todayExecutions)
                        .completedPinnedInstances(completedPinnedInstances)
                        .completedCount(completedCount)
                        .inProgressCount(inProgressCount)
                        .pendingCount(pendingCount)
                        .joinedGuildIds(joinedGuildIdsFuture.join())
                        .build();

        log.info(
                "BFF getTodayMissions completed: userId={}, missionCount={}, executionCount={},"
                        + " completedPinnedCount={}",
                userId,
                myMissions.size(),
                todayExecutions.size(),
                completedPinnedInstances.size());
        return response;
    }

    /**
     * LUT-915: 미션·수행 목록의 길드 이름({@code guild_name}) 번역을 싣는다. 길드 서비스에 길드 ID 를 한 번에 물어 이름만 번역한다(내가
     * 마스터인 길드는 원문). 길드 미션이 없으면 길드 서비스를 부르지 않는다.
     *
     * <p>미션의 {@code guild_name} 은 미션을 만들 때의 길드 이름이라, 길드 이름이 그 뒤에 바뀌었으면 번역(지금 이름으로 만든다)을 싣지 않는다. 번역이
     * 실패해도 오늘의 미션은 원문으로 응답한다.
     */
    private void applyGuildNameTranslations(
            List<MissionResponse> myMissions,
            List<MissionExecutionResponse> todayExecutions,
            List<MissionExecutionResponse> completedPinnedInstances,
            String userId,
            String locale) {
        try {
            Set<Long> guildIds = new LinkedHashSet<>();
            myMissions.forEach(m -> addGuildId(guildIds, m.getGuildId()));
            todayExecutions.forEach(e -> addGuildId(guildIds, e.getGuildId()));
            completedPinnedInstances.forEach(e -> addGuildId(guildIds, e.getGuildId()));
            if (guildIds.isEmpty()) {
                return;
            }
            Map<Long, GuildNameTranslation> names =
                    guildQueryService.translateGuildNames(guildIds, userId, locale);
            for (MissionResponse mission : myMissions) {
                TranslationInfo translation =
                        matchGuildName(names, mission.getGuildId(), mission.getGuildName());
                if (translation != null) {
                    mission.setGuildTranslation(translation);
                }
            }
            for (List<MissionExecutionResponse> executions :
                    List.of(todayExecutions, completedPinnedInstances)) {
                for (MissionExecutionResponse execution : executions) {
                    TranslationInfo translation =
                            matchGuildName(names, execution.getGuildId(), execution.getGuildName());
                    if (translation != null) {
                        execution.setGuildTranslation(translation);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("길드 이름 번역 실패 - 원문만 응답: userId={}, error={}", userId, e.getMessage());
        }
    }

    private static void addGuildId(Set<Long> guildIds, String guildId) {
        Long parsed = parseGuildId(guildId);
        if (parsed != null) {
            guildIds.add(parsed);
        }
    }

    /** 미션의 길드 ID 는 문자열이다 — 숫자가 아니면(없음·깨진 값) null */
    private static Long parseGuildId(String guildId) {
        if (guildId == null || guildId.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(guildId.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 그 길드의 이름 번역 — 보여 주는 길드 이름이 번역한 원문(지금 길드 이름)과 같을 때만 */
    private static TranslationInfo matchGuildName(
            Map<Long, GuildNameTranslation> names, String guildId, String guildName) {
        Long parsed = parseGuildId(guildId);
        GuildNameTranslation name = parsed != null ? names.get(parsed) : null;
        return name != null && name.name().equals(guildName) ? name.translation() : null;
    }
}
