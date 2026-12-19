package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.LocalDate;
import java.util.List;

/**
 * LUT-1000: 길드 주간 성과 — 어드민 길드 주간 성과 화면이 읽는다. 값의 정의는 운영 집계 스크립트(SQL 레포 {@code
 * queries/utils/psql/guild_weekly_report/}, LUT-961)와 같고 {@code docs/KPI_STATS.md} "길드 주간 성과" 절에
 * 있다.
 *
 * <p>기준 주 = KST 월요일 00:00 ~ 다음 월요일 00:00, 기준일 = 그 주 일요일. 뺄 계정(제외 목록·테스트 계정·탈퇴한 사람·user_db 에 없는 ID)은
 * 모든 값의 분자·분모에서 빠진다. 비율은 0~1, 소수 넷째 자리까지이고 분모가 0 이면 null.
 *
 * <p>이름에 숫자가 든 필드({@code attended_7d} 등)는 {@code @JsonProperty} 로 이름을 직접 준다 — snake_case 변환은 숫자 앞에
 * 밑줄을 넣지 않는다({@code attended7d} 로 나간다).
 *
 * @param weekStart 기준 주의 월요일(KST)
 * @param refDate 기준일 = 그 주 일요일
 * @param weekComplete 끝난 주인가(오늘(KST) > 기준일). false 면 값이 계속 바뀐다
 * @param attributionFinal 데려온 가입이 굳었는가(오늘(KST) > 기준일 + 7일)
 * @param attributionFinalDate 데려온 가입이 더 늘지 않는 첫 날 = 기준일 + 8일
 * @param guilds 활성 길드 — 길드 번호 순
 */
