package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.policy;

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
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Predicate;

/**
 * LUT-1000: 길드 주간 성과 계산 — DB 4곳에서 읽어 온 행 여섯 묶음을 유저 ID·길드 ID 로 합쳐 길드별 표와 전체 한 줄을 만든다. 스프링·DB 에 기대지
 * 않는 순수 계산이다.
 *
 * <p><b>정답은 운영 집계 스크립트의 {@code merge_guild_weekly.py}</b>(SQL 레포 {@code
 * queries/utils/psql/guild_weekly_report/}, LUT-961)다 — 이 클래스는 그 파일을 규칙 하나씩 옮긴 것이고, 같은 원천이면 같은 숫자가
 * 나와야 한다({@code GuildWeeklyGoldenTest} 가 그 스크립트가 만든 CSV 와 모든 칸을 견준다). 규칙을 바꿀 때는 두 곳을 함께 바꾼다.
 *
 * <p>뺄 계정은 여기 한 곳에서 뺀다: user_db 에 없는 ID(완전 삭제·기준일 뒤 가입) · 제외 목록 · 테스트 계정 · 탈퇴한 사람. 이 계정들은 모든 값의
 * 분자·분모에서 빠진다(길드의 누적 포인트만 예외 — 저장된 값 그대로다).
 */
public final class GuildWeeklyCalculator {

    /** 가입 뒤 이 기간 안에 든 첫 길드를 "데려온 길드"로 센다 */
    public static final int ATTRIBUTION_DAYS = 7;

    /** 가입한 지 이 날 수 이상 지난 사람만 "다시 온 사람" 계산의 분모에 넣는다 */
    public static final int OLD_MEMBER_DAYS = 31;

    private static final Duration ATTRIBUTION_WINDOW = Duration.ofDays(ATTRIBUTION_DAYS);

    /** 길드 미션 완료 수 칸 — [그 주, 그 주 자동 종료, 30일, 30일 자동 종료]. 자동 종료는 기간 칸 + 1 */
    private static final int WEEK = 0;

    private static final int D30 = 2;
    private static final int MISSION_SLOTS = 4;

    /** 첫 길드 = 처음 든 시각이 가장 이른 가입 행, 시각이 같으면 길드 번호가 작은 쪽 */
    private static final BinaryOperator<FirstGuild> EARLIER =
            BinaryOperator.minBy(
                    Comparator.comparing(FirstGuild::joinedAt)
                            .thenComparingLong(FirstGuild::guildId));

    private GuildWeeklyCalculator() {}

