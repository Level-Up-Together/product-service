package io.pinkspider.leveluptogethermvp.statsservice.guildstats.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.application.GuildWeeklyStatsService;
import io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.dto.GuildWeeklyStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.KpiDates;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-1000: 길드 주간 성과 내부 API (admin-service Feign — 어드민 길드 주간 성과 화면, {@code X-Internal-Api-Key}).
 *
 * <p>{@code GET /api/internal/guild-stats/weekly?week=YYYY-MM-DD} — {@code week} 는 KST 날짜이고 그 날짜가 든
 * 주(월~일)를 센다. 없으면 지난주. 아직 시작하지 않은 주·날짜 형식 오류는 400 {@code 100101}.
 */
@RestController
@RequestMapping("/api/internal/guild-stats")
@RequiredArgsConstructor
public class GuildStatsInternalController {

    private final GuildWeeklyStatsService weeklyService;

    @GetMapping("/weekly")
    public ResponseEntity<ApiResult<GuildWeeklyStatsResponse>> weekly(
            @RequestParam(value = "week", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate week) {
        return ResponseEntity.ok(
                ApiResult.<GuildWeeklyStatsResponse>builder()
                        .value(weeklyService.weekly(week, KpiDates.today()))
                        .build());
    }
}
