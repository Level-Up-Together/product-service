package io.pinkspider.leveluptogethermvp.supportservice.api.exception;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.supportservice.api.CustomerInquiryController;
import io.pinkspider.leveluptogethermvp.supportservice.application.GuestInquiryException;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 비로그인 문의 접수의 거절을 4xx 로 응답한다 — 플랫폼 {@code RestExceptionHandler} 가 500 으로 바꾸기 전에 잡도록
 * HIGHEST_PRECEDENCE, 범위는 {@link CustomerInquiryController} 로 한정한다(이 컨트롤러의 다른 응답은 그대로).
 *
 * <ul>
 *   <li>이메일 없음·형식 오류 400 {@code 000301}
 *   <li>접수 횟수 초과 429 {@code 000302}
 *   <li>내용 길이 초과 400 {@code 000303}
 * </ul>
 */
@RestControllerAdvice(assignableTypes = CustomerInquiryController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class GuestInquiryExceptionHandler {

    @Autowired(required = false)
    private MessageSource messageSource;

    @ExceptionHandler(GuestInquiryException.class)
    public ResponseEntity<Object> handle(GuestInquiryException e) {
        log.info("[guest-inquiry] 거절 code={} status={}", e.getCode(), e.getStatus().value());
        return ResponseEntity.status(e.getStatus())
                .body(
                        ApiResult.builder()
                                .code(e.getCode())
                                .message(resolveMessage(e.getMessageKey()))
                                .build());
    }

    private String resolveMessage(String messageKey) {
        if (messageSource == null) {
            return messageKey;
        }
        Locale locale = LocaleContextHolder.getLocale();
        return messageSource.getMessage(messageKey, null, messageKey, locale);
    }
}
