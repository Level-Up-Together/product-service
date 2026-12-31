package io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.dto.source;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * LUT-1000: 길드 주간 성과의 유저 1행 (user_db) — 기준일 끝(KST)까지 가입한 유저와 제외 판정 값.
 *
 * @param signupAtUtc 가입 시각(UTC) — "가입 뒤 7일 안에 든 첫 길드" 계산에 쓴다
 * @param signupDateKst 가입일(KST) — "가입한 지 31일이 넘은 사람" 판정에 쓴다
 * @param signedUpInWeek 기준 주(KST 월~일) 안에 가입했는가
 * @param test 테스트 계정({@code provider = 'test'})
 * @param withdrawn 탈퇴한 사람(조회 시점 기준)
 */
public record GuildWeeklyUser(
        String userId,
        LocalDateTime signupAtUtc,
        LocalDate signupDateKst,
        boolean signedUpInWeek,
        boolean test,
        boolean withdrawn) {}
