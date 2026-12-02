package io.pinkspider.leveluptogethermvp.bffservice.api.exception;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.leveluptogethermvp.bffservice.api.BffTranslationController;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * LUT-894: 채팅 묶음 번역 API 의 거절을 4xx 로 응답한다 — 플랫폼 {@code RestExceptionHandler} 의 {@code Exception}
 * 핸들러가 500 으로 바꾸기 전에 잡도록 HIGHEST_PRECEDENCE, 범위는 {@link BffTranslationController} 로 한정한다(다른 API 응답은
 * 그대로).
 *
 * <ul>
 *   <li>{@link MessageTranslationException} — 로그인 필요 401 {@code 000202}·권한 없음 403 {@code 000203}
 *   <li>요청 형식 오류(필수 값 누락·ids 50개 초과·모르는 종류) — 400 {@code 000201}
 * </ul>
 */
@RestControllerAdvice(assignableTypes = BffTranslationController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class BffTranslationExceptionHandler {

    @Autowired(required = false)
    private MessageSource messageSource;

    @ExceptionHandler(MessageTranslationException.class)
    public ResponseEntity<Object> handle(MessageTranslationException e) {
        log.info("[translation] 거절 code={} status={}", e.getCode(), e.getStatus().value());
        return respond(e.getStatus(), e.getCode(), e.getMessageKey());
    }

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class
    })
    public ResponseEntity<Object> handleInvalid(Exception e) {
        log.info("[translation] 요청 형식 오류: {}", e.getClass().getSimpleName());
        return respond(
                HttpStatus.BAD_REQUEST,
                MessageTranslationException.CODE_INVALID_REQUEST,
                MessageTranslationException.KEY_INVALID_REQUEST);
    }

    private ResponseEntity<Object> respond(HttpStatus status, String code, String messageKey) {
        return ResponseEntity.status(status)
                .body(ApiResult.builder().code(code).message(resolveMessage(messageKey)).build());
    }

    private String resolveMessage(String messageKey) {
        if (messageSource == null) {
            return messageKey;
        }
        Locale locale = LocaleContextHolder.getLocale();
        return messageSource.getMessage(messageKey, null, messageKey, locale);
    }
}
