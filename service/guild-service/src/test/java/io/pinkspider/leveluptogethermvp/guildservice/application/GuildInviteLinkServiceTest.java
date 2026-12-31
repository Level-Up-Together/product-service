package io.pinkspider.leveluptogethermvp.guildservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteJoinResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteLinkResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInvitePreviewResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildInviteJoinStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.JoinRequestStatus;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildJoinRequestRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GuildInviteLinkServiceTest {

    @Mock private GuildRepository guildRepository;
    @Mock private GuildMemberRepository guildMemberRepository;
    @Mock private GuildJoinRequestRepository joinRequestRepository;
    @Mock private GuildHelper guildHelper;
    @Mock private GuildMemberService guildMemberService;
    @Mock private GuildInviteCodeGenerator inviteCodeGenerator;
    @Mock private GuildTranslator guildTranslator;

    @InjectMocks private GuildInviteLinkService inviteLinkService;

    private String testUserId;
    private Guild testGuild;

    @BeforeEach
    void setUp() {
        testUserId = "test-user-id";
        testGuild =
                Guild.builder()
                        .name("테스트 길드")
                        .visibility(GuildVisibility.PRIVATE)
                        .joinType(GuildJoinType.APPROVAL_REQUIRED)
                        .masterId("master-id")
                        .maxMembers(50)
                        .categoryId(1L)
                        .isActive(true)
                        .build();
        setId(testGuild, 1L);
    }

    /** 공개 + 승인 가입 — 초대 링크로 와도 마스터 승인을 거치는 길드 */
    private void makePublicApprovalGuild() {
        testGuild.setVisibility(GuildVisibility.PUBLIC);
        testGuild.setJoinType(GuildJoinType.APPROVAL_REQUIRED);
    }

    @Nested
    @DisplayName("초대 링크 조회/발급 테스트")
    class GetOrCreateInviteLinkTest {

        @Test
        @DisplayName("이미 코드가 있으면 그대로 반환하고 재발급하지 않는다")
        void returnsExistingCode() {
            // given
            testGuild.setInviteCode("EXISTING123");
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(true);

            // when
            GuildInviteLinkResponse response =
                    inviteLinkService.getOrCreateInviteLink(1L, testUserId);

            // then
            assertThat(response.code()).isEqualTo("EXISTING123");
            assertThat(response.invitePath()).isEqualTo("/guild/invite/EXISTING123");
            // 비공개 길드(초대 전용)는 가입 방식 값과 상관없이 링크로 바로 가입된다
            assertThat(response.requiresApproval()).isFalse();
            verify(inviteCodeGenerator, never()).generateUnique();
            verify(guildRepository, never()).save(any(Guild.class));
        }

        @Test
        @DisplayName("코드가 없으면 지연 발급하고 저장한다")
        void generatesCodeWhenMissing() {
            // given (inviteCode == null)
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(true);
            when(inviteCodeGenerator.generateUnique()).thenReturn("NEWCODE123");

            // when
            GuildInviteLinkResponse response =
                    inviteLinkService.getOrCreateInviteLink(1L, testUserId);

            // then
            assertThat(response.code()).isEqualTo("NEWCODE123");
            assertThat(testGuild.getInviteCode()).isEqualTo("NEWCODE123");
            verify(guildRepository).save(testGuild);
        }

        @ParameterizedTest(name = "{0} + {1} → requires_approval={2}")
        @CsvSource({
            "PUBLIC, APPROVAL_REQUIRED, true",
            "PUBLIC, OPEN, false",
            "PRIVATE, APPROVAL_REQUIRED, false",
            "PRIVATE, OPEN, false",
        })
        @DisplayName("requires_approval 은 공개 + 승인 가입 길드에서만 true — 새로 발급할 때도 같다")
        void requiresApprovalFollowsGuild(
                GuildVisibility visibility, GuildJoinType joinType, boolean expected) {
            // given (inviteCode == null → 지연 발급)
            testGuild.setVisibility(visibility);
            testGuild.setJoinType(joinType);
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(true);
            when(inviteCodeGenerator.generateUnique()).thenReturn("NEWCODE123");

            // when
            GuildInviteLinkResponse response =
                    inviteLinkService.getOrCreateInviteLink(1L, testUserId);

            // then
            assertThat(response.requiresApproval()).isEqualTo(expected);
            assertThat(response.code()).isEqualTo("NEWCODE123");
        }

        @Test
        @DisplayName("길드원이 아니면 초대 링크를 사용할 수 없다")
        void nonMemberCannotAccess() {
            // given
            when(guildHelper.findActiveGuildById(1L)).thenReturn(testGuild);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);

            // when & then
            assertThatThrownBy(() -> inviteLinkService.getOrCreateInviteLink(1L, testUserId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("길드원");
            verify(inviteCodeGenerator, never()).generateUnique();
        }
    }

    @Nested
    @DisplayName("초대 링크 미리보기 테스트")
    class GetPreviewTest {

        @Test
        @DisplayName("유효한 코드면 길드 정보와 합류 가능 여부를 반환한다")
        void validCode() {
            // given
            GuildResponse guildResponse = GuildResponse.builder().name("테스트 길드").build();
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(guildResponse);

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("CODE", testUserId, "en");

            // then
            assertThat(preview.valid()).isTrue();
            assertThat(preview.joinable()).isTrue();
            assertThat(preview.alreadyMember()).isFalse();
            assertThat(preview.reason()).isNull();
            assertThat(preview.guild()).isEqualTo(guildResponse);
            // 비공개 길드 — 링크로 바로 가입, 대기 중인 신청 없음
            assertThat(preview.requiresApproval()).isFalse();
            assertThat(preview.joinRequestPending()).isFalse();
        }

        @ParameterizedTest(name = "{0} + {1} → requires_approval={2}")
        @CsvSource({
            "PUBLIC, APPROVAL_REQUIRED, true",
            "PUBLIC, OPEN, false",
            "PRIVATE, APPROVAL_REQUIRED, false",
            "PRIVATE, OPEN, false",
        })
        @DisplayName("requires_approval 은 공개 + 승인 가입 길드에서만 true")
        void requiresApprovalFollowsGuild(
                GuildVisibility visibility, GuildJoinType joinType, boolean expected) {
            // given
            testGuild.setVisibility(visibility);
            testGuild.setJoinType(joinType);
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(GuildResponse.builder().build());

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("CODE", testUserId, "en");

            // then
            assertThat(preview.requiresApproval()).isEqualTo(expected);
            assertThat(preview.joinRequestPending()).isFalse();
        }

        @Test
        @DisplayName("로그인한 내가 이 길드에 대기 중인 가입 신청이 있으면 join_request_pending=true")
        void joinRequestPending() {
            // given
            makePublicApprovalGuild();
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(joinRequestRepository.existsByGuildIdAndRequesterIdAndStatus(
                            1L, testUserId, JoinRequestStatus.PENDING))
                    .thenReturn(true);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(GuildResponse.builder().build());

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("CODE", testUserId, "en");

            // then
            assertThat(preview.requiresApproval()).isTrue();
            assertThat(preview.joinRequestPending()).isTrue();
            assertThat(preview.alreadyMember()).isFalse();
            assertThat(preview.joinable()).isTrue();
        }

        @Test
        @DisplayName("대기 중인 신청이 있어도 정원 판정은 그대로다 — 정원이 차면 joinable=false, reason=FULL")
        void joinRequestPendingInFullGuild() {
            // given
            makePublicApprovalGuild();
            testGuild.setMaxMembers(10);
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(joinRequestRepository.existsByGuildIdAndRequesterIdAndStatus(
                            1L, testUserId, JoinRequestStatus.PENDING))
                    .thenReturn(true);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(GuildResponse.builder().build());

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("CODE", testUserId, "en");

            // then
            assertThat(preview.joinRequestPending()).isTrue();
            assertThat(preview.joinable()).isFalse();
            assertThat(preview.reason()).isEqualTo("FULL");
        }

        @Test
        @DisplayName("바로 가입되는 길드는 옛 대기 신청이 남아 있어도 join_request_pending=false — 신청을 조회하지도 않는다")
        void joinRequestPendingIsFalseWhenLinkJoinsImmediately() {
            // given — 승인 가입이었다가 자유 가입으로 바뀐 공개 길드
            testGuild.setVisibility(GuildVisibility.PUBLIC);
            testGuild.setJoinType(GuildJoinType.OPEN);
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(GuildResponse.builder().build());

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("CODE", testUserId, "en");

            // then
            assertThat(preview.requiresApproval()).isFalse();
            assertThat(preview.joinRequestPending()).isFalse();
            assertThat(preview.joinable()).isTrue();
            verifyNoInteractions(joinRequestRepository);
        }

        @Test
        @DisplayName("존재하지 않는 코드면 valid=false 로 응답한다")
        void invalidCode() {
            // given
            when(guildRepository.findByInviteCode("BAD")).thenReturn(Optional.empty());

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("BAD", testUserId, "en");

            // then
            assertThat(preview.valid()).isFalse();
            assertThat(preview.joinable()).isFalse();
            assertThat(preview.reason()).isEqualTo("INVALID");
            assertThat(preview.requiresApproval()).isFalse();
            assertThat(preview.joinRequestPending()).isFalse();
            verify(guildTranslator, never()).apply(any(), any(), any(), any());
            verifyNoInteractions(joinRequestRepository);
        }

        @Test
        @DisplayName("정원이 가득 차면 joinable=false, reason=FULL")
        void fullGuild() {
            // given
            testGuild.setMaxMembers(10);
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(GuildResponse.builder().build());

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("CODE", testUserId, "en");

            // then
            assertThat(preview.valid()).isTrue();
            assertThat(preview.joinable()).isFalse();
            assertThat(preview.reason()).isEqualTo("FULL");
        }

        @Test
        @DisplayName(
                "이미 멤버면 정원이 가득 차도 joinable=true(길드로 이동 가능) — 가입 신청은 조회하지 않고"
                        + " join_request_pending=false")
        void alreadyMemberIsJoinable() {
            // given
            makePublicApprovalGuild();
            testGuild.setMaxMembers(10);
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(true);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(GuildResponse.builder().build());

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("CODE", testUserId, "en");

            // then
            assertThat(preview.alreadyMember()).isTrue();
            assertThat(preview.joinable()).isTrue();
            assertThat(preview.reason()).isNull();
            // requires_approval 은 길드 기준이라 길드원이 봐도 true 다
            assertThat(preview.requiresApproval()).isTrue();
            assertThat(preview.joinRequestPending()).isFalse();
            verifyNoInteractions(joinRequestRepository);
        }

        @Test
        @DisplayName(
                "비로그인(userId=null)이면 멤버·가입 신청 조회 없이 정원만으로 판정한다 — requires_approval 은 싣고"
                        + " join_request_pending=false")
        void anonymousViewer() {
            // given
            makePublicApprovalGuild();
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(GuildResponse.builder().build());

            // when
            GuildInvitePreviewResponse preview = inviteLinkService.getPreview("CODE", null, "en");

            // then
            assertThat(preview.alreadyMember()).isFalse();
            assertThat(preview.joinable()).isTrue();
            assertThat(preview.requiresApproval()).isTrue();
            assertThat(preview.joinRequestPending()).isFalse();
            verify(guildMemberRepository, never()).isActiveMember(any(), any());
            verifyNoInteractions(joinRequestRepository);
        }

        @Test
        @DisplayName("길드 이름·소개 번역을 읽는 사람과 요청 언어로 구해 길드 응답에 싣는다")
        void appliesTranslation() {
            // given
            GuildResponse guildResponse = GuildResponse.builder().id(1L).name("테스트 길드").build();
            TranslationInfo translation =
                    TranslationInfo.translated("Test Guild", "A guild", "ko", "en");
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(guildResponse);
            doAnswer(
                            invocation -> {
                                Collection<GuildResponse> responses = invocation.getArgument(1);
                                responses.forEach(r -> r.setTranslation(translation));
                                return null;
                            })
                    .when(guildTranslator)
                    .apply(any(), any(), any(), any());

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("CODE", testUserId, "ja");

            // then
            assertThat(preview.guild().getTranslation()).isSameAs(translation);
            verify(guildTranslator)
                    .apply(List.of(testGuild), List.of(guildResponse), testUserId, "ja");
        }

        @Test
        @DisplayName("비로그인도 번역한다 — 읽는 사람 없이 요청 언어만 넘긴다")
        void appliesTranslationForAnonymousViewer() {
            // given
            GuildResponse guildResponse = GuildResponse.builder().id(1L).name("테스트 길드").build();
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(guildResponse);

            // when
            inviteLinkService.getPreview("CODE", null, null);

            // then
            verify(guildTranslator).apply(List.of(testGuild), List.of(guildResponse), null, null);
        }

        @Test
        @DisplayName("번역에 실패해도 미리보기는 원문으로 응답한다")
        void translationFailureKeepsPreview() {
            // given
            GuildResponse guildResponse = GuildResponse.builder().id(1L).name("테스트 길드").build();
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildMemberRepository.isActiveMember(1L, testUserId)).thenReturn(false);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(guildResponse);
            doThrow(new IllegalStateException("translation down"))
                    .when(guildTranslator)
                    .apply(any(), any(), any(), any());

            // when
            GuildInvitePreviewResponse preview =
                    inviteLinkService.getPreview("CODE", testUserId, "en");

            // then
            assertThat(preview.valid()).isTrue();
            assertThat(preview.joinable()).isTrue();
            assertThat(preview.guild()).isSameAs(guildResponse);
            assertThat(preview.guild().getTranslation()).isNull();
        }
    }

    @Nested
    @DisplayName("초대 링크 참여 테스트")
    class JoinTest {

        @Test
        @DisplayName("유효한 코드면 그 길드로 초대 링크 참여를 맡기고, 바로 가입된 결과(JOINED)를 그대로 돌려준다")
        void joinSuccess() {
            // given
            GuildInviteJoinResponse joined = GuildInviteJoinResponse.joined(1L);
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberService.joinByInviteLink(testGuild, testUserId)).thenReturn(joined);

            // when
            GuildInviteJoinResponse response = inviteLinkService.join("CODE", testUserId);

            // then
            assertThat(response).isSameAs(joined);
            assertThat(response.guildId()).isEqualTo(1L);
            assertThat(response.status()).isEqualTo(GuildInviteJoinStatus.JOINED);
            assertThat(response.joinRequestId()).isNull();
        }

        @Test
        @DisplayName("승인 가입 길드면 승인 대기 결과(PENDING + 신청 ID)를 그대로 돌려준다")
        void joinPending() {
            // given
            makePublicApprovalGuild();
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberService.joinByInviteLink(testGuild, testUserId))
                    .thenReturn(GuildInviteJoinResponse.pending(1L, 77L));

            // when
            GuildInviteJoinResponse response = inviteLinkService.join("CODE", testUserId);

            // then
            assertThat(response.guildId()).isEqualTo(1L);
            assertThat(response.status()).isEqualTo(GuildInviteJoinStatus.PENDING);
            assertThat(response.joinRequestId()).isEqualTo(77L);
        }

        @Test
        @DisplayName("존재하지 않는 코드로 참여하면 예외")
        void joinInvalidCode() {
            // given
            when(guildRepository.findByInviteCode("BAD")).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> inviteLinkService.join("BAD", testUserId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("유효하지 않은");
            verifyNoInteractions(guildMemberService);
        }

        @Test
        @DisplayName("비활성(해체된) 길드의 코드로 참여하면 예외 — 가입도 신청도 하지 않는다")
        void joinInactiveGuild() {
            // given
            testGuild.setIsActive(false);
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));

            // when & then
            assertThatThrownBy(() -> inviteLinkService.join("CODE", testUserId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("유효하지 않은");
            verifyNoInteractions(guildMemberService);
        }

        @Test
        @DisplayName("정원이 차 있으면 정원 초과 거절(040104)이 그대로 올라온다 — 다른 예외로 감싸지 않는다")
        void joinFullGuild() {
            // given
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            GuildCapacityException guildFull = GuildCapacityException.guildFull();
            doThrow(guildFull).when(guildMemberService).joinByInviteLink(testGuild, testUserId);

            // when & then: 감싸면 GuildExceptionHandler 가 못 받아 400 이 500 으로 바뀐다
            assertThatThrownBy(() -> inviteLinkService.join("CODE", testUserId))
                    .isSameAs(guildFull);
        }
    }
}
