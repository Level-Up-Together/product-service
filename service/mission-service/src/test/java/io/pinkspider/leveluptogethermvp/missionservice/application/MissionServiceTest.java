package io.pinkspider.leveluptogethermvp.missionservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.enums.ReportTargetType;
import io.pinkspider.global.event.GuildMissionArrivedEvent;
import io.pinkspider.global.event.MissionStateChangedEvent;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionCreateRequest;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionTemplateResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionTemplate;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.RecommendedMission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionInterval;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionSource;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionParticipantRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionTemplateRepository;
import io.pinkspider.leveluptogethermvp.supportservice.report.application.ReportService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class MissionServiceTest {

    @Mock private MissionRepository missionRepository;

    @Mock private MissionParticipantRepository participantRepository;

    @Mock private MissionCategoryService missionCategoryService;

    @Mock private MissionParticipantService missionParticipantService;

    @Mock private GuildQueryFacade guildQueryFacadeService;

    @Mock private ApplicationEventPublisher eventPublisher;

    @Mock private MissionTemplateRepository missionTemplateRepository;

    @Mock private UserQueryFacade userQueryFacadeService;

    @Mock
    private io.pinkspider.leveluptogethermvp.missionservice.infrastructure
                    .MissionExecutionRepository
            executionRepository;

    @Mock
    private io.pinkspider.leveluptogethermvp.missionservice.infrastructure
                    .DailyMissionInstanceRepository
            dailyMissionInstanceRepository;

    @Mock private ReportService reportService;

    @Mock private MissionTranslator missionTranslator;

    @Captor private ArgumentCaptor<GuildMissionArrivedEvent> eventCaptor;

    @InjectMocks private MissionService missionService;

    private static final String TEST_USER_ID = "test-user-123";
    private static final String ADMIN_USER_ID = "admin-user-456";

    @Nested
    @DisplayName("미션 삭제 테스트")
    class DeleteMissionTest {

        @Test
        @DisplayName("미션 생성자가 DRAFT 상태의 미션을 삭제할 수 있다")
        void deleteMission_byCreator_draftStatus_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            missionService.deleteMission(missionId, TEST_USER_ID);

            // then
            verify(missionRepository).save(mission);
            assertThat(mission.getIsDeleted()).isTrue();
            assertThat(mission.getDeletedAt()).isNotNull();
            verify(missionParticipantService, never()).withdrawFromMission(anyLong(), anyString());
            // LUT-947: 지운 미션의 번역문을 지운다
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.MISSION, missionId));
        }

        @Test
        @DisplayName("미션 생성자가 OPEN 상태의 미션을 삭제할 수 있다")
        void deleteMission_byCreator_openStatus_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            missionService.deleteMission(missionId, TEST_USER_ID);

            // then
            verify(missionRepository).save(mission);
            assertThat(mission.getIsDeleted()).isTrue();
            assertThat(mission.getDeletedAt()).isNotNull();
        }

        @Test
        @DisplayName("미션 생성자가 IN_PROGRESS 상태의 미션을 삭제하면 예외가 발생한다")
        void deleteMission_byCreator_inProgressStatus_throwsException() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when & then
            assertThatThrownBy(() -> missionService.deleteMission(missionId, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("진행중인 미션은 삭제할 수 없습니다.");

            verify(missionRepository, never()).save(any());
        }

        @Test
        @DisplayName("시스템 미션 참여자가 미션을 삭제하면 참여 철회로 처리된다")
        void deleteMission_systemMissionParticipant_withdraws() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("시스템 미션")
                            .description("어드민이 만든 미션")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(ADMIN_USER_ID) // 어드민이 생성자
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.SYSTEM); // 시스템 미션

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            missionService.deleteMission(missionId, TEST_USER_ID); // 일반 사용자가 삭제 요청

            // then
            verify(missionRepository, never()).save(any());
            verify(missionParticipantService).withdrawFromMission(missionId, TEST_USER_ID);
        }

        @Test
        @DisplayName("[QA-112] 미션의 daily_instance가 IN_PROGRESS이면 생성자도 삭제할 수 없다")
        void deleteMission_byCreator_dailyInstanceInProgress_throwsException() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("옷개키기")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(executionRepository.existsInProgressByMissionId(missionId)).thenReturn(false);
            when(dailyMissionInstanceRepository.existsInProgressByMissionId(missionId))
                    .thenReturn(true);

            // when & then
            assertThatThrownBy(() -> missionService.deleteMission(missionId, TEST_USER_ID))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.cannot_delete_in_progress");

            verify(missionRepository, never()).save(any());
        }

        @Test
        @DisplayName("[QA-112] 미션의 execution이 IN_PROGRESS이면 생성자도 삭제할 수 없다")
        void deleteMission_byCreator_executionInProgress_throwsException() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("옷개키기")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(executionRepository.existsInProgressByMissionId(missionId)).thenReturn(true);

            // when & then
            assertThatThrownBy(() -> missionService.deleteMission(missionId, TEST_USER_ID))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.cannot_delete_in_progress");

            verify(missionRepository, never()).save(any());
        }

        @Test
        @DisplayName("[QA-112] 시스템 미션 참여자에게 IN_PROGRESS 인스턴스가 있으면 철회되지 않는다")
        void deleteMission_systemMission_userInProgress_throwsException() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("시스템 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(ADMIN_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.SYSTEM);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(executionRepository.existsInProgressByMissionIdAndUserId(missionId, TEST_USER_ID))
                    .thenReturn(false);
            when(dailyMissionInstanceRepository.existsInProgressByMissionIdAndUserId(
                            missionId, TEST_USER_ID))
                    .thenReturn(true);

            // when & then
            assertThatThrownBy(() -> missionService.deleteMission(missionId, TEST_USER_ID))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.cannot_withdraw_in_progress");

            verify(missionParticipantService, never()).withdrawFromMission(anyLong(), anyString());
        }

        @Test
        @DisplayName("시스템 미션의 생성자(어드민)가 삭제하면 미션 자체가 삭제된다")
        void deleteMission_systemMissionCreator_deletesMission() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("시스템 미션")
                            .description("어드민이 만든 미션")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(ADMIN_USER_ID) // 어드민이 생성자
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.SYSTEM);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            missionService.deleteMission(missionId, ADMIN_USER_ID); // 어드민(생성자)이 삭제 요청

            // then
            verify(missionRepository).save(mission);
            assertThat(mission.getIsDeleted()).isTrue();
            assertThat(mission.getDeletedAt()).isNotNull();
            verify(missionParticipantService, never()).withdrawFromMission(anyLong(), anyString());
        }

        @Test
        @DisplayName("일반 사용자 미션을 생성자가 아닌 사용자가 삭제하면 예외가 발생한다")
        void deleteMission_userMission_notCreator_throwsException() {
            // given
            Long missionId = 1L;
            String otherUserId = "other-user-789";
            Mission mission =
                    Mission.builder()
                            .title("다른 사용자 미션")
                            .description("다른 사용자가 만든 미션")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(otherUserId)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER); // 일반 사용자 미션

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when & then
            assertThatThrownBy(() -> missionService.deleteMission(missionId, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("미션 생성자 또는 길드 관리자만 이 작업을 수행할 수 있습니다.");

            verify(missionRepository, never()).save(any());
            verify(missionParticipantService, never()).withdrawFromMission(anyLong(), anyString());
        }

        @Test
        @DisplayName("존재하지 않는 미션을 삭제하면 예외가 발생한다")
        void deleteMission_notFound_throwsException() {
            // given
            Long missionId = 999L;

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> missionService.deleteMission(missionId, TEST_USER_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("미션을 찾을 수 없습니다");
        }

        @Test
        @DisplayName("미션 생성자가 COMPLETED 상태의 미션을 삭제할 수 있다")
        void deleteMission_byCreator_completedStatus_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("완료된 미션")
                            .description("설명")
                            .status(MissionStatus.COMPLETED)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            missionService.deleteMission(missionId, TEST_USER_ID);

            // then
            verify(missionRepository).save(mission);
            assertThat(mission.getIsDeleted()).isTrue();
            assertThat(mission.getDeletedAt()).isNotNull();
        }

        @Test
        @DisplayName("미션 생성자가 CANCELLED 상태의 미션을 삭제할 수 있다")
        void deleteMission_byCreator_cancelledStatus_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("취소된 미션")
                            .description("설명")
                            .status(MissionStatus.CANCELLED)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            missionService.deleteMission(missionId, TEST_USER_ID);

            // then
            verify(missionRepository).save(mission);
            assertThat(mission.getIsDeleted()).isTrue();
            assertThat(mission.getDeletedAt()).isNotNull();
        }
    }

    @Nested
    @DisplayName("미션 오픈 테스트")
    class OpenMissionTest {

        @Test
        @DisplayName("길드 미션 오픈 시 길드원 자동 참여 + 알림 이벤트가 발행된다")
        void openMission_guildMission_enrollsAndPublishesEvent() {
            // given
            Long missionId = 1L;
            Long guildId = 100L;
            String member1Id = "member-1";
            String member2Id = "member-2";

            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .description("길드 미션 설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(guildId.toString())
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            List<String> memberUserIds = List.of(TEST_USER_ID, member1Id, member2Id);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(guildQueryFacadeService.getActiveMemberUserIds(guildId)).thenReturn(memberUserIds);

            // when
            MissionResponse response = missionService.openMission(missionId, TEST_USER_ID);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(MissionStatus.OPEN);

            // 길드원 자동 참여 확인 (생성자 제외)
            verify(missionParticipantService).addGuildMemberAsParticipant(mission, member1Id);
            verify(missionParticipantService).addGuildMemberAsParticipant(mission, member2Id);
            verify(missionParticipantService, never())
                    .addGuildMemberAsParticipant(mission, TEST_USER_ID);

            // 이벤트 발행 확인 (상태 변경 + 길드 미션 알림)
            verify(eventPublisher).publishEvent(any(MissionStateChangedEvent.class));
            verify(eventPublisher).publishEvent(any(GuildMissionArrivedEvent.class));
        }

        @Test
        @DisplayName("개인 미션 오픈 시 길드원 알림/등록 로직이 호출되지 않는다")
        void openMission_personalMission_noGuildNotification() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("개인 미션")
                            .description("개인 미션 설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            MissionResponse response = missionService.openMission(missionId, TEST_USER_ID);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(MissionStatus.OPEN);

            // 길드 관련 로직이 호출되지 않음
            verify(guildQueryFacadeService, never()).getActiveMemberUserIds(anyLong());
            verify(eventPublisher, never()).publishEvent(any(GuildMissionArrivedEvent.class));
            verify(missionParticipantService, never())
                    .addGuildMemberAsParticipant(any(), anyString());
        }

        @Test
        @DisplayName("미션 생성자가 아닌 사용자가 미션을 오픈하면 예외가 발생한다")
        void openMission_notCreator_throwsException() {
            // given
            Long missionId = 1L;
            String otherUserId = "other-user-789";
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(otherUserId)
                            .build();
            setId(mission, missionId);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when & then
            assertThatThrownBy(() -> missionService.openMission(missionId, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("미션 생성자 또는 길드 관리자만 이 작업을 수행할 수 있습니다.");
        }

        @Test
        @DisplayName("길드 미션이지만 guildId가 null이면 알림/등록 로직이 호출되지 않는다")
        void openMission_guildMissionWithNullGuildId_noNotification() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .description("설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(null) // guildId가 null
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            MissionResponse response = missionService.openMission(missionId, TEST_USER_ID);

            // then
            assertThat(response).isNotNull();
            verify(guildQueryFacadeService, never()).getActiveMemberUserIds(anyLong());
            verify(eventPublisher, never()).publishEvent(any(GuildMissionArrivedEvent.class));
        }
    }

    @Nested
    @DisplayName("미션 생성 테스트")
    class CreateMissionTest {

        private MissionCategoryResponse createTestCategoryResponse(Long id) {
            return MissionCategoryResponse.builder().id(id).name("테스트 카테고리").isActive(true).build();
        }

        @Test
        @DisplayName("개인 미션을 성공적으로 생성한다")
        void createMission_personal_success() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("테스트 미션")
                            .description("테스트 설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .missionInterval(MissionInterval.DAILY)
                            .durationDays(7)
                            .build();

            Mission savedMission =
                    Mission.builder()
                            .title(request.getTitle())
                            .description(request.getDescription())
                            .status(MissionStatus.DRAFT)
                            .visibility(request.getVisibility())
                            .type(request.getType())
                            .source(MissionSource.USER)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(savedMission, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(savedMission);
            doNothing().when(missionParticipantService).addCreatorAsParticipant(any(), anyString());

            // when
            MissionResponse response = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getTitle()).isEqualTo("테스트 미션");
            verify(missionRepository).save(any(Mission.class));
        }

        @Test
        @DisplayName("카테고리가 있는 미션을 생성한다")
        void createMission_withCategory_success() {
            // given
            Long categoryId = 1L;
            MissionCategoryResponse categoryResponse = createTestCategoryResponse(categoryId);

            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("카테고리 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .categoryId(categoryId)
                            .missionInterval(MissionInterval.DAILY)
                            .build();

            Mission savedMission =
                    Mission.builder()
                            .title(request.getTitle())
                            .description(request.getDescription())
                            .status(MissionStatus.DRAFT)
                            .visibility(request.getVisibility())
                            .type(request.getType())
                            .source(MissionSource.USER)
                            .creatorId(TEST_USER_ID)
                            .categoryId(categoryId)
                            .categoryName("테스트 카테고리")
                            .build();
            setId(savedMission, 1L);

            when(missionCategoryService.getCategory(categoryId)).thenReturn(categoryResponse);
            when(missionRepository.save(any(Mission.class))).thenReturn(savedMission);

            // when
            MissionResponse response = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            verify(missionCategoryService).getCategory(categoryId);
        }

        @Test
        @DisplayName("길드 미션 생성 시 guildId가 없으면 예외가 발생한다")
        void createMission_guildMission_noGuildId_throwsException() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(null)
                            .build();

            // when & then
            assertThatThrownBy(() -> missionService.createMission(TEST_USER_ID, request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("길드 미션은 길드 ID가 필요합니다.");
        }

        @Test
        @DisplayName("존재하지 않는 카테고리로 미션 생성 시 예외가 발생한다")
        void createMission_invalidCategory_throwsException() {
            // given
            Long invalidCategoryId = 999L;
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .categoryId(invalidCategoryId)
                            .build();

            when(missionCategoryService.getCategory(invalidCategoryId))
                    .thenThrow(new IllegalArgumentException("존재하지 않는 카테고리입니다."));

            // when & then
            assertThatThrownBy(() -> missionService.createMission(TEST_USER_ID, request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("존재하지 않는 카테고리입니다");
        }

        @Test
        @DisplayName("비활성화된 카테고리로 미션 생성 시 예외가 발생한다")
        void createMission_inactiveCategory_throwsException() {
            // given
            Long categoryId = 1L;
            MissionCategoryResponse inactiveCategory =
                    MissionCategoryResponse.builder()
                            .id(categoryId)
                            .name("비활성 카테고리")
                            .isActive(false)
                            .build();

            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .categoryId(categoryId)
                            .build();

            when(missionCategoryService.getCategory(categoryId)).thenReturn(inactiveCategory);

            // when & then
            assertThatThrownBy(() -> missionService.createMission(TEST_USER_ID, request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("비활성화된 카테고리입니다.");
        }

        @Test
        @DisplayName("customCategory를 사용하여 미션을 생성한다")
        void createMission_withCustomCategory_success() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("커스텀 카테고리 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .customCategory("나만의 카테고리")
                            .build();

            Mission savedMission =
                    Mission.builder()
                            .title(request.getTitle())
                            .description(request.getDescription())
                            .status(MissionStatus.DRAFT)
                            .visibility(request.getVisibility())
                            .type(request.getType())
                            .source(MissionSource.USER)
                            .creatorId(TEST_USER_ID)
                            .customCategory("나만의 카테고리")
                            .build();
            setId(savedMission, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(savedMission);

            // when
            MissionResponse response = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            verify(missionCategoryService, never()).getCategory(any());
        }

        @Test
        @DisplayName("길드 미션 생성 시 guildId가 있으면 길드 이름을 조회한다")
        void createMission_guildMission_fetchesGuildName() {
            // given
            Long guildIdLong = 100L;
            String guildIdStr = "100";
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(guildIdStr)
                            .build();

            when(guildQueryFacadeService.getGuildName(guildIdLong)).thenReturn("테스트 길드");

            Mission savedMission =
                    Mission.builder()
                            .title(request.getTitle())
                            .description(request.getDescription())
                            .status(MissionStatus.DRAFT)
                            .visibility(request.getVisibility())
                            .type(request.getType())
                            .source(MissionSource.USER)
                            .creatorId(TEST_USER_ID)
                            .guildId(guildIdStr)
                            .guildName("테스트 길드")
                            .build();
            setId(savedMission, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(savedMission);

            // when
            MissionResponse response = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            verify(guildQueryFacadeService).getGuildName(guildIdLong);
        }

        @Test
        @DisplayName("길드 미션 생성 시 guildId가 숫자가 아니면 길드 이름 조회를 건너뛴다")
        void createMission_guildMission_invalidGuildId_skipsGuildName() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId("invalid-guild-id")
                            .build();

            Mission savedMission =
                    Mission.builder()
                            .title(request.getTitle())
                            .status(MissionStatus.DRAFT)
                            .visibility(request.getVisibility())
                            .type(request.getType())
                            .source(MissionSource.USER)
                            .creatorId(TEST_USER_ID)
                            .guildId("invalid-guild-id")
                            .build();
            setId(savedMission, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(savedMission);

            // when
            MissionResponse response = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            verify(guildQueryFacadeService, never()).getGuildName(any());
        }

        @Test
        @DisplayName("LUT-227: 길드 미션은 모집중(OPEN) 단계 없이 생성 즉시 IN_PROGRESS 상태다")
        void createMission_guildMission_startsInProgressImmediately() {
            // given
            Long guildIdLong = 100L;
            String guildIdStr = "100";
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .visibility(MissionVisibility.GUILD_ONLY)
                            .type(MissionType.GUILD)
                            .guildId(guildIdStr)
                            .build();

            when(guildQueryFacadeService.getGuildName(guildIdLong)).thenReturn("테스트 길드");

            Mission savedMission =
                    Mission.builder()
                            .title(request.getTitle())
                            .description(request.getDescription())
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(request.getVisibility())
                            .type(request.getType())
                            .source(MissionSource.USER)
                            .creatorId(TEST_USER_ID)
                            .guildId(guildIdStr)
                            .guildName("테스트 길드")
                            .build();
            setId(savedMission, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(savedMission);

            // when
            MissionResponse response = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(MissionStatus.IN_PROGRESS);

            // 저장 시점부터 IN_PROGRESS — open()/start() 전이 없이 초기 상태로 설정된다
            ArgumentCaptor<Mission> missionCaptor = ArgumentCaptor.forClass(Mission.class);
            verify(missionRepository).save(missionCaptor.capture());
            assertThat(missionCaptor.getValue().getStatus()).isEqualTo(MissionStatus.IN_PROGRESS);

            // 상태 히스토리는 생성(CREATE) 이벤트 1건만 발행된다 (OPEN 전환 이벤트 없음)
            ArgumentCaptor<MissionStateChangedEvent> eventCaptor =
                    ArgumentCaptor.forClass(MissionStateChangedEvent.class);
            verify(eventPublisher).publishEvent(eventCaptor.capture());
            assertThat(eventCaptor.getValue().toStatus()).isEqualTo(MissionStatus.IN_PROGRESS);
            assertThat(eventCaptor.getValue().triggerEvent()).isEqualTo("CREATE");
        }

        @Test
        @DisplayName("LUT-227: 길드 미션 생성 시점에 길드원 자동 참여와 도착 알림이 발송된다")
        void createMission_guildMission_enrollsAndNotifiesAtCreation() {
            // given
            Long guildIdLong = 100L;
            String guildIdStr = "100";
            String member1Id = "member-1";
            String member2Id = "member-2";
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .visibility(MissionVisibility.GUILD_ONLY)
                            .type(MissionType.GUILD)
                            .guildId(guildIdStr)
                            .build();

            when(guildQueryFacadeService.getGuildName(guildIdLong)).thenReturn("테스트 길드");
            when(guildQueryFacadeService.getActiveMemberUserIds(guildIdLong))
                    .thenReturn(List.of(TEST_USER_ID, member1Id, member2Id));

            Mission savedMission =
                    Mission.builder()
                            .title(request.getTitle())
                            .description(request.getDescription())
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(request.getVisibility())
                            .type(request.getType())
                            .source(MissionSource.USER)
                            .creatorId(TEST_USER_ID)
                            .guildId(guildIdStr)
                            .guildName("테스트 길드")
                            .build();
            setId(savedMission, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(savedMission);

            // when
            missionService.createMission(TEST_USER_ID, request);

            // then: 생성자를 제외한 길드원 자동 참여
            verify(missionParticipantService).addGuildMemberAsParticipant(savedMission, member1Id);
            verify(missionParticipantService).addGuildMemberAsParticipant(savedMission, member2Id);
            verify(missionParticipantService, never())
                    .addGuildMemberAsParticipant(savedMission, TEST_USER_ID);

            // 진행중 상태로 생성된 시점에 도착 알림 이벤트 발행
            verify(eventPublisher).publishEvent(any(GuildMissionArrivedEvent.class));
        }

        @Test
        @DisplayName("QA-185: PERSONAL 미션은 자동 OPEN 되지 않고 DRAFT 유지")
        void createMission_personalMission_remainsDraft() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("개인 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .build();

            Mission savedMission =
                    Mission.builder()
                            .title(request.getTitle())
                            .status(MissionStatus.DRAFT)
                            .visibility(request.getVisibility())
                            .type(request.getType())
                            .source(MissionSource.USER)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(savedMission, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(savedMission);

            // when
            missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(savedMission.getStatus()).isEqualTo(MissionStatus.DRAFT);
        }

        // ===== QA-138: PERSONAL 활성 미션 20개 보유 한도 (완료/이탈 미션은 카운트 제외) =====

        @Test
        @DisplayName("QA-138: PERSONAL 활성 미션 한도 도달 시 CustomException 발생")
        void createMission_personalAtLimit_throwsCustomException() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("한도 초과 미션")
                            .description("초과")
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .build();

            when(missionRepository.countActivePersonalByCreatorId(TEST_USER_ID))
                    .thenReturn((long) Mission.MAX_PERSONAL_MISSIONS_PER_USER);

            // when & then
            assertThatThrownBy(() -> missionService.createMission(TEST_USER_ID, request))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.creation_limit_exceeded");
            verify(missionRepository, never()).save(any(Mission.class));
        }

        @Test
        @DisplayName("QA-138: PERSONAL 활성 미션이 한도 미만일 때 생성 가능")
        void createMission_personalUnderLimit_succeeds() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("한도 내 미션")
                            .description("성공")
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .build();

            when(missionRepository.countActivePersonalByCreatorId(TEST_USER_ID))
                    .thenReturn((long) (Mission.MAX_PERSONAL_MISSIONS_PER_USER - 1));

            Mission saved =
                    Mission.builder()
                            .title(request.getTitle())
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .source(MissionSource.USER)
                            .status(MissionStatus.DRAFT)
                            .visibility(request.getVisibility())
                            .build();
            setId(saved, 1L);
            when(missionRepository.save(any(Mission.class))).thenReturn(saved);

            // when
            MissionResponse response = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            verify(missionRepository).save(any(Mission.class));
        }

        @Test
        @DisplayName("QA-138: 한도 상수는 20개로 고정")
        void maxPersonalMissionsConstant_is20() {
            assertThat(Mission.MAX_PERSONAL_MISSIONS_PER_USER).isEqualTo(20);
        }

        @Test
        @DisplayName("QA-138: 길드 미션은 활성 미션 한도와 무관하게 생성 가능 (카운트 쿼리 호출 안함)")
        void createMission_guildMission_skipsCountQuery() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("길드용")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId("100")
                            .build();

            Mission saved =
                    Mission.builder()
                            .title(request.getTitle())
                            .type(MissionType.GUILD)
                            .creatorId(TEST_USER_ID)
                            .source(MissionSource.USER)
                            .status(MissionStatus.DRAFT)
                            .visibility(request.getVisibility())
                            .guildId("100")
                            .build();
            setId(saved, 1L);
            when(missionRepository.save(any(Mission.class))).thenReturn(saved);
            when(guildQueryFacadeService.getGuildName(100L)).thenReturn("테스트 길드");

            // when
            MissionResponse response = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            verify(missionRepository, never()).countActivePersonalByCreatorId(anyString());
        }
    }

    @Nested
    @DisplayName("LUT-257: 길드 미션 생성 시 공개범위 강제 테스트")
    class ResolveGuildMissionVisibilityTest {

        @Test
        @DisplayName("공개 길드의 미션은 요청 visibility와 무관하게 PUBLIC으로 저장된다")
        void createMission_publicGuild_forcesVisibilityPublic() {
            // given
            String guildIdStr = "100";
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PRIVATE) // 요청은 비공개지만 무시되어야 함
                            .type(MissionType.GUILD)
                            .guildId(guildIdStr)
                            .build();

            when(guildQueryFacadeService.isGuildPublic(100L)).thenReturn(true);
            when(guildQueryFacadeService.getGuildName(100L)).thenReturn("공개 길드");
            when(missionRepository.save(any(Mission.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            missionService.createMission(TEST_USER_ID, request);

            // then
            ArgumentCaptor<Mission> missionCaptor = ArgumentCaptor.forClass(Mission.class);
            verify(missionRepository).save(missionCaptor.capture());
            assertThat(missionCaptor.getValue().getVisibility())
                    .isEqualTo(MissionVisibility.PUBLIC);
        }

        @Test
        @DisplayName("비공개 길드의 미션은 요청 visibility와 무관하게 PRIVATE으로 저장된다")
        void createMission_privateGuild_forcesVisibilityPrivate() {
            // given
            String guildIdStr = "200";
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC) // 요청은 공개지만 무시되어야 함
                            .type(MissionType.GUILD)
                            .guildId(guildIdStr)
                            .build();

            when(guildQueryFacadeService.isGuildPublic(200L)).thenReturn(false);
            when(guildQueryFacadeService.getGuildName(200L)).thenReturn("비공개 길드");
            when(missionRepository.save(any(Mission.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            missionService.createMission(TEST_USER_ID, request);

            // then
            ArgumentCaptor<Mission> missionCaptor = ArgumentCaptor.forClass(Mission.class);
            verify(missionRepository).save(missionCaptor.capture());
            assertThat(missionCaptor.getValue().getVisibility())
                    .isEqualTo(MissionVisibility.PRIVATE);
        }

        @Test
        @DisplayName("guildId 파싱 실패 시 PRIVATE으로 저장된다")
        void createMission_invalidGuildId_forcesVisibilityPrivate() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId("invalid-guild-id")
                            .build();

            when(missionRepository.save(any(Mission.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            missionService.createMission(TEST_USER_ID, request);

            // then
            ArgumentCaptor<Mission> missionCaptor = ArgumentCaptor.forClass(Mission.class);
            verify(missionRepository).save(missionCaptor.capture());
            assertThat(missionCaptor.getValue().getVisibility())
                    .isEqualTo(MissionVisibility.PRIVATE);
            verify(guildQueryFacadeService, never()).isGuildPublic(any());
        }

        @Test
        @DisplayName("개인 미션은 길드 공개여부와 무관하게 요청한 visibility를 그대로 사용한다")
        void createMission_personalMission_keepsRequestedVisibility() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("개인 미션")
                            .description("설명")
                            .visibility(MissionVisibility.FRIENDS_ONLY)
                            .type(MissionType.PERSONAL)
                            .build();

            when(missionRepository.save(any(Mission.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            missionService.createMission(TEST_USER_ID, request);

            // then
            ArgumentCaptor<Mission> missionCaptor = ArgumentCaptor.forClass(Mission.class);
            verify(missionRepository).save(missionCaptor.capture());
            assertThat(missionCaptor.getValue().getVisibility())
                    .isEqualTo(MissionVisibility.FRIENDS_ONLY);
            verify(guildQueryFacadeService, never()).isGuildPublic(any());
        }
    }

    @Nested
    @DisplayName("미션 조회 테스트")
    class GetMissionTest {

        @Test
        @DisplayName("미션을 조회한다")
        void getMission_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(participantRepository.countActiveParticipants(missionId)).thenReturn(5L);

            // when
            MissionResponse response = missionService.getMission(missionId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getTitle()).isEqualTo("테스트 미션");
            verify(participantRepository).countActiveParticipants(missionId);
        }

        @Test
        @DisplayName("존재하지 않는 미션 조회 시 예외가 발생한다")
        void getMission_notFound_throwsException() {
            // given
            Long missionId = 999L;
            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> missionService.getMission(missionId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("미션을 찾을 수 없습니다");
        }
    }

    @Nested
    @DisplayName("미션 시작 테스트")
    class StartMissionTest {

        @Test
        @DisplayName("미션을 시작한다")
        void startMission_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            MissionResponse response = missionService.startMission(missionId, TEST_USER_ID);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(MissionStatus.IN_PROGRESS);
        }

        @Test
        @DisplayName("미션 생성자가 아닌 사용자가 미션을 시작하면 예외가 발생한다")
        void startMission_notCreator_throwsException() {
            // given
            Long missionId = 1L;
            String otherUserId = "other-user";
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(otherUserId)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when & then
            assertThatThrownBy(() -> missionService.startMission(missionId, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("미션 취소 테스트")
    class CancelMissionTest {

        @Test
        @DisplayName("미션을 취소한다")
        void cancelMission_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            MissionResponse response = missionService.cancelMission(missionId, TEST_USER_ID);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(MissionStatus.CANCELLED);
        }

        @Test
        @DisplayName("미션 생성자가 아닌 사용자가 미션을 취소하면 예외가 발생한다")
        void cancelMission_notCreator_throwsException() {
            // given
            Long missionId = 1L;
            String otherUserId = "other-user";
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(otherUserId)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when & then
            assertThatThrownBy(() -> missionService.cancelMission(missionId, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("내 미션 조회 테스트")
    class GetMyMissionsTest {

        @Test
        @DisplayName("사용자가 참여중인 미션 목록을 조회한다")
        void getMyMissions_success() {
            // given
            Mission mission1 =
                    Mission.builder()
                            .title("미션1")
                            .description("설명1")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission1, 1L);

            Mission mission2 =
                    Mission.builder()
                            .title("미션2")
                            .description("설명2")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission2, 2L);

            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(mission1, mission2));

            // when
            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID);

            // then
            assertThat(result).hasSize(2);
            verify(missionRepository).findByParticipantUserIdSorted(TEST_USER_ID);
        }

        @Test
        @DisplayName("LUT-915: 내 목록에 섞인 남의 미션(길드 미션)만 번역에 넘긴다 — 내가 만든 미션은 넘기지 않는다")
        @SuppressWarnings("unchecked")
        void getMyMissions_translatesOthersMissionsOnly() {
            Mission mine =
                    Mission.builder()
                            .title("내 미션")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mine, 1L);
            Mission guildMission =
                    Mission.builder()
                            .title("朝のランニング")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.GUILD_ONLY)
                            .type(MissionType.GUILD)
                            .creatorId("guild-master")
                            .guildId("12")
                            .guildName("朝活クラブ")
                            .build();
            setId(guildMission, 2L);
            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(mine, guildMission));

            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID, "ko");

            org.mockito.ArgumentCaptor<java.util.Collection<Mission>> sent =
                    org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
            verify(missionTranslator).apply(sent.capture(), eq(result), eq(TEST_USER_ID), eq("ko"));
            assertThat(sent.getValue()).containsExactly(guildMission);
        }

        @Test
        @DisplayName("LUT-915: 전부 내가 만든 미션이면 번역을 부르지 않고, 번역이 실패해도 목록은 그대로 응답한다")
        void getMyMissions_ownOnlyOrTranslationFailure() {
            Mission mine =
                    Mission.builder()
                            .title("내 미션")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mine, 1L);
            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(mine));

            assertThat(missionService.getMyMissions(TEST_USER_ID, "ko")).hasSize(1);
            verify(missionTranslator, never()).apply(any(), any(), any(), any());

            Mission others =
                    Mission.builder()
                            .title("朝のランニング")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.GUILD_ONLY)
                            .type(MissionType.GUILD)
                            .creatorId("guild-master")
                            .build();
            setId(others, 2L);
            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(mine, others));
            org.mockito.Mockito.doThrow(new RuntimeException("번역 캐시 조회 실패"))
                    .when(missionTranslator)
                    .apply(any(), any(), any(), any());

            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID, "ko");

            assertThat(result).hasSize(2);
            assertThat(result.get(1).getTranslation()).isNull();
        }

        @Test
        @DisplayName("참여중인 미션이 없으면 빈 목록을 반환한다")
        void getMyMissions_empty() {
            // given
            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("공개 미션 조회 테스트")
    class GetPublicOpenMissionsTest {

        @Test
        @DisplayName("공개 모집중 미션 목록을 조회한다")
        void getPublicOpenMissions_success() {
            // given
            Mission mission =
                    Mission.builder()
                            .title("공개 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, 1L);

            org.springframework.data.domain.Pageable pageable =
                    org.springframework.data.domain.PageRequest.of(0, 10);
            org.springframework.data.domain.Page<Mission> page =
                    new org.springframework.data.domain.PageImpl<>(List.of(mission));

            when(missionRepository.findOpenPublicMissions(pageable)).thenReturn(page);

            // when
            org.springframework.data.domain.Page<MissionResponse> result =
                    missionService.getPublicOpenMissions(pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            verify(missionRepository).findOpenPublicMissions(pageable);
        }
    }

    @Nested
    @DisplayName("길드 미션 조회 테스트")
    class GetGuildMissionsTest {

        @Test
        @DisplayName("길드 미션 목록을 조회한다")
        void getGuildMissions_success() {
            // given
            String guildId = "100";
            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(guildId)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, 1L);

            // QA-175: 길드 미션 목록은 OPEN/IN_PROGRESS/COMPLETED 노출 (CANCELLED 제외)
            List<MissionStatus> guildListStatuses =
                    List.of(MissionStatus.OPEN, MissionStatus.IN_PROGRESS, MissionStatus.COMPLETED);

            when(missionRepository.findGuildMissions(guildId, guildListStatuses))
                    .thenReturn(List.of(mission));

            // when
            List<MissionResponse> result = missionService.getGuildMissions(guildId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTitle()).isEqualTo("길드 미션");
        }
    }

    @Nested
    @DisplayName("시스템 미션 조회 테스트")
    class GetSystemMissionsTest {

        @Test
        @DisplayName("시스템 미션 템플릿 목록을 조회한다")
        void getSystemMissions_success() {
            // given
            MissionTemplate template =
                    MissionTemplate.builder()
                            .title("시스템 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .source(MissionSource.SYSTEM)
                            .build();
            setId(template, 1L);

            org.springframework.data.domain.Pageable pageable =
                    org.springframework.data.domain.PageRequest.of(0, 10);
            org.springframework.data.domain.Page<MissionTemplate> page =
                    new org.springframework.data.domain.PageImpl<>(List.of(template));

            when(missionTemplateRepository.findPublicTemplates(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, pageable))
                    .thenReturn(page);

            // when
            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissions(null, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
        }

        @Test
        @DisplayName("카테고리별 시스템 미션 템플릿을 조회한다")
        void getSystemMissionsByCategory_success() {
            // given
            Long categoryId = 1L;
            MissionTemplate template =
                    MissionTemplate.builder()
                            .title("카테고리 시스템 미션")
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .source(MissionSource.SYSTEM)
                            .build();
            setId(template, 1L);

            org.springframework.data.domain.Pageable pageable =
                    org.springframework.data.domain.PageRequest.of(0, 10);
            org.springframework.data.domain.Page<MissionTemplate> page =
                    new org.springframework.data.domain.PageImpl<>(List.of(template));

            when(missionTemplateRepository.findPublicTemplatesByCategory(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, categoryId, pageable))
                    .thenReturn(page);

            // when
            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissionsByCategory(null, categoryId, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("LUT-255 다국어(locale) 조회 테스트")
    class LocalizationTest {

        private MissionTemplate localizedTemplate() {
            MissionTemplate template =
                    MissionTemplate.builder()
                            .title("아침 운동")
                            .titleEn("Morning Exercise")
                            .description("아침에 운동하기")
                            .descriptionEn("Exercise in the morning")
                            .visibility(MissionVisibility.PUBLIC)
                            .source(MissionSource.SYSTEM)
                            .categoryId(10L)
                            .categoryName("운동")
                            .build();
            setId(template, 1L);
            return template;
        }

        private MissionCategoryResponse exerciseCategory() {
            return MissionCategoryResponse.builder().id(10L).name("운동").nameEn("Exercise").build();
        }

        @Test
        @DisplayName("미션북: locale=en이면 템플릿 title/description/categoryName이 영어로 반환된다")
        void getSystemMissions_localeEn_returnsEnglish() {
            // given
            org.springframework.data.domain.Pageable pageable =
                    org.springframework.data.domain.PageRequest.of(0, 10);
            when(missionTemplateRepository.findPublicTemplates(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, pageable))
                    .thenReturn(
                            new org.springframework.data.domain.PageImpl<>(
                                    List.of(localizedTemplate())));
            when(missionCategoryService.getCategoriesByIds(List.of(10L)))
                    .thenReturn(List.of(exerciseCategory()));

            // when
            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissions(null, pageable, "en");

            // then
            MissionTemplateResponse response = result.getContent().get(0);
            assertThat(response.getTitle()).isEqualTo("Morning Exercise");
            assertThat(response.getDescription()).isEqualTo("Exercise in the morning");
            assertThat(response.getCategoryName()).isEqualTo("Exercise");
            // raw 다국어 필드는 그대로 유지
            assertThat(response.getTitleEn()).isEqualTo("Morning Exercise");
        }

        @Test
        @DisplayName("미션북: locale이 없으면(기존 시그니처) 한국어가 유지되고 meta 조회를 생략한다")
        void getSystemMissions_noLocale_returnsKorean() {
            // given
            org.springframework.data.domain.Pageable pageable =
                    org.springframework.data.domain.PageRequest.of(0, 10);
            when(missionTemplateRepository.findPublicTemplates(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, pageable))
                    .thenReturn(
                            new org.springframework.data.domain.PageImpl<>(
                                    List.of(localizedTemplate())));

            // when
            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissions(null, pageable);

            // then
            MissionTemplateResponse response = result.getContent().get(0);
            assertThat(response.getTitle()).isEqualTo("아침 운동");
            assertThat(response.getCategoryName()).isEqualTo("운동");
            verify(missionCategoryService, never()).getCategoriesByIds(any());
        }

        @Test
        @DisplayName("미션북 카테고리별: locale=en이면 영어로 반환된다")
        void getSystemMissionsByCategory_localeEn_returnsEnglish() {
            // given
            org.springframework.data.domain.Pageable pageable =
                    org.springframework.data.domain.PageRequest.of(0, 10);
            when(missionTemplateRepository.findPublicTemplatesByCategory(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, 10L, pageable))
                    .thenReturn(
                            new org.springframework.data.domain.PageImpl<>(
                                    List.of(localizedTemplate())));
            when(missionCategoryService.getCategoriesByIds(List.of(10L)))
                    .thenReturn(List.of(exerciseCategory()));

            // when
            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissionsByCategory(null, 10L, pageable, "en");

            // then
            MissionTemplateResponse response = result.getContent().get(0);
            assertThat(response.getTitle()).isEqualTo("Morning Exercise");
            assertThat(response.getCategoryName()).isEqualTo("Exercise");
        }

        @Test
        @DisplayName("나의미션: locale=en이면 title/categoryName이 영어로, 번역 없는 미션은 한국어 fallback")
        void getMyMissions_localeEn_returnsEnglishWithFallback() {
            // given
            Mission systemMission =
                    Mission.builder()
                            .title("아침 운동")
                            .titleEn("Morning Exercise")
                            .description("아침에 운동하기")
                            .descriptionEn("Exercise in the morning")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .categoryId(10L)
                            .categoryName("운동")
                            .build();
            setId(systemMission, 1L);

            // 유저가 직접 만든 미션 (title_en 없음)
            Mission userMission =
                    Mission.builder()
                            .title("내가 만든 미션")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PRIVATE)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(userMission, 2L);

            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(systemMission, userMission));
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.MISSION), any()))
                    .thenReturn(Map.of());
            when(missionCategoryService.getCategoriesByIds(List.of(10L)))
                    .thenReturn(List.of(exerciseCategory()));

            // when
            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID, "en");

            // then
            assertThat(result.get(0).getTitle()).isEqualTo("Morning Exercise");
            assertThat(result.get(0).getCategoryName()).isEqualTo("Exercise");
            assertThat(result.get(1).getTitle()).isEqualTo("내가 만든 미션");
            assertThat(result.get(1).getCategoryName()).isNull();
        }

        @Test
        @DisplayName("나의미션: locale이 없으면(기존 시그니처) 한국어가 유지된다")
        void getMyMissions_noLocale_returnsKorean() {
            // given
            Mission mission =
                    Mission.builder()
                            .title("아침 운동")
                            .titleEn("Morning Exercise")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .categoryId(10L)
                            .categoryName("운동")
                            .build();
            setId(mission, 1L);

            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(mission));
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.MISSION), any()))
                    .thenReturn(Map.of());

            // when
            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID);

            // then
            assertThat(result.get(0).getTitle()).isEqualTo("아침 운동");
            assertThat(result.get(0).getCategoryName()).isEqualTo("운동");
            verify(missionCategoryService, never()).getCategoriesByIds(any());
        }

        @Test
        @DisplayName("미션 상세: locale=en이면 title/categoryName이 영어로 반환된다")
        void getMission_localeEn_returnsEnglish() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("아침 운동")
                            .titleEn("Morning Exercise")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .categoryId(10L)
                            .categoryName("운동")
                            .build();
            setId(mission, missionId);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(participantRepository.countActiveParticipants(missionId)).thenReturn(5L);
            when(missionCategoryService.getCategoriesByIds(List.of(10L)))
                    .thenReturn(List.of(exerciseCategory()));

            // when
            MissionResponse response = missionService.getMission(missionId, "en");

            // then
            assertThat(response.getTitle()).isEqualTo("Morning Exercise");
            assertThat(response.getCategoryName()).isEqualTo("Exercise");
        }

        @Test
        @DisplayName("meta 카테고리 조회 실패 시 스냅샷 한국어 categoryName이 유지된다")
        void getMyMissions_categoryLookupFails_fallbackToSnapshot() {
            // given
            Mission mission =
                    Mission.builder()
                            .title("아침 운동")
                            .titleEn("Morning Exercise")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .categoryId(10L)
                            .categoryName("운동")
                            .build();
            setId(mission, 1L);

            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(mission));
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.MISSION), any()))
                    .thenReturn(Map.of());
            when(missionCategoryService.getCategoriesByIds(List.of(10L)))
                    .thenThrow(new RuntimeException("meta down"));

            // when
            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID, "en");

            // then
            assertThat(result.get(0).getTitle()).isEqualTo("Morning Exercise");
            assertThat(result.get(0).getCategoryName()).isEqualTo("운동");
        }
    }

    @Nested
    @DisplayName("미션 수정 테스트")
    class UpdateMissionTest {

        @Test
        @DisplayName("DRAFT 상태의 미션을 수정한다")
        void updateMission_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("원래 제목")
                            .description("원래 설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .title("수정된 제목")
                                    .description("수정된 설명")
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            MissionResponse response =
                    missionService.updateMission(missionId, TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            assertThat(mission.getTitle()).isEqualTo("수정된 제목");
            assertThat(mission.getDescription()).isEqualTo("수정된 설명");
            // LUT-947: 제목·설명이 바뀌면 옛 번역문을 지운다
            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.MISSION, missionId));
        }

        @Test
        @DisplayName("LUT-947: 제목이 그대로이고 설명을 보내지 않으면 번역문을 지우지 않는다")
        void updateMission_sameText_keepsTranslations() {
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("원래 제목")
                            .description("원래 설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);
            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            missionService.updateMission(
                    missionId,
                    TEST_USER_ID,
                    io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                            .builder()
                            .title("원래 제목")
                            .description("원래 설명")
                            .build());

            verify(eventPublisher, never()).publishEvent(any(TranslationInvalidatedEvent.class));
        }

        @Test
        @DisplayName("LUT-947: 설명만 바뀌어도 번역문을 지운다")
        void updateMission_descriptionOnly_invalidates() {
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("원래 제목")
                            .description("원래 설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);
            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            missionService.updateMission(
                    missionId,
                    TEST_USER_ID,
                    io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                            .builder()
                            .description("바뀐 설명")
                            .build());

            verify(eventPublisher)
                    .publishEvent(TranslationInvalidatedEvent.of(ContentType.MISSION, missionId));
        }

        @Test
        @DisplayName("LUT-361: 미션 수정 시 미완료 인스턴스의 스냅샷을 새 값으로 동기화한다")
        void updateMission_syncsIncompleteInstanceSnapshots() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("원래 제목")
                            .description("원래 설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .expPerCompletion(10)
                            .targetDurationMinutes(30)
                            .bonusExpOnFullCompletion(5)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .title("수정된 제목")
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(dailyMissionInstanceRepository.syncSnapshotsFrom(any(Mission.class)))
                    .thenCallRealMethod();

            // when
            missionService.updateMission(missionId, TEST_USER_ID, request);

            // then: 새 제목을 포함한 스냅샷 전체가 미완료(PENDING/IN_PROGRESS) 인스턴스에 반영된다
            verify(dailyMissionInstanceRepository)
                    .syncSnapshotsForIncompleteInstances(
                            missionId, "수정된 제목", "원래 설명", null, null, 10, 30, 5);
        }

        @Test
        @DisplayName("LUT-282: 리마인더 시각·요일을 설정한다 (진행중 상태에서도 가능)")
        void updateMission_setReminder_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .reminderHour(9)
                                    .reminderMinute(30)
                                    .reminderDaysOfWeek(
                                            java.util.List.of(
                                                    java.time.DayOfWeek.WEDNESDAY,
                                                    java.time.DayOfWeek.MONDAY))
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            MissionResponse response =
                    missionService.updateMission(missionId, TEST_USER_ID, request);

            // then: 요일은 정렬·중복 제거된 CSV 로 저장, 분(LUT-295)은 그대로 반영
            assertThat(response.getReminderHour()).isEqualTo(9);
            assertThat(response.getReminderMinute()).isEqualTo(30);
            assertThat(mission.getReminderHour()).isEqualTo(9);
            assertThat(mission.getReminderMinute()).isEqualTo(30);
            assertThat(mission.getReminderDaysOfWeek()).isEqualTo("MONDAY,WEDNESDAY");
            assertThat(mission.getReminderDaysOfWeekList())
                    .containsExactly(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.WEDNESDAY);
        }

        @Test
        @DisplayName("LUT-295: 리마인더 분 미지정·비정상 값은 0으로 정규화된다")
        void updateMission_reminderMinute_normalized() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .reminderHour(9)
                                    .reminderDaysOfWeek(
                                            java.util.List.of(java.time.DayOfWeek.MONDAY))
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when: 분 미지정
            missionService.updateMission(missionId, TEST_USER_ID, request);

            // then: 0으로 저장
            assertThat(mission.getReminderMinute()).isEqualTo(0);

            // when: 30 이외 값은 0으로 정규화 (30분 격자 스케줄러와 1:1)
            mission.updateReminder(9, 15, java.util.List.of(java.time.DayOfWeek.MONDAY));

            // then
            assertThat(mission.getReminderMinute()).isEqualTo(0);
        }

        @Test
        @DisplayName("LUT-282: clearReminder=true면 리마인더가 해제된다")
        void updateMission_clearReminder_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);
            mission.updateReminder(9, 0, java.util.List.of(java.time.DayOfWeek.MONDAY));

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .clearReminder(true)
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            missionService.updateMission(missionId, TEST_USER_ID, request);

            // then
            assertThat(mission.getReminderHour()).isNull();
            assertThat(mission.getReminderMinute()).isNull();
            assertThat(mission.getReminderDaysOfWeek()).isNull();
            assertThat(mission.getReminderDaysOfWeekList()).isEmpty();
        }

        @Test
        @DisplayName("LUT-257: OPEN 상태의 미션은 안전 필드(제목)만 반영되어 수정된다")
        void updateMission_openStatus_appliesSafeFieldOnly() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .title("수정된 제목")
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            MissionResponse response =
                    missionService.updateMission(missionId, TEST_USER_ID, request);

            // then: 완료/취소가 아니므로 예외 없이 수정되고, 안전 필드(제목)는 반영된다
            assertThat(response).isNotNull();
            assertThat(mission.getTitle()).isEqualTo("수정된 제목");
        }

        @Test
        @DisplayName("LUT-257: OPEN 상태의 미션은 기간·경험치·인원 필드가 무시된다")
        void updateMission_openStatus_ignoresUnsafeFields() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            Integer originalMaxParticipants = mission.getMaxParticipants();
            MissionInterval originalInterval = mission.getMissionInterval();
            Integer originalDurationMinutes = mission.getDurationMinutes();
            Integer originalExpPerCompletion = mission.getExpPerCompletion();
            Integer originalBonusExp = mission.getBonusExpOnFullCompletion();

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .maxParticipants(5)
                                    .startAt(java.time.LocalDateTime.now())
                                    .endAt(java.time.LocalDateTime.now().plusDays(7))
                                    .missionInterval(MissionInterval.WEEKLY)
                                    .durationDays(10)
                                    .durationMinutes(30)
                                    .expPerCompletion(99)
                                    .bonusExpOnFullCompletion(99)
                                    .targetDurationMinutes(15)
                                    .dailyExecutionLimit(3)
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            missionService.updateMission(missionId, TEST_USER_ID, request);

            // then: 모집중/진행중 상태에서는 기간·경험치·인원 필드가 반영되지 않는다
            assertThat(mission.getMaxParticipants()).isEqualTo(originalMaxParticipants);
            assertThat(mission.getStartAt()).isNull();
            assertThat(mission.getEndAt()).isNull();
            assertThat(mission.getMissionInterval()).isEqualTo(originalInterval);
            assertThat(mission.getDurationDays()).isNull();
            assertThat(mission.getDurationMinutes()).isEqualTo(originalDurationMinutes);
            assertThat(mission.getExpPerCompletion()).isEqualTo(originalExpPerCompletion);
            assertThat(mission.getBonusExpOnFullCompletion()).isEqualTo(originalBonusExp);
            assertThat(mission.getTargetDurationMinutes()).isNull();
            assertThat(mission.getDailyExecutionLimit()).isNull();
        }

        @Test
        @DisplayName("LUT-257: COMPLETED 상태의 미션을 수정하면 예외가 발생한다")
        void updateMission_completedStatus_throwsException() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.COMPLETED)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .title("수정된 제목")
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when & then
            assertThatThrownBy(() -> missionService.updateMission(missionId, TEST_USER_ID, request))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("완료되거나 취소된 미션은 수정할 수 없습니다.");
        }

        @Test
        @DisplayName("LUT-257: CANCELLED 상태의 미션을 수정하면 예외가 발생한다")
        void updateMission_cancelledStatus_throwsException() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.CANCELLED)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .title("수정된 제목")
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when & then
            assertThatThrownBy(() -> missionService.updateMission(missionId, TEST_USER_ID, request))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("완료되거나 취소된 미션은 수정할 수 없습니다.");
        }

        @Test
        @DisplayName("LUT-257: 길드 미션은 수정 요청에 visibility가 있어도 무시된다")
        void updateMission_guildMission_visibilityChangeIgnored() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .description("설명")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId("100")
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .visibility(MissionVisibility.PRIVATE)
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            missionService.updateMission(missionId, TEST_USER_ID, request);

            // then: 길드 미션의 공개범위는 길드 공개여부로 강제되므로 요청이 무시된다
            assertThat(mission.getVisibility()).isEqualTo(MissionVisibility.PUBLIC);
        }

        @Test
        @DisplayName("미션 생성자가 아닌 사용자가 수정하면 예외가 발생한다")
        void updateMission_notCreator_throwsException() {
            // given
            Long missionId = 1L;
            String otherUserId = "other-user";
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(otherUserId)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .title("수정된 제목")
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when & then
            assertThatThrownBy(() -> missionService.updateMission(missionId, TEST_USER_ID, request))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("카테고리를 포함하여 미션을 수정한다")
        void updateMission_withCategory_success() {
            // given
            Long missionId = 1L;
            Long categoryId = 2L;
            Mission mission =
                    Mission.builder()
                            .title("원래 제목")
                            .description("원래 설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            MissionCategoryResponse categoryResponse =
                    MissionCategoryResponse.builder()
                            .id(categoryId)
                            .name("새 카테고리")
                            .isActive(true)
                            .build();

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .categoryId(categoryId)
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(missionCategoryService.getCategory(categoryId)).thenReturn(categoryResponse);

            // when
            MissionResponse response =
                    missionService.updateMission(missionId, TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            verify(missionCategoryService).getCategory(categoryId);
        }

        @Test
        @DisplayName("카테고리를 제거하여 미션을 수정한다")
        void updateMission_clearCategory_success() {
            // given
            Long missionId = 1L;

            Mission mission =
                    Mission.builder()
                            .title("원래 제목")
                            .description("원래 설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .categoryId(1L)
                            .categoryName("기존 카테고리")
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .clearCategory(true)
                                    .build();

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            MissionResponse response =
                    missionService.updateMission(missionId, TEST_USER_ID, request);

            // then
            assertThat(response).isNotNull();
            assertThat(mission.getCategoryId()).isNull();
            assertThat(mission.getCategoryName()).isNull();
        }
    }

    @Nested
    @DisplayName("미션 완료 테스트")
    class CompleteMissionTest {

        @Test
        @DisplayName("미션을 완료한다")
        void completeMission_success() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when
            MissionResponse response = missionService.completeMission(missionId, TEST_USER_ID);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(MissionStatus.COMPLETED);
        }

        @Test
        @DisplayName("미션 생성자가 아닌 사용자가 미션을 완료하면 예외가 발생한다")
        void completeMission_notCreator_throwsException() {
            // given
            Long missionId = 1L;
            String otherUserId = "other-user";
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(otherUserId)
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));

            // when & then
            assertThatThrownBy(() -> missionService.completeMission(missionId, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("길드 관리자 권한 테스트")
    class GuildAdminPermissionTest {

        @Test
        @DisplayName("길드 관리자가 길드 미션을 삭제할 수 있다")
        void deleteMission_guildAdmin_success() {
            // given
            Long missionId = 1L;
            Long guildId = 100L;
            String guildMasterId = "guild-master";
            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(guildId.toString())
                            .creatorId("other-creator")
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.global.facade.dto.GuildPermissionCheck permissionCheck =
                    new io.pinkspider.global.facade.dto.GuildPermissionCheck(true, true, false);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(guildQueryFacadeService.checkPermissions(guildId, guildMasterId))
                    .thenReturn(permissionCheck);

            // when
            missionService.deleteMission(missionId, guildMasterId);

            // then
            verify(missionRepository).save(mission);
            assertThat(mission.getIsDeleted()).isTrue();
            assertThat(mission.getDeletedAt()).isNotNull();
        }

        @Test
        @DisplayName("[QA-175] 길드 관리자는 진행 중인 길드 미션을 삭제할 수 있다")
        void deleteMission_guildAdmin_inProgress_success() {
            // given
            Long missionId = 1L;
            Long guildId = 100L;
            String guildMasterId = "guild-master";
            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .description("설명")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(guildId.toString())
                            .creatorId("other-creator")
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.global.facade.dto.GuildPermissionCheck permissionCheck =
                    new io.pinkspider.global.facade.dto.GuildPermissionCheck(true, true, false);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(guildQueryFacadeService.checkPermissions(guildId, guildMasterId))
                    .thenReturn(permissionCheck);

            // when
            missionService.deleteMission(missionId, guildMasterId);

            // then
            verify(missionRepository).save(mission);
            assertThat(mission.getIsDeleted()).isTrue();
            // QA-175: 길드 관리자는 진행중 execution 검증을 우회하므로 호출되지 않는다
            verify(executionRepository, never()).existsInProgressByMissionId(missionId);
            verify(dailyMissionInstanceRepository, never()).existsInProgressByMissionId(missionId);
        }

        @Test
        @DisplayName("[QA-175] 길드 관리자는 진행 중인 길드 미션을 종료할 수 있다")
        void completeMission_guildAdmin_inProgress_success() {
            // given
            Long missionId = 1L;
            Long guildId = 100L;
            String guildMasterId = "guild-master";
            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .description("설명")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(guildId.toString())
                            .creatorId("other-creator")
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            io.pinkspider.global.facade.dto.GuildPermissionCheck permissionCheck =
                    new io.pinkspider.global.facade.dto.GuildPermissionCheck(true, true, false);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(guildQueryFacadeService.checkPermissions(guildId, guildMasterId))
                    .thenReturn(permissionCheck);

            // when
            MissionResponse response = missionService.completeMission(missionId, guildMasterId);

            // then
            assertThat(response.getStatus()).isEqualTo(MissionStatus.COMPLETED);
        }

        @Test
        @DisplayName("[QA-175] 길드 일반 멤버는 길드 미션을 종료할 수 없다")
        void completeMission_guildRegularMember_throwsException() {
            // given
            Long missionId = 1L;
            Long guildId = 100L;
            String memberId = "regular-member";
            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .description("설명")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(guildId.toString())
                            .creatorId("other-creator")
                            .build();
            setId(mission, missionId);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            // 활성 멤버이지만 마스터/서브마스터 아님
            io.pinkspider.global.facade.dto.GuildPermissionCheck permissionCheck =
                    new io.pinkspider.global.facade.dto.GuildPermissionCheck(true, false, false);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(guildQueryFacadeService.checkPermissions(guildId, memberId))
                    .thenReturn(permissionCheck);

            // when & then
            assertThatThrownBy(() -> missionService.completeMission(missionId, memberId))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("신고 처리중 상태 통합 테스트")
    class IsUnderReviewIntegrationTest {

        @Test
        @DisplayName("미션 상세 조회 시 신고 처리중 상태가 true로 반환된다")
        void getMission_underReview_true() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(participantRepository.countActiveParticipants(missionId)).thenReturn(5L);
            when(reportService.isUnderReview(ReportTargetType.MISSION, "1")).thenReturn(true);

            // when
            MissionResponse response = missionService.getMission(missionId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getIsUnderReview()).isTrue();
            verify(reportService).isUnderReview(ReportTargetType.MISSION, "1");
        }

        @Test
        @DisplayName("미션 상세 조회 시 신고 처리중 상태가 false로 반환된다")
        void getMission_underReview_false() {
            // given
            Long missionId = 1L;
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, missionId);

            when(missionRepository.findByIdAndIsDeletedFalse(missionId))
                    .thenReturn(Optional.of(mission));
            when(participantRepository.countActiveParticipants(missionId)).thenReturn(5L);
            when(reportService.isUnderReview(ReportTargetType.MISSION, "1")).thenReturn(false);

            // when
            MissionResponse response = missionService.getMission(missionId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getIsUnderReview()).isFalse();
        }

        @Test
        @DisplayName("내 미션 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getMyMissions_batchUnderReviewCheck() {
            // given
            Mission mission1 =
                    Mission.builder()
                            .title("미션1")
                            .description("설명1")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission1, 1L);

            Mission mission2 =
                    Mission.builder()
                            .title("미션2")
                            .description("설명2")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission2, 2L);

            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(mission1, mission2));

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            underReviewMap.put("2", false);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.MISSION), any()))
                    .thenReturn(underReviewMap);

            // when
            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID);

            // then
            assertThat(result).hasSize(2);
            assertThat(result.get(0).getIsUnderReview()).isTrue();
            assertThat(result.get(1).getIsUnderReview()).isFalse();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.MISSION), any());
        }

        @Test
        @DisplayName("공개 미션 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getPublicOpenMissions_batchUnderReviewCheck() {
            // given
            Mission mission =
                    Mission.builder()
                            .title("공개 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, 1L);

            org.springframework.data.domain.Pageable pageable =
                    org.springframework.data.domain.PageRequest.of(0, 10);
            org.springframework.data.domain.Page<Mission> page =
                    new org.springframework.data.domain.PageImpl<>(List.of(mission));

            when(missionRepository.findOpenPublicMissions(pageable)).thenReturn(page);

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.MISSION), any()))
                    .thenReturn(underReviewMap);

            // when
            org.springframework.data.domain.Page<MissionResponse> result =
                    missionService.getPublicOpenMissions(pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getIsUnderReview()).isTrue();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.MISSION), any());
        }

        @Test
        @DisplayName("길드 미션 목록 조회 시 신고 처리중 상태가 일괄 조회된다")
        void getGuildMissions_batchUnderReviewCheck() {
            // given
            String guildId = "100";
            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(guildId)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, 1L);

            // QA-175: 길드 미션 목록은 OPEN/IN_PROGRESS/COMPLETED 노출 (CANCELLED 제외)
            List<MissionStatus> guildListStatuses =
                    List.of(MissionStatus.OPEN, MissionStatus.IN_PROGRESS, MissionStatus.COMPLETED);

            when(missionRepository.findGuildMissions(guildId, guildListStatuses))
                    .thenReturn(List.of(mission));

            Map<String, Boolean> underReviewMap = new HashMap<>();
            underReviewMap.put("1", true);
            when(reportService.isUnderReviewBatch(eq(ReportTargetType.MISSION), any()))
                    .thenReturn(underReviewMap);

            // when
            List<MissionResponse> result = missionService.getGuildMissions(guildId);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getIsUnderReview()).isTrue();
            verify(reportService).isUnderReviewBatch(eq(ReportTargetType.MISSION), any());
        }

        @Test
        @DisplayName("빈 미션 목록 조회 시 신고 상태 일괄 조회가 호출되지 않는다")
        void getMyMissions_emptyList_noReportServiceCall() {
            // given
            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID);

            // then
            assertThat(result).isEmpty();
            verify(reportService, never()).isUnderReviewBatch(any(), any());
        }
    }

    @Nested
    @DisplayName("템플릿으로 미션 생성 테스트")
    class CreateMissionFromTemplateTest {

        private MissionTemplate createTemplate(Long id) {
            MissionTemplate template =
                    MissionTemplate.builder()
                            .title("30분 독서")
                            .titleEn("30min Reading")
                            .description("매일 30분 독서하기")
                            .descriptionEn("Read for 30 minutes daily")
                            .visibility(MissionVisibility.PUBLIC)
                            .source(MissionSource.SYSTEM)
                            .missionInterval(MissionInterval.DAILY)
                            .durationMinutes(30)
                            .bonusExpOnFullCompletion(50)
                            .isPinned(false)
                            .targetDurationMinutes(30)
                            .dailyExecutionLimit(1)
                            .categoryId(1L)
                            .categoryName("독서")
                            .build();
            TestReflectionUtils.setField(template, "id", id);
            return template;
        }

        @Test
        @DisplayName("템플릿으로 미션을 정상 생성한다")
        void createMissionFromTemplate_success() {
            // given
            Long templateId = 1L;
            MissionTemplate template = createTemplate(templateId);

            when(missionTemplateRepository.findById(templateId)).thenReturn(Optional.of(template));
            when(missionRepository.existsActiveByBaseMissionIdAndCreatorId(
                            templateId, TEST_USER_ID))
                    .thenReturn(false);
            when(missionRepository.save(any(Mission.class)))
                    .thenAnswer(
                            invocation -> {
                                Mission m = invocation.getArgument(0);
                                setId(m, 10L);
                                return m;
                            });

            // when
            MissionResponse result =
                    missionService.createMissionFromTemplate(templateId, TEST_USER_ID);

            // then
            assertThat(result.getTitle()).isEqualTo("30분 독서");
            assertThat(result.getStatus()).isEqualTo(MissionStatus.DRAFT);
            assertThat(result.getSource()).isEqualTo(MissionSource.SYSTEM);
            assertThat(result.getType()).isEqualTo(MissionType.PERSONAL);

            verify(missionRepository).save(any(Mission.class));
            verify(missionParticipantService)
                    .addCreatorAsParticipant(any(Mission.class), eq(TEST_USER_ID));
            verify(eventPublisher).publishEvent(any(MissionStateChangedEvent.class));
        }

        @Test
        @DisplayName("존재하지 않는 템플릿으로 생성 시 예외가 발생한다")
        void createMissionFromTemplate_templateNotFound() {
            // given
            Long templateId = 999L;
            when(missionTemplateRepository.findById(templateId)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(
                            () ->
                                    missionService.createMissionFromTemplate(
                                            templateId, TEST_USER_ID))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("미션 템플릿을 찾을 수 없습니다");
        }

        @Test
        @DisplayName("이미 활성 참여 중인 템플릿으로 생성 시 예외가 발생한다")
        void createMissionFromTemplate_duplicate() {
            // given
            Long templateId = 1L;
            MissionTemplate template = createTemplate(templateId);

            when(missionTemplateRepository.findById(templateId)).thenReturn(Optional.of(template));
            when(missionRepository.existsActiveByBaseMissionIdAndCreatorId(
                            templateId, TEST_USER_ID))
                    .thenReturn(true);

            // when & then
            assertThatThrownBy(
                            () ->
                                    missionService.createMissionFromTemplate(
                                            templateId, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("이미 추가한 미션입니다");
        }

        @Test
        @DisplayName("QA-143: 과거 완료/탈퇴된 동일 템플릿 미션만 있으면 (active=false) 재추가가 가능하다")
        void createMissionFromTemplate_pastCompletedOnly_canReAdd() {
            // given: 활성 참여중 미션은 없는 상태 (active exists=false). 과거에 같은 템플릿으로
            //        COMPLETED/WITHDRAWN 참여만 남아 있는 시나리오를 모사한다.
            Long templateId = 1L;
            MissionTemplate template = createTemplate(templateId);

            when(missionTemplateRepository.findById(templateId)).thenReturn(Optional.of(template));
            when(missionRepository.existsActiveByBaseMissionIdAndCreatorId(
                            templateId, TEST_USER_ID))
                    .thenReturn(false);
            when(missionRepository.save(any(Mission.class)))
                    .thenAnswer(
                            invocation -> {
                                Mission m = invocation.getArgument(0);
                                setId(m, 11L);
                                return m;
                            });

            // when
            MissionResponse result =
                    missionService.createMissionFromTemplate(templateId, TEST_USER_ID);

            // then: 새 미션 record 가 생성된다
            assertThat(result.getId()).isEqualTo(11L);
            verify(missionRepository).save(any(Mission.class));
            verify(missionParticipantService)
                    .addCreatorAsParticipant(any(Mission.class), eq(TEST_USER_ID));
            verify(missionRepository)
                    .existsActiveByBaseMissionIdAndCreatorId(eq(templateId), eq(TEST_USER_ID));
        }

        @Test
        @DisplayName("LUT-257: 템플릿의 visibility와 무관하게 생성된 미션은 항상 PUBLIC이다")
        void createMissionFromTemplate_forcesVisibilityPublic() {
            // given: 템플릿 자체의 visibility가 PRIVATE 이어도 무시되어야 한다
            Long templateId = 1L;
            MissionTemplate template =
                    MissionTemplate.builder()
                            .title("30분 독서")
                            .description("매일 30분 독서하기")
                            .visibility(MissionVisibility.PRIVATE)
                            .source(MissionSource.SYSTEM)
                            .missionInterval(MissionInterval.DAILY)
                            .durationMinutes(30)
                            .build();
            TestReflectionUtils.setField(template, "id", templateId);

            when(missionTemplateRepository.findById(templateId)).thenReturn(Optional.of(template));
            when(missionRepository.existsActiveByBaseMissionIdAndCreatorId(
                            templateId, TEST_USER_ID))
                    .thenReturn(false);
            when(missionRepository.save(any(Mission.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            missionService.createMissionFromTemplate(templateId, TEST_USER_ID);

            // then
            ArgumentCaptor<Mission> missionCaptor = ArgumentCaptor.forClass(Mission.class);
            verify(missionRepository).save(missionCaptor.capture());
            assertThat(missionCaptor.getValue().getVisibility())
                    .isEqualTo(MissionVisibility.PUBLIC);
        }
    }

    // ============================================================
    // getUserMissions 테스트
    // ============================================================

    @Nested
    @DisplayName("getUserMissions 테스트")
    class GetUserMissionsTest {

        private static final String TARGET_USER_ID = "target-user-456";

        private Mission buildMission(MissionVisibility visibility) {
            Mission mission =
                    Mission.builder()
                            .title("테스트 미션")
                            .description("설명")
                            .status(MissionStatus.OPEN)
                            .visibility(visibility)
                            .type(MissionType.PERSONAL)
                            .creatorId(TARGET_USER_ID)
                            .build();
            setId(mission, 1L);
            return mission;
        }

        @Test
        @DisplayName("본인 조회 시 모든 visibility 미션을 반환한다")
        void getUserMissions_self_returnsAll() {
            // given
            List<Mission> missions =
                    List.of(
                            buildMission(MissionVisibility.PUBLIC),
                            buildMission(MissionVisibility.FRIENDS_ONLY),
                            buildMission(MissionVisibility.GUILD_ONLY),
                            buildMission(MissionVisibility.PRIVATE));

            when(missionRepository.findUserMissionsByVisibility(
                            eq(TARGET_USER_ID),
                            eq(
                                    List.of(
                                            MissionVisibility.PUBLIC,
                                            MissionVisibility.FRIENDS_ONLY,
                                            MissionVisibility.GUILD_ONLY,
                                            MissionVisibility.PRIVATE))))
                    .thenReturn(missions);

            // when
            List<MissionResponse> result =
                    missionService.getUserMissions(TARGET_USER_ID, TARGET_USER_ID);

            // then
            assertThat(result).hasSize(4);
            verify(userQueryFacadeService, never()).areFriends(anyString(), anyString());
        }

        @Test
        @DisplayName("친구 조회 시 PUBLIC과 FRIENDS_ONLY 미션을 반환한다")
        void getUserMissions_friend_returnsPublicAndFriendsOnly() {
            // given
            String friendUserId = "friend-user-789";
            List<Mission> missions =
                    List.of(
                            buildMission(MissionVisibility.PUBLIC),
                            buildMission(MissionVisibility.FRIENDS_ONLY));

            when(userQueryFacadeService.areFriends(friendUserId, TARGET_USER_ID)).thenReturn(true);
            when(missionRepository.findUserMissionsByVisibility(
                            eq(TARGET_USER_ID),
                            eq(List.of(MissionVisibility.PUBLIC, MissionVisibility.FRIENDS_ONLY))))
                    .thenReturn(missions);

            // when
            List<MissionResponse> result =
                    missionService.getUserMissions(TARGET_USER_ID, friendUserId);

            // then
            assertThat(result).hasSize(2);
            verify(userQueryFacadeService).areFriends(friendUserId, TARGET_USER_ID);
        }

        @Test
        @DisplayName("타인(낯선 사람) 조회 시 PUBLIC 미션만 반환한다")
        void getUserMissions_stranger_returnsPublicOnly() {
            // given
            String strangerUserId = "stranger-user-999";
            List<Mission> missions = List.of(buildMission(MissionVisibility.PUBLIC));

            when(userQueryFacadeService.areFriends(strangerUserId, TARGET_USER_ID))
                    .thenReturn(false);
            when(missionRepository.findUserMissionsByVisibility(
                            eq(TARGET_USER_ID), eq(List.of(MissionVisibility.PUBLIC))))
                    .thenReturn(missions);

            // when
            List<MissionResponse> result =
                    missionService.getUserMissions(TARGET_USER_ID, strangerUserId);

            // then
            assertThat(result).hasSize(1);
            verify(userQueryFacadeService).areFriends(strangerUserId, TARGET_USER_ID);
        }

        @Test
        @DisplayName("비로그인(currentUserId=null) 조회 시 PUBLIC 미션만 반환한다")
        void getUserMissions_anonymous_returnsPublicOnly() {
            // given
            List<Mission> missions = List.of(buildMission(MissionVisibility.PUBLIC));

            when(missionRepository.findUserMissionsByVisibility(
                            eq(TARGET_USER_ID), eq(List.of(MissionVisibility.PUBLIC))))
                    .thenReturn(missions);

            // when
            List<MissionResponse> result = missionService.getUserMissions(TARGET_USER_ID, null);

            // then
            assertThat(result).hasSize(1);
            verify(userQueryFacadeService, never()).areFriends(anyString(), anyString());
        }

        @Test
        @DisplayName("미션이 없으면 빈 리스트를 반환한다")
        void getUserMissions_empty_returnsEmptyList() {
            // given
            when(userQueryFacadeService.areFriends(anyString(), eq(TARGET_USER_ID)))
                    .thenReturn(false);
            when(missionRepository.findUserMissionsByVisibility(eq(TARGET_USER_ID), any()))
                    .thenReturn(List.of());

            // when
            List<MissionResponse> result =
                    missionService.getUserMissions(TARGET_USER_ID, "other-user");

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("updateMission 추가 분기 테스트")
    class UpdateMissionAdditionalTest {

        private Mission buildDraftMission() {
            Mission mission =
                    Mission.builder()
                            .title("기존 제목")
                            .description("기존 설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, 1L);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);
            return mission;
        }

        @Test
        @DisplayName("LUT-257: 완료 상태 미션 수정 시 예외가 발생한다")
        void updateMission_nonModifiableStatus_throwsException() {
            // given
            Mission mission =
                    Mission.builder()
                            .title("완료된 미션")
                            .description("설명")
                            .status(MissionStatus.COMPLETED)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, 1L);

            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .title("수정된 제목")
                                    .build();

            // when & then
            assertThatThrownBy(() -> missionService.updateMission(1L, TEST_USER_ID, request))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("완료되거나 취소된 미션은 수정할 수 없습니다");
        }

        @Test
        @DisplayName("LUT-257: IN_PROGRESS 상태 미션은 예외 없이 안전 필드만 반영된다")
        void updateMission_inProgressStatus_appliesSafeFieldsOnly() {
            // given
            Mission mission =
                    Mission.builder()
                            .title("기존 제목")
                            .description("기존 설명")
                            .status(MissionStatus.IN_PROGRESS)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, 1L);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);

            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .title("수정된 제목")
                                    .maxParticipants(10)
                                    .build();

            // when
            MissionResponse result = missionService.updateMission(1L, TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            assertThat(mission.getTitle()).isEqualTo("수정된 제목");
            assertThat(mission.getMaxParticipants()).isNull();
        }

        @Test
        @DisplayName("clearCategory=true이면 카테고리를 제거한다")
        void updateMission_clearCategory_removesCategoryFields() {
            // given
            Mission mission = buildDraftMission();
            mission.setCategoryId(1L);
            mission.setCategoryName("운동");

            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .clearCategory(true)
                                    .build();

            // when
            MissionResponse result = missionService.updateMission(1L, TEST_USER_ID, request);

            // then
            assertThat(mission.getCategoryId()).isNull();
            assertThat(mission.getCategoryName()).isNull();
            assertThat(mission.getCustomCategory()).isNull();
        }

        @Test
        @DisplayName("categoryId를 지정하면 카테고리를 업데이트한다")
        void updateMission_withCategoryId_updatesCategoryFields() {
            // given
            Mission mission = buildDraftMission();
            MissionCategoryResponse categoryResponse =
                    MissionCategoryResponse.builder().id(2L).name("독서").isActive(true).build();

            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));
            when(missionCategoryService.getCategory(2L)).thenReturn(categoryResponse);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .categoryId(2L)
                                    .build();

            // when
            MissionResponse result = missionService.updateMission(1L, TEST_USER_ID, request);

            // then
            assertThat(mission.getCategoryId()).isEqualTo(2L);
            assertThat(mission.getCategoryName()).isEqualTo("독서");
        }

        @Test
        @DisplayName("비활성 카테고리로 수정 시 예외가 발생한다")
        void updateMission_inactiveCategory_throwsException() {
            // given
            Mission mission = buildDraftMission();
            MissionCategoryResponse inactiveCategory =
                    MissionCategoryResponse.builder().id(2L).name("비활성").isActive(false).build();

            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));
            when(missionCategoryService.getCategory(2L)).thenReturn(inactiveCategory);

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .categoryId(2L)
                                    .build();

            // when & then
            assertThatThrownBy(() -> missionService.updateMission(1L, TEST_USER_ID, request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("비활성화된 카테고리입니다");
        }

        @Test
        @DisplayName("customCategory를 지정하면 customCategory를 업데이트한다")
        void updateMission_withCustomCategory_updatesCustomCategory() {
            // given
            Mission mission = buildDraftMission();
            mission.setCategoryId(1L);
            mission.setCategoryName("운동");

            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .customCategory("나만의 카테고리")
                                    .build();

            // when
            MissionResponse result = missionService.updateMission(1L, TEST_USER_ID, request);

            // then
            assertThat(mission.getCategoryId()).isNull();
            assertThat(mission.getCustomCategory()).isEqualTo("나만의 카테고리");
            // getCategoryName() falls back to customCategory when categoryName field is null
            assertThat(mission.getCategoryName()).isEqualTo("나만의 카테고리");
        }

        @Test
        @DisplayName("customCategory가 blank이면 customCategory를 업데이트하지 않는다")
        void updateMission_blankCustomCategory_doesNotUpdate() {
            // given
            Mission mission = buildDraftMission();

            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .customCategory("   ")
                                    .build();

            // when
            MissionResponse result = missionService.updateMission(1L, TEST_USER_ID, request);

            // then
            assertThat(mission.getCustomCategory()).isNull();
        }

        @Test
        @DisplayName("모든 필드를 한번에 수정할 수 있다")
        void updateMission_allFields_success() {
            // given
            Mission mission = buildDraftMission();

            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));

            io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                    request =
                            io.pinkspider.leveluptogethermvp.missionservice.domain.dto
                                    .MissionUpdateRequest.builder()
                                    .title("수정된 제목")
                                    .description("수정된 설명")
                                    .visibility(MissionVisibility.PRIVATE)
                                    .maxParticipants(5)
                                    .missionInterval(MissionInterval.DAILY)
                                    .durationMinutes(30)
                                    .expPerCompletion(100)
                                    .bonusExpOnFullCompletion(50)
                                    .targetDurationMinutes(25)
                                    .dailyExecutionLimit(2)
                                    .build();

            // when
            MissionResponse result = missionService.updateMission(1L, TEST_USER_ID, request);

            // then
            assertThat(mission.getTitle()).isEqualTo("수정된 제목");
            assertThat(mission.getDescription()).isEqualTo("수정된 설명");
            assertThat(mission.getVisibility()).isEqualTo(MissionVisibility.PRIVATE);
            assertThat(mission.getMaxParticipants()).isEqualTo(5);
            assertThat(mission.getMissionInterval()).isEqualTo(MissionInterval.DAILY);
            assertThat(mission.getDurationMinutes()).isEqualTo(30);
        }
    }

    @Nested
    @DisplayName("createMission 추가 분기 테스트")
    class CreateMissionAdditionalTest {

        @Test
        @DisplayName("길드 미션에 guildId가 없으면 예외가 발생한다")
        void createMission_guildMissionWithoutGuildId_throwsException() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .type(MissionType.GUILD)
                            .guildId(null)
                            .visibility(MissionVisibility.PUBLIC)
                            .build();

            // when & then
            assertThatThrownBy(() -> missionService.createMission(TEST_USER_ID, request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("길드 ID가 필요합니다");
        }

        @Test
        @DisplayName("customCategory가 있으면 categoryId 없이도 미션을 생성한다")
        void createMission_withCustomCategory_success() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("커스텀 카테고리 미션")
                            .description("설명")
                            .type(MissionType.PERSONAL)
                            .visibility(MissionVisibility.PUBLIC)
                            .customCategory("나만의 운동")
                            .build();

            Mission saved =
                    Mission.builder()
                            .title("커스텀 카테고리 미션")
                            .description("설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .customCategory("나만의 운동")
                            .build();
            setId(saved, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(saved);

            // when
            MissionResponse result = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            verify(missionRepository).save(any(Mission.class));
        }

        @Test
        @DisplayName("categoryId가 null이고 customCategory도 null이면 카테고리 없이 생성된다")
        void createMission_withoutCategory_success() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("카테고리 없는 미션")
                            .description("설명")
                            .type(MissionType.PERSONAL)
                            .visibility(MissionVisibility.PUBLIC)
                            .build();

            Mission saved =
                    Mission.builder()
                            .title("카테고리 없는 미션")
                            .description("설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(saved, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(saved);

            // when
            MissionResponse result = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("guildId 파싱 실패 시 guildName이 null로 설정된다")
        void createMission_guildIdParseFailure_guildNameNull() {
            // given
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("길드 미션")
                            .description("설명")
                            .type(MissionType.GUILD)
                            .guildId("not-a-number")
                            .visibility(MissionVisibility.PUBLIC)
                            .build();

            Mission saved =
                    Mission.builder()
                            .title("길드 미션")
                            .description("설명")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .creatorId(TEST_USER_ID)
                            .guildId("not-a-number")
                            .build();
            setId(saved, 1L);

            when(missionRepository.save(any(Mission.class))).thenReturn(saved);

            // when
            MissionResponse result = missionService.createMission(TEST_USER_ID, request);

            // then
            assertThat(result).isNotNull();
            // 파싱 실패해도 예외 없이 실행됨
        }
    }

    @Nested
    @DisplayName("내 미션 순서 변경 테스트 (QA-71)")
    class ReorderMyMissionsTest {

        private io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant
                buildParticipant(Long missionId, Integer userOrder) {
            return buildParticipant(missionId, userOrder, false);
        }

        private io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant
                buildParticipant(Long missionId, Integer userOrder, boolean isPinned) {
            return buildParticipant(
                    missionId,
                    userOrder,
                    isPinned,
                    io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                            .PERSONAL,
                    io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionInterval
                            .DAILY);
        }

        private io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant
                buildParticipant(
                        Long missionId,
                        Integer userOrder,
                        boolean isPinned,
                        io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                type,
                        io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionInterval
                                interval) {
            Mission mission =
                    Mission.builder()
                            .title("m" + missionId)
                            .isPinned(isPinned)
                            .type(type)
                            .missionInterval(interval)
                            .build();
            setId(mission, missionId);
            var mp =
                    io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant
                            .builder()
                            .mission(mission)
                            .userId(TEST_USER_ID)
                            .status(
                                    io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                            .ParticipantStatus.ACCEPTED)
                            .userOrder(userOrder)
                            .build();
            return mp;
        }

        @Test
        @DisplayName("orderedMissionIds 순서대로 user_order 가 0..N-1 로 갱신된다")
        void reorder_success_setsUserOrderInSequence() {
            // given
            List<Long> ordered = List.of(3L, 1L, 2L);
            var mp1 = buildParticipant(1L, null);
            var mp2 = buildParticipant(2L, null);
            var mp3 = buildParticipant(3L, null);

            when(participantRepository.findActiveByUserIdAndMissionIds(TEST_USER_ID, ordered))
                    .thenReturn(List.of(mp1, mp2, mp3));

            // when
            missionService.reorderMyMissions(TEST_USER_ID, ordered);

            // then
            assertThat(mp3.getUserOrder()).isEqualTo(0);
            assertThat(mp1.getUserOrder()).isEqualTo(1);
            assertThat(mp2.getUserOrder()).isEqualTo(2);
        }

        @Test
        @DisplayName("orderedMissionIds 가 비어있으면 050105 예외를 던진다")
        void reorder_empty_throws() {
            assertThatThrownBy(() -> missionService.reorderMyMissions(TEST_USER_ID, List.of()))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.reorder.empty");
        }

        @Test
        @DisplayName("orderedMissionIds 에 중복이 있으면 050106 예외를 던진다")
        void reorder_duplicate_throws() {
            assertThatThrownBy(
                            () ->
                                    missionService.reorderMyMissions(
                                            TEST_USER_ID, List.of(1L, 2L, 1L)))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.reorder.duplicate");
        }

        @Test
        @DisplayName("참여중이지 않은 missionId 가 섞여 있으면 050107 예외를 던진다")
        void reorder_notParticipant_throws() {
            // given: 요청은 3개인데 활성 참여자는 2개만 매칭
            List<Long> ordered = List.of(1L, 2L, 99L);
            var mp1 = buildParticipant(1L, null);
            var mp2 = buildParticipant(2L, null);

            when(participantRepository.findActiveByUserIdAndMissionIds(TEST_USER_ID, ordered))
                    .thenReturn(List.of(mp1, mp2));

            // when / then
            assertThatThrownBy(() -> missionService.reorderMyMissions(TEST_USER_ID, ordered))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.reorder.not_participant");
        }

        @Test
        @DisplayName("QA-140: 일반/고정 미션이 섞여 있으면 050108 예외를 던진다")
        void reorder_mixedPinnedAndRegular_throws() {
            // given: 일반 미션 1개 + 고정 미션 1개
            List<Long> ordered = List.of(1L, 2L);
            var mp1 = buildParticipant(1L, null, /*isPinned*/ false);
            var mp2 = buildParticipant(2L, null, /*isPinned*/ true);

            when(participantRepository.findActiveByUserIdAndMissionIds(TEST_USER_ID, ordered))
                    .thenReturn(List.of(mp1, mp2));

            // when / then
            assertThatThrownBy(() -> missionService.reorderMyMissions(TEST_USER_ID, ordered))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.reorder.mixed_type");
        }

        @Test
        @DisplayName("QA-186: WEEKLY 길드 미션은 고정 섹션 — 일반 PERSONAL DAILY 와 섞이면 050108 예외")
        void reorder_guildWeeklyWithPersonalDaily_throws() {
            // given: QA-186 새 정책 — 길드라도 WEEKLY/isPinned 면 고정 섹션으로 분류된다
            List<Long> ordered = List.of(2L, 1L);
            var personal =
                    buildParticipant(
                            1L,
                            null, /*isPinned*/
                            false,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                    .PERSONAL,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionInterval.DAILY);
            var guildWeekly =
                    buildParticipant(
                            2L,
                            null, /*isPinned*/
                            false,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                    .GUILD,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionInterval.WEEKLY);

            when(participantRepository.findActiveByUserIdAndMissionIds(TEST_USER_ID, ordered))
                    .thenReturn(List.of(personal, guildWeekly));

            // when / then
            assertThatThrownBy(() -> missionService.reorderMyMissions(TEST_USER_ID, ordered))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.reorder.mixed_type");
        }

        @Test
        @DisplayName("QA-186: 고정 길드 미션은 PERSONAL 고정 미션과 함께 정렬 가능")
        void reorder_guildPinnedWithPersonalPinned_success() {
            // given: 둘 다 고정 섹션이므로 통과해야 한다
            List<Long> ordered = List.of(2L, 1L);
            var personalPinned =
                    buildParticipant(
                            1L,
                            null, /*isPinned*/
                            true,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                    .PERSONAL,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionInterval.DAILY);
            var guildPinned =
                    buildParticipant(
                            2L,
                            null, /*isPinned*/
                            true,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                    .GUILD,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionInterval.DAILY);

            when(participantRepository.findActiveByUserIdAndMissionIds(TEST_USER_ID, ordered))
                    .thenReturn(List.of(personalPinned, guildPinned));

            // when
            missionService.reorderMyMissions(TEST_USER_ID, ordered);

            // then
            assertThat(guildPinned.getUserOrder()).isEqualTo(0);
            assertThat(personalPinned.getUserOrder()).isEqualTo(1);
        }

        @Test
        @DisplayName("QA-186: 고정 길드 미션과 일반 길드 DAILY 미션을 섞으면 050108 예외")
        void reorder_guildPinnedWithGuildDaily_throws() {
            // given: 길드 안에서도 고정 vs 일반 섹션이 분리된다
            List<Long> ordered = List.of(1L, 2L);
            var guildPinned =
                    buildParticipant(
                            1L,
                            null, /*isPinned*/
                            true,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                    .GUILD,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionInterval.DAILY);
            var guildDaily =
                    buildParticipant(
                            2L,
                            null, /*isPinned*/
                            false,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                    .GUILD,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionInterval.DAILY);

            when(participantRepository.findActiveByUserIdAndMissionIds(TEST_USER_ID, ordered))
                    .thenReturn(List.of(guildPinned, guildDaily));

            // when / then
            assertThatThrownBy(() -> missionService.reorderMyMissions(TEST_USER_ID, ordered))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.reorder.mixed_type");
        }

        @Test
        @DisplayName("QA-142: PERSONAL WEEKLY 와 PERSONAL DAILY 가 섞이면 050108 예외 유지 (회귀 방지)")
        void reorder_personalWeeklyWithPersonalDaily_throws() {
            // given: 개인 미션 한정으로는 WEEKLY 가 FIXED 섹션이므로 거부가 유지되어야 한다
            List<Long> ordered = List.of(1L, 2L);
            var personalDaily =
                    buildParticipant(
                            1L,
                            null, /*isPinned*/
                            false,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                    .PERSONAL,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionInterval.DAILY);
            var personalWeekly =
                    buildParticipant(
                            2L,
                            null, /*isPinned*/
                            false,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType
                                    .PERSONAL,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionInterval.WEEKLY);

            when(participantRepository.findActiveByUserIdAndMissionIds(TEST_USER_ID, ordered))
                    .thenReturn(List.of(personalDaily, personalWeekly));

            // when / then
            assertThatThrownBy(() -> missionService.reorderMyMissions(TEST_USER_ID, ordered))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.reorder.mixed_type");
        }

        @Test
        @DisplayName("QA-140: 고정 미션만 묶여 있으면 정상 동작한다")
        void reorder_allPinned_success() {
            // given
            List<Long> ordered = List.of(2L, 1L);
            var mp1 = buildParticipant(1L, null, /*isPinned*/ true);
            var mp2 = buildParticipant(2L, null, /*isPinned*/ true);

            when(participantRepository.findActiveByUserIdAndMissionIds(TEST_USER_ID, ordered))
                    .thenReturn(List.of(mp1, mp2));

            // when
            missionService.reorderMyMissions(TEST_USER_ID, ordered);

            // then
            assertThat(mp2.getUserOrder()).isEqualTo(0);
            assertThat(mp1.getUserOrder()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("브랜치 커버리지 보강 테스트")
    class BranchCoverageTest {

        private static final List<MissionStatus> GUILD_LIST_STATUSES =
                List.of(MissionStatus.OPEN, MissionStatus.IN_PROGRESS, MissionStatus.COMPLETED);

        private Mission guildMission(
                Long id, String guildId, String creatorId, MissionStatus status) {
            Mission mission =
                    Mission.builder()
                            .title("길드 미션")
                            .status(status)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId(guildId)
                            .creatorId(creatorId)
                            .build();
            setId(mission, id);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);
            return mission;
        }

        private Mission draftPersonal(Long id) {
            Mission mission =
                    Mission.builder()
                            .title("개인 미션")
                            .status(MissionStatus.DRAFT)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(TEST_USER_ID)
                            .build();
            setId(mission, id);
            TestReflectionUtils.setField(mission, "source", MissionSource.USER);
            return mission;
        }

        private MissionTemplate template(Long id, Long categoryId, Integer targetDurationMinutes) {
            MissionTemplate t =
                    MissionTemplate.builder()
                            .title("템플릿" + id)
                            .description("설명")
                            .visibility(MissionVisibility.PUBLIC)
                            .source(MissionSource.SYSTEM)
                            .categoryId(categoryId)
                            .categoryName("카테고리")
                            .targetDurationMinutes(targetDurationMinutes)
                            .build();
            setId(t, id);
            return t;
        }

        private final org.springframework.data.domain.Pageable pageable =
                org.springframework.data.domain.PageRequest.of(0, 10);

        // ---------- createMission ----------

        @Test
        @DisplayName("createMission: customCategory 가 공백이면 카테고리 없이 생성된다")
        void createMission_blankCustomCategory_ignored() {
            MissionCreateRequest request =
                    MissionCreateRequest.builder()
                            .title("미션")
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .customCategory("   ")
                            .executionMode(null)
                            .build();
            ArgumentCaptor<Mission> captor = ArgumentCaptor.forClass(Mission.class);
            when(missionRepository.save(captor.capture()))
                    .thenAnswer(
                            inv -> {
                                Mission m = inv.getArgument(0);
                                setId(m, 1L);
                                return m;
                            });

            MissionResponse response = missionService.createMission(TEST_USER_ID, request);

            assertThat(captor.getValue().getCustomCategory()).isNull();
            assertThat(response.getCategoryId()).isNull();
            assertThat(response.getExecutionMode())
                    .isEqualTo(
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionExecutionMode.TIMED);
        }

        @Test
        @DisplayName("createMissionFromTemplate: 템플릿 executionMode 가 null 이면 TIMED 로 생성된다")
        void createMissionFromTemplate_nullExecutionMode_defaultsTimed() {
            MissionTemplate t = template(5L, 1L, null);
            TestReflectionUtils.setField(t, "executionMode", null);
            when(missionTemplateRepository.findById(5L)).thenReturn(Optional.of(t));
            when(missionRepository.existsActiveByBaseMissionIdAndCreatorId(5L, TEST_USER_ID))
                    .thenReturn(false);
            when(missionRepository.save(any(Mission.class)))
                    .thenAnswer(
                            inv -> {
                                Mission m = inv.getArgument(0);
                                setId(m, 50L);
                                return m;
                            });

            MissionResponse response = missionService.createMissionFromTemplate(5L, TEST_USER_ID);

            assertThat(response.getExecutionMode())
                    .isEqualTo(
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionExecutionMode.TIMED);
        }

        // ---------- reorder ----------

        @Test
        @DisplayName("reorderMyMissions: orderedMissionIds 가 null 이면 050105 예외")
        void reorder_null_throws() {
            assertThatThrownBy(() -> missionService.reorderMyMissions(TEST_USER_ID, null))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.reorder.empty");
        }

        // ---------- getMyMissions / getGuildMissions / localize ----------

        @Test
        @DisplayName("getGuildMissions: 결과가 비어 있으면 신고 상태 배치 조회를 생략한다")
        void getGuildMissions_empty_skipsReportBatch() {
            when(missionRepository.findGuildMissions("100", GUILD_LIST_STATUSES))
                    .thenReturn(List.of());

            List<MissionResponse> result = missionService.getGuildMissions("100", "en");

            assertThat(result).isEmpty();
            verify(reportService, never()).isUnderReviewBatch(any(), any());
            verify(missionCategoryService, never()).getCategoriesByIds(any());
        }

        @Test
        @DisplayName("getGuildMissions: id 없는 미션은 누적 EXP 계산을 건너뛰고, EXP 합이 null 이면 0 으로 본다")
        void getGuildMissions_totalExp_nullSafe() {
            Mission noId =
                    Mission.builder()
                            .title("id 없음")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId("100")
                            .creatorId(TEST_USER_ID)
                            .build();
            Mission withId = guildMission(7L, "100", TEST_USER_ID, MissionStatus.OPEN);
            when(missionRepository.findGuildMissions("100", GUILD_LIST_STATUSES))
                    .thenReturn(List.of(noId, withId));
            when(executionRepository.sumExpEarnedByMissionId(7L)).thenReturn(null);
            when(dailyMissionInstanceRepository.sumExpEarnedByMissionId(7L)).thenReturn(null);

            List<MissionResponse> result = missionService.getGuildMissions("100");

            assertThat(result.get(0).getTotalExpEarned()).isNull();
            assertThat(result.get(1).getTotalExpEarned()).isZero();
            verify(executionRepository, never()).sumExpEarnedByMissionId(null);
        }

        @Test
        @DisplayName("getMyMissions: locale 이 공백이면 meta 조회를 생략한다")
        void getMyMissions_blankLocale_skipsLocalize() {
            Mission mission = draftPersonal(1L);
            TestReflectionUtils.setField(mission, "categoryId", 10L);
            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(mission));

            missionService.getMyMissions(TEST_USER_ID, "  ");

            verify(missionCategoryService, never()).getCategoriesByIds(any());
        }

        @Test
        @DisplayName("getMyMissions: locale 이 있어도 결과가 비면 meta 조회를 생략한다")
        void getMyMissions_emptyWithLocale_skipsLocalize() {
            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of());

            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID, "en");

            assertThat(result).isEmpty();
            verify(missionCategoryService, never()).getCategoriesByIds(any());
        }

        @Test
        @DisplayName("getMyMissions: categoryId 가 모두 null 이면 meta 조회 없이 스냅샷 유지")
        void getMyMissions_noCategoryIds_skipsMeta() {
            Mission mission = draftPersonal(1L);
            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(mission));

            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID, "en");

            assertThat(result).hasSize(1);
            verify(missionCategoryService, never()).getCategoriesByIds(any());
        }

        @Test
        @DisplayName("getMyMissions: id 없는 카테고리·번역명 없는 카테고리는 무시된다")
        void getMyMissions_categoryEdgeCases() {
            Mission m1 = draftPersonal(1L);
            TestReflectionUtils.setField(m1, "categoryId", 10L);
            TestReflectionUtils.setField(m1, "categoryName", "운동");
            Mission m2 = draftPersonal(2L);
            TestReflectionUtils.setField(m2, "categoryId", 11L);
            TestReflectionUtils.setField(m2, "categoryName", "독서");
            when(missionRepository.findByParticipantUserIdSorted(TEST_USER_ID))
                    .thenReturn(List.of(m1, m2));
            when(missionCategoryService.getCategoriesByIds(List.of(10L, 11L)))
                    .thenReturn(
                            List.of(
                                    MissionCategoryResponse.builder()
                                            .id(null)
                                            .name("무시")
                                            .nameEn("Ignored")
                                            .build(),
                                    MissionCategoryResponse.builder()
                                            .id(10L)
                                            .name(null)
                                            .nameEn(null)
                                            .build(),
                                    MissionCategoryResponse.builder()
                                            .id(11L)
                                            .name("독서")
                                            .nameEn("Reading")
                                            .build()));

            List<MissionResponse> result = missionService.getMyMissions(TEST_USER_ID, "en");

            assertThat(result.get(0).getCategoryName()).isEqualTo("운동");
            assertThat(result.get(1).getCategoryName()).isEqualTo("Reading");
        }

        // ---------- getSystemMissions (로그인 유저) ----------

        @Test
        @DisplayName("미션북: 로그인 유저는 목표시간 있는 템플릿에만 has_achieved_target 이 채워진다")
        void getSystemMissions_loggedIn_fillsAchievedTarget() {
            MissionTemplate withTarget = template(1L, 10L, 30);
            MissionTemplate noTarget = template(2L, null, null);
            when(missionTemplateRepository.findPublicTemplates(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, pageable))
                    .thenReturn(
                            new org.springframework.data.domain.PageImpl<>(
                                    List.of(withTarget, noTarget)));
            when(dailyMissionInstanceRepository.findAchievedTargetTemplateIds(
                            TEST_USER_ID, List.of(1L)))
                    .thenReturn(List.of(1L));
            when(executionRepository.findAchievedTargetTemplateIds(TEST_USER_ID, List.of(1L)))
                    .thenReturn(List.of());
            when(missionCategoryService.getCategoriesByIds(List.of(10L)))
                    .thenReturn(
                            List.of(
                                    MissionCategoryResponse.builder()
                                            .id(10L)
                                            .name("운동")
                                            .nameEn("Exercise")
                                            .build()));

            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissions(TEST_USER_ID, pageable, "en");

            assertThat(result.getContent().get(0).getHasAchievedTarget()).isTrue();
            assertThat(result.getContent().get(0).getCategoryName()).isEqualTo("Exercise");
            assertThat(result.getContent().get(1).getHasAchievedTarget()).isNull();
            assertThat(result.getContent().get(1).getCategoryName()).isEqualTo("카테고리");
        }

        @Test
        @DisplayName("미션북: 로그인 유저지만 목표시간 템플릿이 없으면 달성 조회를 생략한다")
        void getSystemMissions_loggedIn_noTargets_skipsAchievedLookup() {
            when(missionTemplateRepository.findPublicTemplates(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, pageable))
                    .thenReturn(
                            new org.springframework.data.domain.PageImpl<>(
                                    List.of(template(3L, null, null))));

            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissions(TEST_USER_ID, pageable, "  ");

            assertThat(result.getContent()).hasSize(1);
            verify(dailyMissionInstanceRepository, never())
                    .findAchievedTargetTemplateIds(any(), any());
            verify(missionCategoryService, never()).getCategoriesByIds(any());
        }

        @Test
        @DisplayName("미션북: 비로그인·locale 지정이지만 결과가 비면 meta 조회를 생략한다")
        void getSystemMissions_anonymous_emptyPage() {
            when(missionTemplateRepository.findPublicTemplates(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, pageable))
                    .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of()));

            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissions(null, pageable, "en");

            assertThat(result.getContent()).isEmpty();
            verify(missionCategoryService, never()).getCategoriesByIds(any());
        }

        @Test
        @DisplayName("미션북 카테고리별: 로그인 유저는 목표시간 있는 템플릿에만 has_achieved_target 이 채워진다")
        void getSystemMissionsByCategory_loggedIn_fillsAchievedTarget() {
            MissionTemplate withTarget = template(1L, 10L, 30);
            MissionTemplate noTarget = template(2L, 10L, null);
            when(missionTemplateRepository.findPublicTemplatesByCategory(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, 10L, pageable))
                    .thenReturn(
                            new org.springframework.data.domain.PageImpl<>(
                                    List.of(withTarget, noTarget)));
            when(dailyMissionInstanceRepository.findAchievedTargetTemplateIds(
                            TEST_USER_ID, List.of(1L)))
                    .thenReturn(List.of());
            when(executionRepository.findAchievedTargetTemplateIds(TEST_USER_ID, List.of(1L)))
                    .thenReturn(List.of(1L));

            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissionsByCategory(TEST_USER_ID, 10L, pageable);

            assertThat(result.getContent().get(0).getHasAchievedTarget()).isTrue();
            assertThat(result.getContent().get(1).getHasAchievedTarget()).isNull();
        }

        @Test
        @DisplayName("미션북 카테고리별: 로그인 유저지만 목표시간 템플릿이 없으면 달성 조회를 생략한다")
        void getSystemMissionsByCategory_loggedIn_noTargets() {
            when(missionTemplateRepository.findPublicTemplatesByCategory(
                            MissionSource.SYSTEM, MissionVisibility.PUBLIC, 10L, pageable))
                    .thenReturn(
                            new org.springframework.data.domain.PageImpl<>(
                                    List.of(template(3L, 10L, null))));

            org.springframework.data.domain.Page<MissionTemplateResponse> result =
                    missionService.getSystemMissionsByCategory(TEST_USER_ID, 10L, pageable, "  ");

            assertThat(result.getContent()).hasSize(1);
            verify(executionRepository, never()).findAchievedTargetTemplateIds(any(), any());
        }

        // ---------- updateMission ----------

        @Test
        @DisplayName("updateMission: DRAFT 상태에서는 시작/종료 시각·기간(일)이 반영된다")
        void updateMission_draft_appliesSchedule() {
            Mission mission = draftPersonal(1L);
            java.time.LocalDateTime start = java.time.LocalDateTime.of(2026, 10, 1, 9, 0);
            java.time.LocalDateTime end = start.plusDays(7);
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));
            var request =
                    io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                            .builder()
                            .startAt(start)
                            .endAt(end)
                            .durationDays(7)
                            .build();

            missionService.updateMission(1L, TEST_USER_ID, request);

            assertThat(mission.getStartAt()).isEqualTo(start);
            assertThat(mission.getEndAt()).isEqualTo(end);
            assertThat(mission.getDurationDays()).isEqualTo(7);
        }

        @Test
        @DisplayName("updateMission: 리마인더 요일만 보내도 리마인더 갱신 경로를 탄다")
        void updateMission_reminderDaysOnly() {
            Mission mission = draftPersonal(1L);
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));
            var request =
                    io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest
                            .builder()
                            .reminderDaysOfWeek(List.of(java.time.DayOfWeek.MONDAY))
                            .build();

            missionService.updateMission(1L, TEST_USER_ID, request);

            // 시각이 없으므로 활성화되지 않는다 (시각+요일 모두 필요)
            assertThat(mission.getReminderHour()).isNull();
        }

        // ---------- 권한: validateMissionOwner / isGuildAdmin ----------

        @Test
        @DisplayName("길드 마스터는 생성자가 아니어도 길드 미션을 시작할 수 있다")
        void startMission_guildMaster_allowed() {
            Mission mission = guildMission(1L, "100", "other", MissionStatus.OPEN);
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));
            when(guildQueryFacadeService.checkPermissions(100L, TEST_USER_ID))
                    .thenReturn(
                            new io.pinkspider.global.facade.dto.GuildPermissionCheck(
                                    true, false, true));

            MissionResponse response = missionService.startMission(1L, TEST_USER_ID);

            assertThat(response.getStatus()).isEqualTo(MissionStatus.IN_PROGRESS);
        }

        @Test
        @DisplayName("길드 일반 멤버는 길드 미션을 시작할 수 없다")
        void startMission_guildRegularMember_denied() {
            Mission mission = guildMission(1L, "100", "other", MissionStatus.OPEN);
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));
            when(guildQueryFacadeService.checkPermissions(100L, TEST_USER_ID))
                    .thenReturn(
                            new io.pinkspider.global.facade.dto.GuildPermissionCheck(
                                    true, false, false));

            assertThatThrownBy(() -> missionService.startMission(1L, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("비활성 길드 멤버는 마스터 플래그가 있어도 길드 미션을 시작할 수 없다")
        void startMission_inactiveMember_denied() {
            Mission mission = guildMission(1L, "100", "other", MissionStatus.OPEN);
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));
            when(guildQueryFacadeService.checkPermissions(100L, TEST_USER_ID))
                    .thenReturn(
                            new io.pinkspider.global.facade.dto.GuildPermissionCheck(
                                    false, true, false));

            assertThatThrownBy(() -> missionService.startMission(1L, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("guildId 가 없는 길드 미션은 길드 권한 조회 없이 생성자 외 거부된다")
        void startMission_guildMissionWithoutGuildId_denied() {
            Mission mission = guildMission(1L, null, "other", MissionStatus.OPEN);
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));

            assertThatThrownBy(() -> missionService.startMission(1L, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
            verify(guildQueryFacadeService, never()).checkPermissions(any(), any());
        }

        @Test
        @DisplayName("deleteMission: guildId 없는 길드 미션은 생성자 외 삭제할 수 없다")
        void deleteMission_guildMissionWithoutGuildId_denied() {
            Mission mission = guildMission(1L, null, "other", MissionStatus.OPEN);
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));

            assertThatThrownBy(() -> missionService.deleteMission(1L, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
            verify(guildQueryFacadeService, never()).checkPermissions(any(), any());
        }

        @Test
        @DisplayName("deleteMission: 비활성 길드 멤버는 길드 미션을 삭제할 수 없다")
        void deleteMission_inactiveMember_denied() {
            Mission mission = guildMission(1L, "100", "other", MissionStatus.OPEN);
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));
            when(guildQueryFacadeService.checkPermissions(100L, TEST_USER_ID))
                    .thenReturn(
                            new io.pinkspider.global.facade.dto.GuildPermissionCheck(
                                    false, true, false));

            assertThatThrownBy(() -> missionService.deleteMission(1L, TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
            verify(missionRepository, never()).save(any());
        }

        @Test
        @DisplayName("[QA-112] 시스템 미션 참여자에게 IN_PROGRESS execution 이 있으면 철회되지 않는다")
        void deleteMission_systemMission_userExecutionInProgress_throws() {
            Mission mission =
                    Mission.builder()
                            .title("시스템 미션")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.PERSONAL)
                            .creatorId(ADMIN_USER_ID)
                            .build();
            setId(mission, 1L);
            TestReflectionUtils.setField(mission, "source", MissionSource.SYSTEM);
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(mission));
            when(executionRepository.existsInProgressByMissionIdAndUserId(1L, TEST_USER_ID))
                    .thenReturn(true);

            assertThatThrownBy(() -> missionService.deleteMission(1L, TEST_USER_ID))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class)
                    .hasMessageContaining("error.mission.cannot_withdraw_in_progress");
            verify(dailyMissionInstanceRepository, never())
                    .existsInProgressByMissionIdAndUserId(any(), any());
        }
    }

    @Nested
    @DisplayName("getGuildMissions: 나의 미션 여부·다시하기 가능 여부 (LUT-849)")
    class GuildMissionParticipationFlagsTest {

        private static final List<MissionStatus> GUILD_LIST_STATUSES =
                List.of(MissionStatus.OPEN, MissionStatus.IN_PROGRESS, MissionStatus.COMPLETED);

        private Mission mission(Long id, String guildId, MissionStatus status) {
            Mission mission =
                    Mission.builder()
                            .title("길드 미션 " + id)
                            .status(status)
                            .visibility(MissionVisibility.GUILD_ONLY)
                            .type(MissionType.GUILD)
                            .guildId(guildId)
                            .creatorId("master")
                            .build();
            setId(mission, id);
            return mission;
        }

        private MissionParticipant participant(Mission mission, ParticipantStatus status) {
            return MissionParticipant.builder()
                    .mission(mission)
                    .userId(TEST_USER_ID)
                    .status(status)
                    .progress(0)
                    .build();
        }

        @Test
        @DisplayName("참여 상태별로 in_my_missions·can_rejoin 을 채우고, 내 참여·길드원 여부는 한 번씩만 조회한다")
        void fillsFlagsByParticipation() {
            Mission active = mission(1L, "100", MissionStatus.IN_PROGRESS);
            Mission withdrawn = mission(2L, "100", MissionStatus.IN_PROGRESS);
            Mission neverJoined = mission(3L, "100", MissionStatus.OPEN);
            Mission completedByMe = mission(4L, "100", MissionStatus.IN_PROGRESS);
            Mission ended = mission(5L, "100", MissionStatus.COMPLETED);
            when(missionRepository.findGuildMissions("100", GUILD_LIST_STATUSES))
                    .thenReturn(List.of(active, withdrawn, neverJoined, completedByMe, ended));
            when(participantRepository.findByUserIdAndMissionIdIn(
                            TEST_USER_ID, List.of(1L, 2L, 3L, 4L, 5L)))
                    .thenReturn(
                            List.of(
                                    participant(active, ParticipantStatus.ACCEPTED),
                                    participant(withdrawn, ParticipantStatus.WITHDRAWN),
                                    participant(completedByMe, ParticipantStatus.COMPLETED)));
            when(guildQueryFacadeService.isActiveMember(100L, TEST_USER_ID)).thenReturn(true);

            List<MissionResponse> result =
                    missionService.getGuildMissions("100", null, TEST_USER_ID);

            assertThat(result)
                    .extracting(MissionResponse::getInMyMissions)
                    .containsExactly(true, false, false, false, false);
            // 철회·받은 적 없음만 다시하기 — 완료한 일반 미션(1회성)·끝난 미션은 아니다
            assertThat(result)
                    .extracting(MissionResponse::getCanRejoin)
                    .containsExactly(false, true, true, false, false);
            verify(guildQueryFacadeService, times(1)).isActiveMember(100L, TEST_USER_ID);
        }

        @Test
        @DisplayName("길드원이 아니면 다시하기를 모두 숨긴다")
        void nonMember_hidesRejoin() {
            Mission withdrawn = mission(2L, "100", MissionStatus.IN_PROGRESS);
            when(missionRepository.findGuildMissions("100", GUILD_LIST_STATUSES))
                    .thenReturn(List.of(withdrawn));
            when(participantRepository.findByUserIdAndMissionIdIn(TEST_USER_ID, List.of(2L)))
                    .thenReturn(List.of(participant(withdrawn, ParticipantStatus.WITHDRAWN)));
            when(guildQueryFacadeService.isActiveMember(100L, TEST_USER_ID)).thenReturn(false);

            List<MissionResponse> result =
                    missionService.getGuildMissions("100", null, TEST_USER_ID);

            assertThat(result.get(0).getInMyMissions()).isFalse();
            assertThat(result.get(0).getCanRejoin()).isFalse();
        }

        @Test
        @DisplayName("길드원 여부 조회가 실패하면 다시하기를 숨기고 목록은 그대로 내린다")
        void memberLookupFailure_hidesRejoin() {
            Mission neverJoined = mission(3L, "100", MissionStatus.OPEN);
            when(missionRepository.findGuildMissions("100", GUILD_LIST_STATUSES))
                    .thenReturn(List.of(neverJoined));
            when(participantRepository.findByUserIdAndMissionIdIn(TEST_USER_ID, List.of(3L)))
                    .thenReturn(List.of());
            when(guildQueryFacadeService.isActiveMember(100L, TEST_USER_ID))
                    .thenThrow(new RuntimeException("guild down"));

            List<MissionResponse> result =
                    missionService.getGuildMissions("100", null, TEST_USER_ID);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getCanRejoin()).isFalse();
        }

        @Test
        @DisplayName("길드 ID 가 숫자가 아니면 길드원 조회 없이 다시하기를 숨긴다")
        void invalidGuildId_hidesRejoin() {
            Mission neverJoined = mission(3L, "abc", MissionStatus.OPEN);
            when(missionRepository.findGuildMissions("abc", GUILD_LIST_STATUSES))
                    .thenReturn(List.of(neverJoined));
            when(participantRepository.findByUserIdAndMissionIdIn(TEST_USER_ID, List.of(3L)))
                    .thenReturn(List.of());

            List<MissionResponse> result =
                    missionService.getGuildMissions("abc", null, TEST_USER_ID);

            assertThat(result.get(0).getCanRejoin()).isFalse();
            verify(guildQueryFacadeService, never()).isActiveMember(any(), any());
        }

        @Test
        @DisplayName("요청자가 없으면(기존 호출) 두 값을 채우지 않고 내 참여도 조회하지 않는다")
        void noUser_skipsFlags() {
            when(missionRepository.findGuildMissions("100", GUILD_LIST_STATUSES))
                    .thenReturn(List.of(mission(1L, "100", MissionStatus.IN_PROGRESS)));

            List<MissionResponse> result = missionService.getGuildMissions("100", null);

            assertThat(result.get(0).getInMyMissions()).isNull();
            assertThat(result.get(0).getCanRejoin()).isNull();
            verify(participantRepository, never()).findByUserIdAndMissionIdIn(any(), any());
        }
    }

    @Nested
    @DisplayName("createMissionFromRecommended — 첫 미션 온보딩 추천 미션 (LUT-782)")
    class CreateMissionFromRecommended {

        private RecommendedMission recommended(Long categoryId) {
            RecommendedMission r =
                    RecommendedMission.create(
                            "5분 독서",
                            "Read for 5 minutes",
                            "5分間読書",
                            null,
                            "اقرأ لمدة 5 دقائق",
                            categoryId,
                            io.pinkspider.leveluptogethermvp.missionservice.domain.enums
                                    .MissionExecutionMode.TIMED,
                            5,
                            "📖",
                            true,
                            1);
            TestReflectionUtils.setField(r, "id", 3L);
            return r;
        }

        private Mission saveAndCapture() {
            ArgumentCaptor<Mission> captor = ArgumentCaptor.forClass(Mission.class);
            verify(missionRepository).save(captor.capture());
            return captor.getValue();
        }

        @org.junit.jupiter.api.BeforeEach
        void stubSave() {
            when(missionRepository.save(any(Mission.class)))
                    .thenAnswer(
                            invocation -> {
                                Mission m = invocation.getArgument(0);
                                setId(m, 10L);
                                return m;
                            });
        }

        @Test
        @DisplayName("일반·공개·유저 출처 미션을 만들고, 4개 언어 이름·종류·목표 시간·추천 ID 를 옮긴다")
        void createsMission() {
            when(missionCategoryService.getCategory(5L))
                    .thenReturn(
                            MissionCategoryResponse.builder()
                                    .id(5L)
                                    .name("독서")
                                    .isActive(true)
                                    .build());

            MissionResponse result =
                    missionService.createMissionFromRecommended(
                            recommended(5L), TEST_USER_ID, "en");

            Mission saved = saveAndCapture();
            assertThat(saved.getTitle()).isEqualTo("5분 독서");
            assertThat(saved.getTitleEn()).isEqualTo("Read for 5 minutes");
            assertThat(saved.getTitleJa()).isEqualTo("5分間読書");
            assertThat(saved.getTitleAr()).isEqualTo("اقرأ لمدة 5 دقائق");
            assertThat(saved.getStatus()).isEqualTo(MissionStatus.DRAFT);
            assertThat(saved.getVisibility()).isEqualTo(MissionVisibility.PUBLIC);
            assertThat(saved.getType()).isEqualTo(MissionType.PERSONAL);
            assertThat(saved.getSource()).isEqualTo(MissionSource.USER);
            assertThat(saved.getIsPinned()).isFalse();
            assertThat(saved.getTargetDurationMinutes()).isEqualTo(5);
            assertThat(saved.getCategoryId()).isEqualTo(5L);
            assertThat(saved.getCategoryName()).isEqualTo("독서");
            assertThat(saved.getRecommendedMissionId()).isEqualTo(3L);
            // 응답 이름은 요청 언어
            assertThat(result.getTitle()).isEqualTo("Read for 5 minutes");
            verify(missionParticipantService).addCreatorAsParticipant(saved, TEST_USER_ID);
            verify(eventPublisher).publishEvent(any(MissionStateChangedEvent.class));
        }

        @Test
        @DisplayName("카테고리가 꺼져 있으면 카테고리 없이 만든다")
        void inactiveCategory() {
            when(missionCategoryService.getCategory(5L))
                    .thenReturn(
                            MissionCategoryResponse.builder()
                                    .id(5L)
                                    .name("독서")
                                    .isActive(false)
                                    .build());

            missionService.createMissionFromRecommended(recommended(5L), TEST_USER_ID, null);

            Mission saved = saveAndCapture();
            assertThat(saved.getCategoryId()).isNull();
            assertThat(saved.getCategoryName()).isNull();
        }

        @Test
        @DisplayName("카테고리 조회가 실패해도 시작을 막지 않는다")
        void categoryLookupFails() {
            when(missionCategoryService.getCategory(5L))
                    .thenThrow(new RuntimeException("not found"));

            missionService.createMissionFromRecommended(recommended(5L), TEST_USER_ID, null);

            assertThat(saveAndCapture().getCategoryId()).isNull();
        }

        @Test
        @DisplayName("카테고리 없는 추천 미션은 카테고리 조회를 하지 않는다")
        void noCategory() {
            missionService.createMissionFromRecommended(recommended(null), TEST_USER_ID, null);

            assertThat(saveAndCapture().getCategoryId()).isNull();
            verify(missionCategoryService, never()).getCategory(any());
        }
    }

    @Nested
    @DisplayName("LUT-894: 다른 사람이 만든 미션의 번역")
    class TranslationTest {

        private Mission mission(long id, String creatorId) {
            Mission mission =
                    Mission.builder()
                            .title("아침 달리기")
                            .description("매일 30분")
                            .status(MissionStatus.OPEN)
                            .visibility(MissionVisibility.PUBLIC)
                            .type(MissionType.GUILD)
                            .guildId("100")
                            .creatorId(creatorId)
                            .build();
            setId(mission, id);
            return mission;
        }

        @Test
        @DisplayName("미션 상세(읽는 사람 포함)는 번역기를 부르고, 예전 상세(2인자)는 번역하지 않는다")
        void getMissionWithViewer() {
            Mission master = mission(1L, "master");
            when(missionRepository.findByIdAndIsDeletedFalse(1L)).thenReturn(Optional.of(master));

            MissionResponse response = missionService.getMission(1L, "en", TEST_USER_ID);
            missionService.getMission(1L, "en");

            verify(missionTranslator).apply(List.of(master), List.of(response), TEST_USER_ID, "en");
            verify(missionTranslator, times(1)).apply(any(), any(), any(), any());
        }

        @Test
        @DisplayName("길드 미션 목록은 요청자 기준으로 번역한다 (마스터 본인의 미션 원문 처리는 번역기가 한다)")
        void guildMissions() {
            Mission master = mission(1L, "master");
            when(missionRepository.findGuildMissions(eq("100"), any())).thenReturn(List.of(master));

            List<MissionResponse> result =
                    missionService.getGuildMissions("100", "ja", TEST_USER_ID);

            verify(missionTranslator).apply(List.of(master), result, TEST_USER_ID, "ja");
        }

        @Test
        @DisplayName("다른 유저의 미션 목록은 번역하고, 내 목록(본인 조회)은 원문 그대로 둔다")
        void userMissions() {
            Mission others = mission(1L, "target");
            when(missionRepository.findUserMissionsByVisibility(eq("target"), any()))
                    .thenReturn(List.of(others));

            List<MissionResponse> strangerView =
                    missionService.getUserMissions("target", null, "en");
            missionService.getUserMissions("target", "target", "en");

            verify(missionTranslator).apply(List.of(others), strangerView, null, "en");
            verify(missionTranslator, times(1)).apply(any(), any(), any(), any());
        }
    }
}
