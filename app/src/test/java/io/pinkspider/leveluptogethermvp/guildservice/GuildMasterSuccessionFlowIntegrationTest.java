package io.pinkspider.leveluptogethermvp.guildservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.MissionQueryFacade;
import io.pinkspider.global.facade.dto.GuildMissionParticipationDto;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.AttendanceRecord;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.AttendanceRecordRepository;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessionBatchService;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMemberService;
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
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.DailyMissionInstanceRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionExecutionRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionParticipantRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.Notification;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.enums.UserStatus;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * LUT-969: 길드 마스터 자동 승계를 실제 DB(H2)와 실제 빈으로 확인한다.
 *
 * <p>승계는 네 개 DB 를 건넌다 — 길드(길드·멤버·승계 기록), 유저(계정 상태), 게이미피케이션(출석), 미션(길드 미션 참여). 조건이 JPQL 안에 있고(출석
 * 시각·참여 횟수 합계), 길드 한 곳씩 따로 커밋하며, 알림은 커밋 뒤에 나간다. 그래서 Mockito 단위 테스트만으로는 "정말 넘어가는가"를 알 수 없다.
 *
 * <p>"오래 출석하지 않은 마스터"는 출석 행의 만든 시각을 4개월 전으로 돌려 만든다(출석 행은 저장한 시각으로 찍힌다). 배치에 넘기는 시각을 하루씩 뒤로 밀어 예고 →
 * 대기 → 승계를 본다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("길드 마스터 자동 승계 통합 테스트 (LUT-969)")
class GuildMasterSuccessionFlowIntegrationTest {

    private static final String PREFIX = "lut969-";
    private static final AtomicLong SEQ = new AtomicLong(System.nanoTime());

    @Autowired private GuildMasterSuccessionBatchService batchService;
    @Autowired private GuildMemberService guildMemberService;
    @Autowired private GamificationQueryFacade gamificationQueryFacade;
    @Autowired private MissionQueryFacade missionQueryFacade;

    @Autowired private GuildRepository guildRepository;
    @Autowired private GuildMemberRepository guildMemberRepository;
    @Autowired private GuildMasterSuccessionRepository successionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AttendanceRecordRepository attendanceRecordRepository;
    @Autowired private MissionRepository missionRepository;
    @Autowired private MissionParticipantRepository participantRepository;
    @Autowired private MissionExecutionRepository executionRepository;
    @Autowired private DailyMissionInstanceRepository instanceRepository;
    @Autowired private NotificationRepository notificationRepository;

    @Autowired
    @Qualifier("gamificationDataSource")
    private DataSource gamificationDataSource;

    private final LocalDateTime base = LocalDateTime.now();

    // ==================== 쿼리 ====================

    @Test
    @DisplayName("출석 조회: 그 시각 이후에 만들어진 출석 행이 있는 유저만 — 출석 날짜가 UTC 날짜보다 하루 일러도 놓치지 않는다")
    void attendedSince_usesRowCreationTime() {
        String recent = user("recent");
        String old = user("old");
        String never = user("never");
        String earlyDate = user("early-date");
        attend(recent, base.minusDays(2));
        attend(old, base.minusMonths(4));
        // 유저 시간대가 UTC 보다 뒤라 출석 날짜가 기준 시각의 날짜보다 하루 이른 경우
        LocalDateTime since = base.minusMonths(3);
        attend(earlyDate, since.plusHours(1), since.toLocalDate().minusDays(1));

        Set<String> attended =
                gamificationQueryFacade.findUserIdsAttendedSince(
                        List.of(recent, old, never, earlyDate, PREFIX + "no-such-user"), since);

        assertThat(attended).containsExactlyInAnyOrder(recent, earlyDate);
    }

