package io.pinkspider.leveluptogethermvp.userservice.mypage.presentation.exception;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.userservice.mypage.application.exception.CountrySettingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * LUT-904: 국가·국기 표시 설정 거절을 400 으로 응답한다. 플랫폼 {@code RestExceptionHandler} 는 모든 {@code
 * CustomException} 을 500 으로 바꾸므로 마이페이지 패키지 한정 {@code HIGHEST_PRECEDENCE} 어드바이스를 둔다(선물 {@code
 * ShopGiftExceptionHandler} 와 같은 구조). 본문은 다른 오류와 같은 {@code ApiResult}(code + 현지화 message).
 */
@RestControllerAdvice(basePackages = "io.pinkspider.leveluptogethermvp.userservice.mypage")
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class CountrySettingExceptionHandler {

    @Nullable private final MessageSource messageSource;

    public CountrySettingExceptionHandler(@Nullable MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(CountrySettingException.class)
    public ResponseEntity<Object> handle(CountrySettingException e) {
        // 정상적인 입력 거절이라 error 가 아닌 info
        log.info("[mypage-country] 요청 거절: code={}", e.getCode());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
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
