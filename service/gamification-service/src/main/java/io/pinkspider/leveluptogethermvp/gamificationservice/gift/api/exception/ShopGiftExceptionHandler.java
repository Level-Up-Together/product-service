package io.pinkspider.leveluptogethermvp.gamificationservice.gift.api.exception;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * LUT-887: 선물하기 오류를 예외가 가진 상태 코드(400·403·404·409)로 응답한다. 플랫폼 {@code RestExceptionHandler} 는 모든
 * {@code CustomException} 을 500 으로 바꾸므로 선물 패키지 한정 {@code HIGHEST_PRECEDENCE} 어드바이스를 둔다(탑 {@code
 * TowerExceptionHandler} 와 같은 구조). 본문은 다른 오류와 같은 {@code ApiResult}(code + 현지화 message).
 */
@RestControllerAdvice(basePackages = "io.pinkspider.leveluptogethermvp.gamificationservice.gift")
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class ShopGiftExceptionHandler {

    @Nullable private final MessageSource messageSource;

    public ShopGiftExceptionHandler(@Nullable MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(ShopGiftException.class)
    public ResponseEntity<Object> handle(ShopGiftException e) {
        // 정상적인 거절(조건 미충족·입력 오류)이라 error 가 아닌 info
        log.info("[shop-gift] 요청 거절: status={} code={}", e.getStatus().value(), e.getCode());
        return ResponseEntity.status(e.getStatus())
                .body(
                        ApiResult.builder()
                                .code(e.getCode())
                                .message(resolveMessage(e.getMessage()))
                                .build());
    }

    private String resolveMessage(String key) {
        if (messageSource == null) {
            return key;
        }
        return messageSource.getMessage(key, null, key, LocaleContextHolder.getLocale());
    }
}
