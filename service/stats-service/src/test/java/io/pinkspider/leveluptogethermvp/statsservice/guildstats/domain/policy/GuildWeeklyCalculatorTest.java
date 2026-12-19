package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklySource;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.ExcludedAccounts;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.Guild;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse.Total;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyAttendance;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyCompletions;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyGuild;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyMembership;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyPoints;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyUser;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * LUT-1000: 합치는 규칙 하나씩 — 스크립트 CSV 와의 대조는 {@link GuildWeeklyGoldenTest}, 여기는 견본이 지나가지 않는 갈래와 규칙별 작은
 * 예.
 */
@DisplayName("길드 주간 성과 계산 규칙 (LUT-1000)")
class GuildWeeklyCalculatorTest {

    private static final LocalDate WEEK_START = LocalDate.of(2026, 12, 7);
    private static final LocalDate REF_DATE = LocalDate.of(2026, 12, 13);
    private static final GuildWeeklyPeriod PERIOD =
            GuildWeeklyPeriod.of(WEEK_START, LocalDate.of(2026, 12, 30));

    /** 그 주 안의 가입 시각(UTC) */
    private static final LocalDateTime SIGNUP = LocalDateTime.of(2026, 12, 8, 1, 0);

    private static final LocalDateTime LONG_AGO = LocalDateTime.of(2026, 2, 1, 0, 0);

    /** 오래전에 가입한 보통 유저 */
    private static GuildWeeklyUser user(String id) {
        return new GuildWeeklyUser(id, LONG_AGO, LONG_AGO.toLocalDate(), false, false, false);
    }

    /** 그 주에 가입한 유저 */
    private static GuildWeeklyUser newcomer(String id) {
        return new GuildWeeklyUser(id, SIGNUP, SIGNUP.toLocalDate(), true, false, false);
    }

    private static GuildWeeklyGuild guild(long id) {
        return new GuildWeeklyGuild(id, "길드 " + id, false, 1, 0);
    }

    /** 기준일 끝에 길드원인 가입 행(그 주 전에 들었다) */
    private static GuildWeeklyMembership member(long guildId, String userId) {
        return new GuildWeeklyMembership(guildId, userId, true, false, LONG_AGO, false);
    }

    /** 그 주에 든 가입 행 — 처음 든 시각과 만든 사람 여부를 고른다 */
    private static GuildWeeklyMembership joined(
            long guildId, String userId, LocalDateTime firstJoinedAt, boolean founder) {
        return new GuildWeeklyMembership(guildId, userId, true, true, firstJoinedAt, founder);
    }

    private static GuildWeeklyCompletions completions(
            String userId, String guildId, int week, int weekAuto, int d30, int d30Auto) {
        return new GuildWeeklyCompletions(userId, guildId, week, weekAuto, d30, d30Auto);
    }

    private static GuildWeeklyStatsResponse calculate(
            GuildWeeklySource source, String... excluded) {
        return GuildWeeklyCalculator.calculate(PERIOD, source, Set.of(excluded));
    }

    private static GuildWeeklySource source(
            List<GuildWeeklyUser> users,
            List<GuildWeeklyGuild> guilds,
            List<GuildWeeklyMembership> memberships) {
        return new GuildWeeklySource(users, guilds, memberships, List.of(), List.of(), List.of());
    }

    @Test
    @DisplayName("원천이 비어 있으면 길드 없음·모든 수 0·비율은 전부 null, 기준 주 값은 그대로 싣는다")
    void emptySource() {
        GuildWeeklyStatsResponse r = calculate(source(List.of(), List.of(), List.of()));

        assertThat(r.weekStart()).isEqualTo(WEEK_START);
        assertThat(r.refDate()).isEqualTo(REF_DATE);
        assertThat(r.weekComplete()).isTrue();
        assertThat(r.attributionFinal()).isTrue();
        assertThat(r.attributionFinalDate()).isEqualTo(LocalDate.of(2026, 12, 21));
        assertThat(r.guilds()).isEmpty();
        assertThat(r.excludedAccounts()).isEqualTo(new ExcludedAccounts(0, 0, 0));
        assertThat(r.total())
                .isEqualTo(
                        new Total(
                                0, 0, 0, 0, 0, null, 0, null, 0, 0, null, 0, null, 0, 0, null, 0, 0,
                                0, 0, 0, 0, 0, 0, 0));
    }

