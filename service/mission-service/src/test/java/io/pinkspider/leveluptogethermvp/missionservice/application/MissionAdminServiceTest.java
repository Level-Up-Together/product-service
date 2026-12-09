package io.pinkspider.leveluptogethermvp.missionservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionAdminPageResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionAdminRequest;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionAdminResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionInterval;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionParticipationType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionSource;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.DailyMissionInstanceRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionExecutionRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class MissionAdminServiceTest {

    @Mock private MissionRepository missionRepository;

    @Mock private MissionExecutionRepository executionRepository;

    @Mock private DailyMissionInstanceRepository dailyMissionInstanceRepository;

    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private MissionAdminService service;

    private Mission createTestMission(Long id) {
        Mission mission =
                Mission.builder()
                        .title("테스트 미션")
                        .description("미션 설명")
                        .status(MissionStatus.OPEN)
                        .visibility(MissionVisibility.PUBLIC)
                        .type(MissionType.PERSONAL)
                        .source(MissionSource.SYSTEM)
                        .participationType(MissionParticipationType.DIRECT)
                        .missionInterval(MissionInterval.DAILY)
                        .creatorId("admin-1")
                        .expPerCompletion(10)
                        .bonusExpOnFullCompletion(50)
                        .guildExpPerCompletion(5)
                        .guildBonusExpOnFullCompletion(20)
                        .build();
        setId(mission, id);
        return mission;
    }

    private MissionAdminRequest createTestRequest() {
        return new MissionAdminRequest(
                "새 미션",
                "New Mission",
                null,
                null,
                null,
                "설명",
                "Description",
                null,
                null,
                null,
                "OPEN",
                "PUBLIC",
                "PERSONAL",
                "SYSTEM",
                "DIRECT",
                true,
                "admin-1",
                null,
                10,
                null,
                null,
                "DAILY",
                30,
                null,
                10,
                50,
                false,
                null,
                null,
                5,
                20);
    }

    @Nested
    @DisplayName("searchMissions 테스트")
    class SearchMissionsTest {

        @Test
        @DisplayName("키워드로 미션을 검색한다")
        void searchByKeyword() {
            // given
            Mission mission = createTestMission(1L);
            Pageable pageable = PageRequest.of(0, 10);
            when(missionRepository.searchMissionsAdmin(
                            any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(new PageImpl<>(List.of(mission)));

            // when
            MissionAdminPageResponse result =
                    service.searchMissions("테스트", null, null, null, null, null, null, pageable);

            // then
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("검색 조건 없이 전체 조회한다")
        void searchWithoutCriteria() {
            // given
            Mission mission = createTestMission(1L);
            Pageable pageable = PageRequest.of(0, 10);
            when(missionRepository.findAllByIsDeletedFalseOrderByCreatedAtDesc(pageable))
                    .thenReturn(new PageImpl<>(List.of(mission)));

            // when
            MissionAdminPageResponse result =
                    service.searchMissions(null, null, null, null, null, null, null, pageable);

            // then
            assertThat(result).isNotNull();
        }
    }

    @Nested
    @DisplayName("createMission 테스트")
    class CreateMissionTest {

        @Test
        @DisplayName("미션을 생성한다")
        void createMission() {
            // given
            MissionAdminRequest request = createTestRequest();
            Mission saved = createTestMission(1L);
            when(missionRepository.save(any(Mission.class))).thenReturn(saved);

            // when
            MissionAdminResponse result = service.createMission(request);

            // then
            assertThat(result).isNotNull();
            verify(missionRepository).save(any(Mission.class));
        }

        @Test
        @DisplayName("source가 null이면 SYSTEM으로 기본 설정된다")
        void defaultSource() {
            // given
            MissionAdminRequest request =
                    new MissionAdminRequest(
                            "미션",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            "OPEN",
                            "PUBLIC",
                            "PERSONAL",
                            null,
                            null,
                            null,
                            "admin-1",
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null);
            Mission saved = createTestMission(1L);
            when(missionRepository.save(any(Mission.class))).thenReturn(saved);

            // when
            MissionAdminResponse result = service.createMission(request);

            // then
            assertThat(result).isNotNull();
        }
    }

    @Nested
    @DisplayName("updateMission 테스트")
    class UpdateMissionTest {

        @Test
        @DisplayName("미션을 수정한다")
        void updateMission() {
            // given
            Mission existing = createTestMission(1L);
            MissionAdminRequest request = createTestRequest();
            when(missionRepository.findById(1L)).thenReturn(Optional.of(existing));
            when(missionRepository.save(any(Mission.class))).thenReturn(existing);

            // when
            MissionAdminResponse result = service.updateMission(1L, request);

            // then
            assertThat(result).isNotNull();
            verify(missionRepository).save(any(Mission.class));
            // LUT-947: 대표 제목·설명이 바뀌면 옛 번역문을 지운다
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.MISSION, 1L));
        }

        @Test
        @DisplayName("LUT-947: 대표 제목이 같아도 설명이 바뀌면 번역문을 지운다")
        void updateMission_descriptionChanged_invalidates() {
            Mission existing = createTestMission(1L);
            existing.setTitle("새 미션");
            when(missionRepository.findById(1L)).thenReturn(Optional.of(existing));
            when(missionRepository.save(any(Mission.class))).thenReturn(existing);

            service.updateMission(1L, createTestRequest());

            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.MISSION, 1L));
        }

        @Test
        @DisplayName("LUT-947: 대표 제목·설명이 그대로면 번역문을 지우지 않는다")
        void updateMission_sameText_keepsTranslations() {
            Mission existing = createTestMission(1L);
            existing.setTitle("새 미션");
            existing.setDescription("설명");
            when(missionRepository.findById(1L)).thenReturn(Optional.of(existing));
            when(missionRepository.save(any(Mission.class))).thenReturn(existing);

            service.updateMission(1L, createTestRequest());

            verify(eventPublisher, never()).publishEvent(any(TranslationInvalidatedEvent.class));
        }

        @Test
        @DisplayName("LUT-361: 수정 시 미완료 인스턴스의 스냅샷을 동기화한다")
        void updateMission_syncsIncompleteInstanceSnapshots() {
            // given
            Mission existing = createTestMission(1L);
            MissionAdminRequest request = createTestRequest();
            when(missionRepository.findById(1L)).thenReturn(Optional.of(existing));
            when(missionRepository.save(any(Mission.class))).thenReturn(existing);

            // when
            service.updateMission(1L, request);

            // then
            verify(dailyMissionInstanceRepository).syncSnapshotsFrom(existing);
        }

        @Test
        @DisplayName("존재하지 않는 미션은 예외를 발생시킨다")
        void throwsWhenNotFound() {
            when(missionRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateMission(999L, createTestRequest()))
                    .isInstanceOf(CustomException.class);
        }
    }

    @Nested
    @DisplayName("updateMissionStatus 테스트")
    class UpdateMissionStatusTest {

        @Test
        @DisplayName("미션 상태를 변경한다")
        void updateStatus() {
            Mission mission = createTestMission(1L);
            when(missionRepository.findById(1L)).thenReturn(Optional.of(mission));
            when(missionRepository.save(any(Mission.class))).thenReturn(mission);

            MissionAdminResponse result = service.updateMissionStatus(1L, "COMPLETED");

            assertThat(result).isNotNull();
        }
    }

    @Nested
    @DisplayName("deleteMission 테스트")
    class DeleteMissionTest {

        @Test
        @DisplayName("미션을 소프트 삭제한다")
        void deleteMission() {
            Mission mission = createTestMission(1L);
            when(missionRepository.findById(1L)).thenReturn(Optional.of(mission));

            service.deleteMission(1L);

            verify(missionRepository).save(any(Mission.class));
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.MISSION, 1L));
        }

        @Test
        @DisplayName("존재하지 않는 미션은 예외를 발생시킨다")
        void throwsWhenNotFound() {
            when(missionRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.deleteMission(999L))
                    .isInstanceOf(CustomException.class);
        }

        @Test
        @DisplayName("[QA-112] IN_PROGRESS daily_instance가 있으면 어드민도 삭제할 수 없다")
        void throwsWhenDailyInstanceInProgress() {
            Mission mission = createTestMission(1L);
            when(missionRepository.findById(1L)).thenReturn(Optional.of(mission));
            when(executionRepository.existsInProgressByMissionId(1L)).thenReturn(false);
            when(dailyMissionInstanceRepository.existsInProgressByMissionId(1L)).thenReturn(true);

            assertThatThrownBy(() -> service.deleteMission(1L))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.mission.cannot_delete_in_progress");
        }

        @Test
        @DisplayName("[QA-112] IN_PROGRESS execution이 있으면 어드민도 삭제할 수 없다")
        void throwsWhenExecutionInProgress() {
            Mission mission = createTestMission(1L);
            when(missionRepository.findById(1L)).thenReturn(Optional.of(mission));
            when(executionRepository.existsInProgressByMissionId(1L)).thenReturn(true);

            assertThatThrownBy(() -> service.deleteMission(1L))
                    .isInstanceOf(CustomException.class)
                    .hasMessageContaining("error.mission.cannot_delete_in_progress");
        }
    }

    @Nested
    @DisplayName("getMission 테스트")
    class GetMissionTest {

        @Test
        @DisplayName("미션을 조회한다")
        void getMission() {
            Mission mission = createTestMission(1L);
            when(missionRepository.findById(1L)).thenReturn(Optional.of(mission));

            MissionAdminResponse result = service.getMission(1L);

            assertThat(result).isNotNull();
        }
    }

    @Nested
    @DisplayName("getAllMissions 테스트")
    class GetAllMissionsTest {

        @Test
        @DisplayName("전체 미션을 조회한다")
        void getAllMissions() {
            when(missionRepository.findAll()).thenReturn(List.of(createTestMission(1L)));

            List<MissionAdminResponse> result = service.getAllMissions();

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    @DisplayName("getMissionsBySource 테스트")
    class GetMissionsBySourceTest {

        @Test
        @DisplayName("소스별 미션을 조회한다")
        void getMissionsBySource() {
            when(missionRepository.findBySource(MissionSource.SYSTEM))
                    .thenReturn(List.of(createTestMission(1L)));

            List<MissionAdminResponse> result = service.getMissionsBySource("SYSTEM");

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    @DisplayName("countBySource 테스트")
    class CountBySourceTest {

        @Test
        @DisplayName("소스별 미션 수를 반환한다")
        void countBySource() {
            when(missionRepository.countBySource(MissionSource.SYSTEM)).thenReturn(10L);

            Long result = service.countBySource("SYSTEM");

            assertThat(result).isEqualTo(10L);
        }
    }
}
