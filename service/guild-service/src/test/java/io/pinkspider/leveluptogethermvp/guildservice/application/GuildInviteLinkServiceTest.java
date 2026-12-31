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
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteJoinResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteLinkResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInvitePreviewResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GuildInviteLinkServiceTest {

    @Mock private GuildRepository guildRepository;
    @Mock private GuildMemberRepository guildMemberRepository;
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
            verify(guildTranslator, never()).apply(any(), any(), any(), any());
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
        @DisplayName("이미 멤버면 정원이 가득 차도 joinable=true(길드로 이동 가능)")
        void alreadyMemberIsJoinable() {
            // given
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
        }

        @Test
        @DisplayName("비로그인(userId=null)이면 멤버 조회 없이 정원만으로 판정한다")
        void anonymousViewer() {
            // given
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            when(guildMemberRepository.countActiveMembers(1L)).thenReturn(10L);
            when(guildHelper.buildGuildResponseWithCategory(any(Guild.class), anyInt()))
                    .thenReturn(GuildResponse.builder().build());

            // when
            GuildInvitePreviewResponse preview = inviteLinkService.getPreview("CODE", null, "en");

            // then
            assertThat(preview.alreadyMember()).isFalse();
            assertThat(preview.joinable()).isTrue();
            verify(guildMemberRepository, never()).isActiveMember(any(), any());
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
    @DisplayName("초대 링크 합류 테스트")
    class JoinTest {

        @Test
        @DisplayName("유효한 코드로 합류하면 공통 멤버 추가를 호출하고 guildId 를 반환한다")
        void joinSuccess() {
            // given
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));

            // when
            GuildInviteJoinResponse response = inviteLinkService.join("CODE", testUserId);

            // then
            assertThat(response.guildId()).isEqualTo(1L);
            verify(guildMemberService).addActiveMember(testGuild, testUserId);
        }

        @Test
        @DisplayName("존재하지 않는 코드로 합류하면 예외")
        void joinInvalidCode() {
            // given
            when(guildRepository.findByInviteCode("BAD")).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> inviteLinkService.join("BAD", testUserId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("유효하지 않은");
            verify(guildMemberService, never()).addActiveMember(any(), any());
        }

        @Test
        @DisplayName("정원이 차 있으면 공통 멤버 추가의 정원 초과 거절(040104)이 그대로 올라온다 — 다른 예외로 감싸지 않는다")
        void joinFullGuild() {
            // given
            when(guildRepository.findByInviteCode("CODE")).thenReturn(Optional.of(testGuild));
            GuildCapacityException guildFull = GuildCapacityException.guildFull();
            doThrow(guildFull).when(guildMemberService).addActiveMember(testGuild, testUserId);

            // when & then: 감싸면 GuildExceptionHandler 가 못 받아 400 이 500 으로 바뀐다
            assertThatThrownBy(() -> inviteLinkService.join("CODE", testUserId))
                    .isSameAs(guildFull);
        }
    }
}