    @Test
    @DisplayName("길드 미션 참여: 그 길드의 길드 미션을 시작했거나 직접 완료한 횟수와 그 경험치 — 일반 미션과 고정 미션을 합친다")
    void guildMissionParticipation_countsStartsAndDirectCompletions() {
        long guildId = SEQ.incrementAndGet();
        long otherGuildId = SEQ.incrementAndGet();
        String u1 = PREFIX + "u1-" + SEQ.incrementAndGet();
        String u2 = PREFIX + "u2-" + SEQ.incrementAndGet();
        String outsider = PREFIX + "outsider-" + SEQ.incrementAndGet();
        LocalDateTime since = base.minusMonths(3);
        LocalDateTime inWindow = base.minusDays(10);
        LocalDateTime beforeWindow = base.minusMonths(4);

        // u1: 일반 2회(완료 30 + 진행 중) + 고정 1회(직접 완료 15) = 3회·45
        execution(
                guildId,
                u1,
                ExecutionStatus.COMPLETED,
                inWindow,
                inWindow.plusMinutes(30),
                false,
                30);
        execution(guildId, u1, ExecutionStatus.IN_PROGRESS, inWindow, null, false, 0);
        instance(
                guildId,
                u1,
                inWindow.toLocalDate(),
                ExecutionStatus.COMPLETED,
                null,
                inWindow,
                false,
                15);
        // u1 의 세지 않는 기록: 기간 전에 시작해 자동 종료 · 다른 길드 · 개인 미션 · 날짜 범위 밖 고정 미션
        execution(guildId, u1, ExecutionStatus.COMPLETED, beforeWindow, inWindow, true, 120);
        execution(otherGuildId, u1, ExecutionStatus.COMPLETED, inWindow, inWindow, false, 99);
        execution(null, u1, ExecutionStatus.COMPLETED, inWindow, inWindow, false, 99);
        instance(
                guildId,
                u1,
                since.toLocalDate().minusDays(5),
                ExecutionStatus.COMPLETED,
                inWindow,
                inWindow,
                false,
                99);
        // u2: 기간 전에 시작해 기간 안에 직접 완료 = 1회·20
        execution(guildId, u2, ExecutionStatus.COMPLETED, beforeWindow, inWindow, false, 20);
        // 조회 대상이 아닌 사람
        execution(guildId, outsider, ExecutionStatus.COMPLETED, inWindow, inWindow, false, 50);

        Map<String, GuildMissionParticipationDto> result =
                missionQueryFacade.getGuildMissionParticipation(
                        guildId, List.of(u1, u2, PREFIX + "nobody"), since);

        assertThat(result)
                .containsOnlyKeys(u1, u2)
                .containsEntry(u1, new GuildMissionParticipationDto(3, 45))
                .containsEntry(u2, new GuildMissionParticipationDto(1, 20));
    }

    @Test
    @DisplayName("배치 대상 길드: 활성 길드의 (길드 ID, 마스터 ID) — 해체·정지된 길드는 빠진다")
    void activeGuildMasters_excludesClosedAndBanned() {
        Guild active = guild("active", PREFIX + "m-active");
        Guild dissolved = guild("dissolved", PREFIX + "m-dissolved");
        dissolved.deactivate();
        guildRepository.saveAndFlush(dissolved);
        Guild banned = guild("banned", PREFIX + "m-banned");
        banned.banFromReport("신고");
        guildRepository.saveAndFlush(banned);

        List<Object[]> rows = guildRepository.findActiveGuildMasters();

        assertThat(rows)
                .anySatisfy(
                        row ->
                                assertThat(row)
                                        .containsExactly(active.getId(), PREFIX + "m-active"));
        assertThat(rows)
                .extracting(row -> (Long) row[0])
                .doesNotContain(dissolved.getId(), banned.getId());
    }

    // ==================== 흐름 ====================

