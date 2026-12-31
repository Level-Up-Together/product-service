package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarStatsService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 아바타 통계 어드민 내부 API — 판매 수·보유 유저 수·지금 착용한 유저 수. 요청 때 집계한다(스냅샷 없음). 날짜는 한국 시간 {@code YYYY-MM-DD}, 양끝
 * 포함. 형식·기간 오류는 {@code AvatarExceptionHandler} 가 400 으로 응답한다({@code 121102}·{@code 12118x}).
 */
@RestController
@RequestMapping("/api/internal/avatar/stats")
@RequiredArgsConstructor
public class AvatarStatsAdminInternalController {

    private final AvatarStatsService avatarStatsService;

    /** 요약 — 기간 합계와 날짜별 줄. 기간은 꼭 있어야 하고 최대 400일 */
    @GetMapping("/summary")
    public ApiResult<AvatarStatsSummaryResponse> summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to) {
        return ApiResult.<AvatarStatsSummaryResponse>builder()
                .value(avatarStatsService.summary(from, to))
                .build();
    }

    /** 아이템별 — 기간을 비우면 전체 기간. 부위로 거를 수 있다 */
    @GetMapping("/parts")
    public ApiResult<AvatarPartStatsResponse> parts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to,
            @RequestParam(required = false) AvatarSlot slot) {
        return ApiResult.<AvatarPartStatsResponse>builder()
                .value(avatarStatsService.parts(from, to, slot))
                .build();
    }
}
