package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.policy;

import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklySource;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyAttendance;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyCompletions;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyGuild;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyMembership;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyPoints;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source.GuildWeeklyUser;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * LUT-1000: 길드 주간 성과 견본({@code fixture/statsservice/guildweekly/}) 읽기. {@code raw/} 의 CSV 6개는 운영 집계
 * 스크립트의 SQL 6개를 psql 로 돌린 결과이고, 여기서 원천 리더가 하는 것과 같은 방식으로 행으로 바꾼다 — 불리언은 {@code t} 만 참, 빈 칸은 null.
 */
final class GuildWeeklyFixture {

    static final String DIR = "fixture/statsservice/guildweekly/";
    static final LocalDate WEEK_START = LocalDate.of(2026, 12, 7);

    private GuildWeeklyFixture() {}

    static GuildWeeklySource source() {
        return new GuildWeeklySource(
                rows(
                        "raw/users.csv",
                        r ->
                                new GuildWeeklyUser(
                                        r.get("user_id"),
                                        LocalDateTime.parse(r.get("signup_at_utc")),
                                        LocalDate.parse(r.get("signup_date_kst")),
                                        isTrue(r, "signed_up_in_week"),
                                        isTrue(r, "is_test"),
                                        isTrue(r, "is_withdrawn"))),
                rows(
                        "raw/guilds.csv",
                        r ->
                                new GuildWeeklyGuild(
                                        Long.parseLong(r.get("guild_id")),
                                        r.get("guild_name"),
                                        isTrue(r, "is_banned"),
                                        Integer.parseInt(r.get("current_level")),
                                        Long.parseLong(r.get("total_point")))),
                rows(
                        "raw/members.csv",
                        r ->
                                new GuildWeeklyMembership(
                                        Long.parseLong(r.get("guild_id")),
                                        r.get("user_id"),
                                        isTrue(r, "member_at_ref"),
                                        isTrue(r, "joined_in_week"),
                                        r.get("first_joined_at_utc").isEmpty()
                                                ? null
                                                : LocalDateTime.parse(r.get("first_joined_at_utc")),
                                        isTrue(r, "is_founder"))),
                rows(
                        "raw/points.csv",
                        r ->
                                new GuildWeeklyPoints(
                                        Long.parseLong(r.get("guild_id")),
                                        r.get("user_id"),
                                        Long.parseLong(r.get("week_points")))),
                rows(
                        "raw/completions.csv",
                        r ->
                                new GuildWeeklyCompletions(
                                        r.get("user_id"),
                                        r.get("guild_id").isEmpty() ? null : r.get("guild_id"),
                                        Integer.parseInt(r.get("week_completions")),
                                        Integer.parseInt(r.get("week_auto_completions")),
                                        Integer.parseInt(r.get("d30_completions")),
                                        Integer.parseInt(r.get("d30_auto_completions")))),
                rows(
                        "raw/attendance.csv",
                        r ->
                                new GuildWeeklyAttendance(
                                        r.get("user_id"),
                                        Integer.parseInt(r.get("days_7d")),
                                        Integer.parseInt(r.get("days_30d")))));
    }

    /** 제외 목록 — 한 줄에 ID 하나 */
    static Set<String> excludedIds() {
        return Set.copyOf(read("excluded.txt").lines().filter(line -> !line.isBlank()).toList());
    }

    /** 첫 줄을 칸 이름으로 읽은 CSV 행들 */
    static List<Map<String, String>> csv(String name) {
        List<List<String>> records = parse(read(name));
        List<String> header = records.get(0);
        List<Map<String, String>> rows = new ArrayList<>();
        for (List<String> record : records.subList(1, records.size())) {
            Map<String, String> row = new LinkedHashMap<>();
            for (int i = 0; i < header.size(); i++) {
                row.put(header.get(i), record.get(i));
            }
            rows.add(row);
        }
        return rows;
    }

    private static <T> List<T> rows(String name, Function<Map<String, String>, T> mapper) {
        return csv(name).stream().map(mapper).toList();
    }

    private static boolean isTrue(Map<String, String> row, String column) {
        return "t".equals(row.get(column));
    }

    private static String read(String name) {
        try (InputStream in =
                GuildWeeklyFixture.class.getClassLoader().getResourceAsStream(DIR + name)) {
            if (in == null) {
                throw new IllegalStateException("견본 파일이 없다 — " + DIR + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 큰따옴표로 감싼 칸(쉼표·큰따옴표가 든 길드 이름)을 읽는 최소한의 CSV 파서 */
    private static List<List<String>> parse(String text) {
        List<List<String>> records = new ArrayList<>();
        List<String> record = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (quoted) {
                if (ch != '"') {
                    cell.append(ch);
                } else if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    quoted = false;
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',') {
                record.add(cell.toString());
                cell.setLength(0);
            } else if (ch == '\n') {
                record.add(cell.toString());
                cell.setLength(0);
                records.add(record);
                record = new ArrayList<>();
            } else if (ch != '\r') {
                cell.append(ch);
            }
        }
        return records;
    }
}