    @Test
    @DisplayName("3개월 미출석 마스터: 예고 → 7일 대기 → 길드 미션 참여가 가장 많은 길드원에게 승계, 새 마스터·길드원에게 알림")
    void inactiveMaster_noticedThenTransferredToMostActiveMember() {
        String master = user("master");
        String alice = user("alice");
        String bob = user("bob");
        String absent = user("absent"); // 참여는 가장 많지만 3개월 동안 출석하지 않았다
        String suspended = user("suspended"); // 참여·출석이 있지만 정지 계정
        suspend(suspended);
        attend(master, base.minusMonths(4));
        attend(alice, base.minusDays(1));
        attend(bob, base.minusDays(1));
        attend(suspended, base.minusDays(1));
        Guild guild = guild("flow", master);
        member(guild, master, GuildMemberRole.MASTER, base.minusYears(1));
        member(guild, alice, GuildMemberRole.MEMBER, base.minusMonths(6));
        member(guild, bob, GuildMemberRole.MEMBER, base.minusMonths(1));
        member(guild, absent, GuildMemberRole.MEMBER, base.minusMonths(8));
        member(guild, suspended, GuildMemberRole.MEMBER, base.minusMonths(8));
        participate(guild.getId(), alice, 2, 10);
        participate(guild.getId(), bob, 5, 10);
        participate(guild.getId(), absent, 9, 10);
        participate(guild.getId(), suspended, 9, 10);
        keepBatchGuardQuiet();

        // 1) 예고
        batchService.run(base);

        GuildMasterSuccession noticed = onlyRow(guild);
        assertThat(noticed.getStatus()).isEqualTo(GuildMasterSuccessionStatus.NOTICED);
        assertThat(noticed.getReason()).isEqualTo(GuildMasterSuccessionReason.INACTIVE);
        assertThat(noticed.getPreviousMasterId()).isEqualTo(master);
        assertThat(noticed.getDueAt()).isEqualTo(noticed.getNoticedAt().plusDays(7));
        assertThat(masterOf(guild)).isEqualTo(master);
        Notification notice =
                awaitNotification(master, NotificationType.GUILD_MASTER_CHANGE_NOTICE);
        assertThat(notice.getMessage()).contains(guild.getName()).contains("7");
        assertThat(notice.getActionUrl()).isEqualTo("/guild/" + guild.getId());

        // 2) 기한 전 — 다시 예고하지 않고 기다린다
        batchService.run(base.plusDays(3));

        assertThat(onlyRow(guild).getStatus()).isEqualTo(GuildMasterSuccessionStatus.NOTICED);
        assertThat(masterOf(guild)).isEqualTo(master);

        // 3) 기한이 지났다 — 넘긴다
        batchService.run(base.plusDays(7).plusMinutes(1));

        assertThat(masterOf(guild)).isEqualTo(bob);
        assertThat(roleOf(guild, bob)).isEqualTo(GuildMemberRole.MASTER);
        // 앞선 마스터는 일반 길드원으로 남는다
        GuildMember previous = memberOf(guild, master);
        assertThat(previous.getRole()).isEqualTo(GuildMemberRole.MEMBER);
        assertThat(previous.getStatus()).isEqualTo(GuildMemberStatus.ACTIVE);
        GuildMasterSuccession transferred = onlyRow(guild);
        assertThat(transferred.getStatus()).isEqualTo(GuildMasterSuccessionStatus.TRANSFERRED);
        assertThat(transferred.getNewMasterId()).isEqualTo(bob);
        assertThat(transferred.getSelection()).isEqualTo(GuildMasterSuccessionSelection.ACTIVITY);
        assertThat(transferred.getParticipationCount()).isEqualTo(5);
        assertThat(transferred.getParticipationExp()).isEqualTo(50);
        assertThat(transferred.getTransferredAt()).isNotNull();

        // 새 마스터와 나머지 길드원(앞선 마스터 포함)에게 알림
        Notification assigned = awaitNotification(bob, NotificationType.GUILD_MASTER_ASSIGNED);
        assertThat(assigned.getMessage()).contains(guild.getName());
        assertThat(assigned.getActionUrl()).isEqualTo("/guild/" + guild.getId());
        String bobNickname = userRepository.findById(bob).orElseThrow().getNickname();
        Notification changed = awaitNotification(alice, NotificationType.GUILD_MASTER_CHANGED);
        assertThat(changed.getMessage()).contains(bobNickname).contains(guild.getName());
        awaitNotification(master, NotificationType.GUILD_MASTER_CHANGED);
        assertThat(notificationTypes(bob)).doesNotContain(NotificationType.GUILD_MASTER_CHANGED);

        // 4) 다시 돌려도 그대로다 — 새 마스터는 출석했으므로 예고하지 않는다
        batchService.run(base.plusDays(8));

        assertThat(masterOf(guild)).isEqualTo(bob);
        assertThat(successionRepository.findByGuildIdOrderByIdDesc(guild.getId())).hasSize(1);
    }

