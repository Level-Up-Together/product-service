package io.pinkspider.leveluptogethermvp.guildservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.MissionQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.GuildMissionParticipationDto;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessorSelector.Candidate;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("길드 마스터 자동 승계 대상자 고르기 (LUT-969)")
class GuildMasterSuccessorSelectorTest {

    private static final Long GUILD_ID = 7L;
    private static final String MASTER = "master";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 1, 0);
    private static final LocalDateTime SINCE = NOW.minusMonths(3);

    @Mock private UserQueryFacade userQueryFacadeService;
    @Mock private GamificationQueryFacade gamificationQueryFacadeService;
    @Mock private MissionQueryFacade missionQueryFacadeService;

    private GuildMasterSuccessorSelector selector;
    private long nextId = 1;

    @BeforeEach
    void setUp() {
        selector =
                new GuildMasterSuccessorSelector(
                        userQueryFacadeService,
                        gamificationQueryFacadeService,
                        missionQueryFacadeService,
                        new GuildMasterSuccessionProperties());
    }

    private GuildMember member(String userId, LocalDateTime joinedAt) {
        return member(userId, joinedAt, GuildMemberRole.MEMBER, GuildMemberStatus.ACTIVE);
    }

    private GuildMember member(
            String userId, LocalDateTime joinedAt, GuildMemberRole role, GuildMemberStatus status) {
        GuildMember member =
                GuildMember.builder()
                        .userId(userId)
                        .role(role)
                        .status(status)
                        .joinedAt(joinedAt)
                        .build();
        setId(member, nextId++);
        return member;
    }

    /** 넘겨받은 ID 를 모두 활성 계정·출석한 사람으로 돌려준다 */
    private void allActiveAndAttended() {
        when(userQueryFacadeService.getActiveUserIds(anyList()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(gamificationQueryFacadeService.findUserIdsAttendedSince(anyCollection(), eq(SINCE)))
                .thenAnswer(inv -> Set.copyOf(inv.<List<String>>getArgument(0)));
    }

    private void participation(Map<String, GuildMissionParticipationDto> byUser) {
        when(missionQueryFacadeService.getGuildMissionParticipation(
                        eq(GUILD_ID), anyCollection(), eq(SINCE)))
                .thenReturn(byUser);
    }

    @Test
    @DisplayName("마스터 말고 길드원이 없으면 빈 값 — 다른 서비스를 부르지 않는다")
    void noOtherMembers() {
        GuildMember master =
                member(MASTER, NOW.minusYears(1), GuildMemberRole.MASTER, GuildMemberStatus.ACTIVE);
        GuildMember left =
                member("left", NOW.minusYears(1), GuildMemberRole.MEMBER, GuildMemberStatus.LEFT);

        Optional<Candidate> picked = selector.select(GUILD_ID, MASTER, List.of(master, left), NOW);

        assertThat(picked).isEmpty();
        verifyNoInteractions(
                userQueryFacadeService, gamificationQueryFacadeService, missionQueryFacadeService);
    }

    @Test
    @DisplayName("길드 미션 참여 횟수가 가장 많은 길드원을 고른다 — 경험치가 더 많아도 횟수가 먼저다")
    void mostParticipationFirst() {
        GuildMember often = member("often", NOW.minusDays(10));
        GuildMember rich = member("rich", NOW.minusDays(300));
        allActiveAndAttended();
        participation(
                Map.of(
                        "often", new GuildMissionParticipationDto(12, 120),
                        "rich", new GuildMissionParticipationDto(5, 700)));

        Candidate picked =
                selector.select(GUILD_ID, MASTER, List.of(rich, often), NOW).orElseThrow();

        assertThat(picked.member()).isSameAs(often);
        assertThat(picked.participationCount()).isEqualTo(12);
        assertThat(picked.participationExp()).isEqualTo(120);
    }

    @Test
    @DisplayName("참여 횟수가 같으면 얻은 경험치가 많은 길드원을 고른다")
    void sameCount_moreExpWins() {
        GuildMember low = member("low", NOW.minusDays(300));
        GuildMember high = member("high", NOW.minusDays(10));
        allActiveAndAttended();
        participation(
                Map.of(
                        "low", new GuildMissionParticipationDto(5, 50),
                        "high", new GuildMissionParticipationDto(5, 90)));

        Candidate picked = selector.select(GUILD_ID, MASTER, List.of(low, high), NOW).orElseThrow();

        assertThat(picked.member()).isSameAs(high);
    }

    @Test
    @DisplayName("횟수·경험치가 모두 같으면 먼저 가입한 길드원 — 가입 시각이 없는 사람은 뒤, 그래도 같으면 멤버 행 ID 순")
    void sameCountAndExp_earlierJoinWins() {
        GuildMember noJoinDate = member("no-join-date", null);
        GuildMember newer = member("newer", NOW.minusDays(10));
        GuildMember older = member("older", NOW.minusDays(200));
        GuildMember olderTwin = member("older-twin", NOW.minusDays(200));
        allActiveAndAttended();
        // 참여 기록이 아예 없는 길드원은 0회·0 으로 본다
        participation(Map.of());

        Candidate picked =
                selector.select(GUILD_ID, MASTER, List.of(noJoinDate, newer, olderTwin, older), NOW)
                        .orElseThrow();

        assertThat(picked.member()).isSameAs(older);
        assertThat(picked.participationCount()).isZero();
        assertThat(picked.participationExp()).isZero();
    }

    @Test
    @DisplayName("지금의 마스터·탈퇴한 멤버·정지·탈퇴 계정·기간에 출석하지 않은 길드원은 후보에서 뺀다")
    void excludesIneligibleMembers() {
        GuildMember master =
                member(MASTER, NOW.minusYears(1), GuildMemberRole.MASTER, GuildMemberStatus.ACTIVE);
        GuildMember kicked =
                member(
                        "kicked",
                        NOW.minusYears(1),
                        GuildMemberRole.MEMBER,
                        GuildMemberStatus.KICKED);
        GuildMember suspended = member("suspended", NOW.minusDays(100));
        GuildMember absent = member("absent", NOW.minusDays(100));
        GuildMember eligible = member("eligible", NOW.minusDays(5));
        when(userQueryFacadeService.getActiveUserIds(List.of("suspended", "absent", "eligible")))
                .thenReturn(List.of("absent", "eligible"));
        when(gamificationQueryFacadeService.findUserIdsAttendedSince(
                        List.of("absent", "eligible"), SINCE))
                .thenReturn(Set.of("eligible"));
        // 빠진 사람들이 참여가 더 많아도 소용없다 — 후보만 조회한다
        when(missionQueryFacadeService.getGuildMissionParticipation(
                        GUILD_ID, List.of("eligible"), SINCE))
                .thenReturn(Map.of("eligible", new GuildMissionParticipationDto(1, 10)));

        Candidate picked =
                selector.select(
                                GUILD_ID,
                                MASTER,
                                List.of(master, kicked, suspended, absent, eligible),
                                NOW)
                        .orElseThrow();

        assertThat(picked.member()).isSameAs(eligible);
    }

    @Test
    @DisplayName("남은 길드원이 모두 정지·탈퇴 계정이면 빈 값 — 출석을 조회하지 않는다")
    void noActiveAccounts() {
        when(userQueryFacadeService.getActiveUserIds(anyList())).thenReturn(List.of());

        Optional<Candidate> picked =
                selector.select(GUILD_ID, MASTER, List.of(member("gone", NOW)), NOW);

        assertThat(picked).isEmpty();
        verifyNoInteractions(gamificationQueryFacadeService, missionQueryFacadeService);
    }

    @Test
    @DisplayName("기간에 출석한 길드원이 없으면 빈 값 — 길드 미션 참여를 조회하지 않는다")
    void nobodyAttended() {
        when(userQueryFacadeService.getActiveUserIds(anyList()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(gamificationQueryFacadeService.findUserIdsAttendedSince(anyCollection(), any()))
                .thenReturn(Set.of());

        Optional<Candidate> picked =
                selector.select(GUILD_ID, MASTER, List.of(member("idle", NOW)), NOW);

        assertThat(picked).isEmpty();
        verify(missionQueryFacadeService, never())
                .getGuildMissionParticipation(any(), anyCollection(), any());
    }

    @Test
    @DisplayName("기간은 설정한 개월 수 — 바꾸면 출석·참여 조회의 시작 시각이 함께 바뀐다")
    void usesConfiguredMonths() {
        GuildMasterSuccessionProperties properties = new GuildMasterSuccessionProperties();
        properties.setInactiveMonths(1);
        selector =
                new GuildMasterSuccessorSelector(
                        userQueryFacadeService,
                        gamificationQueryFacadeService,
                        missionQueryFacadeService,
                        properties);
        LocalDateTime oneMonthAgo = NOW.minusMonths(1);
        when(userQueryFacadeService.getActiveUserIds(anyList()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(gamificationQueryFacadeService.findUserIdsAttendedSince(List.of("a"), oneMonthAgo))
                .thenReturn(Set.of("a"));
        when(missionQueryFacadeService.getGuildMissionParticipation(
                        GUILD_ID, List.of("a"), oneMonthAgo))
                .thenReturn(Map.of());

        assertThat(selector.select(GUILD_ID, MASTER, List.of(member("a", NOW)), NOW)).isPresent();
    }
}