    @Test
    @DisplayName("뺄 까닭이 겹치면 하나로만 센다 — 제외 목록 → 테스트 계정 → 탈퇴 순, 뺀 계정은 어느 값에도 들지 않는다")
    void dropReasonPrecedence() {
        List<GuildWeeklyUser> users =
                List.of(
                        user("kept"),
                        // 제외 목록 + 테스트 + 탈퇴 → 제외 목록
                        new GuildWeeklyUser(
                                "listed", SIGNUP, SIGNUP.toLocalDate(), true, true, true),
                        // 테스트 + 탈퇴 → 테스트
                        new GuildWeeklyUser(
                                "tester", SIGNUP, SIGNUP.toLocalDate(), true, true, true),
                        new GuildWeeklyUser(
                                "gone", SIGNUP, SIGNUP.toLocalDate(), true, false, true));
        GuildWeeklySource source =
                new GuildWeeklySource(
                        users,
                        List.of(guild(1)),
                        List.of(
                                member(1, "kept"),
                                joined(1, "listed", SIGNUP.plusHours(1), false),
                                joined(1, "tester", SIGNUP.plusHours(1), false),
                                joined(1, "gone", SIGNUP.plusHours(1), false),
                                // user_db 에 없는 ID(완전 삭제) — 뺀 계정 수에는 들지 않는다
                                member(1, "deleted")),
                        List.of(
                                new GuildWeeklyPoints(1, "kept", 4),
                                new GuildWeeklyPoints(1, "listed", 6),
                                new GuildWeeklyPoints(1, "deleted", 6)),
                        List.of(
                                completions("kept", "1", 1, 0, 1, 0),
                                completions("tester", "1", 5, 5, 5, 5),
                                completions("deleted", "1", 3, 0, 3, 0)),
                        List.of(
                                new GuildWeeklyAttendance("kept", 1, 1),
                                new GuildWeeklyAttendance("gone", 7, 30)));

        GuildWeeklyStatsResponse r = calculate(source, "listed", "not-in-db");

        assertThat(r.excludedAccounts()).isEqualTo(new ExcludedAccounts(1, 1, 1));
        assertThat(r.total().eligibleUsers()).isEqualTo(1);
        assertThat(r.total().weekSignups()).isZero();
        assertThat(r.total().attributedSignups()).isZero();
        Guild g = r.guilds().get(0);
        assertThat(g.members()).isEqualTo(1);
        assertThat(g.newMembers()).isZero();
        assertThat(g.weekPoints()).isEqualTo(4);
        assertThat(g.guildMissionCompletions()).isEqualTo(1);
        assertThat(g.guildMissionUsers()).isEqualTo(1);
        assertThat(g.guildMissionAutoCompletions()).isZero();
        assertThat(g.attended7d()).isEqualTo(1);
        assertThat(g.attended30d()).isEqualTo(1);
    }

    @Test
    @DisplayName("첫 길드 = 처음 든 시각이 가장 이른 행, 같으면 길드 번호가 작은 쪽 — 행 순서와 상관없다")
    void firstGuildIsEarliestThenSmallerId() {
        LocalDateTime at = SIGNUP.plusDays(1);
        GuildWeeklySource source =
                source(
                        List.of(newcomer("tie"), newcomer("early")),
                        List.of(guild(1), guild(2), guild(3)),
                        List.of(
                                // 같은 시각 — 번호가 큰 길드의 행이 먼저 와도 1번 길드
                                joined(2, "tie", at, false),
                                joined(1, "tie", at, false),
                                joined(3, "tie", at.plusSeconds(1), false),
                                // 더 이른 행이 뒤에 와도 그 길드(3번)
                                joined(1, "early", at, false),
                                joined(3, "early", at.minusNanos(1_000), false)));

        GuildWeeklyStatsResponse r = calculate(source);

        assertThat(r.guilds()).extracting(Guild::attributedSignups).containsExactly(1, 0, 1);
        assertThat(r.total().weekSignups()).isEqualTo(2);
        assertThat(r.total().attributedSignups()).isEqualTo(2);
    }

