package io.pinkspider.leveluptogethermvp.gamificationservice.gift.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondRefundService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondRefundResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-887: Admin 내부 API — 다이아 결제 건 환불 처리(운영자 수동·스토어 알림 누락 대비·개발 서버 검증). 스토어 환불 알림과 같은 서비스를 부른다 — 결제
 * 건을 환불로 표시하고 그 결제의 핑크가 쓰인 선물을 회수한다. 다이아 잔액은 건드리지 않는다.
 *
 * <p>경로는 결제 이력({@code /api/internal/diamond-payments})에 속하지만 선물 패키지에 둔다 — 없는 결제 건을 404 로 돌려주는 선물 전용
 * 어드바이스({@code ShopGiftExceptionHandler}, 패키지 한정)를 같이 쓰려고.
 */
@RestController
@RequestMapping("/api/internal/diamond-payments")
@RequiredArgsConstructor
@Slf4j
public class DiamondRefundAdminInternalController {

    private final DiamondRefundService diamondRefundService;

    /** 이미 환불 처리된 건이면 {@code already_refunded=true} 로 아무것도 하지 않는다. 없는 결제 건은 404(121016) */
    @PostMapping("/{purchaseId}/refund")
    public ApiResult<DiamondRefundResponse> refund(
            @PathVariable Long purchaseId,
            @RequestHeader(value = "X-Admin-Id", required = false) Long adminId) {
        log.info("다이아 결제 수동 환불 요청: purchaseId={}, adminId={}", purchaseId, adminId);
        DiamondRefundResponse response =
                diamondRefundService
                        .refundByPurchaseId(purchaseId, "admin")
                        .orElseThrow(() -> new ShopGiftException(ShopGiftError.PURCHASE_NOT_FOUND));
        return ApiResult.<DiamondRefundResponse>builder().value(response).build();
    }
}