@JsonNaming(SnakeCaseStrategy.class)
public record GuildWeeklyStatsResponse(
        LocalDate weekStart,
        LocalDate refDate,
        boolean weekComplete,
        boolean attributionFinal,
        LocalDate attributionFinalDate,
        ExcludedAccounts excludedAccounts,
        Total total,
        List<Guild> guilds) {

    /**
     * 기준일까지 가입한 유저 중 뺀 계정 수. 한 계정이 여러 까닭에 걸리면 앞의 것 하나로만 센다(제외 목록 → 테스트 계정 → 탈퇴).
     *
     * @param excludedList 제외 목록({@code app.stats.activity.excluded-user-ids})
     * @param test 테스트 계정({@code provider = 'test'})
     * @param withdrawn 탈퇴한 사람(조회 시점 기준)
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record ExcludedAccounts(int excludedList, int test, int withdrawn) {}

    /**
     * 전체 한 줄 — 사람은 중복 없이 센다(두 길드에 든 사람은 한 명).
     *
     * @param activeGuilds 활성 길드 수(= {@code guilds} 길이)
     * @param guildsWithMembers 그중 길드원이 있는 길드 수
     * @param eligibleUsers 대상 유저 — 기준일까지 가입한 유저에서 뺄 계정을 뺀 수
     * @param guildMembers 길드원(사람 수)
     * @param memberships 길드 가입 건수(길드별 길드원 수의 합)
     * @param guildJoinRate 길드원 ÷ 대상 유저
     * @param weeklyActiveGuildMembers 길드에 들어 있고 그 주에 미션을 1번 이상 완료한 사람
     * @param weeklyActiveGuildMembersRate ÷ 길드원
     * @param newMembers 어느 길드든 그 주에 든 길드원
     * @param attended7d 기준일까지 7일 안에 출석한 길드원
     * @param attended30d 기준일까지 30일 안에 출석한 길드원
     * @param oldMembers 가입한 지 31일이 넘은 길드원
     * @param oldMembersBack30d 그중 기준일까지 30일 안에 출석한 사람
     * @param weekPoints 길드별 주간 포인트의 합
     * @param guildMissionCompletions 그 주 길드 미션 완료 수(표에 있는 길드만)
     * @param guildMissionUsers 완료한 사람 수
     * @param guildMissionGuilds 완료가 있는 길드 수
     * @param weekSignups 그 주에 가입한 사람(뺄 계정 제외)
     * @param attributedSignups 길드별 데려온 가입의 합
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Total(
            int activeGuilds,
            int guildsWithMembers,
            int eligibleUsers,
            int guildMembers,
            int memberships,
            Double guildJoinRate,
            int weeklyActiveGuildMembers,
            Double weeklyActiveGuildMembersRate,
            int newMembers,
            @JsonProperty("attended_7d") int attended7d,
            @JsonProperty("attended_7d_rate") Double attended7dRate,
            @JsonProperty("attended_30d") int attended30d,
            @JsonProperty("attended_30d_rate") Double attended30dRate,
            int oldMembers,
            @JsonProperty("old_members_back_30d") int oldMembersBack30d,
            @JsonProperty("old_members_back_30d_rate") Double oldMembersBack30dRate,
            long weekPoints,
            int guildMissionCompletions,
            int guildMissionUsers,
            int guildMissionGuilds,
            @JsonProperty("guild_mission_completions_30d") int guildMissionCompletions30d,
            @JsonProperty("guild_mission_users_30d") int guildMissionUsers30d,
            @JsonProperty("guild_mission_guilds_30d") int guildMissionGuilds30d,
            int weekSignups,
            int attributedSignups) {}

    /**
     * 길드 한 줄.
     *
     * @param guildName 저장된 이름 그대로(유저가 쓴 글 — CSV 로 내보낼 때는 화면이 다듬는다)
     * @param banned 신고로 정지된 길드
     * @param currentLevel 길드 레벨(조회 시점)
     * @param members 길드원 — 기준일 끝에 그 길드에 든 사람
     * @param newMembers 그중 그 주에 든 사람
     * @param activeMembers 그중 그 주에 미션(개인 미션 포함)을 1번 이상 완료한 사람
     * @param attended7d 그중 기준일까지 7일 안에 출석한 사람
     * @param attended30d 그중 기준일까지 30일 안에 출석한 사람
     * @param oldMembers 그중 가입한 지 31일이 넘은 사람
     * @param oldMembersBack30d 그중 기준일까지 30일 안에 출석한 사람
     * @param weekPoints 그 주에 쌓인 활동 포인트 합(뺄 계정 제외)
     * @param totalPoint 누적 활동 포인트 — 조회 시점 값(뺄 계정이 쌓은 몫도 들어 있다)
     * @param guildMissionCompletions 그 주에 이 길드의 길드 미션을 완료한 수(자동 종료 포함, 지금은 떠난 사람 포함)
     * @param guildMissionUsers 완료한 사람 수
     * @param guildMissionAutoCompletions 그중 4시간 자동 종료
     * @param attributedSignups 데려온 가입 — 그 주 가입자 중, 가입 뒤 7일 안에 든 첫 길드가 이 길드인 사람(길드를 만든 사람 제외)
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Guild(
            long guildId,
            String guildName,
            boolean banned,
            int currentLevel,
            int members,
            int newMembers,
            int activeMembers,
            Double activeMembersRate,
            @JsonProperty("attended_7d") int attended7d,
            @JsonProperty("attended_7d_rate") Double attended7dRate,
            @JsonProperty("attended_30d") int attended30d,
            @JsonProperty("attended_30d_rate") Double attended30dRate,
            int oldMembers,
            @JsonProperty("old_members_back_30d") int oldMembersBack30d,
            @JsonProperty("old_members_back_30d_rate") Double oldMembersBack30dRate,
            long weekPoints,
            long totalPoint,
            int guildMissionCompletions,
            int guildMissionUsers,
            int guildMissionAutoCompletions,
            @JsonProperty("guild_mission_completions_30d") int guildMissionCompletions30d,
            @JsonProperty("guild_mission_users_30d") int guildMissionUsers30d,
            @JsonProperty("guild_mission_auto_completions_30d") int guildMissionAutoCompletions30d,
            int attributedSignups) {}
}