    @Test
    @DisplayName("데려온 가입 — 가입 뒤 정확히 7일이면 세지 않고 1마이크로초 모자라면 센다")
    void attributionWindowIsStrictlyUnderSevenDays() {
        GuildWeeklySource source =
                source(
                        List.of(newcomer("exact"), newcomer("under"), newcomer("alone")),
                        List.of(guild(1)),
                        List.of(
                                joined(1, "exact", SIGNUP.plusDays(7), false),
                                joined(1, "under", SIGNUP.plusDays(7).minusNanos(1_000), false)));

        GuildWeeklyStatsResponse r = calculate(source);

        assertThat(r.guilds().get(0).attributedSignups()).isEqualTo(1);
        // 길드에 든 적이 없는 가입자도 그 주 가입에는 센다
        assertThat(r.total().weekSignups()).isEqualTo(3);
        assertThat(r.total().attributedSignups()).isEqualTo(1);
    }

    @Test
    @DisplayName("데려온 가입 — 길드를 만든 사람·첫 길드가 표에 없는 사람·그 주 전에 가입한 사람은 세지 않는다")
    void attributionSkipsFoundersUnlistedAndOlderSignups() {
        LocalDateTime at = SIGNUP.plusHours(2);
        GuildWeeklySource source =
                source(
                        List.of(
                                newcomer("founder"),
                                newcomer("unlisted-first"),
                                newcomer("no-time"),
                                user("older")),
                        List.of(guild(1), guild(2)),
                        List.of(
                                joined(1, "founder", at, true),
                                // 첫 길드(9번)가 표에 없다 — 나중에 든 1번 길드로 넘기지 않는다
                                joined(9, "unlisted-first", at, false),
                                joined(1, "unlisted-first", at.plusHours(1), false),
                                // 처음 든 시각이 없는 행은 첫 길드를 찾을 때 건너뛴다 → 첫 길드는 2번
                                new GuildWeeklyMembership(1, "no-time", true, true, null, false),
                                joined(2, "no-time", at.plusHours(5), false),
                                joined(1, "older", at, false)));

        GuildWeeklyStatsResponse r = calculate(source);

        assertThat(r.guilds()).extracting(Guild::attributedSignups).containsExactly(0, 1);
        assertThat(r.total().weekSignups()).isEqualTo(3);
        // 세지 않아도 길드원·새 길드원에는 든다
        assertThat(r.guilds().get(0).members()).isEqualTo(4);
        assertThat(r.guilds().get(0).newMembers()).isEqualTo(4);
    }

    @Test
    @DisplayName("미션 완료 — 길드가 없는(null·빈 글자) 완료는 활동에만 세고, 길드 미션은 mission.guild_id 글자가 길드 번호와 같을 때만")
    void completionsWithoutGuildCountOnlyAsActivity() {
        GuildWeeklySource source =
                new GuildWeeklySource(
                        List.of(user("a"), user("b"), user("c"), user("d")),
                        List.of(guild(1)),
                        List.of(member(1, "a"), member(1, "b"), member(1, "c"), member(1, "d")),
                        List.of(),
                        List.of(
                                completions("a", null, 2, 1, 2, 1),
                                completions("b", "", 1, 0, 1, 0),
                                // "01" 은 1번 길드가 아니다(스크립트는 글자로 견준다)
                                completions("c", "01", 4, 0, 4, 0),
                                // 그 주에는 없고 30일에만 있는 길드 미션 완료
                                completions("d", "1", 0, 0, 3, 2)),
                        List.of());

        GuildWeeklyStatsResponse r = calculate(source);

        Guild g = r.guilds().get(0);
        assertThat(g.activeMembers()).isEqualTo(3);
        assertThat(g.activeMembersRate()).isEqualTo(0.75);
        assertThat(g.guildMissionCompletions()).isZero();
        assertThat(g.guildMissionUsers()).isZero();
        assertThat(g.guildMissionCompletions30d()).isEqualTo(3);
        assertThat(g.guildMissionUsers30d()).isEqualTo(1);
        assertThat(g.guildMissionAutoCompletions30d()).isEqualTo(2);
        assertThat(r.total().guildMissionGuilds()).isZero();
        assertThat(r.total().guildMissionGuilds30d()).isEqualTo(1);
        assertThat(r.total().weeklyActiveGuildMembers()).isEqualTo(3);
    }

