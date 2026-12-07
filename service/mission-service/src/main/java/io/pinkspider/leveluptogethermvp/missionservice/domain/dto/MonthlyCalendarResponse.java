package io.pinkspider.leveluptogethermvp.missionservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.dto.TranslationInfo;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 월별 캘린더 응답 DTO 캘린더에 표시할 월별 미션 실행 내역과 총 획득 경험치를 포함 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class MonthlyCalendarResponse {

    /** 조회 연도 */
    private int year;

    /** 조회 월 */
    private int month;

    /** 월별 총 획득 경험치 (QA-217: 경험치 이력 기반 — 출석·업적 보상 등 미션 외 경험치 포함) */
    private int totalExp;

    /**
     * QA-217: 날짜별 총 획득 경험치 (key: "yyyy-MM-dd"). 경험치 이력 기반으로 출석·업적 보상 등 미션 외 경험치를 포함해 오늘의 MVP 표기와
     * 일치한다. 경험치 이력 조회 실패 시 비어 있을 수 있다 (프론트는 미션 합계로 fallback).
     */
    private Map<String, Integer> dailyExp;

    /** 날짜별 완료된 미션 목록 (key: "yyyy-MM-dd", value: 해당 날짜 완료 미션 목록) */
    private Map<String, List<DailyMission>> dailyMissions;

    /**
     * LUT-568: 날짜별 미션 외 보상 내역 (key: "yyyy-MM-dd"). 출석({@code ATTENDANCE})과 체크 미션 일일 마일스톤({@code
     * DAILY_MISSION_MILESTONE}, {@code milestone}=3/5)을 캘린더 상세에 출석 보상처럼 행으로 표시하기 위한 것. 경험치 이력 조회 실패
     * 시 비어 있다 — {@code daily_exp} 는 그대로 유지(구버전 프론트 폴백).
     */
    private Map<String, List<DailyReward>> dailyRewards;

    /** 완료된 미션이 있는 날짜 목록 (캘린더 하이라이트용) */
    private List<String> completedDates;

    /**
     * LUT-924: 연속 실천 방어권이 쓰인 날짜 목록("yyyy-MM-dd", 오름차순, 유저 로컬 날짜) — 캘린더가 실천한 날과 다른 색(회색)으로 표시한다.
     * 방어권은 미션을 놓친 날에만 쓰이므로 보통 {@code completed_dates} 와 겹치지 않는다. 없거나 조회에 실패하면 빈 목록.
     */
    private List<String> shieldedDates;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class DailyMission {
        private Long missionId;
        private String missionTitle;
        private String categoryName;
        private Integer expEarned;
        private Integer durationMinutes;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;

        /** LUT-434: 미션 유형 (PERSONAL/GUILD) — 캘린더 블록 길드 색상 판별용 */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String missionType;

        /**
         * LUT-850: 이 기록의 날짜 키("yyyy-MM-dd" — 일반 미션 execution_date, 고정 미션 instance_date). 시간 수정
         * API({@code PATCH /{missionId}/executions/{executionDate}/time})가 이 날짜로 기록을 찾는다. 목록은 완료 시각
         * 날짜로 묶이므로(LUT-240) 자정을 넘긴 기록은 묶인 날짜와 다르다 — 예전엔 웹이 묶인 날짜(블록 칸)를 보내 "수행 기록을 찾을 수 없습니다" 가 났다.
         */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String executionDate;

        /**
         * LUT-914: 미션 이름 번역 — <b>다른 사람이 만든 미션</b>(길드 마스터가 만든 길드 미션 등)에만 싣는다. 내가 만든 미션·완료 뒤 이름이 바뀐
         * 고정 미션에는 필드가 없다. 모양은 주간 캘린더({@link WeeklyCalendarResponse.CalendarMission})와 같다.
         */
        @Setter
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private TranslationInfo translation;
    }

    /** LUT-568: 날짜별 보상 행 */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class DailyReward {
        public static final String TYPE_ATTENDANCE = "ATTENDANCE";
        public static final String TYPE_DAILY_MISSION_MILESTONE = "DAILY_MISSION_MILESTONE";

        /** 보상 유형: ATTENDANCE / DAILY_MISSION_MILESTONE */
        private String type;

        /** 획득 경험치 */
        private Integer exp;

        /** 마일스톤 수 (DAILY_MISSION_MILESTONE 만, 3 또는 5) */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private Integer milestone;
    }
}