    @Test
    @DisplayName("예고 뒤 7일 안에 마스터가 출석하면 승계를 거둔다 — 기한이 지나도 넘어가지 않는다")
    void inactiveMaster_attendsWithinNotice_canceled() {
        String master = user("returning-master");
        String member = user("member");
        attend(master, base.minusMonths(5));
        attend(member, base.minusDays(1));
        Guild guild = guild("cancel", master);
        member(guild, master, GuildMemberRole.MASTER, base.minusYears(1));
        member(guild, member, GuildMemberRole.MEMBER, base.minusMonths(2));
        keepBatchGuardQuiet();

        batchService.run(base);
        assertThat(onlyRow(guild).getStatus()).isEqualTo(GuildMasterSuccessionStatus.NOTICED);

        // 예고 뒤에 마스터가 접속했다(출석 행이 지금 시각으로 생긴다)
        attend(master, LocalDateTime.now().plusSeconds(1));
        batchService.run(base.plusDays(8));

        GuildMasterSuccession row = onlyRow(guild);
        assertThat(row.getStatus()).isEqualTo(GuildMasterSuccessionStatus.CANCELED);
        assertThat(row.getCancelReason())
                .isEqualTo(GuildMasterSuccessionCancelReason.MASTER_ATTENDED);
        assertThat(masterOf(guild)).isEqualTo(master);
        assertThat(roleOf(guild, member)).isEqualTo(GuildMemberRole.MEMBER);
    }

    @Test
    @DisplayName("넘겨받을 길드원이 없는 길드(마스터 혼자·출석한 길드원 없음)에는 예고하지 않는다")
    void inactiveMaster_withoutCandidate_notNoticed() {
        String soloMaster = user("solo-master");
        attend(soloMaster, base.minusMonths(4));
        Guild solo = guild("solo", soloMaster);
        member(solo, soloMaster, GuildMemberRole.MASTER, base.minusYears(1));

        String idleMaster = user("idle-master");
        String idleMember = user("idle-member");
        attend(idleMaster, base.minusMonths(4));
        attend(idleMember, base.minusMonths(4));
        Guild idle = guild("idle", idleMaster);
        member(idle, idleMaster, GuildMemberRole.MASTER, base.minusYears(1));
        member(idle, idleMember, GuildMemberRole.MEMBER, base.minusMonths(6));
        keepBatchGuardQuiet();

        batchService.run(base);

        assertThat(successionRepository.findByGuildIdOrderByIdDesc(solo.getId())).isEmpty();
        assertThat(successionRepository.findByGuildIdOrderByIdDesc(idle.getId())).isEmpty();
        assertThat(masterOf(idle)).isEqualTo(idleMaster);
    }

    @Test
    @DisplayName("마스터 회원 탈퇴: 예고 없이 같은 기준으로 바로 승계하고 기록한다 — 다른 길드의 마스터여도 넘겨받는다")
    void masterWithdrawal_transfersImmediatelyByActivity() {
        String master = user("leaving-master");
        String alice = user("alice");
        String bob = user("bob");
        attend(master, base.minusDays(1));
        attend(alice, base.minusDays(1));
        attend(bob, base.minusDays(1));
        Guild guild = guild("withdraw", master);
        member(guild, master, GuildMemberRole.MASTER, base.minusYears(1));
        // alice 가 먼저 가입했지만 참여는 bob 이 많다
        member(guild, alice, GuildMemberRole.MEMBER, base.minusMonths(9));
        member(guild, bob, GuildMemberRole.MEMBER, base.minusMonths(1));
        participate(guild.getId(), alice, 1, 10);
        participate(guild.getId(), bob, 3, 10);
        // bob 은 이미 다른 길드의 마스터다
        Guild bobsGuild = guild("bobs", bob);
        member(bobsGuild, bob, GuildMemberRole.MASTER, base.minusMonths(3));

        guildMemberService.cleanupMembershipsForWithdrawnUser(master);

        assertThat(masterOf(guild)).isEqualTo(bob);
        assertThat(roleOf(guild, bob)).isEqualTo(GuildMemberRole.MASTER);
        assertThat(masterOf(bobsGuild)).isEqualTo(bob);
        GuildMember left = memberOf(guild, master);
        assertThat(left.getStatus()).isEqualTo(GuildMemberStatus.LEFT);
        assertThat(left.getRole()).isEqualTo(GuildMemberRole.MEMBER);
        GuildMasterSuccession row = onlyRow(guild);
        assertThat(row.getReason()).isEqualTo(GuildMasterSuccessionReason.WITHDRAWAL);
        assertThat(row.getStatus()).isEqualTo(GuildMasterSuccessionStatus.TRANSFERRED);
        assertThat(row.getPreviousMasterId()).isEqualTo(master);
        assertThat(row.getNewMasterId()).isEqualTo(bob);
        assertThat(row.getSelection()).isEqualTo(GuildMasterSuccessionSelection.ACTIVITY);
        assertThat(row.getParticipationCount()).isEqualTo(3);
        assertThat(row.getNoticedAt()).isNull();

        awaitNotification(bob, NotificationType.GUILD_MASTER_ASSIGNED);
        awaitNotification(alice, NotificationType.GUILD_MASTER_CHANGED);
        // 탈퇴한 앞선 마스터에게는 알리지 않는다
        assertThat(notificationTypes(master)).doesNotContain(NotificationType.GUILD_MASTER_CHANGED);
    }

