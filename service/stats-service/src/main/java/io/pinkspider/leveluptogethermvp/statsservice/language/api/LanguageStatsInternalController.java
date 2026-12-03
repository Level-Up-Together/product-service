package io.pinkspider.leveluptogethermvp.statsservice.language.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.statsservice.language.application.LanguageStatsService;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-900: 언어별 사용자 수 내부 API (admin-service Feign — 어드민 KPI 화면, {@code X-Internal-Api-Key}).
 *
 * <p>{@code GET /api/internal/kpi/languages?from&to} — KST {@code yyyy-MM-dd}(양끝 포함, 최대 400일,
 * from>to 는 바꿔서). 형식·범위 오류 400 {@code 100101}, 필수 누락 {@code 100102}.
 */
@RestController
@RequestMapping("/api/internal/kpi/languages")
@RequiredArgsConstructor
public class LanguageStatsInternalController {

    private final LanguageStatsService languageStatsService;

    @GetMapping
    public ResponseEntity<ApiResult<LanguageStatsResponse>> languages(
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(
                ApiResult.<LanguageStatsResponse>builder()
                        .value(languageStatsService.languages(from, to))
                        .build());
    }
}