    /**
     * @param excludedIds 제외 목록({@code app.stats.activity.excluded-user-ids})
     */
    public static GuildWeeklyStatsResponse calculate(
            GuildWeeklyPeriod period, GuildWeeklySource source, Set<String> excludedIds) {
        // ── 유저와 뺄 계정 ─────────────────────────────────────────────
        Map<String, GuildWeeklyUser> users = new LinkedHashMap<>();
        source.users().forEach(user -> users.put(user.userId(), user));
        Predicate<String> kept = userId -> dropReason(users, excludedIds, userId) == null;

        Map<DropReason, Integer> droppedUsers = new EnumMap<>(DropReason.class);
        users.keySet()
                .forEach(
                        userId -> {
                            DropReason why = dropReason(users, excludedIds, userId);
                            if (why != null) {
                                droppedUsers.merge(why, 1, Integer::sum);
                            }
                        });
        int eligibleUsers = count(users.keySet(), kept);

        // ── 길드와 길드원 ──────────────────────────────────────────────
        List<GuildWeeklyGuild> guilds = source.guilds();
        Map<Long, Set<String>> members = new LinkedHashMap<>(); // 기준일 끝의 길드원
        Map<Long, Set<String>> newMembers = new LinkedHashMap<>(); // 그중 그 주에 든 사람
        for (GuildWeeklyGuild guild : guilds) {
            members.put(guild.guildId(), new HashSet<>());
            newMembers.put(guild.guildId(), new HashSet<>());
        }
        Map<String, FirstGuild> firstGuilds = new HashMap<>();
        for (GuildWeeklyMembership row : source.memberships()) {
            // 첫 길드는 떠난 행·표에 없는 길드·뺄 계정의 행까지 모두 보고 찾는다
            if (row.firstJoinedAtUtc() != null) {
                firstGuilds.merge(
                        row.userId(),
                        new FirstGuild(row.firstJoinedAtUtc(), row.guildId(), row.founder()),
                        EARLIER);
            }
            Set<String> guildMembers = members.get(row.guildId());
            if (!row.memberAtRef() || guildMembers == null || !kept.test(row.userId())) {
                continue;
            }
            guildMembers.add(row.userId());
            if (row.joinedInWeek()) {
                newMembers.get(row.guildId()).add(row.userId());
            }
        }

        // ── 미션 완료 ──────────────────────────────────────────────────
        Map<String, Integer> weekCompletions = new HashMap<>(); // 유저 → 그 주 완료 수(개인·길드 모두)
        // 길드(mission.guild_id 문자열) → 유저 → [그 주, 그 주 자동 종료, 30일, 30일 자동 종료]
        Map<String, Map<String, int[]>> guildMissions = new HashMap<>();
        for (GuildWeeklyCompletions row : source.completions()) {
            if (!kept.test(row.userId())) {
                continue;
            }
            int[] counts = {
                row.weekCompletions(),
                row.weekAutoCompletions(),
                row.d30Completions(),
                row.d30AutoCompletions()
            };
            weekCompletions.merge(row.userId(), counts[WEEK], Integer::sum);
            if (row.guildId() != null && !row.guildId().isEmpty()) {
                int[] slot =
                        guildMissions
                                .computeIfAbsent(row.guildId(), key -> new HashMap<>())
                                .computeIfAbsent(row.userId(), key -> new int[MISSION_SLOTS]);
                for (int i = 0; i < MISSION_SLOTS; i++) {
                    slot[i] += counts[i];
                }
            }
        }
        Predicate<String> activeInWeek = userId -> weekCompletions.getOrDefault(userId, 0) > 0;

        // ── 출석 · 포인트 ──────────────────────────────────────────────
        Set<String> attended7d = new HashSet<>();
        Set<String> attended30d = new HashSet<>();
        for (GuildWeeklyAttendance row : source.attendance()) {
            if (row.days7d() > 0) {
                attended7d.add(row.userId());
            }
            if (row.days30d() > 0) {
                attended30d.add(row.userId());
            }
        }
        Map<Long, Long> weekPoints = new HashMap<>();
        for (GuildWeeklyPoints row : source.points()) {
            if (kept.test(row.userId())) {
                weekPoints.merge(row.guildId(), row.weekPoints(), Long::sum);
            }
        }

        // ── 데려온 가입: 그 주 가입자의 "가입 뒤 7일 안에 든 첫 길드" ────────────
        Map<Long, Integer> attributed = new HashMap<>();
        int weekSignups = 0;
        for (GuildWeeklyUser user : users.values()) {
            if (!user.signedUpInWeek() || !kept.test(user.userId())) {
                continue;
            }
            weekSignups++;
            FirstGuild first = firstGuilds.get(user.userId());
            // 세지 않는 사람: 길드에 든 적이 없다 · 가입 뒤 7일이 지나서 들었다 · 그 길드를 직접 만들었다 · 첫 길드가 표에 없다(해체 등)
            if (first == null
                    || !joinedWithinWindow(user, first)
                    || first.founder()
                    || !members.containsKey(first.guildId())) {
                continue;
            }
            attributed.merge(first.guildId(), 1, Integer::sum);
        }

        // ── 길드별 표 ──────────────────────────────────────────────────
        LocalDate oldCutoff = period.refDate().minusDays(OLD_MEMBER_DAYS);
        Predicate<String> old = userId -> !users.get(userId).signupDateKst().isAfter(oldCutoff);
        Predicate<String> oldAndBack = old.and(attended30d::contains);

        List<Guild> guildRows = new ArrayList<>();
        long totalWeekPoints = 0;
        int totalAttributed = 0;
        for (GuildWeeklyGuild guild : guilds) {
            Set<String> guildMembers = members.get(guild.guildId());
            int memberCount = guildMembers.size();
            int active = count(guildMembers, activeInWeek);
            int back7d = count(guildMembers, attended7d::contains);
            int back30d = count(guildMembers, attended30d::contains);
            int oldCount = count(guildMembers, old);
            int oldBack = count(guildMembers, oldAndBack);
            Map<String, int[]> missions =
                    guildMissions.getOrDefault(Long.toString(guild.guildId()), Map.of());
            long points = weekPoints.getOrDefault(guild.guildId(), 0L);
            int attributedSignups = attributed.getOrDefault(guild.guildId(), 0);
            totalWeekPoints += points;
            totalAttributed += attributedSignups;
            guildRows.add(
                    new Guild(
                            guild.guildId(),
                            guild.name(),
                            guild.banned(),
                            guild.currentLevel(),
                            memberCount,
                            newMembers.get(guild.guildId()).size(),
                            active,
                            GuildWeeklyRates.rate(active, memberCount),
                            back7d,
                            GuildWeeklyRates.rate(back7d, memberCount),
                            back30d,
                            GuildWeeklyRates.rate(back30d, memberCount),
                            oldCount,
                            oldBack,
                            GuildWeeklyRates.rate(oldBack, oldCount),
                            points,
                            guild.totalPoint(),
                            sum(missions, WEEK),
                            people(missions, WEEK).size(),
                            sum(missions, WEEK + 1),
                            sum(missions, D30),
                            people(missions, D30).size(),
                            sum(missions, D30 + 1),
                            attributedSignups));
        }

        // ── 전체 한 줄 (사람은 중복 없이 센다 — 두 길드에 든 사람은 한 명) ────────
        Set<String> allMembers = union(members.values());
        int memberCount = allMembers.size();
        int active = count(allMembers, activeInWeek);
        int back7d = count(allMembers, attended7d::contains);
        int back30d = count(allMembers, attended30d::contains);
        int oldCount = count(allMembers, old);
        int oldBack = count(allMembers, oldAndBack);
        MissionTotal weekMissions = missionTotal(guilds, guildMissions, WEEK);
        MissionTotal d30Missions = missionTotal(guilds, guildMissions, D30);

        Total total =
                new Total(
                        guilds.size(),
                        (int) members.values().stream().filter(m -> !m.isEmpty()).count(),
                        eligibleUsers,
                        memberCount,
                        members.values().stream().mapToInt(Set::size).sum(),
                        GuildWeeklyRates.rate(memberCount, eligibleUsers),
                        active,
                        GuildWeeklyRates.rate(active, memberCount),
                        union(newMembers.values()).size(),
                        back7d,
                        GuildWeeklyRates.rate(back7d, memberCount),
                        back30d,
                        GuildWeeklyRates.rate(back30d, memberCount),
                        oldCount,
                        oldBack,
                        GuildWeeklyRates.rate(oldBack, oldCount),
                        totalWeekPoints,
                        weekMissions.completions(),
                        weekMissions.users(),
                        weekMissions.guilds(),
                        d30Missions.completions(),
                        d30Missions.users(),
                        d30Missions.guilds(),
                        weekSignups,
                        totalAttributed);

        return new GuildWeeklyStatsResponse(
                period.weekStart(),
                period.refDate(),
                period.weekComplete(),
                period.attributionFinal(),
                period.attributionFinalDate(),
                new ExcludedAccounts(
                        droppedUsers.getOrDefault(DropReason.EXCLUDED, 0),
                        droppedUsers.getOrDefault(DropReason.TEST, 0),
                        droppedUsers.getOrDefault(DropReason.WITHDRAWN, 0)),
                total,
                guildRows);
    }