    @Test
    @DisplayName("마스터 회원 탈퇴 — 최근 출석한 길드원이 없으면 예전 순서(부길드마스터 → 먼저 가입한 순)로 넘긴다")
    void masterWithdrawal_withoutActiveCandidate_fallsBackToSeniority() {
        String master = user("leaving-master");
        String elder = user("elder");
        String subMaster = user("sub-master");
        // 남는 길드원 둘 다 출석 기록이 없다
        Guild guild = guild("fallback", master);
        member(guild, master, GuildMemberRole.MASTER, base.minusYears(1));
        member(guild, elder, GuildMemberRole.MEMBER, base.minusMonths(10));
        member(guild, subMaster, GuildMemberRole.SUB_MASTER, base.minusMonths(1));

        guildMemberService.cleanupMembershipsForWithdrawnUser(master);

        assertThat(masterOf(guild)).isEqualTo(subMaster);
        GuildMasterSuccession row = onlyRow(guild);
        assertThat(row.getSelection()).isEqualTo(GuildMasterSuccessionSelection.SENIORITY);
        assertThat(row.getNewMasterId()).isEqualTo(subMaster);
    }

    // ==================== 준비·조회 도우미 ====================

    private String user(String name) {
        long seq = SEQ.incrementAndGet();
        return userRepository
                .saveAndFlush(
                        Users.builder()
                                .nickname(PREFIX + name + "-" + seq)
                                .email(PREFIX + name + "-" + seq + "@test.com")
                                .provider("google")
                                .build())
                .getId();
    }

    private void suspend(String userId) {
        Users user = userRepository.findById(userId).orElseThrow();
        user.updateStatus(UserStatus.SUSPENDED);
        userRepository.saveAndFlush(user);
    }

    private void attend(String userId, LocalDateTime at) {
        attend(userId, at, at.toLocalDate());
    }

    /** 출석 행을 만들고 만든 시각을 {@code at} 으로 돌린다(저장하면 지금 시각으로 찍힌다) */
    private void attend(String userId, LocalDateTime at, LocalDate attendanceDate) {
        attendanceRecordRepository.saveAndFlush(AttendanceRecord.create(userId, attendanceDate, 1));
        new JdbcTemplate(gamificationDataSource)
                .update(
                        "UPDATE attendance_record SET created_at = ? WHERE user_id = ? AND"
                                + " attendance_date = ?",
                        Timestamp.valueOf(at),
                        userId,
                        java.sql.Date.valueOf(attendanceDate));
    }

    /** 배치는 마스터 5명 이상이 모두 미출석이면 조회 이상으로 보고 예고하지 않는다 — 출석한 마스터가 있는 길드를 하나 둔다 */
    private void keepBatchGuardQuiet() {
        String activeMaster = user("active-master");
        attend(activeMaster, base.minusDays(1));
        Guild healthy = guild("healthy", activeMaster);
        member(healthy, activeMaster, GuildMemberRole.MASTER, base.minusYears(1));
    }

    private Guild guild(String name, String masterId) {
        return guildRepository.saveAndFlush(
                Guild.builder()
                        .name(PREFIX + name + "-" + SEQ.incrementAndGet())
                        .visibility(GuildVisibility.PUBLIC)
                        .masterId(masterId)
                        .categoryId(1L)
                        .build());
    }

