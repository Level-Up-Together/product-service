package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseHistoryService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseHistoryPageResponse;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 아바타 구매 이력 어드민 내부 API — 최신 먼저. 거르기(유저·부위·묶음·기간)는 모두 선택이다. 날짜는 한국 시간 {@code YYYY-MM-DD}, 양끝 포함.
 * 형식·기간 오류는 {@code AvatarExceptionHandler} 가 400 으로 응답한다.
 */
@RestController
@RequestMapping("/api/internal/avatar/purchases")
@RequiredArgsConstructor
public class AvatarPurchaseAdminInternalController {

    private final AvatarPurchaseHistoryService avatarPurchaseHistoryService;

    @GetMapping
    public ApiResult<AvatarPurchaseHistoryPageResponse> search(
            @RequestParam(name = "user_id", required = false) String userId,
            @RequestParam(name = "part_id", required = false) Long partId,
            @RequestParam(name = "bundle_id", required = false) Long bundleId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResult.<AvatarPurchaseHistoryPageResponse>builder()
                .value(
                        avatarPurchaseHistoryService.search(
                                userId, partId, bundleId, from, to, page, size))
                .build();
    }
}
