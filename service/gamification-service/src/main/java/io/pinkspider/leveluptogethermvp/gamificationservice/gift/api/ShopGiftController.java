package io.pinkspider.leveluptogethermvp.gamificationservice.gift.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftOpenResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftReceivedResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-887: 상점 아이템 선물하기 — 전부 로그인 필요. 거절은 {@code ShopGiftExceptionHandler} 가 400·403·404·409 와 코드
 * {@code 1210xx} 로 응답한다.
 */
@RestController
@RequestMapping("/api/v1/shop/gifts")
@RequiredArgsConstructor
public class ShopGiftController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final ShopGiftService shopGiftService;

    /** 친구에게 아이템 선물 — 핑크 다이아만 차감. 같은 Idempotency-Key 재요청은 저장된 선물로 응답 */
    @PostMapping
    public ResponseEntity<ApiResult<ShopGiftSendResponse>> send(
            @CurrentUser String userId,
            @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody ShopGiftSendRequest request) {
        ShopGiftSendResponse response = shopGiftService.send(userId, request, idempotencyKey);
        return ResponseEntity.ok(ApiResult.<ShopGiftSendResponse>builder().value(response).build());
    }

    /** 내가 받았고 아직 열지 않은 선물 — 최신 먼저 최대 20개 */
    @GetMapping("/received/unopened")
    public ResponseEntity<ApiResult<List<ShopGiftReceivedResponse>>> getUnopened(
            @CurrentUser String userId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        return ResponseEntity.ok(
                ApiResult.<List<ShopGiftReceivedResponse>>builder()
                        .value(shopGiftService.getUnopened(userId, acceptLanguage))
                        .build());
    }

    /** 선물 상자 열기 — 받는 사람만, 여러 번 불러도 같은 결과 */
    @PostMapping("/{giftId}/open")
    public ResponseEntity<ApiResult<ShopGiftOpenResponse>> open(
            @CurrentUser String userId, @PathVariable Long giftId) {
        return ResponseEntity.ok(
                ApiResult.<ShopGiftOpenResponse>builder()
                        .value(shopGiftService.open(userId, giftId))
                        .build());
    }
}
