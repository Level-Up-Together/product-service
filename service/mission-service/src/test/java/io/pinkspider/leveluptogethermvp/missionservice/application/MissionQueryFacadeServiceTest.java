package io.pinkspider.leveluptogethermvp.missionservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.dto.InProgressMissionDto;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionTemplate;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionSource;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.DailyMissionInstanceRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionExecutionRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionTemplateRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("MissionQueryFacadeService 테스트 (LUT-257)")
class MissionQueryFacadeServiceTest {

    @Mock private MissionExecutionRepository missionExecutionRepository;

    @Mock private DailyMissionInstanceRepository dailyMissionInstanceRepository;

    @Mock private MissionTemplateRepository missionTemplateRepository;

    @InjectMocks private MissionQueryFacadeService facadeService;

    private static final String USER_ID = "test-user-123";

    private Mission buildMission(
            Long missionId,
            Long categoryId,
            String categoryName,
            String title,
            MissionVisibility visibility,
            String guildId) {
        Mission mission =
                Mission.builder()
                        .title(title)
                        .description("설명")
                        .status(io.pinkspider.global.enums.MissionStatus.IN_PROGRESS)
                        .visibility(visibility)
                        .type(guildId != null ? MissionType.GUILD : MissionType.PERSONAL)
                        .creatorId(USER_ID)
                        .guildId(guildId)
                        .categoryId(categoryId)
                        .categoryName(categoryName)
                        .build();
        setId(mission, missionId);
        return mission;
    }

    private MissionExecution buildExecution(Mission mission, LocalDateTime startedAt) {
        MissionParticipant participant =
                MissionParticipant.builder().mission(mission).userId(USER_ID).build();
        return MissionExecution.builder().participant(participant).startedAt(startedAt).build();
    }

    private DailyMissionInstance buildInstance(Mission mission, LocalDateTime startedAt) {
        MissionParticipant participant =
                MissionParticipant.builder().mission(mission).userId(USER_ID).build();
        return DailyMissionInstance.builder()
                .participant(participant)
                .missionTitle(mission.getTitle())
                .startedAt(startedAt)
                .build();
    }

    @Nested
    @DisplayName("findInProgressMission")
    class FindInProgressMissionTest {