    @Test
    @DisplayName("표에 없는 길드(해체 등)의 가입 행·포인트·길드 미션은 어느 값에도 넣지 않는다")
    void unlistedGuildIsLeftOut() {
        GuildWeeklySource source =
                new GuildWeeklySource(
                        List.of(user("a")),
                        List.of(guild(1)),
                        List.of(member(9, "a")),
                        List.of(new GuildWeeklyPoints(9, "a", 6)),
                        List.of(completions("a", "9", 2, 0, 2, 0)),
                        List.of(new GuildWeeklyAttendance("a", 1, 1)));

        GuildWeeklyStatsResponse r = calculate(source);

        assertThat(r.guilds()).hasSize(1);
        assertThat(r.guilds().get(0).members()).isZero();
        assertThat(r.guilds().get(0).weekPoints()).isZero();
        assertThat(r.total().guildMembers()).isZero();
        assertThat(r.total().guildsWithMembers()).isZero();
        assertThat(r.total().weekPoints()).isZero();
        assertThat(r.total().guildMissionCompletions()).isZero();
        assertThat(r.total().guildMissionUsers()).isZero();
        assertThat(r.total().guildJoinRate()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("전체 한 줄은 사람을 중복 없이 센다 — 두 길드에 든 사람은 한 명, 가입 건수는 둘")
    void totalCountsEachPersonOnce() {
        GuildWeeklySource source =
                new GuildWeeklySource(
                        List.of(user("both"), user("one"), user("outsider")),
                        List.of(guild(1), guild(2)),
                        List.of(
                                member(1, "both"),
                                joined(2, "both", LONG_AGO.plusDays(1), false),
                                member(2, "one")),
                        List.of(
                                new GuildWeeklyPoints(1, "both", 3),
                                new GuildWeeklyPoints(2, "both", 2),
                                // 길드원이 아닌 사람이 쌓은 포인트도 그 길드에 센다
                                new GuildWeeklyPoints(2, "outsider", 1)),
                        List.of(
                                completions("both", "1", 1, 1, 1, 1),
                                completions("both", "2", 2, 0, 2, 0),
                                // 길드원이 아닌 사람이 완료한 길드 미션도 그 길드에 센다
                                completions("outsider", "2", 1, 0, 1, 0)),
                        List.of(new GuildWeeklyAttendance("both", 2, 5)));

        GuildWeeklyStatsResponse r = calculate(source);

        Total total = r.total();
        assertThat(total.activeGuilds()).isEqualTo(2);
        assertThat(total.guildsWithMembers()).isEqualTo(2);
        assertThat(total.eligibleUsers()).isEqualTo(3);
        assertThat(total.guildMembers()).isEqualTo(2);
        assertThat(total.memberships()).isEqualTo(3);
        assertThat(total.guildJoinRate()).isEqualTo(0.6667);
        assertThat(total.weeklyActiveGuildMembers()).isEqualTo(1);
        assertThat(total.weeklyActiveGuildMembersRate()).isEqualTo(0.5);
        assertThat(total.newMembers()).isEqualTo(1);
        assertThat(total.attended7d()).isEqualTo(1);
        assertThat(total.attended30d()).isEqualTo(1);
        assertThat(total.weekPoints()).isEqualTo(6);
        assertThat(total.guildMissionCompletions()).isEqualTo(4);
        assertThat(total.guildMissionUsers()).isEqualTo(2);
        assertThat(total.guildMissionGuilds()).isEqualTo(2);
        assertThat(r.guilds()).extracting(Guild::members).containsExactly(1, 2);
        assertThat(r.guilds()).extracting(Guild::weekPoints).containsExactly(3L, 3L);
        assertThat(r.guilds()).extracting(Guild::guildMissionUsers).containsExactly(1, 2);
        assertThat(r.guilds()).extracting(Guild::guildMissionAutoCompletions).containsExactly(1, 0);
    }

    @Test
    @DisplayName("31일+ 재방문 — 가입일(KST)이 기준일 31일 전까지인 길드원만 분모, 그중 30일 안에 출석한 사람이 분자")
    void oldMemberCutoff() {
        LocalDate cutoff = REF_DATE.minusDays(31);
        GuildWeeklySource source =
                new GuildWeeklySource(
                        List.of(
                                new GuildWeeklyUser(
                                        "old-back", LONG_AGO, cutoff, false, false, false),
                                new GuildWeeklyUser(
                                        "old-away", LONG_AGO, cutoff, false, false, false),
                                new GuildWeeklyUser(
                                        "recent",
                                        LONG_AGO,
                                        cutoff.plusDays(1),
                                        false,
                                        false,
                                        false)),
                        List.of(guild(1)),
                        List.of(member(1, "old-back"), member(1, "old-away"), member(1, "recent")),
                        List.of(),
                        List.of(),
                        List.of(
                                new GuildWeeklyAttendance("old-back", 0, 1),
                                // 날 수가 0 인 줄은 출석으로 치지 않는다
                                new GuildWeeklyAttendance("old-away", 0, 0),
                                new GuildWeeklyAttendance("recent", 3, 3)));

        Guild g = calculate(source).guilds().get(0);

        assertThat(g.oldMembers()).isEqualTo(2);
        assertThat(g.oldMembersBack30d()).isEqualTo(1);
        assertThat(g.oldMembersBack30dRate()).isEqualTo(0.5);
        assertThat(g.attended7d()).isEqualTo(1);
        assertThat(g.attended7dRate()).isEqualTo(0.3333);
        assertThat(g.attended30d()).isEqualTo(2);
        assertThat(g.attended30dRate()).isEqualTo(0.6667);
    }

    @Test
    @DisplayName("길드 한 줄 — 이름·정지 여부·레벨·누적 포인트는 읽은 값 그대로, 순서는 읽은 순서(길드 번호 순)")
    void guildRowPassesStoredValuesThrough() {
        GuildWeeklySource source =
                source(
                        List.of(),
                        List.of(
                                new GuildWeeklyGuild(3, "=SUM(A1)", true, 7, 1234),
                                new GuildWeeklyGuild(10, "새벽 러닝 크루", false, 2, 5)),
                        // 기준일 끝에 길드원이 아닌 행은 길드원으로 세지 않는다
                        List.of(new GuildWeeklyMembership(3, "x", false, true, LONG_AGO, false)));

        List<Guild> guilds = calculate(source).guilds();

        assertThat(guilds).extracting(Guild::guildId).containsExactly(3L, 10L);
        Guild first = guilds.get(0);
        // 이름은 다듬지 않는다(수식으로 읽히는 첫 글자도 그대로 — CSV 로 내보낼 때 화면이 다듬는다)
        assertThat(first.guildName()).isEqualTo("=SUM(A1)");
        assertThat(first.banned()).isTrue();
        assertThat(first.currentLevel()).isEqualTo(7);
        assertThat(first.totalPoint()).isEqualTo(1234);
        assertThat(first.members()).isZero();
        assertThat(first.activeMembersRate()).isNull();
        assertThat(first.attended7dRate()).isNull();
        assertThat(first.attended30dRate()).isNull();
        assertThat(first.oldMembersBack30dRate()).isNull();
    }
}
