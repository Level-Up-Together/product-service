package io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source;

import java.time.LocalDateTime;

/**
 * LUT-1000: 길드 주간 성과의 길드 가입 1행 (guild_db {@code guild_member}) — 모든 길드·모든 상태("첫 길드"를 찾으려면 떠난 행도
 * 필요하다).
 *
 * @param memberAtRef 기준일 끝(KST)에 길드원이었는가
 * @param joinedInWeek 가입 시각이 기준 주(KST 월~일) 안인가
 * @param firstJoinedAtUtc 그 길드에 처음 든 시각 = 행이 만들어진 시각(UTC). 다시 가입해도 바뀌지 않는다. 값이 없으면 null
 * @param founder 길드를 만든 사람의 행인가(행이 길드 생성 뒤 1분 안에 만들어졌다)
 */
public record GuildWeeklyMembership(
        long guildId,
        String userId,
        boolean memberAtRef,
        boolean joinedInWeek,
        LocalDateTime firstJoinedAtUtc,
        boolean founder) {}
