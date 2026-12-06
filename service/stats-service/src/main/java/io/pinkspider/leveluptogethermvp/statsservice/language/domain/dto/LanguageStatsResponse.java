package io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.LocalDate;
import java.util.List;

/**
 * LUT-900: 기간 언어별 사용자 수 — 어드민 KPI 화면이 그대로 읽는다(4개 밖 언어 수요 측정).
 *
 * <p>언어 = 유효한 {@code X-Content-Language} 의 정규화 값, 없으면 화면 언어(ko·en·ja·ar, 중국어 간체는 {@code zh-CN} —
 * LUT-918). 한 유저가 기간 안에 두 언어로 기록되면 양쪽 언어에 모두 세므로 {@code languages[].share} 합이 1 을 넘을 수 있다. 제외
 * 유저({@code app.stats.activity.excluded-user-ids})는 빠진다.
 *
 * @param from 시작일 (KST, 바꿔 받은 뒤)
 * @param to 종료일 (KST, 양끝 포함)
 * @param dataSince 언어 기록 첫 날짜(전체 기준) — 그 전 날짜는 0 으로 나온다. 기록이 없으면 null
 * @param totalUsers 기간 안 서로 다른 유저 수
 * @param languages 언어별 — users 내림차순(같으면 언어 코드 순)
 * @param daily 날짜 × 언어 — 기간의 모든 날짜 × {@code languages} 의 모든 언어(0 포함), 날짜 오름차순·언어는 {@code languages}
 *     순서
 */
@JsonNaming(SnakeCaseStrategy.class)
public record LanguageStatsResponse(
        LocalDate from,
        LocalDate to,
        LocalDate dataSince,
        long totalUsers,
        List<LanguageUsers> languages,
        List<DailyLanguageUsers> daily) {

    /**
     * @param users 기간 안 그 언어로 기록된 서로 다른 유저 수
     * @param share users ÷ total_users (0~1, 소수 넷째 자리 반올림)
     * @param avgDau 기간 일평균 그 언어 유저 수 (일별 유저 수 합 ÷ 기간 일수, 소수 둘째 자리 반올림)
     * @param uiLanguage 화면 언어 5개(ko·en·ja·ar·zh-CN) 중 하나인가
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record LanguageUsers(
            String language, long users, double share, double avgDau, boolean uiLanguage) {}

    /** 날짜 × 언어 유저 수 */
    @JsonNaming(SnakeCaseStrategy.class)
    public record DailyLanguageUsers(LocalDate date, String language, long users) {}
}
