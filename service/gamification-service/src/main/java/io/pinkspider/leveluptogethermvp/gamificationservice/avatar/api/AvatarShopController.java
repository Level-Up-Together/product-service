package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPurchaseService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarShopService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 아바타 상점 — 목록(비로그인 허용: SecurityConfig 의 GET permitAll 과 짝)과 부위·묶음 구매(로그인 필요). 거절은 {@code
 * AvatarExceptionHandler} 가 4xx {@code 12115x} 로 응답한다.
 */
@RestController
@RequestMapping("/api/v1/avatar")
@RequiredArgsConstructor
public class AvatarShopController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final AvatarShopService shopService;
    private final AvatarPurchaseService purchaseService;

    /** 상점 목록 — 판매 중인 부위 전부 + 내가 가진 부위, 성별별 기본 구성. 비로그인은 구경만 한다 */
    @GetMapping("/catalog")
    public ApiResult<AvatarCatalogResponse> getCatalog(
            @CurrentUser(required = false) String userId,
            @RequestParam(value = "slot", required = false) AvatarSlot slot,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        return ApiResult.<AvatarCatalogResponse>builder()
                .value(shopService.getCatalog(userId, slot, acceptLanguage))
                .build();
    }

    /** 부위 구매 — 블루 다이아 먼저, 모자란 만큼 핑크. 같은 Idempotency-Key 재요청은 차감 없이 저장된 결과로 응답 */
    @PostMapping("/parts/{partId}/purchase")
    public ApiResult<AvatarPurchaseResponse> purchasePart(
            @CurrentUser String userId,
            @PathVariable Long partId,
            @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false)
                    String idempotencyKey) {
        return ApiResult.<AvatarPurchaseResponse>builder()
                .value(purchaseService.purchasePart(userId, partId, idempotencyKey))
                .build();
    }

    /**
     * 묶음(한 벌) 구매 — 낼 값은 묶음 가격에서 이미 가진 부위의 낱개 가격을 뺀 값. 아직 안 가진 부위만 받는다. 같은 Idempotency-Key 재요청은 차감
     * 없이 저장된 결과로 응답
     */
    @PostMapping("/bundles/{bundleId}/purchase")
    public ApiResult<AvatarBundlePurchaseResponse> purchaseBundle(
            @CurrentUser String userId,
            @PathVariable Long bundleId,
            @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false)
                    String idempotencyKey) {
        return ApiResult.<AvatarBundlePurchaseResponse>builder()
                .value(purchaseService.purchaseBundle(userId, bundleId, idempotencyKey))
                .build();
    }
}
