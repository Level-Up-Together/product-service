package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception;

import io.pinkspider.global.exception.CustomException;
import org.springframework.http.HttpStatus;

/**
 * LUT-887: 선물하기 거절 — 상태 코드를 들고 있어 {@code ShopGiftExceptionHandler} 가 플랫폼 500 대신 그
 * 코드(400·403·404·409)로 응답한다(탑 {@code TowerException} 과 같은 구조).
 */
public class ShopGiftException extends CustomException {

    private final ShopGiftError error;

    public ShopGiftException(ShopGiftError error) {
        super(error.code(), error.messageKey());
        this.error = error;
    }

    public ShopGiftError getError() {
        return error;
    }

    public HttpStatus getStatus() {
        return error.status();
    }
}
