package io.pinkspider.leveluptogethermvp.guildservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.event.GuildJoinApprovedEvent;
import io.pinkspider.global.event.GuildJoinRejectedEvent;
import io.pinkspider.global.event.GuildJoinRequestedEvent;
import io.pinkspider.global.event.GuildJoinedEvent;
import io.pinkspider.global.event.GuildMemberJoinedChatNotifyEvent;
import io.pinkspider.global.event.GuildMemberKickedChatNotifyEvent;
import io.pinkspider.global.event.GuildMemberLeftChatNotifyEvent;
import io.pinkspider.global.event.GuildMemberRemovedEvent;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.facade.dto.UserTitleDto;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteJoinResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildJoinRequestDto;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildJoinRequestResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildMemberResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildJoinRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildInviteJoinStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.JoinRequestStatus;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildJoinRequestRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class GuildMemberServiceTest {

    @Mock private GuildMemberRepository guildMemberRepository;

    @Mock private GuildJoinRequestRepository joinRequestRepository;

    @Mock private UserQueryFacade userQueryFacadeService;

    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    @Mock private ApplicationEventPublisher eventPublisher;

    @Mock private GuildHelper guildHelper;

    @Mock private GuildMasterSuccessionService guildMasterSuccessionService;

    @InjectMocks private GuildMemberService guildMemberService;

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
                        .joinType(GuildJoinType.APPROVAL_REQUIRED) // 승인 필요 길드로 설정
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
    }

    /**
     * 정원 초과 거절 — 400 040104. 예외 문구는 메시지 키이고, 요청 언어 문구는 {@code GuildExceptionHandler} 가 푼다. 문구 인자·세부
     * 값은 없다.
     */
    private static void assertGuildFull(GuildCapacityException e) {
        assertThat(e.getCode()).isEqualTo("040104");
        assertThat(e.getMessage()).isEqualTo("error.guild.full");
        assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(e.getMessageArgs()).isNull();
        assertThat(e.getDetail()).isNull();
    }

    @Nested
    @DisplayName("길드 가입 신청 테스트")
    class RequestJoinTest {

        @Test
        @DisplayName("정상적으로 가입 신청을 하고 마스터에게 알림 이벤트가 발행된다")
        void requestJoin_success() {
            // given
            GuildJoinRequestDto joinRequest =
                    GuildJoinRequestDto.builder().message("가입 희망합니다").build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(joinRequestRepository.existsByGuildIdAndRequesterIdAndStatus(
                            1L, testUserId, JoinRequestStatus.PENDING))
                    .thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(joinRequestRepository.save(any(GuildJoinRequest.class)))
                    .thenAnswer(
                            invocation -> {
                                GuildJoinRequest request = invocation.getArgument(0);
                                setId(request, 1L);
                                return request;
                            });
            when(guildMemberRepository.findOfficerUserIdsByGuildId(1L))
                    .thenReturn(List.of(testMasterId));
            when(userQueryFacadeService.getUserNickname(testUserId)).thenReturn("신청자닉네임");

            // when
            GuildJoinRequestResponse response =
                    guildMemberService.requestJoin(1L, testUserId, joinRequest);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(JoinRequestStatus.PENDING);
            verify(joinRequestRepository).save(any(GuildJoinRequest.class));
            verify(eventPublisher).publishEvent(any(GuildJoinRequestedEvent.class));
        }

        @Test
        @DisplayName("길드에 마스터/부마스터가 없으면 알림 이벤트를 발행하지 않는다")
        void requestJoin_noOfficers_skipsNotification() {
            // given
            GuildJoinRequestDto joinRequest =
                    GuildJoinRequestDto.builder().message("가입 희망합니다").build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(joinRequestRepository.existsByGuildIdAndRequesterIdAndStatus(
                            1L, testUserId, JoinRequestStatus.PENDING))
                    .thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(joinRequestRepository.save(any(GuildJoinRequest.class)))
                    .thenAnswer(
                            invocation -> {
                                GuildJoinRequest request = invocation.getArgument(0);
                                setId(request, 1L);
                                return request;
                            });
            when(guildMemberRepository.findOfficerUserIdsByGuildId(1L))
                    .thenReturn(Collections.emptyList());

            // when
            guildMemberService.requestJoin(1L, testUserId, joinRequest);

            // then
            verify(eventPublisher, never()).publishEvent(any(GuildJoinRequestedEvent.class));
        }

        @Test
        @DisplayName("비공개 길드에는 가입 신청할 수 없다")
        void requestJoin_failWhenPrivateGuild() {
            // given
            Guild privateGuild =
                    Guild.builder()
                            .name("비공개 길드")
                            .description("비공개")
                            .visibility(GuildVisibility.PRIVATE)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(privateGuild, 2L);

            GuildJoinRequestDto joinRequest =
                    GuildJoinRequestDto.builder().message("가입 희망합니다").build();

            when(guildHelper.findActiveGuildById(2L)).thenReturn(privateGuild);

            // when & then
            assertThatThrownBy(() -> guildMemberService.requestJoin(2L, testUserId, joinRequest))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("비공개 길드는 초대를 통해서만 가입할 수 있습니다");
        }

        @Test
        @DisplayName("이미 길드 멤버인 경우 가입 신청할 수 없다")
        void requestJoin_failWhenAlreadyMember() {
            // given
            GuildJoinRequestDto joinRequest =
                    GuildJoinRequestDto.builder().message("가입 희망합니다").build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(true);

            // when & then
            assertThatThrownBy(() -> guildMemberService.requestJoin(1L, testUserId, joinRequest))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("이미 길드 멤버입니다");
        }

        @Test
        @DisplayName("길드 인원이 가득 찬 경우 가입 신청할 수 없다")
        void requestJoin_failWhenGuildFull() {
            // given
            GuildJoinRequestDto joinRequest =
                    GuildJoinRequestDto.builder().message("가입 희망합니다").build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(50L); // maxMembers = 50

            // when & then
            assertThatThrownBy(() -> guildMemberService.requestJoin(1L, testUserId, joinRequest))
                    .isInstanceOfSatisfying(
                            GuildCapacityException.class, GuildMemberServiceTest::assertGuildFull);
        }

        @Test
        @DisplayName("APPROVAL_REQUIRED 길드에 이미 대기 중인 가입 신청이 있으면 예외가 발생한다")
        void requestJoin_failWhenAlreadyPending() {
            // given
            GuildJoinRequestDto joinRequest =
                    GuildJoinRequestDto.builder().message("가입 희망합니다").build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(joinRequestRepository.existsByGuildIdAndRequesterIdAndStatus(
                            1L, testUserId, JoinRequestStatus.PENDING))
                    .thenReturn(true);

            // when & then
            assertThatThrownBy(() -> guildMemberService.requestJoin(1L, testUserId, joinRequest))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("이미 가입 신청이 진행 중입니다");
        }
    }

    @Nested
    @DisplayName("가입 신청 승인 테스트")
    class ApproveJoinRequestTest {

        @Test
        @DisplayName("정상적으로 가입 신청을 승인한다")
        void approveJoinRequest_success() {
            // given
            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .message("가입 희망합니다")
                            .build();
            setId(joinRequest, 1L);

            when(joinRequestRepository.findById(1L)).thenReturn(Optional.of(joinRequest));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.save(any(GuildMember.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            GuildMemberResponse response = guildMemberService.approveJoinRequest(1L, testMasterId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getUserId()).isEqualTo(testUserId);
            assertThat(response.getRole()).isEqualTo(GuildMemberRole.MEMBER);
            verify(guildMemberRepository).save(any(GuildMember.class));
            verify(eventPublisher).publishEvent(any(GuildJoinApprovedEvent.class));
        }

        @Test
        @DisplayName("길드 마스터 또는 부길드마스터만 가입 신청을 승인할 수 있다")
        void approveJoinRequest_failWhenNotMasterOrSubMaster() {
            // given
            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .message("가입 희망합니다")
                            .build();
            setId(joinRequest, 1L);

            String regularMemberId = "regular-member-id";
            GuildMember regularMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(regularMemberId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(joinRequestRepository.findById(1L)).thenReturn(Optional.of(joinRequest));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, regularMemberId))
                    .thenReturn(Optional.of(regularMember));

            // when & then
            assertThatThrownBy(() -> guildMemberService.approveJoinRequest(1L, regularMemberId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("길드 마스터 또는 부길드마스터만 이 작업을 수행할 수 있습니다");
        }

        @Test
        @DisplayName("이미 처리된 가입 신청은 승인할 수 없다")
        void approveJoinRequest_failWhenAlreadyProcessed() {
            // given
            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .message("가입 희망합니다")
                            .build();
            setId(joinRequest, 1L);
            joinRequest.reject(testMasterId, "거절");

            when(joinRequestRepository.findById(1L)).thenReturn(Optional.of(joinRequest));

            // when & then
            assertThatThrownBy(() -> guildMemberService.approveJoinRequest(1L, testMasterId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("이미 처리된 가입 신청입니다");
        }
    }

    @Nested
    @DisplayName("부길드마스터 가입 승인 테스트")
    class ApproveJoinRequestBySubMasterTest {

        @Test
        @DisplayName("부길드마스터도 가입 신청을 승인할 수 있다")
        void approveJoinRequest_bySubMaster_success() {
            // given
            String subMasterId = "sub-master-id";
            GuildMember subMasterMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(subMasterId)
                            .role(GuildMemberRole.SUB_MASTER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .message("가입 희망합니다")
                            .build();
            setId(joinRequest, 1L);

            when(joinRequestRepository.findById(1L)).thenReturn(Optional.of(joinRequest));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, subMasterId))
                    .thenReturn(Optional.of(subMasterMember));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.save(any(GuildMember.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            GuildMemberResponse response = guildMemberService.approveJoinRequest(1L, subMasterId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getUserId()).isEqualTo(testUserId);
            assertThat(response.getRole()).isEqualTo(GuildMemberRole.MEMBER);
            verify(guildMemberRepository).save(any(GuildMember.class));
        }
    }

    @Nested
    @DisplayName("가입 신청 거절 테스트")
    class RejectJoinRequestTest {

        @Test
        @DisplayName("가입 신청을 거절한다")
        void rejectJoinRequest_success() {
            // given
            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .status(JoinRequestStatus.PENDING)
                            .build();
            setId(joinRequest, 1L);

            when(joinRequestRepository.findById(1L)).thenReturn(Optional.of(joinRequest));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));

            // when
            GuildJoinRequestResponse response =
                    guildMemberService.rejectJoinRequest(1L, testMasterId, "테스트 거절 사유");

            // then
            assertThat(response).isNotNull();
            assertThat(joinRequest.getStatus()).isEqualTo(JoinRequestStatus.REJECTED);
            verify(eventPublisher).publishEvent(any(GuildJoinRejectedEvent.class));
        }

        @Test
        @DisplayName("이미 처리된 가입 신청을 거절하면 예외가 발생한다")
        void rejectJoinRequest_alreadyProcessed_throwsException() {
            // given
            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .status(JoinRequestStatus.APPROVED)
                            .build();
            setId(joinRequest, 1L);

            when(joinRequestRepository.findById(1L)).thenReturn(Optional.of(joinRequest));

            // when & then
            assertThatThrownBy(
                            () -> guildMemberService.rejectJoinRequest(1L, testMasterId, "거절 사유"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("이미 처리된 가입 신청입니다.");
        }
    }

    @Nested
    @DisplayName("길드 탈퇴 테스트")
    class LeaveGuildTest {

        @Test
        @DisplayName("정상적으로 길드를 탈퇴한다")
        void leaveGuild_success() {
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
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(member));
            when(userQueryFacadeService.getUserNickname(testUserId)).thenReturn("나가는멤버");

            // when
            guildMemberService.leaveGuild(1L, testUserId);

            // then
            assertThat(member.getStatus()).isEqualTo(GuildMemberStatus.LEFT);
            // 직접 나간 길드원은 단체채팅에 '길드를 떠났습니다' 메시지가 남는다 (회원 탈퇴 정리와 다르다)
            verify(eventPublisher).publishEvent(new GuildMemberLeftChatNotifyEvent(1L, "나가는멤버"));
            verify(eventPublisher).publishEvent(any(GuildMemberRemovedEvent.class));
        }

        @Test
        @DisplayName("길드 마스터는 탈퇴할 수 없다")
        void leaveGuild_failWhenMaster() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);

            // when & then
            assertThatThrownBy(() -> guildMemberService.leaveGuild(1L, testMasterId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("길드 마스터는 탈퇴할 수 없습니다");
        }

        @Test
        @DisplayName("길드 멤버가 아닌 사람이 탈퇴하면 예외가 발생한다")
        void leaveGuild_notMember_throwsException() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> guildMemberService.leaveGuild(1L, testUserId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("길드 멤버가 아닙니다");
        }

        @Test
        @DisplayName("이미 탈퇴한 멤버가 다시 탈퇴하면 예외가 발생한다")
        void leaveGuild_alreadyLeft_throwsException() {
            // given
            GuildMember leftMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.LEFT)
                            .joinedAt(LocalDateTime.now().minusDays(10))
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(leftMember));

            // when & then
            assertThatThrownBy(() -> guildMemberService.leaveGuild(1L, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("이미 탈퇴한 멤버입니다");
        }
    }

    @Nested
    @DisplayName("길드 마스터 이전 테스트")
    class TransferMasterTest {

        @Test
        @DisplayName("정상적으로 길드 마스터를 이전한다")
        void transferMaster_success() {
            // given
            String newMasterId = "new-master-id";

            GuildMember newMasterMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(newMasterId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, newMasterId))
                    .thenReturn(Optional.of(newMasterMember));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));

            // when
            guildMemberService.transferMaster(1L, testMasterId, newMasterId);

            // then
            assertThat(testGuild.getMasterId()).isEqualTo(newMasterId);
            assertThat(newMasterMember.getRole()).isEqualTo(GuildMemberRole.MASTER);
            assertThat(testMasterMember.getRole()).isEqualTo(GuildMemberRole.MEMBER);
        }

        @Test
        @DisplayName("길드 마스터만 마스터 권한을 이전할 수 있다")
        void transferMaster_failWhenNotMaster() {
            // given
            String nonMasterId = "non-master-id";
            String newMasterId = "new-master-id";

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            doThrow(new IllegalStateException("길드 마스터만 이 작업을 수행할 수 있습니다."))
                    .when(guildHelper)
                    .validateMaster(testGuild, nonMasterId);

            // when & then
            assertThatThrownBy(
                            () -> guildMemberService.transferMaster(1L, nonMasterId, newMasterId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("길드 마스터만 이 작업을 수행할 수 있습니다");
        }
    }

    @Nested
    @DisplayName("부길드마스터 승격 테스트")
    class PromoteToSubMasterTest {

        @Test
        @DisplayName("길드 마스터가 멤버를 부길드마스터로 승격시킨다")
        void promoteToSubMaster_success() {
            // given
            GuildMember targetMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(targetMember));
            when(userQueryFacadeService.getUserProfile(testUserId))
                    .thenReturn(
                            new UserProfileInfo(
                                    testUserId, "테스트유저", null, 1, null, null, null, "JP"));

            // when
            GuildMemberResponse response =
                    guildMemberService.promoteToSubMaster(1L, testMasterId, testUserId);

            // then
            assertThat(targetMember.getRole()).isEqualTo(GuildMemberRole.SUB_MASTER);
            assertThat(response.getRole()).isEqualTo(GuildMemberRole.SUB_MASTER);
            // LUT-904: 공개 국가(켠 멤버만)
            assertThat(response.getCountryCode()).isEqualTo("JP");
        }

        @Test
        @DisplayName("LUT-255: locale=en이면 승격 응답의 장착 칭호가 영어로 반환된다")
        void promoteToSubMaster_localeEn_returnsEnglishTitle() {
            // given
            GuildMember targetMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(targetMember));
            when(userQueryFacadeService.getUserProfile(testUserId))
                    .thenReturn(
                            new UserProfileInfo(testUserId, "테스트유저", null, 1, null, null, null));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(testUserId))
                    .thenReturn(
                            List.of(
                                    new UserTitleDto(
                                            1L,
                                            testUserId,
                                            10L,
                                            "용감한",
                                            "Brave",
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
                                            null)));

            // when
            GuildMemberResponse response =
                    guildMemberService.promoteToSubMaster(1L, testMasterId, testUserId, "en");

            // then
            assertThat(response.getEquippedTitleName()).isEqualTo("Brave");
            assertThat(response.getEquippedTitleRarity()).isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("LUT-255: locale이 없으면(기존 시그니처) 장착 칭호가 한국어로 유지된다")
        void promoteToSubMaster_noLocale_returnsKoreanTitle() {
            // given
            GuildMember targetMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(targetMember));
            when(userQueryFacadeService.getUserProfile(testUserId))
                    .thenReturn(
                            new UserProfileInfo(testUserId, "테스트유저", null, 1, null, null, null));
            when(gamificationQueryFacadeService.getEquippedTitlesByUserId(testUserId))
                    .thenReturn(
                            List.of(
                                    new UserTitleDto(
                                            1L,
                                            testUserId,
                                            10L,
                                            "용감한",
                                            "Brave",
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
                                            null)));

            // when
            GuildMemberResponse response =
                    guildMemberService.promoteToSubMaster(1L, testMasterId, testUserId);

            // then
            assertThat(response.getEquippedTitleName()).isEqualTo("용감한");
        }

        @Test
        @DisplayName("LUT-424: 승격 응답에 장착 아이템 희귀도가 포함된다")
        void promoteToSubMaster_setsEquippedItemRarities() {
            // given
            GuildMember targetMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(targetMember));
            when(userQueryFacadeService.getUserProfile(testUserId))
                    .thenReturn(
                            new UserProfileInfo(testUserId, "테스트유저", null, 1, null, null, null));
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(testUserId)))
                    .thenReturn(
                            Map.of(
                                    testUserId,
                                    List.of(
                                            new EquippedItemRarityDto(
                                                    "BASIC", TitleRarity.LEGENDARY))));

            // when
            GuildMemberResponse response =
                    guildMemberService.promoteToSubMaster(1L, testMasterId, testUserId);

            // then
            assertThat(response.getEquippedItemRarities()).hasSize(1);
            assertThat(response.getEquippedItemRarities().get(0).itemType()).isEqualTo("BASIC");
            assertThat(response.getEquippedItemRarities().get(0).rarity())
                    .isEqualTo(TitleRarity.LEGENDARY);
        }

        @Test
        @DisplayName("LUT-424: 아이템 희귀도 조회 실패 시에도 승격 응답은 빈 배열로 정상 반환된다")
        void promoteToSubMaster_itemRarityLookupFails_returnsEmptyList() {
            // given
            GuildMember targetMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(targetMember));
            when(userQueryFacadeService.getUserProfile(testUserId))
                    .thenReturn(
                            new UserProfileInfo(testUserId, "테스트유저", null, 1, null, null, null));
            when(gamificationQueryFacadeService.getEquippedItemRaritiesByUserIds(
                            List.of(testUserId)))
                    .thenThrow(new RuntimeException("gamification down"));

            // when
            GuildMemberResponse response =
                    guildMemberService.promoteToSubMaster(1L, testMasterId, testUserId);

            // then
            assertThat(response.getRole()).isEqualTo(GuildMemberRole.SUB_MASTER);
            assertThat(response.getEquippedItemRarities()).isEmpty();
        }

        /** LUT-1037: 승격·강등 대상 멤버 조회 준비 */
        private void givenTargetMember(GuildMemberRole role) {
            GuildMember targetMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(role)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(targetMember));
            when(userQueryFacadeService.getUserProfile(testUserId))
                    .thenReturn(
                            new UserProfileInfo(testUserId, "테스트유저", null, 1, null, null, null));
        }

        @Test
        @DisplayName("LUT-1037: 승격 응답 — 대상이 구독자면 is_subscriber true (구독 조회는 한 번)")
        void promoteToSubMaster_subscriber_isSubscriberTrue() {
            // given
            givenTargetMember(GuildMemberRole.MEMBER);
            when(gamificationQueryFacadeService.getSubscribedUserIds(List.of(testUserId)))
                    .thenReturn(java.util.Set.of(testUserId));

            // when
            GuildMemberResponse response =
                    guildMemberService.promoteToSubMaster(1L, testMasterId, testUserId);

            // then
            assertThat(response.getIsSubscriber()).isTrue();
            verify(gamificationQueryFacadeService).getSubscribedUserIds(List.of(testUserId));
        }

        @Test
        @DisplayName("LUT-1037: 승격 응답 — 구독자가 아니면 false, 구독 조회가 실패해도 승격은 되고 false 다")
        void promoteToSubMaster_nonSubscriberOrLookupFails_isSubscriberFalse() {
            // given - 첫 호출(강등)은 비구독자, 두 번째 호출(승격)은 조회 실패
            givenTargetMember(GuildMemberRole.SUB_MASTER);
            when(gamificationQueryFacadeService.getSubscribedUserIds(List.of(testUserId)))
                    .thenReturn(java.util.Set.of())
                    .thenThrow(new RuntimeException("gamification down"));

            // when
            GuildMemberResponse demoted =
                    guildMemberService.demoteFromSubMaster(1L, testMasterId, testUserId);
            GuildMemberResponse promoted =
                    guildMemberService.promoteToSubMaster(1L, testMasterId, testUserId);

            // then
            assertThat(demoted.getRole()).isEqualTo(GuildMemberRole.MEMBER);
            assertThat(demoted.getIsSubscriber()).isFalse();
            assertThat(promoted.getRole()).isEqualTo(GuildMemberRole.SUB_MASTER);
            assertThat(promoted.getIsSubscriber()).isFalse();
        }

        @Test
        @DisplayName("길드 마스터가 아닌 사람은 승격시킬 수 없다")
        void promoteToSubMaster_failWhenNotMaster() {
            // given
            String nonMasterId = "non-master-id";
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            doThrow(new IllegalStateException("길드 마스터만 이 작업을 수행할 수 있습니다."))
                    .when(guildHelper)
                    .validateMaster(testGuild, nonMasterId);

            // when & then
            assertThatThrownBy(
                            () ->
                                    guildMemberService.promoteToSubMaster(
                                            1L, nonMasterId, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("길드 마스터만");
        }

        @Test
        @DisplayName("이미 부길드마스터인 멤버는 승격할 수 없다")
        void promoteToSubMaster_failWhenAlreadySubMaster() {
            // given
            GuildMember subMasterMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.SUB_MASTER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(subMasterMember));

            // when & then
            assertThatThrownBy(
                            () ->
                                    guildMemberService.promoteToSubMaster(
                                            1L, testMasterId, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("이미 부길드마스터입니다");
        }

        @Test
        @DisplayName("마스터 역할인 멤버는 부길드마스터로 승격할 수 없다")
        void promoteToSubMaster_failWhenTargetIsMaster() {
            // given
            GuildMember masterAsTarget =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId("another-master")
                            .role(GuildMemberRole.MASTER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, "another-master"))
                    .thenReturn(Optional.of(masterAsTarget));

            // when & then
            assertThatThrownBy(
                            () ->
                                    guildMemberService.promoteToSubMaster(
                                            1L, testMasterId, "another-master"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("길드 마스터는 승격 대상이 아닙니다");
        }

        @Test
        @DisplayName("비활성 멤버는 부길드마스터로 승격할 수 없다")
        void promoteToSubMaster_failWhenNotActive() {
            // given
            GuildMember leftMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.LEFT)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(leftMember));

            // when & then
            assertThatThrownBy(
                            () ->
                                    guildMemberService.promoteToSubMaster(
                                            1L, testMasterId, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("활성 상태의 멤버만 승격할 수 있습니다");
        }

        @Test
        @DisplayName("자기 자신을 부길드마스터로 승격할 수 없다")
        void promoteToSubMaster_failWhenSelf() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);

            // when & then
            assertThatThrownBy(
                            () ->
                                    guildMemberService.promoteToSubMaster(
                                            1L, testMasterId, testMasterId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("자기 자신을 부길드마스터로 승격할 수 없습니다");
        }
    }

    @Nested
    @DisplayName("부길드마스터 강등 테스트")
    class DemoteFromSubMasterTest {

        @Test
        @DisplayName("길드 마스터가 부길드마스터를 일반 멤버로 강등시킨다")
        void demoteFromSubMaster_success() {
            // given
            GuildMember subMasterMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.SUB_MASTER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(subMasterMember));
            when(userQueryFacadeService.getUserProfile(testUserId))
                    .thenReturn(
                            new UserProfileInfo(testUserId, "테스트유저", null, 1, null, null, null));

            // when
            GuildMemberResponse response =
                    guildMemberService.demoteFromSubMaster(1L, testMasterId, testUserId);

            // then
            assertThat(subMasterMember.getRole()).isEqualTo(GuildMemberRole.MEMBER);
            assertThat(response.getRole()).isEqualTo(GuildMemberRole.MEMBER);
        }

        @Test
        @DisplayName("부길드마스터가 아닌 멤버는 강등할 수 없다")
        void demoteFromSubMaster_failWhenNotSubMaster() {
            // given
            GuildMember normalMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(normalMember));

            // when & then
            assertThatThrownBy(
                            () ->
                                    guildMemberService.demoteFromSubMaster(
                                            1L, testMasterId, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("부길드마스터만 강등할 수 있습니다");
        }
    }

    @Nested
    @DisplayName("멤버 추방 테스트")
    class KickMemberTest {

        @Test
        @DisplayName("길드 마스터가 일반 멤버를 추방한다")
        void kickMember_byMaster_success() {
            // given
            GuildMember targetMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(targetMember));
            when(userQueryFacadeService.getUserNickname(testUserId)).thenReturn("추방멤버");

            // when
            guildMemberService.kickMember(1L, testMasterId, testUserId);

            // then
            assertThat(targetMember.getStatus()).isEqualTo(GuildMemberStatus.KICKED);
            // 추방은 단체채팅에 추방 메시지가 남는다
            verify(eventPublisher).publishEvent(new GuildMemberKickedChatNotifyEvent(1L, "추방멤버"));
            verify(eventPublisher).publishEvent(any(GuildMemberRemovedEvent.class));
        }

        @Test
        @DisplayName("부길드마스터가 일반 멤버를 추방한다")
        void kickMember_bySubMaster_success() {
            // given
            String subMasterId = "sub-master-id";
            GuildMember subMasterMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(subMasterId)
                            .role(GuildMemberRole.SUB_MASTER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            GuildMember targetMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, subMasterId))
                    .thenReturn(Optional.of(subMasterMember));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(targetMember));

            // when
            guildMemberService.kickMember(1L, subMasterId, testUserId);

            // then
            assertThat(targetMember.getStatus()).isEqualTo(GuildMemberStatus.KICKED);
        }

        @Test
        @DisplayName("부길드마스터는 다른 부길드마스터를 추방할 수 없다")
        void kickMember_subMasterCannotKickSubMaster() {
            // given
            String subMasterId1 = "sub-master-id-1";
            String subMasterId2 = "sub-master-id-2";
            GuildMember subMasterMember1 =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(subMasterId1)
                            .role(GuildMemberRole.SUB_MASTER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            GuildMember subMasterMember2 =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(subMasterId2)
                            .role(GuildMemberRole.SUB_MASTER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, subMasterId1))
                    .thenReturn(Optional.of(subMasterMember1));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, subMasterId2))
                    .thenReturn(Optional.of(subMasterMember2));

            // when & then
            assertThatThrownBy(() -> guildMemberService.kickMember(1L, subMasterId1, subMasterId2))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("부길드마스터는 다른 부길드마스터나 길드 마스터를 추방할 수 없습니다");
        }

        @Test
        @DisplayName("일반 멤버는 추방 권한이 없다")
        void kickMember_memberCannotKick() {
            // given
            String memberId = "member-id";
            GuildMember normalMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(memberId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, memberId))
                    .thenReturn(Optional.of(normalMember));

            // when & then
            assertThatThrownBy(() -> guildMemberService.kickMember(1L, memberId, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("길드 마스터 또는 부길드마스터만 멤버를 추방할 수 있습니다");
        }

        @Test
        @DisplayName("자기 자신을 추방할 수 없다")
        void kickMember_cannotKickSelf() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);

            // when & then
            assertThatThrownBy(() -> guildMemberService.kickMember(1L, testMasterId, testMasterId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("자기 자신을 추방할 수 없습니다");
        }

        @Test
        @DisplayName("이미 탈퇴한 멤버는 추방할 수 없다")
        void kickMember_alreadyLeft_throwsException() {
            // given
            GuildMember leftMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.LEFT)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(leftMember));

            // when & then
            assertThatThrownBy(() -> guildMemberService.kickMember(1L, testMasterId, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("이미 탈퇴하거나 추방된 멤버입니다");
        }

        @Test
        @DisplayName("추방 대상이 마스터이면 예외가 발생한다")
        void kickMember_targetIsMaster_throwsException() {
            // given
            GuildMember targetMasterMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId("another-id")
                            .role(GuildMemberRole.MASTER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, "another-id"))
                    .thenReturn(Optional.of(targetMasterMember));

            // when & then
            assertThatThrownBy(() -> guildMemberService.kickMember(1L, testMasterId, "another-id"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("길드 마스터는 추방할 수 없습니다");
        }
    }

    @Nested
    @DisplayName("가입 신청 대기 목록 조회 테스트")
    class GetPendingJoinRequestsTest {

        @Test
        @DisplayName("가입 신청 대기 목록을 조회한다")
        void getPendingJoinRequests_success() {
            // given
            Pageable pageable = PageRequest.of(0, 10);
            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .message("가입 희망합니다")
                            .status(JoinRequestStatus.PENDING)
                            .build();
            setId(joinRequest, 1L);

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(joinRequestRepository.findPendingRequests(eq(1L), any(Pageable.class)))
                    .thenReturn(
                            new org.springframework.data.domain.PageImpl<>(List.of(joinRequest)));
            // LUT-905: 신청자 공개 국가(프로필 값)
            when(userQueryFacadeService.getUserProfile(testUserId))
                    .thenReturn(
                            new io.pinkspider.global.facade.dto.UserProfileInfo(
                                    testUserId, "신청자", null, 1, null, null, null, "KR"));

            // when
            org.springframework.data.domain.Page<GuildJoinRequestResponse> result =
                    guildMemberService.getPendingJoinRequests(1L, testMasterId, pageable);

            // then
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getStatus()).isEqualTo(JoinRequestStatus.PENDING);
            assertThat(result.getContent().get(0).getRequesterNickname()).isEqualTo("신청자");
            assertThat(result.getContent().get(0).getRequesterCountryCode()).isEqualTo("KR");
        }
    }

    @Nested
    @DisplayName("길드 재가입 테스트")
    class RejoinGuildTest {

        @Test
        @DisplayName("OPEN 길드에서 탈퇴 후 재가입하면 기존 멤버십이 재활성화된다")
        void requestJoin_openGuild_rejoinAfterLeave_success() {
            // given
            Guild openGuild =
                    Guild.builder()
                            .name("오픈 길드")
                            .description("오픈 길드 설명")
                            .visibility(GuildVisibility.PUBLIC)
                            .joinType(GuildJoinType.OPEN)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(openGuild, 1L);

            GuildMember leftMember =
                    GuildMember.builder()
                            .guild(openGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.LEFT)
                            .joinedAt(LocalDateTime.now().minusDays(10))
                            .leftAt(LocalDateTime.now().minusDays(1))
                            .build();
            setId(leftMember, 1L);

            GuildJoinRequestDto joinRequest = GuildJoinRequestDto.builder().build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(openGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(leftMember));

            // when
            GuildJoinRequestResponse response =
                    guildMemberService.requestJoin(1L, testUserId, joinRequest);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(JoinRequestStatus.APPROVED);
            assertThat(response.getIsMember()).isTrue();
            assertThat(response.getCurrentMemberCount()).isNotNull();
            assertThat(response.getGuildName()).isEqualTo("오픈 길드");
            assertThat(leftMember.getStatus()).isEqualTo(GuildMemberStatus.ACTIVE);
            assertThat(leftMember.getRole()).isEqualTo(GuildMemberRole.MEMBER);
            assertThat(leftMember.getLeftAt()).isNull();
            // save가 호출되지 않음 (기존 레코드 업데이트)
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
        }

        @Test
        @DisplayName("OPEN 길드에서 추방 후 재가입하면 기존 멤버십이 재활성화된다")
        void requestJoin_openGuild_rejoinAfterKick_success() {
            // given
            Guild openGuild =
                    Guild.builder()
                            .name("오픈 길드")
                            .description("오픈 길드 설명")
                            .visibility(GuildVisibility.PUBLIC)
                            .joinType(GuildJoinType.OPEN)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(openGuild, 1L);

            GuildMember kickedMember =
                    GuildMember.builder()
                            .guild(openGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.KICKED)
                            .joinedAt(LocalDateTime.now().minusDays(10))
                            .leftAt(LocalDateTime.now().minusDays(1))
                            .build();
            setId(kickedMember, 1L);

            GuildJoinRequestDto joinRequest = GuildJoinRequestDto.builder().build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(openGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(kickedMember));

            // when
            GuildJoinRequestResponse response =
                    guildMemberService.requestJoin(1L, testUserId, joinRequest);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(JoinRequestStatus.APPROVED);
            assertThat(response.getIsMember()).isTrue();
            assertThat(response.getCurrentMemberCount()).isNotNull();
            assertThat(kickedMember.getStatus()).isEqualTo(GuildMemberStatus.ACTIVE);
            assertThat(kickedMember.getRole()).isEqualTo(GuildMemberRole.MEMBER);
            assertThat(kickedMember.getLeftAt()).isNull();
        }

        @Test
        @DisplayName("APPROVAL_REQUIRED 길드에서 탈퇴 후 재가입 승인 시 기존 멤버십이 재활성화된다")
        void approveJoinRequest_rejoinAfterLeave_success() {
            // given
            GuildMember leftMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.LEFT)
                            .joinedAt(LocalDateTime.now().minusDays(10))
                            .leftAt(LocalDateTime.now().minusDays(1))
                            .build();
            setId(leftMember, 1L);

            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .message("재가입 희망합니다")
                            .build();
            setId(joinRequest, 1L);

            when(joinRequestRepository.findById(1L)).thenReturn(Optional.of(joinRequest));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(leftMember));

            // when
            GuildMemberResponse response = guildMemberService.approveJoinRequest(1L, testMasterId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getUserId()).isEqualTo(testUserId);
            assertThat(response.getRole()).isEqualTo(GuildMemberRole.MEMBER);
            assertThat(leftMember.getStatus()).isEqualTo(GuildMemberStatus.ACTIVE);
            assertThat(leftMember.getLeftAt()).isNull();
            // save가 호출되지 않음 (기존 레코드 업데이트)
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
        }

        @Test
        @DisplayName("신규 가입자에 대한 OPEN 길드 가입은 새 멤버를 생성한다")
        void requestJoin_openGuild_newMember_createsMembership() {
            // given
            Guild openGuild =
                    Guild.builder()
                            .name("오픈 길드")
                            .description("오픈 길드 설명")
                            .visibility(GuildVisibility.PUBLIC)
                            .joinType(GuildJoinType.OPEN)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(openGuild, 1L);

            GuildJoinRequestDto joinRequest = GuildJoinRequestDto.builder().build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(openGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.empty());
            when(guildMemberRepository.save(any(GuildMember.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            GuildJoinRequestResponse response =
                    guildMemberService.requestJoin(1L, testUserId, joinRequest);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(JoinRequestStatus.APPROVED);
            assertThat(response.getIsMember()).isTrue();
            assertThat(response.getCurrentMemberCount()).isNotNull();
            assertThat(response.getGuildName()).isEqualTo("오픈 길드");
            verify(guildMemberRepository).save(any(GuildMember.class));
        }

        @Test
        @DisplayName("신규 가입자에 대한 APPROVAL_REQUIRED 길드 승인은 새 멤버를 생성한다")
        void approveJoinRequest_newMember_createsMembership() {
            // given
            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .message("가입 희망합니다")
                            .build();
            setId(joinRequest, 1L);

            when(joinRequestRepository.findById(1L)).thenReturn(Optional.of(joinRequest));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.empty());
            when(guildMemberRepository.save(any(GuildMember.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            GuildMemberResponse response = guildMemberService.approveJoinRequest(1L, testMasterId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getUserId()).isEqualTo(testUserId);
            assertThat(response.getRole()).isEqualTo(GuildMemberRole.MEMBER);
            verify(guildMemberRepository).save(any(GuildMember.class));
        }
    }

    @Nested
    @DisplayName("초대를 통한 가입 테스트")
    class InviteMemberTest {

        @Test
        @DisplayName("비공개 길드에 초대로 신규 멤버를 추가한다")
        void inviteMember_newMember_success() {
            // given
            Guild privateGuild =
                    Guild.builder()
                            .name("비공개 길드")
                            .description("비공개")
                            .visibility(GuildVisibility.PRIVATE)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(privateGuild, 2L);

            when(guildHelper.findActiveGuildById(2L)).thenReturn(privateGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(2L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.isActiveMember(2L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(2L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(2L, testUserId))
                    .thenReturn(Optional.empty());
            when(guildMemberRepository.save(any(GuildMember.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            when(userQueryFacadeService.getUserNickname(testUserId)).thenReturn("테스트유저");

            // when
            GuildMemberResponse response =
                    guildMemberService.inviteMember(2L, testMasterId, testUserId);

            // then
            assertThat(response).isNotNull();
            assertThat(response.getUserId()).isEqualTo(testUserId);
            verify(guildMemberRepository).save(any(GuildMember.class));
        }

        @Test
        @DisplayName("이미 길드 멤버이면 초대할 수 없다")
        void inviteMember_alreadyMember_throwsException() {
            // given
            Guild privateGuild =
                    Guild.builder()
                            .name("비공개 길드")
                            .visibility(GuildVisibility.PRIVATE)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(privateGuild, 2L);

            when(guildHelper.findActiveGuildById(2L)).thenReturn(privateGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(2L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.isActiveMember(2L, testUserId)).thenReturn(true);

            // when & then
            assertThatThrownBy(() -> guildMemberService.inviteMember(2L, testMasterId, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("이미 길드 멤버입니다");
        }

        @Test
        @DisplayName("길드 정원이 가득 찼으면 초대할 수 없다")
        void inviteMember_guildFull_throwsException() {
            // given
            Guild privateGuild =
                    Guild.builder()
                            .name("비공개 길드")
                            .visibility(GuildVisibility.PRIVATE)
                            .masterId(testMasterId)
                            .maxMembers(10)
                            .categoryId(testCategoryId)
                            .build();
            setId(privateGuild, 2L);

            when(guildHelper.findActiveGuildById(2L)).thenReturn(privateGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(2L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.isActiveMember(2L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(2L)).thenReturn(10L);

            // when & then
            assertThatThrownBy(() -> guildMemberService.inviteMember(2L, testMasterId, testUserId))
                    .isInstanceOfSatisfying(
                            GuildCapacityException.class, GuildMemberServiceTest::assertGuildFull);
        }

        @Test
        @DisplayName("탈퇴한 멤버를 다시 초대하면 재가입 처리된다")
        void inviteMember_rejoinAfterLeave_success() {
            // given
            Guild privateGuild =
                    Guild.builder()
                            .name("비공개 길드")
                            .visibility(GuildVisibility.PRIVATE)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(privateGuild, 2L);

            GuildMember leftMember =
                    GuildMember.builder()
                            .guild(privateGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.LEFT)
                            .joinedAt(LocalDateTime.now().minusDays(10))
                            .leftAt(LocalDateTime.now().minusDays(1))
                            .build();
            setId(leftMember, 1L);

            when(guildHelper.findActiveGuildById(2L)).thenReturn(privateGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(2L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.isActiveMember(2L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(2L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(2L, testUserId))
                    .thenReturn(Optional.of(leftMember));
            when(userQueryFacadeService.getUserNickname(testUserId)).thenReturn("테스트유저");

            // when
            GuildMemberResponse response =
                    guildMemberService.inviteMember(2L, testMasterId, testUserId);

            // then
            assertThat(response).isNotNull();
            assertThat(leftMember.getStatus()).isEqualTo(GuildMemberStatus.ACTIVE);
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
        }
    }

    @Nested
    @DisplayName("가입 신청 추가 예외 테스트")
    class ApproveJoinRequestExtraTest {

        @Test
        @DisplayName("가입 신청이 존재하지 않으면 예외가 발생한다")
        void approveJoinRequest_notFound_throwsException() {
            // given
            when(joinRequestRepository.findById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> guildMemberService.approveJoinRequest(999L, testMasterId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("가입 신청을 찾을 수 없습니다");
        }

        @Test
        @DisplayName("길드 정원이 가득 찬 상태에서 승인하면 예외가 발생한다")
        void approveJoinRequest_guildFull_throwsException() {
            // given
            GuildJoinRequest joinRequest =
                    GuildJoinRequest.builder()
                            .guild(testGuild)
                            .requesterId(testUserId)
                            .message("가입 희망합니다")
                            .build();
            setId(joinRequest, 1L);

            when(joinRequestRepository.findById(1L)).thenReturn(Optional.of(joinRequest));
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testMasterId))
                    .thenReturn(Optional.of(testMasterMember));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(50L); // maxMembers = 50

            // when & then
            assertThatThrownBy(() -> guildMemberService.approveJoinRequest(1L, testMasterId))
                    .isInstanceOfSatisfying(
                            GuildCapacityException.class, GuildMemberServiceTest::assertGuildFull);
        }
    }

    @Nested
    @DisplayName("가입 신청 거절 추가 테스트")
    class RejectJoinRequestExtraTest {

        @Test
        @DisplayName("가입 신청이 존재하지 않으면 예외가 발생한다")
        void rejectJoinRequest_notFound_throwsException() {
            // given
            when(joinRequestRepository.findById(999L)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> guildMemberService.rejectJoinRequest(999L, testMasterId, "거절"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("가입 신청을 찾을 수 없습니다");
        }
    }

    @Nested
    @DisplayName("마스터 이전 추가 예외 테스트")
    class TransferMasterExtraTest {

        @Test
        @DisplayName("새 마스터 대상이 길드원이 아니면 예외가 발생한다")
        void transferMaster_newMasterNotMember_throwsException() {
            // given
            String newMasterId = "new-master-id";

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, newMasterId))
                    .thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(
                            () -> guildMemberService.transferMaster(1L, testMasterId, newMasterId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("새 길드 마스터가 길드원이 아닙니다");
        }

        @Test
        @DisplayName("새 마스터 대상이 비활성 멤버이면 예외가 발생한다")
        void transferMaster_newMasterInactive_throwsException() {
            // given
            String newMasterId = "new-master-id";
            GuildMember inactiveMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(newMasterId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.LEFT)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, newMasterId))
                    .thenReturn(Optional.of(inactiveMember));

            // when & then
            assertThatThrownBy(
                            () -> guildMemberService.transferMaster(1L, testMasterId, newMasterId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("활성 상태의 길드원만 마스터가 될 수 있습니다");
        }
    }

    @Nested
    @DisplayName("회원 탈퇴 멤버십 정리 테스트 (LUT-287)")
    class CleanupMembershipsForWithdrawnUserTest {

        @Test
        @DisplayName("일반 멤버는 탈퇴 처리하고 미션 정리 이벤트만 발행한다 — 단체채팅에 떠났다는 메시지를 남기지 않는다")
        void cleanup_regularMember_leavesWithoutChatNotice() {
            // given
            GuildMember member =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();

            when(guildMemberRepository.findAllActiveGuildMemberships(testUserId))
                    .thenReturn(List.of(member));

            // when
            guildMemberService.cleanupMembershipsForWithdrawnUser(testUserId);

            // then
            assertThat(member.isActive()).isFalse();
            // LUT-972: 회원 탈퇴한 유저의 정보는 길드원에게 알리지 않는다 — 닉네임도 읽지 않는다
            verify(eventPublisher, never()).publishEvent(any(GuildMemberLeftChatNotifyEvent.class));
            verify(userQueryFacadeService, never()).getUserNickname(anyString());
            verify(eventPublisher).publishEvent(new GuildMemberRemovedEvent(testUserId, 1L));
        }

        @Test
        @DisplayName("마스터는 남는 길드원을 승계 서비스에 넘겨 새 마스터를 정한 뒤 탈퇴 처리한다 (LUT-969)")
        void cleanup_master_delegatesSuccessionThenLeaves() {
            // given
            GuildMember subMaster =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId("sub-master-id")
                            .role(GuildMemberRole.SUB_MASTER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now())
                            .build();
            GuildMember olderMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId("older-member-id")
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.ACTIVE)
                            .joinedAt(LocalDateTime.now().minusDays(30))
                            .build();

            when(guildMemberRepository.findAllActiveGuildMemberships(testMasterId))
                    .thenReturn(List.of(testMasterMember));
            when(guildMemberRepository.findByGuildIdAndStatus(1L, GuildMemberStatus.ACTIVE))
                    .thenReturn(List.of(testMasterMember, olderMember, subMaster));
            // 누구에게 넘길지(길드 미션 참여 → 경험치, 없으면 예전 순서)는 승계 서비스가 정한다
            when(guildMasterSuccessionService.succeedOnWithdrawal(
                            eq(testGuild),
                            eq(testMasterMember),
                            eq(List.of(olderMember, subMaster)),
                            any(LocalDateTime.class)))
                    .thenReturn(olderMember);

            // when
            guildMemberService.cleanupMembershipsForWithdrawnUser(testMasterId);

            // then — 탈퇴하는 마스터는 넘겨받을 후보에 들어가지 않고, 승계 뒤에 탈퇴 처리된다
            assertThat(testMasterMember.isActive()).isFalse();
            // LUT-972: 승계 뒤 빠지는 마스터도 단체채팅에 떠났다는 메시지를 남기지 않는다
            verify(eventPublisher, never()).publishEvent(any(GuildMemberLeftChatNotifyEvent.class));
            verify(userQueryFacadeService, never()).getUserNickname(anyString());
            verify(eventPublisher).publishEvent(any(GuildMemberRemovedEvent.class));
        }

        @Test
        @DisplayName("마스터가 마지막 멤버면 길드를 해체한다")
        void cleanup_soleMaster_dissolvesGuild() {
            // given
            when(guildMemberRepository.findAllActiveGuildMemberships(testMasterId))
                    .thenReturn(List.of(testMasterMember));
            when(guildMemberRepository.findByGuildIdAndStatus(1L, GuildMemberStatus.ACTIVE))
                    .thenReturn(List.of(testMasterMember));

            // when
            guildMemberService.cleanupMembershipsForWithdrawnUser(testMasterId);

            // then
            assertThat(testMasterMember.isActive()).isFalse();
            assertThat(testGuild.getIsActive()).isFalse();
            // 넘겨받을 길드원이 없으므로 승계하지 않는다
            verifyNoInteractions(guildMasterSuccessionService);
            // 해체된 길드에는 채팅 알림을 남기지 않고 미션 정리 이벤트만 발행
            verify(eventPublisher, never()).publishEvent(any(GuildMemberLeftChatNotifyEvent.class));
            verify(eventPublisher).publishEvent(any(GuildMemberRemovedEvent.class));
            // LUT-947: 해체한 길드의 이름·소개 번역문을 지운다
            verify(eventPublisher)
                    .publishEvent(
                            TranslationInvalidatedEvent.of(ContentType.GUILD, testGuild.getId()));
        }

        @Test
        @DisplayName("활성 멤버십이 없으면 아무 것도 하지 않는다")
        void cleanup_noMemberships_noop() {
            // given
            when(guildMemberRepository.findAllActiveGuildMemberships(testUserId))
                    .thenReturn(List.of());

            // when
            guildMemberService.cleanupMembershipsForWithdrawnUser(testUserId);

            // then
            verify(eventPublisher, never()).publishEvent(any());
            verify(userQueryFacadeService, never()).getUserNickname(anyString());
        }
    }

    @Nested
    @DisplayName("addActiveMember(초대 링크 합류 공통 경로) 테스트")
    class AddActiveMemberTest {

        @Test
        @DisplayName("신규 유저를 활성 멤버로 추가하고 가입 이벤트를 발행한다")
        void addsNewMember() {
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.empty());
            when(userQueryFacadeService.getUserNickname(testUserId)).thenReturn("유저");

            guildMemberService.addActiveMember(testGuild, testUserId);

            verify(guildMemberRepository).save(any(GuildMember.class));
            verify(eventPublisher).publishEvent(any(GuildJoinedEvent.class));
            verify(eventPublisher).publishEvent(any(GuildMemberJoinedChatNotifyEvent.class));
        }

        @Test
        @DisplayName("이미 활성 멤버면 멱등하게 아무것도 하지 않는다")
        void alreadyMemberIsNoop() {
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(true);

            guildMemberService.addActiveMember(testGuild, testUserId);

            verify(guildMemberRepository, never()).save(any(GuildMember.class));
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("정원이 가득 차면 예외를 던진다")
        void fullGuildThrows() {
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(50L);

            assertThatThrownBy(() -> guildMemberService.addActiveMember(testGuild, testUserId))
                    .isInstanceOfSatisfying(
                            GuildCapacityException.class, GuildMemberServiceTest::assertGuildFull);
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("탈퇴 이력이 있으면 재가입 처리한다")
        void rejoinsLeftMember() {
            GuildMember leftMember =
                    GuildMember.builder()
                            .guild(testGuild)
                            .userId(testUserId)
                            .role(GuildMemberRole.MEMBER)
                            .status(GuildMemberStatus.LEFT)
                            .build();
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.of(leftMember));
            when(userQueryFacadeService.getUserNickname(testUserId)).thenReturn("유저");

            guildMemberService.addActiveMember(testGuild, testUserId);

            assertThat(leftMember.getStatus()).isEqualTo(GuildMemberStatus.ACTIVE);
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
            verify(eventPublisher).publishEvent(any(GuildJoinedEvent.class));
        }
    }

    /**
     * 초대 링크 참여 — 세 길드 종류(공개 + 자유 가입 · 공개 + 승인 가입 · 비공개) × (새 사람 · 이미 길드원 · 이미 신청함 · 정원 참).
     *
     * <p>공개 + 승인 가입 길드만 승인 대기 신청을 만들고, 나머지는 바로 가입시킨다. 예전에는 어떤 길드든 바로 가입됐다(LUT-1027).
     */
    @Nested
    @DisplayName("joinByInviteLink — 초대 링크 참여 (바로 가입 / 승인 대기)")
    class JoinByInviteLinkTest {

        private Guild guild(GuildVisibility visibility, GuildJoinType joinType) {
            Guild guild =
                    Guild.builder()
                            .name("초대 링크 길드")
                            .visibility(visibility)
                            .joinType(joinType)
                            .masterId(testMasterId)
                            .maxMembers(50)
                            .categoryId(testCategoryId)
                            .build();
            setId(guild, 1L);
            return guild;
        }

        /** 공개 + 승인 가입 — 초대 링크로 와도 승인을 거치는 길드 */
        private Guild approvalGuild() {
            return guild(GuildVisibility.PUBLIC, GuildJoinType.APPROVAL_REQUIRED);
        }

        private void givenNoPendingRequest() {
            when(joinRequestRepository.findFirstByGuildIdAndRequesterIdAndStatusOrderByIdAsc(
                            1L, testUserId, JoinRequestStatus.PENDING))
                    .thenReturn(Optional.empty());
        }

        private void givenSavedRequestGetsId(long requestId) {
            when(joinRequestRepository.save(any(GuildJoinRequest.class)))
                    .thenAnswer(
                            invocation -> {
                                GuildJoinRequest request = invocation.getArgument(0);
                                setId(request, requestId);
                                return request;
                            });
        }

        private static void assertJoined(GuildInviteJoinResponse response) {
            assertThat(response.guildId()).isEqualTo(1L);
            assertThat(response.status()).isEqualTo(GuildInviteJoinStatus.JOINED);
            assertThat(response.joinRequestId()).isNull();
        }

        private static void assertPending(GuildInviteJoinResponse response, long requestId) {
            assertThat(response.guildId()).isEqualTo(1L);
            assertThat(response.status()).isEqualTo(GuildInviteJoinStatus.PENDING);
            assertThat(response.joinRequestId()).isEqualTo(requestId);
        }

        // ---- 바로 가입되는 길드: 공개 + 자유 가입, 비공개(초대 전용 — 가입 방식 값과 상관없이)

        @ParameterizedTest(name = "{0} + {1}")
        @CsvSource({"PUBLIC, OPEN", "PRIVATE, OPEN", "PRIVATE, APPROVAL_REQUIRED"})
        @DisplayName(
                "바로 가입 길드 — 새 사람은 바로 길드원이 되고 JOINED. 가입 신청 표는 보지도 쓰지도 않는다(남아 있는 대기 신청이 있어도 같다)")
        void immediate_newUserJoins(GuildVisibility visibility, GuildJoinType joinType) {
            Guild guild = guild(visibility, joinType);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.findByGuildIdAndUserId(1L, testUserId))
                    .thenReturn(Optional.empty());
            when(userQueryFacadeService.getUserNickname(testUserId)).thenReturn("유저");

            GuildInviteJoinResponse response =
                    guildMemberService.joinByInviteLink(guild, testUserId);

            assertJoined(response);
            verify(guildMemberRepository).save(any(GuildMember.class));
            verify(eventPublisher).publishEvent(any(GuildJoinedEvent.class));
            verify(eventPublisher).publishEvent(any(GuildMemberJoinedChatNotifyEvent.class));
            verify(eventPublisher, never()).publishEvent(any(GuildJoinRequestedEvent.class));
            verifyNoInteractions(joinRequestRepository);
        }

        @ParameterizedTest(name = "{0} + {1}")
        @CsvSource({"PUBLIC, OPEN", "PRIVATE, OPEN", "PRIVATE, APPROVAL_REQUIRED"})
        @DisplayName("바로 가입 길드 — 이미 길드원이면 아무것도 하지 않고 JOINED (멱등)")
        void immediate_alreadyMember(GuildVisibility visibility, GuildJoinType joinType) {
            Guild guild = guild(visibility, joinType);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(true);

            GuildInviteJoinResponse response =
                    guildMemberService.joinByInviteLink(guild, testUserId);

            assertJoined(response);
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
            verifyNoInteractions(joinRequestRepository, eventPublisher);
        }

        @ParameterizedTest(name = "{0} + {1}")
        @CsvSource({"PUBLIC, OPEN", "PRIVATE, OPEN", "PRIVATE, APPROVAL_REQUIRED"})
        @DisplayName("바로 가입 길드 — 정원이 차 있으면 400 040104, 길드원도 신청도 만들지 않는다")
        void immediate_fullGuild(GuildVisibility visibility, GuildJoinType joinType) {
            Guild guild = guild(visibility, joinType);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(50L);

            assertThatThrownBy(() -> guildMemberService.joinByInviteLink(guild, testUserId))
                    .isInstanceOfSatisfying(
                            GuildCapacityException.class, GuildMemberServiceTest::assertGuildFull);
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
            verifyNoInteractions(joinRequestRepository, eventPublisher);
        }

        // ---- 승인을 거치는 길드: 공개 + 승인 가입

        @Test
        @DisplayName("승인 가입 길드 — 새 사람은 가입되지 않고 승인 대기 신청이 만들어진다. 마스터·부길드마스터에게 가입 신청 알림이 간다")
        void approval_newUserCreatesPendingRequest() {
            Guild guild = approvalGuild();
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            givenNoPendingRequest();
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            givenSavedRequestGetsId(77L);
            when(guildMemberRepository.findOfficerUserIdsByGuildId(1L))
                    .thenReturn(List.of(testMasterId, "sub-master-id"));
            when(userQueryFacadeService.getUserNickname(testUserId)).thenReturn("신청자닉네임");

            GuildInviteJoinResponse response =
                    guildMemberService.joinByInviteLink(guild, testUserId);

            assertPending(response, 77L);

            // 신청은 가입 신청(requestJoin)이 만드는 것과 같은 모양 — 메시지만 없다
            ArgumentCaptor<GuildJoinRequest> requestCaptor =
                    ArgumentCaptor.forClass(GuildJoinRequest.class);
            verify(joinRequestRepository).save(requestCaptor.capture());
            GuildJoinRequest saved = requestCaptor.getValue();
            assertThat(saved.getGuild()).isSameAs(guild);
            assertThat(saved.getRequesterId()).isEqualTo(testUserId);
            assertThat(saved.getMessage()).isNull();
            assertThat(saved.getStatus()).isEqualTo(JoinRequestStatus.PENDING);

            // 알림은 가입 신청 이벤트 하나뿐 — 가입 이벤트(업적·채팅 가입 알림)는 승인될 때 나간다
            ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
            verify(eventPublisher).publishEvent(eventCaptor.capture());
            verifyNoMoreInteractions(eventPublisher);
            assertThat(eventCaptor.getValue())
                    .isInstanceOfSatisfying(
                            GuildJoinRequestedEvent.class,
                            event -> {
                                assertThat(event.requesterId()).isEqualTo(testUserId);
                                assertThat(event.requesterNickname()).isEqualTo("신청자닉네임");
                                assertThat(event.guildId()).isEqualTo(1L);
                                assertThat(event.guildName()).isEqualTo("초대 링크 길드");
                                assertThat(event.joinRequestId()).isEqualTo(77L);
                                assertThat(event.officerIds())
                                        .containsExactly(testMasterId, "sub-master-id");
                            });

            // 길드원으로 만들지 않는다. 탈퇴·추방 이력도 여기서는 보지 않는다(재가입 처리는 승인할 때)
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
            verify(guildMemberRepository, never()).findByGuildIdAndUserId(any(), any());
        }

        @Test
        @DisplayName("승인 가입 길드 — 마스터·부길드마스터가 없으면 알림 없이 신청만 만든다 (가입 신청과 같다)")
        void approval_noOfficers_createsRequestWithoutEvent() {
            Guild guild = approvalGuild();
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            givenNoPendingRequest();
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            givenSavedRequestGetsId(78L);
            when(guildMemberRepository.findOfficerUserIdsByGuildId(1L))
                    .thenReturn(Collections.emptyList());

            GuildInviteJoinResponse response =
                    guildMemberService.joinByInviteLink(guild, testUserId);

            assertPending(response, 78L);
            verifyNoInteractions(eventPublisher, userQueryFacadeService);
        }

        @Test
        @DisplayName("승인 가입 길드 — 이미 길드원이면 신청을 만들지 않고 JOINED (멱등)")
        void approval_alreadyMember() {
            Guild guild = approvalGuild();
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(true);

            GuildInviteJoinResponse response =
                    guildMemberService.joinByInviteLink(guild, testUserId);

            assertJoined(response);
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
            verifyNoInteractions(joinRequestRepository, eventPublisher);
        }

        @Test
        @DisplayName("승인 가입 길드 — 이미 대기 중인 신청이 있으면 새 신청도 알림도 만들지 않고 그 신청으로 PENDING (오류 아님)")
        void approval_alreadyPending_returnsExistingRequest() {
            Guild guild = approvalGuild();
            GuildJoinRequest existing =
                    GuildJoinRequest.builder().guild(guild).requesterId(testUserId).build();
            setId(existing, 55L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(joinRequestRepository.findFirstByGuildIdAndRequesterIdAndStatusOrderByIdAsc(
                            1L, testUserId, JoinRequestStatus.PENDING))
                    .thenReturn(Optional.of(existing));

            GuildInviteJoinResponse response =
                    guildMemberService.joinByInviteLink(guild, testUserId);

            assertPending(response, 55L);
            verify(joinRequestRepository, never()).save(any(GuildJoinRequest.class));
            verifyNoInteractions(eventPublisher);
            // 이미 낸 신청은 정원이 찼어도 그대로 돌려준다 — 정원은 새 신청을 만들 때와 승인할 때 본다
            verify(guildMemberRepository, never()).countActiveMembers(any());
        }

        @Test
        @DisplayName("승인 가입 길드 — 정원이 차 있으면 새 신청을 만들지 않고 가입 신청과 같은 400 040104")
        void approval_fullGuild() {
            Guild guild = approvalGuild();
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            givenNoPendingRequest();
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(50L);

            assertThatThrownBy(() -> guildMemberService.joinByInviteLink(guild, testUserId))
                    .isInstanceOfSatisfying(
                            GuildCapacityException.class, GuildMemberServiceTest::assertGuildFull);
            verify(joinRequestRepository, never()).save(any(GuildJoinRequest.class));
            verify(guildMemberRepository, never()).save(any(GuildMember.class));
            verifyNoInteractions(eventPublisher);
        }
    }
}
