package io.pinkspider.leveluptogethermvp.guildservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.event.GuildMasterAssignedEvent;
import io.pinkspider.global.event.GuildMasterChangeNoticeEvent;
import io.pinkspider.global.event.GuildMasterSucceededEvent;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessionService.Outcome;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessorSelector.Candidate;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMasterSuccession;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionCancelReason;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionReason;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionSelection;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMasterSuccessionRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
@DisplayName("길드 마스터 자동 승계 (LUT-969)")
class GuildMasterSuccessionServiceTest {

    private static final Long GUILD_ID = 7L;
    private static final String MASTER = "master";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 1, 0);

    @Mock private GuildRepository guildRepository;
    @Mock private GuildMemberRepository guildMemberRepository;
    @Mock private GuildMasterSuccessionRepository successionRepository;
    @Mock private GuildMasterSuccessorSelector successorSelector;
    @Mock private GamificationQueryFacade gamificationQueryFacadeService;
    @Mock private UserQueryFacade userQueryFacadeService;
    @Mock private ApplicationEventPublisher eventPublisher;

    private GuildMasterSuccessionService service;
    private Guild guild;
    private GuildMember masterMember;
    private GuildMember alice;
    private GuildMember bob;
    private long nextId = 1;

    @BeforeEach
    void setUp() {
        service =
                new GuildMasterSuccessionService(
                        guildRepository,
                        guildMemberRepository,
                        successionRepository,
                        successorSelector,
                        gamificationQueryFacadeService,
                        userQueryFacadeService,
                        new GuildMasterSuccessionProperties(),
                        eventPublisher);
        guild =
                Guild.builder()
                        .name("새벽 러닝")
                        .visibility(GuildVisibility.PUBLIC)
                        .masterId(MASTER)
                        .categoryId(1L)
                        .build();
        setId(guild, GUILD_ID);
        masterMember = member(MASTER, GuildMemberRole.MASTER, NOW.minusYears(1));
        alice = member("alice", GuildMemberRole.MEMBER, NOW.minusDays(100));
        bob = member("bob", GuildMemberRole.MEMBER, NOW.minusDays(50));
    }

    private GuildMember member(String userId, GuildMemberRole role, LocalDateTime joinedAt) {
        GuildMember member =
                GuildMember.builder()
                        .guild(guild)
                        .userId(userId)
                        .role(role)
                        .status(GuildMemberStatus.ACTIVE)
                        .joinedAt(joinedAt)
                        .build();
        setId(member, nextId++);
        return member;
    }

    private void guildFound() {
        when(guildRepository.findByIdAndIsActiveTrue(GUILD_ID)).thenReturn(Optional.of(guild));
    }

    private void noNoticedRow() {
        when(successionRepository.findFirstByGuildIdAndStatusOrderByIdDesc(
                        GUILD_ID, GuildMasterSuccessionStatus.NOTICED))
                .thenReturn(Optional.empty());
    }

    private CapturedEvents capturedEvents() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        GuildMasterAssignedEvent assigned = null;
        GuildMasterSucceededEvent succeeded = null;
        for (Object event : captor.getAllValues()) {
            if (event instanceof GuildMasterAssignedEvent e) {
                assigned = e;
            }
            if (event instanceof GuildMasterSucceededEvent e) {
                succeeded = e;
            }
        }
        return new CapturedEvents(assigned, succeeded);
    }

    private record CapturedEvents(
            GuildMasterAssignedEvent assigned, GuildMasterSucceededEvent succeeded) {}

    @Nested
    @DisplayName("notice — 오래 출석하지 않은 마스터에게 예고")
    class Notice {

        @Test
        @DisplayName("넘겨받을 길드원이 있으면 예고 기록을 남기고 마스터에게 알림 이벤트를 낸다 — 기한은 7일 뒤")
        void notices() {
            guildFound();
            noNoticedRow();
            List<GuildMember> members = List.of(masterMember, alice);
            when(guildMemberRepository.findActiveMembers(GUILD_ID)).thenReturn(members);
            when(successorSelector.select(GUILD_ID, MASTER, members, NOW))
                    .thenReturn(Optional.of(new Candidate(alice, 3, 30)));

            boolean noticed = service.notice(GUILD_ID, MASTER, NOW);

            assertThat(noticed).isTrue();
            ArgumentCaptor<GuildMasterSuccession> row =
                    ArgumentCaptor.forClass(GuildMasterSuccession.class);
            verify(successionRepository).save(row.capture());
            assertThat(row.getValue().getGuildId()).isEqualTo(GUILD_ID);
            assertThat(row.getValue().getReason()).isEqualTo(GuildMasterSuccessionReason.INACTIVE);
            assertThat(row.getValue().getStatus()).isEqualTo(GuildMasterSuccessionStatus.NOTICED);
            assertThat(row.getValue().getPreviousMasterId()).isEqualTo(MASTER);
            assertThat(row.getValue().getNoticedAt()).isEqualTo(NOW);
            assertThat(row.getValue().getDueAt()).isEqualTo(NOW.plusDays(7));
            // 예고 때는 새 마스터를 정하지 않는다 — 넘길 때 다시 고른다
            assertThat(row.getValue().getNewMasterId()).isNull();

            ArgumentCaptor<GuildMasterChangeNoticeEvent> event =
                    ArgumentCaptor.forClass(GuildMasterChangeNoticeEvent.class);
            verify(eventPublisher).publishEvent(event.capture());
            assertThat(event.getValue().masterId()).isEqualTo(MASTER);
            assertThat(event.getValue().userId()).isEqualTo(MASTER);
            assertThat(event.getValue().guildId()).isEqualTo(GUILD_ID);
            assertThat(event.getValue().guildName()).isEqualTo("새벽 러닝");
            assertThat(event.getValue().daysUntilChange()).isEqualTo(7);
        }

        @Test
        @DisplayName("넘겨받을 길드원이 없으면 예고하지 않는다")
        void noCandidate() {
            guildFound();
            noNoticedRow();
            when(guildMemberRepository.findActiveMembers(GUILD_ID))
                    .thenReturn(List.of(masterMember));
            when(successorSelector.select(eq(GUILD_ID), eq(MASTER), anyList(), eq(NOW)))
                    .thenReturn(Optional.empty());

            assertThat(service.notice(GUILD_ID, MASTER, NOW)).isFalse();

            verify(successionRepository, never()).save(any());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("이미 예고해 둔 길드는 다시 예고하지 않는다")
        void alreadyNoticed() {
            guildFound();
            when(successionRepository.findFirstByGuildIdAndStatusOrderByIdDesc(
                            GUILD_ID, GuildMasterSuccessionStatus.NOTICED))
                    .thenReturn(
                            Optional.of(
                                    GuildMasterSuccession.noticed(
                                            GUILD_ID, MASTER, NOW.minusDays(1), NOW.plusDays(6))));

            assertThat(service.notice(GUILD_ID, MASTER, NOW)).isFalse();

            verifyNoInteractions(successorSelector, eventPublisher);
        }

        @Test
        @DisplayName("길드가 없거나(해체) 정지됐거나 그사이 마스터가 바뀌었으면 예고하지 않는다")
        void guildGoneBannedOrMasterChanged() {
            when(guildRepository.findByIdAndIsActiveTrue(GUILD_ID)).thenReturn(Optional.empty());
            assertThat(service.notice(GUILD_ID, MASTER, NOW)).isFalse();

            guildFound();
            assertThat(service.notice(GUILD_ID, "someone-else", NOW)).isFalse();

            guild.banFromReport("신고");
            assertThat(service.notice(GUILD_ID, MASTER, NOW)).isFalse();

            verifyNoInteractions(successionRepository, successorSelector, eventPublisher);
        }
    }

    @Nested
    @DisplayName("processNoticed — 예고해 둔 길드 처리")
    class ProcessNoticed {

        private static final Long SUCCESSION_ID = 100L;
        private GuildMasterSuccession noticed;

        @BeforeEach
        void setUp() {
            noticed =
                    GuildMasterSuccession.noticed(
                            GUILD_ID, MASTER, NOW.minusDays(7), NOW.minusMinutes(1));
            setId(noticed, SUCCESSION_ID);
        }

        private void rowFound() {
            when(successionRepository.findById(SUCCESSION_ID)).thenReturn(Optional.of(noticed));
        }

        private void masterNotAttended() {
            when(gamificationQueryFacadeService.findUserIdsAttendedSince(
                            List.of(MASTER), noticed.getNoticedAt()))
                    .thenReturn(Set.of());
        }

        @Test
        @DisplayName("기한이 지나도 마스터가 출석하지 않았으면 고른 길드원에게 넘긴다 — 앞선 마스터는 일반 길드원으로 남는다")
        void transfers() {
            rowFound();
            guildFound();
            masterNotAttended();
            List<GuildMember> members = List.of(masterMember, alice, bob);
            when(guildMemberRepository.findActiveMembers(GUILD_ID)).thenReturn(members);
            when(successorSelector.select(GUILD_ID, MASTER, members, NOW))
                    .thenReturn(Optional.of(new Candidate(bob, 9, 140)));
            when(userQueryFacadeService.getUserNickname("bob")).thenReturn("밥");

            Outcome outcome = service.processNoticed(SUCCESSION_ID, NOW);

            assertThat(outcome).isEqualTo(Outcome.TRANSFERRED);
            assertThat(guild.getMasterId()).isEqualTo("bob");
            assertThat(bob.getRole()).isEqualTo(GuildMemberRole.MASTER);
            assertThat(masterMember.getRole()).isEqualTo(GuildMemberRole.MEMBER);
            assertThat(masterMember.isActive()).isTrue();
            assertThat(alice.getRole()).isEqualTo(GuildMemberRole.MEMBER);

            assertThat(noticed.getStatus()).isEqualTo(GuildMasterSuccessionStatus.TRANSFERRED);
            assertThat(noticed.getNewMasterId()).isEqualTo("bob");
            assertThat(noticed.getSelection()).isEqualTo(GuildMasterSuccessionSelection.ACTIVITY);
            assertThat(noticed.getParticipationCount()).isEqualTo(9);
            assertThat(noticed.getParticipationExp()).isEqualTo(140);
            assertThat(noticed.getTransferredAt()).isEqualTo(NOW);

            CapturedEvents events = capturedEvents();
            // 길드 마스터 업적을 다시 보게 한다
            assertThat(events.assigned().userId()).isEqualTo("bob");
            assertThat(events.assigned().guildId()).isEqualTo(GUILD_ID);
            assertThat(events.succeeded().newMasterId()).isEqualTo("bob");
            assertThat(events.succeeded().userId()).isEqualTo("bob");
            assertThat(events.succeeded().newMasterNickname()).isEqualTo("밥");
            assertThat(events.succeeded().previousMasterId()).isEqualTo(MASTER);
            assertThat(events.succeeded().guildName()).isEqualTo("새벽 러닝");
            assertThat(events.succeeded().reason()).isEqualTo("INACTIVE");
            // 새 마스터는 빼고, 길드에 남는 앞선 마스터는 알린다
            assertThat(events.succeeded().memberIds()).containsExactly(MASTER, "alice");
        }

        @Test
        @DisplayName("길드의 마스터 ID 만 남고 멤버 행이 없어도 넘긴다 / 닉네임을 못 읽으면 이름 없이 이벤트를 낸다")
        void transfers_withoutMasterMemberRow_andNicknameFailure() {
            rowFound();
            guildFound();
            masterNotAttended();
            List<GuildMember> members = List.of(alice);
            when(guildMemberRepository.findActiveMembers(GUILD_ID)).thenReturn(members);
            when(successorSelector.select(GUILD_ID, MASTER, members, NOW))
                    .thenReturn(Optional.of(new Candidate(alice, 0, 0)));
            when(userQueryFacadeService.getUserNickname("alice"))
                    .thenThrow(new IllegalStateException("user db down"));

            assertThat(service.processNoticed(SUCCESSION_ID, NOW)).isEqualTo(Outcome.TRANSFERRED);

            assertThat(guild.getMasterId()).isEqualTo("alice");
            assertThat(alice.getRole()).isEqualTo(GuildMemberRole.MASTER);
            CapturedEvents events = capturedEvents();
            assertThat(events.succeeded().newMasterNickname()).isNull();
            assertThat(events.succeeded().memberIds()).isEmpty();
        }

        @Test
        @DisplayName("기한 전이면 기다린다 — 기한과 같은 시각이면 넘긴다")
        void waitsUntilDue() {
            rowFound();
            guildFound();
            masterNotAttended();

            assertThat(service.processNoticed(SUCCESSION_ID, noticed.getDueAt().minusSeconds(1)))
                    .isEqualTo(Outcome.WAITING);
            assertThat(noticed.isNoticed()).isTrue();
            verifyNoInteractions(successorSelector, eventPublisher);

            when(guildMemberRepository.findActiveMembers(GUILD_ID)).thenReturn(List.of(alice));
            when(successorSelector.select(GUILD_ID, MASTER, List.of(alice), noticed.getDueAt()))
                    .thenReturn(Optional.of(new Candidate(alice, 1, 10)));
            assertThat(service.processNoticed(SUCCESSION_ID, noticed.getDueAt()))
                    .isEqualTo(Outcome.TRANSFERRED);
        }

        @Test
        @DisplayName("기한이 지났는데 넘겨받을 길드원이 없으면 넘기지 않고 예고 상태로 둔다 — 다음 실행 때 다시 본다")
        void noCandidateAtDue() {
            rowFound();
            guildFound();
            masterNotAttended();
            when(guildMemberRepository.findActiveMembers(GUILD_ID))
                    .thenReturn(List.of(masterMember));
            when(successorSelector.select(eq(GUILD_ID), eq(MASTER), anyList(), eq(NOW)))
                    .thenReturn(Optional.empty());

            assertThat(service.processNoticed(SUCCESSION_ID, NOW)).isEqualTo(Outcome.NO_CANDIDATE);

            assertThat(noticed.isNoticed()).isTrue();
            assertThat(guild.getMasterId()).isEqualTo(MASTER);
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("예고 뒤에 마스터가 출석했으면 거둔다 — 기한이 지났어도 넘기지 않는다")
        void canceledWhenMasterAttended() {
            rowFound();
            guildFound();
            when(gamificationQueryFacadeService.findUserIdsAttendedSince(
                            List.of(MASTER), noticed.getNoticedAt()))
                    .thenReturn(Set.of(MASTER));

            assertThat(service.processNoticed(SUCCESSION_ID, NOW)).isEqualTo(Outcome.CANCELED);

            assertThat(noticed.getStatus()).isEqualTo(GuildMasterSuccessionStatus.CANCELED);
            assertThat(noticed.getCancelReason())
                    .isEqualTo(GuildMasterSuccessionCancelReason.MASTER_ATTENDED);
            assertThat(noticed.getCanceledAt()).isEqualTo(NOW);
            assertThat(guild.getMasterId()).isEqualTo(MASTER);
            verifyNoInteractions(successorSelector, eventPublisher);
        }

        @Test
        @DisplayName("그사이 마스터가 바뀌었으면(직접 위임·회원 탈퇴) 거둔다")
        void canceledWhenMasterChanged() {
            rowFound();
            guildFound();
            guild.transferMaster("alice");

            assertThat(service.processNoticed(SUCCESSION_ID, NOW)).isEqualTo(Outcome.CANCELED);

            assertThat(noticed.getCancelReason())
                    .isEqualTo(GuildMasterSuccessionCancelReason.MASTER_CHANGED);
            verifyNoInteractions(gamificationQueryFacadeService, successorSelector);
        }

        @Test
        @DisplayName("길드가 해체됐거나 정지됐으면 거둔다")
        void canceledWhenGuildClosed() {
            rowFound();
            when(guildRepository.findByIdAndIsActiveTrue(GUILD_ID)).thenReturn(Optional.empty());

            assertThat(service.processNoticed(SUCCESSION_ID, NOW)).isEqualTo(Outcome.CANCELED);
            assertThat(noticed.getCancelReason())
                    .isEqualTo(GuildMasterSuccessionCancelReason.GUILD_CLOSED);

            GuildMasterSuccession second =
                    GuildMasterSuccession.noticed(GUILD_ID, MASTER, NOW.minusDays(7), NOW);
            when(successionRepository.findById(101L)).thenReturn(Optional.of(second));
            guildFound();
            guild.banFromReport("신고");

            assertThat(service.processNoticed(101L, NOW)).isEqualTo(Outcome.CANCELED);
            assertThat(second.getCancelReason())
                    .isEqualTo(GuildMasterSuccessionCancelReason.GUILD_CLOSED);
        }

        @Test
        @DisplayName("없는 기록·이미 끝난 기록은 건너뛴다")
        void skipsFinishedRows() {
            when(successionRepository.findById(404L)).thenReturn(Optional.empty());
            assertThat(service.processNoticed(404L, NOW)).isEqualTo(Outcome.SKIPPED);

            noticed.cancel(GuildMasterSuccessionCancelReason.MASTER_ATTENDED, NOW.minusDays(1));
            rowFound();
            assertThat(service.processNoticed(SUCCESSION_ID, NOW)).isEqualTo(Outcome.SKIPPED);

            verifyNoInteractions(guildRepository, eventPublisher);
        }
    }

    @Nested
    @DisplayName("succeedOnWithdrawal — 마스터의 회원 탈퇴")
    class SucceedOnWithdrawal {

        @Test
        @DisplayName("같은 기준으로 고른 길드원에게 예고 없이 바로 넘기고 기록한다 — 탈퇴하는 마스터에게는 알리지 않는다")
        void transfersByActivity() {
            List<GuildMember> others = List.of(alice, bob);
            when(successorSelector.select(GUILD_ID, MASTER, others, NOW))
                    .thenReturn(Optional.of(new Candidate(alice, 4, 44)));
            noNoticedRow();
            when(userQueryFacadeService.getUserNickname("alice")).thenReturn("앨리스");

            GuildMember successor = service.succeedOnWithdrawal(guild, masterMember, others, NOW);

            assertThat(successor).isSameAs(alice);
            assertThat(guild.getMasterId()).isEqualTo("alice");
            assertThat(alice.getRole()).isEqualTo(GuildMemberRole.MASTER);
            assertThat(masterMember.getRole()).isEqualTo(GuildMemberRole.MEMBER);

            ArgumentCaptor<GuildMasterSuccession> row =
                    ArgumentCaptor.forClass(GuildMasterSuccession.class);
            verify(successionRepository).save(row.capture());
            assertThat(row.getValue().getReason())
                    .isEqualTo(GuildMasterSuccessionReason.WITHDRAWAL);
            assertThat(row.getValue().getStatus())
                    .isEqualTo(GuildMasterSuccessionStatus.TRANSFERRED);
            assertThat(row.getValue().getPreviousMasterId()).isEqualTo(MASTER);
            assertThat(row.getValue().getNewMasterId()).isEqualTo("alice");
            assertThat(row.getValue().getSelection())
                    .isEqualTo(GuildMasterSuccessionSelection.ACTIVITY);
            assertThat(row.getValue().getParticipationCount()).isEqualTo(4);
            assertThat(row.getValue().getParticipationExp()).isEqualTo(44);
            assertThat(row.getValue().getTransferredAt()).isEqualTo(NOW);
            assertThat(row.getValue().getNoticedAt()).isNull();

            CapturedEvents events = capturedEvents();
            assertThat(events.assigned().userId()).isEqualTo("alice");
            assertThat(events.succeeded().reason()).isEqualTo("WITHDRAWAL");
            assertThat(events.succeeded().newMasterNickname()).isEqualTo("앨리스");
            assertThat(events.succeeded().memberIds()).containsExactly("bob");
        }

        @Test
        @DisplayName("활동으로 고를 길드원이 없으면 예전 순서로 넘긴다 — 부길드마스터가 먼저")
        void fallsBackToSubMaster() {
            GuildMember subMaster = member("sub", GuildMemberRole.SUB_MASTER, NOW.minusDays(1));
            List<GuildMember> others = List.of(alice, subMaster, bob);
            when(successorSelector.select(GUILD_ID, MASTER, others, NOW))
                    .thenReturn(Optional.empty());
            noNoticedRow();

            GuildMember successor = service.succeedOnWithdrawal(guild, masterMember, others, NOW);

            assertThat(successor).isSameAs(subMaster);
            assertThat(guild.getMasterId()).isEqualTo("sub");
            ArgumentCaptor<GuildMasterSuccession> row =
                    ArgumentCaptor.forClass(GuildMasterSuccession.class);
            verify(successionRepository).save(row.capture());
            assertThat(row.getValue().getSelection())
                    .isEqualTo(GuildMasterSuccessionSelection.SENIORITY);
            assertThat(row.getValue().getParticipationCount()).isZero();
            assertThat(row.getValue().getParticipationExp()).isZero();
        }

        @Test
        @DisplayName("부길드마스터도 없으면 먼저 가입한 길드원 — 가입 시각이 없는 사람은 뒤")
        void fallsBackToEarliestJoined() {
            GuildMember noJoinDate = member("no-join-date", GuildMemberRole.MEMBER, null);
            List<GuildMember> others = List.of(noJoinDate, bob, alice);
            when(successorSelector.select(GUILD_ID, MASTER, others, NOW))
                    .thenReturn(Optional.empty());
            noNoticedRow();

            GuildMember successor = service.succeedOnWithdrawal(guild, masterMember, others, NOW);

            // alice 가 bob 보다 먼저 가입했다
            assertThat(successor).isSameAs(alice);
        }

        @Test
        @DisplayName("예고해 둔 승계가 있으면 닫는다 — 탈퇴로 이미 넘어갔다")
        void closesNoticedRow() {
            GuildMasterSuccession noticed =
                    GuildMasterSuccession.noticed(
                            GUILD_ID, MASTER, NOW.minusDays(2), NOW.plusDays(5));
            List<GuildMember> others = List.of(alice);
            when(successorSelector.select(GUILD_ID, MASTER, others, NOW))
                    .thenReturn(Optional.of(new Candidate(alice, 1, 10)));
            when(successionRepository.findFirstByGuildIdAndStatusOrderByIdDesc(
                            GUILD_ID, GuildMasterSuccessionStatus.NOTICED))
                    .thenReturn(Optional.of(noticed));

            service.succeedOnWithdrawal(guild, masterMember, others, NOW);

            assertThat(noticed.getStatus()).isEqualTo(GuildMasterSuccessionStatus.CANCELED);
            assertThat(noticed.getCancelReason())
                    .isEqualTo(GuildMasterSuccessionCancelReason.MASTER_CHANGED);
            assertThat(noticed.getCanceledAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("남는 길드원이 없으면 부르는 쪽 잘못이다 — 길드 해체는 탈퇴 처리가 한다")
        void rejectsEmptyOthers() {
            assertThatThrownBy(
                            () -> service.succeedOnWithdrawal(guild, masterMember, List.of(), NOW))
                    .isInstanceOf(IllegalArgumentException.class);

            verifyNoInteractions(successorSelector, successionRepository, eventPublisher);
        }
    }
}