    /** 뺄 까닭 — 여러 개에 걸리면 앞의 것 하나. 뺄 계정이 아니면 null */
    private static DropReason dropReason(
            Map<String, GuildWeeklyUser> users, Set<String> excludedIds, String userId) {
        GuildWeeklyUser user = users.get(userId);
        if (user == null) {
            return DropReason.UNKNOWN; // user_db 에 없다(완전 삭제) 또는 기준일 뒤에 가입했다
        }
        if (excludedIds.contains(userId)) {
            return DropReason.EXCLUDED;
        }
        if (user.test()) {
            return DropReason.TEST;
        }
        if (user.withdrawn()) {
            return DropReason.WITHDRAWN;
        }
        return null;
    }

    /** 가입 시각부터 첫 길드에 든 시각까지가 7일 미만인가 — 정확히 7일이면 세지 않는다 */
    private static boolean joinedWithinWindow(GuildWeeklyUser user, FirstGuild first) {
        Duration waited = Duration.between(user.signupAtUtc(), first.joinedAt());
        return waited.compareTo(ATTRIBUTION_WINDOW) < 0;
    }

    /** 그 길드의 길드 미션 완료 수(또는 자동 종료 수) 합 */
    private static int sum(Map<String, int[]> perUser, int slot) {
        return perUser.values().stream().mapToInt(counts -> counts[slot]).sum();
    }

    /** 그 길드의 길드 미션을 1번 이상 완료한 사람 */
    private static Set<String> people(Map<String, int[]> perUser, int slot) {
        Set<String> people = new HashSet<>();
        perUser.forEach(
                (userId, counts) -> {
                    if (counts[slot] > 0) {
                        people.add(userId);
                    }
                });
        return people;
    }

    /** 표에 있는 길드의 길드 미션 완료 합 — 완료 수·완료한 사람(중복 없이)·완료가 있는 길드 수. 표에 없는 길드(해체 등)의 완료는 넣지 않는다 */
    private static MissionTotal missionTotal(
            List<GuildWeeklyGuild> guilds,
            Map<String, Map<String, int[]>> guildMissions,
            int slot) {
        int completions = 0;
        int guildCount = 0;
        Set<String> users = new HashSet<>();
        for (GuildWeeklyGuild guild : guilds) {
            Map<String, int[]> perUser =
                    guildMissions.getOrDefault(Long.toString(guild.guildId()), Map.of());
            int done = sum(perUser, slot);
            if (done > 0) {
                guildCount++;
                completions += done;
                users.addAll(people(perUser, slot));
            }
        }
        return new MissionTotal(completions, users.size(), guildCount);
    }

    private static int count(Collection<String> userIds, Predicate<String> condition) {
        return (int) userIds.stream().filter(condition).count();
    }

    private static Set<String> union(Collection<Set<String>> sets) {
        Set<String> all = new HashSet<>();
        sets.forEach(all::addAll);
        return all;
    }

    private enum DropReason {
        UNKNOWN,
        EXCLUDED,
        TEST,
        WITHDRAWN
    }

    private record FirstGuild(LocalDateTime joinedAt, long guildId, boolean founder) {}

    private record MissionTotal(int completions, int users, int guilds) {}
}
