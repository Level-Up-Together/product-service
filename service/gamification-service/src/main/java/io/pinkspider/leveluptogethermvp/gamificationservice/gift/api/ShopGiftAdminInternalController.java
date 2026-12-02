package io.pinkspider.leveluptogethermvp.gamificationservice.gift.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftRestrictionAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftAdminResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionLiftRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionLogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRestrictionResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-887: Admin 내부 API — 선물 내역·선물 제한. 인증 불필요(SecurityConfig 에서 /api/internal/** permitAll —
 * InternalApiKeyFilter 가 방어). 운영자 ID 는 아이템 지급 내부 API 와 같이 {@code X-Admin-Id} 헤더로 받는다.
 */
@RestController
@RequestMapping("/api/internal/shop-gifts")
@RequiredArgsConstructor
public class ShopGiftAdminInternalController {

    private final ShopGiftAdminService shopGiftAdminService;
    private final ShopGiftRestrictionAdminService restrictionAdminService;

    /** 선물 내역 — 최신 먼저. {@code user_id} = 보낸 사람이거나 받는 사람, {@code from}·{@code to} = KST 날짜(양끝 포함) */
    @GetMapping
    public ApiResult<ShopGiftPageResponse<ShopGiftAdminResponse>> search(
            @RequestParam(name = "user_id", required = false) String userId,
            @RequestParam(name = "sender_id", required = false) String senderId,
            @RequestParam(name = "recipient_id", required = false) String recipientId,
            @RequestParam(required = false) String nickname,
            @RequestParam(required = false) ShopGiftStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResult.<ShopGiftPageResponse<ShopGiftAdminResponse>>builder()
                .value(
                        shopGiftAdminService.search(
                                userId,
                                senderId,
                                recipientId,
                                nickname,
                                status,
                                from,
                                to,
                                page,
                                size))
                .build();
    }

    /** 선물 제한 목록 — {@code active} 없으면 제한된 적 있는 유저 전부 */
    @GetMapping("/restrictions")
    public ApiResult<ShopGiftPageResponse<ShopGiftRestrictionResponse>> restrictions(
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResult.<ShopGiftPageResponse<ShopGiftRestrictionResponse>>builder()
                .value(restrictionAdminService.list(active, page, size))
                .build();
    }

    /** 수동 제한 — 사유 필수. 이미 제한 중이면 409(121018) */
    @PostMapping("/restrictions")
    public ApiResult<ShopGiftRestrictionResponse> restrict(
            @Valid @RequestBody ShopGiftRestrictRequest request,
            @RequestHeader("X-Admin-Id") Long adminId) {
        return ApiResult.<ShopGiftRestrictionResponse>builder()
                .value(
                        restrictionAdminService.restrict(
                                request.userId().trim(), request.reason().trim(), adminId))
                .build();
    }

    /** 제한 해제 — 사유 필수. 제한 중이 아니면 404(121017) */
    @PostMapping("/restrictions/{userId}/lift")
    public ApiResult<ShopGiftRestrictionResponse> lift(
            @PathVariable String userId,
            @Valid @RequestBody ShopGiftRestrictionLiftRequest request,
            @RequestHeader("X-Admin-Id") Long adminId) {
        return ApiResult.<ShopGiftRestrictionResponse>builder()
                .value(restrictionAdminService.lift(userId, request.reason().trim(), adminId))
                .build();
    }

    /** 한 유저의 제한·해제 이력 — 최신 먼저 */
    @GetMapping("/restrictions/{userId}/logs")
    public ApiResult<List<ShopGiftRestrictionLogResponse>> logs(@PathVariable String userId) {
        return ApiResult.<List<ShopGiftRestrictionLogResponse>>builder()
                .value(restrictionAdminService.logs(userId))
                .build();
    }
}