        @Test
        @DisplayName("실행중인 execution과 instance가 모두 없으면 empty를 반환한다")
        void returnsEmptyWhenNeitherExists() {
            when(missionExecutionRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.empty());
            when(dailyMissionInstanceRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.empty());

            Optional<InProgressMissionDto> result = facadeService.findInProgressMission(USER_ID);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("execution만 존재하면 execution 기반 DTO를 반환한다")
        void returnsExecutionDtoWhenOnlyExecutionExists() {
            Mission mission = buildMission(1L, 10L, "운동", "달리기", MissionVisibility.PUBLIC, null);
            LocalDateTime startedAt = LocalDateTime.now();
            MissionExecution execution = buildExecution(mission, startedAt);

            when(missionExecutionRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.of(execution));
            when(dailyMissionInstanceRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.empty());

            Optional<InProgressMissionDto> result = facadeService.findInProgressMission(USER_ID);

            assertThat(result).isPresent();
            InProgressMissionDto dto = result.get();
            assertThat(dto.missionId()).isEqualTo(1L);
            assertThat(dto.categoryId()).isEqualTo(10L);
            assertThat(dto.categoryName()).isEqualTo("운동");
            assertThat(dto.title()).isEqualTo("달리기");
            assertThat(dto.visibility()).isEqualTo("PUBLIC");
            assertThat(dto.guildId()).isNull();
            assertThat(dto.startedAt()).isEqualTo(startedAt);
        }

        @Test
        @DisplayName("LUT-377: locale 지정 시 번역 제목을, 번역이 없으면 원문을 반환한다")
        void returnsLocalizedTitleWhenLocaleGiven() {
            Mission mission =
                    Mission.builder()
                            .title("달리기")
                            .titleEn("Running")
                            .description("설명")
                            .status(io.pinkspider.global.enums.MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(USER_ID)
                            .categoryId(10L)
                            .categoryName("운동")
                            .build();
            setId(mission, 1L);
            MissionExecution execution = buildExecution(mission, LocalDateTime.now());

            when(missionExecutionRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.of(execution));
            when(dailyMissionInstanceRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.empty());

            Optional<InProgressMissionDto> en = facadeService.findInProgressMission(USER_ID, "en");
            assertThat(en).isPresent();
            assertThat(en.get().title()).isEqualTo("Running");

            // 번역이 없는 언어(ja)는 원문 폴백
            Optional<InProgressMissionDto> ja = facadeService.findInProgressMission(USER_ID, "ja");
            assertThat(ja).isPresent();
            assertThat(ja.get().title()).isEqualTo("달리기");
        }

        @Test
        @DisplayName("instance만 존재하면 instance 기반 DTO를 반환한다")
        void returnsInstanceDtoWhenOnlyInstanceExists() {
            Mission mission =
                    buildMission(2L, 20L, "독서", "고정 미션", MissionVisibility.GUILD_ONLY, "100");
            LocalDateTime startedAt = LocalDateTime.now();
            DailyMissionInstance instance = buildInstance(mission, startedAt);

            when(missionExecutionRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.empty());
            when(dailyMissionInstanceRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.of(instance));

            Optional<InProgressMissionDto> result = facadeService.findInProgressMission(USER_ID);

            assertThat(result).isPresent();
            InProgressMissionDto dto = result.get();
            assertThat(dto.missionId()).isEqualTo(2L);
            assertThat(dto.visibility()).isEqualTo("GUILD_ONLY");
            assertThat(dto.guildId()).isEqualTo("100");
            assertThat(dto.startedAt()).isEqualTo(startedAt);
        }

        @Test
        @DisplayName("둘 다 존재하면 더 최근에 시작한 execution 쪽을 반환한다")
        void returnsMoreRecentExecutionWhenBothExist() {
            Mission executionMission =
                    buildMission(1L, 10L, "운동", "달리기", MissionVisibility.PUBLIC, null);
            Mission instanceMission =
                    buildMission(2L, 20L, "독서", "고정 미션", MissionVisibility.PRIVATE, null);

            LocalDateTime older = LocalDateTime.now().minusHours(1);
            LocalDateTime newer = LocalDateTime.now();

            MissionExecution execution = buildExecution(executionMission, newer);
            DailyMissionInstance instance = buildInstance(instanceMission, older);

            when(missionExecutionRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.of(execution));
            when(dailyMissionInstanceRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.of(instance));

            Optional<InProgressMissionDto> result = facadeService.findInProgressMission(USER_ID);

            assertThat(result).isPresent();
            assertThat(result.get().missionId()).isEqualTo(1L);
        }

        @Test
        @DisplayName("둘 다 존재하면 더 최근에 시작한 instance 쪽을 반환한다")
        void returnsMoreRecentInstanceWhenBothExist() {
            Mission executionMission =
                    buildMission(1L, 10L, "운동", "달리기", MissionVisibility.PUBLIC, null);
            Mission instanceMission =
                    buildMission(2L, 20L, "독서", "고정 미션", MissionVisibility.PRIVATE, null);

            LocalDateTime older = LocalDateTime.now().minusHours(1);
            LocalDateTime newer = LocalDateTime.now();

            MissionExecution execution = buildExecution(executionMission, older);
            DailyMissionInstance instance = buildInstance(instanceMission, newer);

            when(missionExecutionRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.of(execution));
            when(dailyMissionInstanceRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.of(instance));

            Optional<InProgressMissionDto> result = facadeService.findInProgressMission(USER_ID);

            assertThat(result).isPresent();
            assertThat(result.get().missionId()).isEqualTo(2L);
        }

        @Test
        @DisplayName("execution의 startedAt이 null이면 instance 쪽을 반환한다")
        void returnsInstanceWhenExecutionStartedAtIsNull() {
            Mission executionMission =
                    buildMission(1L, 10L, "운동", "달리기", MissionVisibility.PUBLIC, null);
            Mission instanceMission =
                    buildMission(2L, 20L, "독서", "고정 미션", MissionVisibility.PRIVATE, null);

            MissionExecution execution = buildExecution(executionMission, null);
            DailyMissionInstance instance = buildInstance(instanceMission, LocalDateTime.now());

            when(missionExecutionRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.of(execution));
            when(dailyMissionInstanceRepository.findInProgressByUserId(USER_ID))
                    .thenReturn(Optional.of(instance));

            Optional<InProgressMissionDto> result = facadeService.findInProgressMission(USER_ID);

            assertThat(result).isPresent();
            assertThat(result.get().missionId()).isEqualTo(2L);
        }
    }

    @Nested
    @DisplayName("countClearedMissionBookTemplates")
    class CountClearedMissionBookTemplatesTest {

        @Test
        @DisplayName("execution과 instance의 클리어 템플릿을 합집합으로 카운트한다")
        void countsUnionOfClearedTemplateIds() {
            when(missionExecutionRepository.findAchievedTargetTemplateIdsByUserId(USER_ID))
                    .thenReturn(List.of(1L, 2L));
            when(dailyMissionInstanceRepository.findAchievedTargetTemplateIdsByUserId(USER_ID))
                    .thenReturn(List.of(2L, 3L));

            int result = facadeService.countClearedMissionBookTemplates(USER_ID);

            assertThat(result).isEqualTo(3);
        }
    }

    @Nested
    @DisplayName("findClearedMissionBookTemplateIds")
    class FindClearedMissionBookTemplateIdsTest {

        @Test
        @DisplayName("execution과 instance의 클리어 템플릿 ID 집합을 합쳐서 반환한다")
        void returnsUnionOfClearedTemplateIds() {
            when(missionExecutionRepository.findAchievedTargetTemplateIdsByUserId(USER_ID))
                    .thenReturn(List.of(1L));
            when(dailyMissionInstanceRepository.findAchievedTargetTemplateIdsByUserId(USER_ID))
                    .thenReturn(List.of(2L));

            Set<Long> result = facadeService.findClearedMissionBookTemplateIds(USER_ID);

            assertThat(result).containsExactlyInAnyOrder(1L, 2L);
        }
    }

    @Nested
    @DisplayName("getMissionBookTemplateTitles")
    class GetMissionBookTemplateTitlesTest {

        @Test
        @DisplayName("템플릿 ID로 제목 맵을 반환한다")
        void returnsTemplateTitleMap() {
            MissionTemplate template =
                    MissionTemplate.builder()
                            .title("30분 독서")
                            .visibility(MissionVisibility.PUBLIC)
                            .source(MissionSource.SYSTEM)
                            .build();
            setId(template, 1L);

            when(missionTemplateRepository.findAllById(Set.of(1L))).thenReturn(List.of(template));

            var result = facadeService.getMissionBookTemplateTitles(Set.of(1L));

            assertThat(result).containsEntry(1L, "30분 독서");
        }

        @Test
        @DisplayName("templateIds가 비어있으면 빈 맵을 반환한다")
        void returnsEmptyMapForEmptyInput() {
            assertThat(facadeService.getMissionBookTemplateTitles(Set.of())).isEmpty();
            assertThat(facadeService.getMissionBookTemplateTitles(null)).isEmpty();
        }
    }

    @Nested
    @DisplayName("findInProgressMissions (배치, LUT-275)")
    class FindInProgressMissionsTest {

        private static final String USER_A = "user-a";
        private static final String USER_B = "user-b";

        private MissionExecution executionFor(
                String userId, Mission mission, LocalDateTime startedAt) {
            MissionParticipant participant =
                    MissionParticipant.builder().mission(mission).userId(userId).build();
            return MissionExecution.builder().participant(participant).startedAt(startedAt).build();
        }

        private DailyMissionInstance instanceFor(
                String userId, Mission mission, LocalDateTime startedAt) {
            MissionParticipant participant =
                    MissionParticipant.builder().mission(mission).userId(userId).build();
            return DailyMissionInstance.builder()
                    .participant(participant)
                    .missionTitle(mission.getTitle())
                    .startedAt(startedAt)
                    .build();
        }

        @Test
        @DisplayName("userIds가 비어있으면 repository 호출 없이 빈 맵을 반환한다")
        void returnsEmptyMapForEmptyInput() {
            assertThat(facadeService.findInProgressMissions(List.of())).isEmpty();
            assertThat(facadeService.findInProgressMissions(null)).isEmpty();
        }

        @Test
        @DisplayName("유저별로 병합되며, execution/instance 둘 다 있으면 최근 시작 쪽을 반환한다")
        void mergesLatestPerUser() {
            LocalDateTime now = LocalDateTime.now();
            Mission missionA = buildMission(1L, 10L, "운동", "달리기", MissionVisibility.PUBLIC, null);
            Mission missionB1 =
                    buildMission(2L, 20L, "독서", "일반 미션", MissionVisibility.PRIVATE, null);
            Mission missionB2 =
                    buildMission(3L, 30L, "공부", "고정 미션", MissionVisibility.PUBLIC, null);
            List<String> userIds = List.of(USER_A, USER_B);

            when(missionExecutionRepository.findInProgressByUserIdIn(userIds))
                    .thenReturn(
                            List.of(
                                    executionFor(USER_A, missionA, now.minusMinutes(30)),
                                    executionFor(USER_B, missionB1, now.minusMinutes(20))));
            when(dailyMissionInstanceRepository.findInProgressByUserIdIn(userIds))
                    .thenReturn(List.of(instanceFor(USER_B, missionB2, now.minusMinutes(5))));

            var result = facadeService.findInProgressMissions(userIds);

            assertThat(result).hasSize(2);
            assertThat(result.get(USER_A).missionId()).isEqualTo(1L);
            // USER_B는 instance(3L)가 execution(2L)보다 최근 시작 → instance 우선
            assertThat(result.get(USER_B).missionId()).isEqualTo(3L);
            assertThat(result.get(USER_B).visibility()).isEqualTo("PUBLIC");
        }

        @Test
        @DisplayName("진행중 미션이 없는 유저는 결과 맵에 포함되지 않는다")
        void excludesUsersWithoutInProgressMission() {
            List<String> userIds = List.of(USER_A, USER_B);
            Mission missionA = buildMission(1L, 10L, "운동", "달리기", MissionVisibility.PUBLIC, null);
            LocalDateTime now = LocalDateTime.now();

            when(missionExecutionRepository.findInProgressByUserIdIn(userIds))
                    .thenReturn(List.of(executionFor(USER_A, missionA, now)));
            when(dailyMissionInstanceRepository.findInProgressByUserIdIn(userIds))
                    .thenReturn(List.of());

            var result = facadeService.findInProgressMissions(userIds);

            assertThat(result).containsOnlyKeys(USER_A);
        }

        @Test
        @DisplayName("LUT-297: 전체 진행중 미션 조회도 유저별 최근 시작 병합 규칙을 따른다")
        void findAllInProgressMissions_mergesLatestPerUser() {
            LocalDateTime now = LocalDateTime.now();
            Mission missionA = buildMission(1L, 10L, "운동", "달리기", MissionVisibility.PUBLIC, null);
            Mission missionB1 =
                    buildMission(2L, 20L, "독서", "일반 미션", MissionVisibility.PRIVATE, null);
            Mission missionB2 =
                    buildMission(3L, 30L, "공부", "고정 미션", MissionVisibility.PUBLIC, null);

            when(missionExecutionRepository.findAllInProgress())
                    .thenReturn(
                            List.of(
                                    executionFor(USER_A, missionA, now.minusMinutes(30)),
                                    executionFor(USER_B, missionB1, now.minusMinutes(20))));
            when(dailyMissionInstanceRepository.findAllInProgress())
                    .thenReturn(List.of(instanceFor(USER_B, missionB2, now.minusMinutes(5))));

            var result = facadeService.findAllInProgressMissions();

            assertThat(result).hasSize(2);
            assertThat(result.get(USER_A).missionId()).isEqualTo(1L);
            assertThat(result.get(USER_B).missionId()).isEqualTo(3L);
        }

        @Test
        @DisplayName("LUT-297: 진행중 미션이 하나도 없으면 빈 맵을 반환한다")
        void findAllInProgressMissions_empty() {
            when(missionExecutionRepository.findAllInProgress()).thenReturn(List.of());
            when(dailyMissionInstanceRepository.findAllInProgress()).thenReturn(List.of());

            assertThat(facadeService.findAllInProgressMissions()).isEmpty();
        }
    }

    @Nested
    @DisplayName("LUT-529: 미션 완료 로컬 날짜 배치 조회")
    class FindMissionCompletedLocalDates {

        private static final String USER_A = "user-a";
        private static final String USER_B = "user-b";
        // 조회 창은 실제 쿼리 파라미터일 뿐 mock 이라 값 자체는 무관
        private final LocalDateTime START = LocalDateTime.of(2026, 7, 12, 0, 0);
        private final LocalDateTime END = LocalDateTime.of(2026, 7, 28, 0, 0);

        @Test
        @DisplayName("completedAt(UTC)을 유저 타임존 로컬 날짜로 버킷팅하고 두 테이블을 합집합한다")
        void bucketsByTimezoneAndUnions() {
            // 일반 미션: userA 07-27 00:30 UTC(+9 → 07-27 09:30), userB 07-25 16:00 UTC(+9 → 07-26
            // 01:00)
            when(missionExecutionRepository.findCompletedUserAndTimeByUserIdIn(
                            List.of(USER_A, USER_B), START, END))
                    .thenReturn(
                            List.<Object[]>of(
                                    new Object[] {USER_A, LocalDateTime.of(2026, 7, 27, 0, 30)},
                                    new Object[] {USER_B, LocalDateTime.of(2026, 7, 25, 16, 0)}));
            // 고정 미션: userA 07-27 15:00 UTC(+9 → 07-28 00:00) → userA 는 07-27·07-28 두 날짜
            when(dailyMissionInstanceRepository.findCompletedUserAndTimeByUserIdIn(
                            List.of(USER_A, USER_B), START, END))
                    .thenReturn(
                            List.<Object[]>of(
                                    new Object[] {USER_A, LocalDateTime.of(2026, 7, 27, 15, 0)}));

            Map<String, Set<LocalDate>> result =
                    facadeService.findMissionCompletedLocalDates(
                            List.of(USER_A, USER_B), START, END, "Asia/Seoul");

            assertThat(result.get(USER_A))
                    .containsExactlyInAnyOrder(
                            LocalDate.of(2026, 7, 27), LocalDate.of(2026, 7, 28));
            assertThat(result.get(USER_B)).containsExactly(LocalDate.of(2026, 7, 26));
        }

        @Test
        @DisplayName("잘못된 타임존이면 Asia/Seoul 로 폴백한다")
        void fallsBackToSeoulOnInvalidTimezone() {
            when(missionExecutionRepository.findCompletedUserAndTimeByUserIdIn(
                            List.of(USER_A), START, END))
                    .thenReturn(
                            List.<Object[]>of(
                                    new Object[] {USER_A, LocalDateTime.of(2026, 7, 27, 0, 30)}));
            when(dailyMissionInstanceRepository.findCompletedUserAndTimeByUserIdIn(
                            List.of(USER_A), START, END))
                    .thenReturn(List.of());

            Map<String, Set<LocalDate>> result =
                    facadeService.findMissionCompletedLocalDates(
                            List.of(USER_A), START, END, "Not/AZone");

            // +9 폴백 → 07-27
            assertThat(result.get(USER_A)).containsExactly(LocalDate.of(2026, 7, 27));
        }

        @Test
        @DisplayName("대상 유저가 비면 조회 없이 빈 맵을 반환한다")
        void emptyUserIds() {
            assertThat(
                            facadeService.findMissionCompletedLocalDates(
                                    List.of(), START, END, "Asia/Seoul"))
                    .isEmpty();
        }
    }

    @Nested
    @DisplayName("getGuildMissionParticipation 테스트 (LUT-969)")
    class GetGuildMissionParticipationTest {

        private final java.time.LocalDateTime since = java.time.LocalDateTime.of(2026, 9, 14, 1, 0);

        @Test
        @DisplayName("일반 미션과 고정 미션의 참여 횟수·경험치를 유저별로 더한다 — 길드 ID 는 문자열로 비교한다")
        void mergesRegularAndPinned() {
            // given
            java.util.List<String> userIds = java.util.List.of("u1", "u2", "u3");
            java.util.List<Object[]> regular = new java.util.ArrayList<>();
            regular.add(new Object[] {"u1", 3L, 30L});
            regular.add(new Object[] {"u2", 1L, null});
            java.util.List<Object[]> pinned = new java.util.ArrayList<>();
            pinned.add(new Object[] {"u1", 2L, 45L});
            pinned.add(new Object[] {"u3", null, 7});
            when(missionExecutionRepository.sumGuildMissionParticipation("7", userIds, since))
                    .thenReturn(regular);
            // 고정 미션 인스턴스 날짜는 하루 여유를 둔다
            when(dailyMissionInstanceRepository.sumGuildMissionParticipation(
                            "7", userIds, since, java.time.LocalDate.of(2026, 9, 13)))
                    .thenReturn(pinned);

            // when
            java.util.Map<String, io.pinkspider.global.facade.dto.GuildMissionParticipationDto>
                    result = facadeService.getGuildMissionParticipation(7L, userIds, since);

            // then
            assertThat(result)
                    .containsOnlyKeys("u1", "u2", "u3")
                    .containsEntry(
                            "u1",
                            new io.pinkspider.global.facade.dto.GuildMissionParticipationDto(5, 75))
                    .containsEntry(
                            "u2",
                            new io.pinkspider.global.facade.dto.GuildMissionParticipationDto(1, 0))
                    .containsEntry(
                            "u3",
                            new io.pinkspider.global.facade.dto.GuildMissionParticipationDto(0, 7));
        }

        @Test
        @DisplayName("길드 ID·유저·기준 시각이 없으면 조회하지 않고 빈 맵")
        void emptyInput() {
            assertThat(
                            facadeService.getGuildMissionParticipation(
                                    null, java.util.List.of("u"), since))
                    .isEmpty();
            assertThat(facadeService.getGuildMissionParticipation(7L, null, since)).isEmpty();
            assertThat(facadeService.getGuildMissionParticipation(7L, java.util.List.of(), since))
                    .isEmpty();
            assertThat(facadeService.getGuildMissionParticipation(7L, java.util.List.of("u"), null))
                    .isEmpty();

            org.mockito.Mockito.verifyNoInteractions(
                    missionExecutionRepository, dailyMissionInstanceRepository);
        }
    }
}