    private void member(Guild guild, String userId, GuildMemberRole role, LocalDateTime joinedAt) {
        guildMemberRepository.saveAndFlush(
                GuildMember.builder()
                        .guild(guild)
                        .userId(userId)
                        .role(role)
                        .status(GuildMemberStatus.ACTIVE)
                        .joinedAt(joinedAt)
                        .build());
    }

    /** 그 길드의 길드 미션을 최근에 {@code times} 번 직접 완료했다(한 번에 {@code expEach}) */
    private void participate(long guildId, String userId, int times, int expEach) {
        for (int i = 0; i < times; i++) {
            LocalDateTime at = base.minusDays(2 + i);
            execution(
                    guildId,
                    userId,
                    ExecutionStatus.COMPLETED,
                    at,
                    at.plusMinutes(10),
                    false,
                    expEach);
        }
    }

    private MissionParticipant participant(Long guildId, String userId, boolean pinned) {
        Mission mission =
                missionRepository.save(
                        Mission.builder()
                                .title(PREFIX + "mission-" + SEQ.incrementAndGet())
                                .status(MissionStatus.IN_PROGRESS)
                                .visibility(MissionVisibility.PUBLIC)
                                .type(guildId == null ? MissionType.PERSONAL : MissionType.GUILD)
                                .guildId(guildId == null ? null : String.valueOf(guildId))
                                .creatorId(PREFIX + "creator")
                                .isPinned(pinned)
                                .build());
        return participantRepository.save(
                MissionParticipant.builder()
                        .mission(mission)
                        .userId(userId)
                        .status(ParticipantStatus.IN_PROGRESS)
                        .build());
    }

    private void execution(
            Long guildId,
            String userId,
            ExecutionStatus status,
            LocalDateTime startedAt,
            LocalDateTime completedAt,
            boolean autoCompleted,
            int expEarned) {
        MissionExecution execution =
                MissionExecution.builder()
                        .participant(participant(guildId, userId, false))
                        .executionDate(startedAt.toLocalDate())
                        .status(status)
                        .build();
        execution.setStartedAt(startedAt);
        execution.setCompletedAt(completedAt);
        execution.setIsAutoCompleted(autoCompleted);
        execution.setExpEarned(expEarned);
        executionRepository.saveAndFlush(execution);
    }

    private void instance(
            Long guildId,
            String userId,
            LocalDate date,
            ExecutionStatus status,
            LocalDateTime startedAt,
            LocalDateTime completedAt,
            boolean autoCompleted,
            int expEarned) {
        DailyMissionInstance instance =
                DailyMissionInstance.createFrom(participant(guildId, userId, true), date, 1);
        instance.setStatus(status);
        instance.setStartedAt(startedAt);
        instance.setCompletedAt(completedAt);
        instance.setIsAutoCompleted(autoCompleted);
        instance.setExpEarned(expEarned);
        instanceRepository.saveAndFlush(instance);
    }

    private String masterOf(Guild guild) {
        return guildRepository.findById(guild.getId()).orElseThrow().getMasterId();
    }

    private GuildMember memberOf(Guild guild, String userId) {
        return guildMemberRepository.findByGuildIdAndUserId(guild.getId(), userId).orElseThrow();
    }

    private GuildMemberRole roleOf(Guild guild, String userId) {
        return memberOf(guild, userId).getRole();
    }

    private GuildMasterSuccession onlyRow(Guild guild) {
        List<GuildMasterSuccession> rows =
                successionRepository.findByGuildIdOrderByIdDesc(guild.getId());
        assertThat(rows).hasSize(1);
        return rows.get(0);
    }

    private List<NotificationType> notificationTypes(String userId) {
        return notificationRepository.findUnreadByUserId(userId).stream()
                .map(Notification::getNotificationType)
                .toList();
    }

    /** 알림은 커밋 뒤 다른 스레드에서 만들어진다 — 잠깐 기다린다 */
    private Notification awaitNotification(String userId, NotificationType type) {
        long deadline = System.currentTimeMillis() + 10_000;
        while (true) {
            Optional<Notification> found =
                    notificationRepository.findUnreadByUserId(userId).stream()
                            .filter(n -> n.getNotificationType() == type)
                            .findFirst();
            if (found.isPresent()) {
                return found.get();
            }
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError(type + " 알림이 만들어지지 않았다: userId=" + userId);
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
    }
}
