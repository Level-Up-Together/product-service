package io.pinkspider.leveluptogethermvp.bffservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MissionTodayDataResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildNameTranslation;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionExecutionQueryService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionService;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionExecutionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BffMissionServiceTest {

    @Mock private MissionService missionService;

    @Mock private MissionExecutionQueryService missionExecutionQueryService;

    @Mock
    private io.pinkspider.leveluptogethermvp.guildservice.application.GuildQueryService
            guildQueryService;

    private BffMissionService bffMissionService;

    // 테스트용 동기 Executor - CompletableFuture가 즉시 실행되도록 함
    private final java.util.concurrent.Executor directExecutor = Runnable::run;

    @BeforeEach
    void setUpService() {
        // BffMissionService 수동 생성 (Executor 주입을 위해)
        bffMissionService =
                new BffMissionService(
                        missionService,
                        missionExecutionQueryService,
                        guildQueryService,
                        directExecutor);
    }

    private static final String TEST_USER_ID = "test-user-123";

    private MissionResponse createTestMissionResponse(Long id) {
        return MissionResponse.builder()
                .id(id)
                .title("테스트 미션 " + id)
                .description("테스트 미션 설명")
                .build();
    }

    private MissionExecutionResponse createTestExecutionResponse(Long id, ExecutionStatus status) {
        return MissionExecutionResponse.builder().id(id).status(status).build();
    }

    @Nested
    @DisplayName("getTodayMissions 테스트")
    class GetTodayMissionsTest {

        @Test
        @DisplayName("locale 지정 시 하위 서비스들에 locale을 전달한다 (LUT-255)")
        void getTodayMissions_passesLocaleToSubServices() {
            // given
            when(missionService.getMyMissions(TEST_USER_ID, "en")).thenReturn(List.of());
            when(missionExecutionQueryService.getTodayExecutions(TEST_USER_ID, "en"))
                    .thenReturn(List.of());
            when(missionExecutionQueryService.getCompletedPinnedInstancesForToday(
                            TEST_USER_ID, "en"))
                    .thenReturn(List.of());

            // when
            bffMissionService.getTodayMissions(TEST_USER_ID, "en");

            // then
            org.mockito.Mockito.verify(missionService).getMyMissions(TEST_USER_ID, "en");
            org.mockito.Mockito.verify(missionExecutionQueryService)
                    .getTodayExecutions(TEST_USER_ID, "en");
            org.mockito.Mockito.verify(missionExecutionQueryService)
                    .getCompletedPinnedInstancesForToday(TEST_USER_ID, "en");
        }

        @Test
        @DisplayName("LUT-915: 길드 미션의 길드 이름 번역을 미션·수행 목록에 싣는다 — 길드 이름이 바뀐 미션·일반 미션에는 싣지 않는다")
        void getTodayMissions_appliesGuildNameTranslations() {
            MissionResponse guildMission =
                    MissionResponse.builder().id(1L).guildId("12").guildName("朝活クラブ").build();
            MissionResponse renamedGuild =
                    MissionResponse.builder().id(2L).guildId("30").guildName("옛 길드 이름").build();
            MissionResponse personal = createTestMissionResponse(3L);
            MissionResponse brokenGuildId =
                    MissionResponse.builder().id(4L).guildId("abc").guildName("朝活クラブ").build();
            MissionExecutionResponse guildExecution =
                    MissionExecutionResponse.builder()
                            .id(10L)
                            .status(ExecutionStatus.PENDING)
                            .guildId("12")
                            .guildName("朝活クラブ")
                            .build();
            // 길드 ID 가 빈 문자열인 수행 — 길드 미션이 아닌 것으로 본다
            MissionExecutionResponse personalExecution =
                    MissionExecutionResponse.builder()
                            .id(11L)
                            .status(ExecutionStatus.PENDING)
                            .guildId(" ")
                            .build();
            MissionExecutionResponse completedPinned =
                    MissionExecutionResponse.builder()
                            .id(20L)
                            .status(ExecutionStatus.COMPLETED)
                            .guildId(" 12 ")
                            .guildName("朝活クラブ")
                            .build();
            MissionExecutionResponse unknownGuild =
                    MissionExecutionResponse.builder()
                            .id(21L)
                            .status(ExecutionStatus.COMPLETED)
                            .guildId("77")
                            .guildName("사라진 길드")
                            .build();
            when(missionService.getMyMissions(TEST_USER_ID, "ko"))
                    .thenReturn(List.of(guildMission, renamedGuild, personal, brokenGuildId));
            when(missionExecutionQueryService.getTodayExecutions(TEST_USER_ID, "ko"))
                    .thenReturn(List.of(guildExecution, personalExecution));
            when(missionExecutionQueryService.getCompletedPinnedInstancesForToday(
                            TEST_USER_ID, "ko"))
                    .thenReturn(List.of(completedPinned, unknownGuild));
            TranslationInfo translated = TranslationInfo.translated("아침 활동 클럽", null, "ja", "ko");
            when(guildQueryService.translateGuildNames(
                            java.util.Set.of(12L, 30L, 77L), TEST_USER_ID, "ko"))
                    .thenReturn(
                            Map.of(
                                    12L,
                                    new GuildNameTranslation("朝活クラブ", translated),
                                    30L,
                                    new GuildNameTranslation(
                                            "새 길드 이름", TranslationInfo.notTranslated("ko"))));

            MissionTodayDataResponse result =
                    bffMissionService.getTodayMissions(TEST_USER_ID, "ko");

            assertThat(result.getMyMissions().get(0).getGuildTranslation()).isSameAs(translated);
            assertThat(result.getMyMissions().get(1).getGuildTranslation()).isNull();
            assertThat(result.getMyMissions().get(2).getGuildTranslation()).isNull();
            assertThat(result.getMyMissions().get(3).getGuildTranslation()).isNull();
            assertThat(result.getTodayExecutions().get(0).getGuildTranslation())
                    .isSameAs(translated);
            assertThat(result.getTodayExecutions().get(1).getGuildTranslation()).isNull();
            assertThat(result.getCompletedPinnedInstances().get(0).getGuildTranslation())
                    .isSameAs(translated);
            assertThat(result.getCompletedPinnedInstances().get(1).getGuildTranslation()).isNull();
        }

        @Test
        @DisplayName("LUT-915: 길드 미션이 없으면 길드 이름 번역을 부르지 않고, 번역이 실패해도 오늘의 미션은 내려간다")
        void getTodayMissions_guildNameTranslationSkippedOrFails() {
            when(missionService.getMyMissions(TEST_USER_ID, "ko"))
                    .thenReturn(List.of(createTestMissionResponse(1L)));

            bffMissionService.getTodayMissions(TEST_USER_ID, "ko");

            org.mockito.Mockito.verify(guildQueryService, org.mockito.Mockito.never())
                    .translateGuildNames(
                            org.mockito.ArgumentMatchers.any(),
                            org.mockito.ArgumentMatchers.any(),
                            org.mockito.ArgumentMatchers.any());

            MissionResponse guildMission =
                    MissionResponse.builder().id(2L).guildId("12").guildName("朝活クラブ").build();
            when(missionService.getMyMissions(TEST_USER_ID, "ko"))
                    .thenReturn(List.of(guildMission));
            when(guildQueryService.translateGuildNames(
                            org.mockito.ArgumentMatchers.any(),
                            org.mockito.ArgumentMatchers.any(),
                            org.mockito.ArgumentMatchers.any()))
                    .thenThrow(new IllegalStateException("guild db down"));

            MissionTodayDataResponse result =
                    bffMissionService.getTodayMissions(TEST_USER_ID, "ko");

            assertThat(result.getMyMissions()).hasSize(1);
            assertThat(result.getMyMissions().get(0).getGuildTranslation()).isNull();
        }

        @Test
        @DisplayName("LUT-915: 다른 스레드에서 조회해도 이 요청의 기기·브라우저 언어(X-Content-Language)가 보인다")
        void getTodayMissions_propagatesContentLanguageToWorkers() {
            java.util.concurrent.ExecutorService pool =
                    java.util.concurrent.Executors.newFixedThreadPool(2);
            try {
                BffMissionService threaded =
                        new BffMissionService(
                                missionService,
                                missionExecutionQueryService,
                                guildQueryService,
                                pool);
                Map<String, String> seen = new java.util.concurrent.ConcurrentHashMap<>();
                when(missionService.getMyMissions(TEST_USER_ID, "en"))
                        .thenAnswer(
                                inv -> {
                                    seen.put(
                                            "missions",
                                            ContentLocaleContextHolder.targetLocale("en")
                                                    + "@"
                                                    + Thread.currentThread().getName());
                                    return List.of();
                                });
                when(missionExecutionQueryService.getTodayExecutions(TEST_USER_ID, "en"))
                        .thenAnswer(
                                inv -> {
                                    seen.put(
                                            "executions",
                                            ContentLocaleContextHolder.targetLocale("en"));
                                    return List.of();
                                });

                ContentLocaleContextHolder.setFromHeader("es-MX");
                try {
                    threaded.getTodayMissions(TEST_USER_ID, "en");
                } finally {
                    ContentLocaleContextHolder.reset();
                }

                assertThat(seen.get("missions"))
                        .startsWith("es@")
                        .doesNotEndWith("@" + Thread.currentThread().getName());
                assertThat(seen.get("executions")).isEqualTo("es");
            } finally {
                pool.shutdownNow();
            }
        }

        @Test
        @DisplayName("LUT-877: 내가 가입한 길드 ID 를 가입 순서 그대로 싣는다 — 길드별 묶음 순서")
        void getTodayMissions_includesJoinedGuildIds() {
            when(guildQueryService.getJoinedGuildIds(TEST_USER_ID)).thenReturn(List.of(30L, 12L));

            MissionTodayDataResponse result = bffMissionService.getTodayMissions(TEST_USER_ID);

            assertThat(result.getJoinedGuildIds()).containsExactly(30L, 12L);
        }

        @Test
        @DisplayName("LUT-877: 길드 조회가 실패해도 오늘의 미션은 내려가고 가입 길드 목록만 빈다")
        void getTodayMissions_joinedGuildLookupFails_emptyList() {
            when(missionService.getMyMissions(TEST_USER_ID, null))
                    .thenReturn(List.of(createTestMissionResponse(1L)));
            when(guildQueryService.getJoinedGuildIds(TEST_USER_ID))
                    .thenThrow(new IllegalStateException("guild db down"));

            MissionTodayDataResponse result = bffMissionService.getTodayMissions(TEST_USER_ID);

            assertThat(result.getMyMissions()).hasSize(1);
            assertThat(result.getJoinedGuildIds()).isEmpty();
        }

        @Test
        @DisplayName("오늘의 미션 데이터를 성공적으로 조회한다")
        void getTodayMissions_success() {
            // given
            List<MissionResponse> myMissions =
                    List.of(createTestMissionResponse(1L), createTestMissionResponse(2L));

            List<MissionExecutionResponse> todayExecutions =
                    List.of(
                            createTestExecutionResponse(1L, ExecutionStatus.COMPLETED),
                            createTestExecutionResponse(2L, ExecutionStatus.IN_PROGRESS),
                            createTestExecutionResponse(3L, ExecutionStatus.PENDING));

            when(missionService.getMyMissions(TEST_USER_ID, null)).thenReturn(myMissions);
            when(missionExecutionQueryService.getTodayExecutions(TEST_USER_ID, null))
                    .thenReturn(todayExecutions);

            // when
            MissionTodayDataResponse result = bffMissionService.getTodayMissions(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getMyMissions()).hasSize(2);
            assertThat(result.getTodayExecutions()).hasSize(3);
            assertThat(result.getCompletedCount()).isEqualTo(1);
            assertThat(result.getInProgressCount()).isEqualTo(1);
            assertThat(result.getPendingCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("미션 서비스 예외 발생 시 빈 리스트 반환")
        void getTodayMissions_missionServiceException_returnsEmptyList() {
            // given
            when(missionService.getMyMissions(TEST_USER_ID, null))
                    .thenThrow(new RuntimeException("미션 서비스 오류"));
            when(missionExecutionQueryService.getTodayExecutions(TEST_USER_ID, null))
                    .thenReturn(Collections.emptyList());

            // when
            MissionTodayDataResponse result = bffMissionService.getTodayMissions(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getMyMissions()).isEmpty();
            assertThat(result.getTodayExecutions()).isEmpty();
        }

        @Test
        @DisplayName("실행 서비스 예외 발생 시 빈 리스트 반환")
        void getTodayMissions_executionServiceException_returnsEmptyList() {
            // given
            when(missionService.getMyMissions(TEST_USER_ID, null))
                    .thenReturn(Collections.emptyList());
            when(missionExecutionQueryService.getTodayExecutions(TEST_USER_ID, null))
                    .thenThrow(new RuntimeException("실행 서비스 오류"));

            // when
            MissionTodayDataResponse result = bffMissionService.getTodayMissions(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getMyMissions()).isEmpty();
            assertThat(result.getTodayExecutions()).isEmpty();
        }

        @Test
        @DisplayName("미션이 없는 경우 통계가 모두 0")
        void getTodayMissions_noMissions_zeroStats() {
            // given
            when(missionService.getMyMissions(TEST_USER_ID, null))
                    .thenReturn(Collections.emptyList());
            when(missionExecutionQueryService.getTodayExecutions(TEST_USER_ID, null))
                    .thenReturn(Collections.emptyList());

            // when
            MissionTodayDataResponse result = bffMissionService.getTodayMissions(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getMyMissions()).isEmpty();
            assertThat(result.getTodayExecutions()).isEmpty();
            assertThat(result.getCompletedCount()).isEqualTo(0);
            assertThat(result.getInProgressCount()).isEqualTo(0);
            assertThat(result.getPendingCount()).isEqualTo(0);
        }

        @Test
        @DisplayName("모든 실행이 완료된 경우")
        void getTodayMissions_allCompleted() {
            // given
            List<MissionResponse> myMissions = List.of(createTestMissionResponse(1L));

            List<MissionExecutionResponse> todayExecutions =
                    List.of(
                            createTestExecutionResponse(1L, ExecutionStatus.COMPLETED),
                            createTestExecutionResponse(2L, ExecutionStatus.COMPLETED),
                            createTestExecutionResponse(3L, ExecutionStatus.COMPLETED));

            when(missionService.getMyMissions(TEST_USER_ID, null)).thenReturn(myMissions);
            when(missionExecutionQueryService.getTodayExecutions(TEST_USER_ID, null))
                    .thenReturn(todayExecutions);

            // when
            MissionTodayDataResponse result = bffMissionService.getTodayMissions(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getCompletedCount()).isEqualTo(3);
            assertThat(result.getInProgressCount()).isEqualTo(0);
            assertThat(result.getPendingCount()).isEqualTo(0);
        }

        @Test
        @DisplayName("모든 실행이 진행 중인 경우")
        void getTodayMissions_allInProgress() {
            // given
            List<MissionResponse> myMissions = List.of(createTestMissionResponse(1L));

            List<MissionExecutionResponse> todayExecutions =
                    List.of(
                            createTestExecutionResponse(1L, ExecutionStatus.IN_PROGRESS),
                            createTestExecutionResponse(2L, ExecutionStatus.IN_PROGRESS));

            when(missionService.getMyMissions(TEST_USER_ID, null)).thenReturn(myMissions);
            when(missionExecutionQueryService.getTodayExecutions(TEST_USER_ID, null))
                    .thenReturn(todayExecutions);

            // when
            MissionTodayDataResponse result = bffMissionService.getTodayMissions(TEST_USER_ID);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getCompletedCount()).isEqualTo(0);
            assertThat(result.getInProgressCount()).isEqualTo(2);
            assertThat(result.getPendingCount()).isEqualTo(0);
        }
    }
}
