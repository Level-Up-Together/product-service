package io.pinkspider.leveluptogethermvp.feedservice.api.exception;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.leveluptogethermvp.feedservice.domain.exception.FeedAccessDeniedException;
import io.pinkspider.leveluptogethermvp.feedservice.domain.exception.FeedNotFoundException;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * LUT-954: 없는 피드는 404, 볼 수 없는 피드는 403 으로 응답한다. 본문은 다른 에러와 같은 {@code ApiResult}(code + 현지화 message).
 * 플랫폼 RestExceptionHandler(HIGHEST_PRECEDENCE+1)는 {@code CustomException} 을 500 + error 로그로 내므로
 * HIGHEST_PRECEDENCE 로 먼저 잡는다 — 시즌 {@code BffSeasonExceptionHandler} 와 같은 구조.
 *
 * <p>둘 다 정상적으로 생기는 상황(지운 글의 공유 링크, 비로그인이 친구 공개 글을 엶)이라 error 로그를 남기지 않는다.
 */
@RestControllerAdvice(annotations = RestController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class FeedExceptionHandler {

    @Autowired(required = false)
    private MessageSource messageSource;

    @ExceptionHandler(FeedNotFoundException.class)
    public ResponseEntity<Object> handleNotFound(FeedNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, e);
    }

    @ExceptionHandler(FeedAccessDeniedException.class)
    public ResponseEntity<Object> handleAccessDenied(FeedAccessDeniedException e) {
        return respond(HttpStatus.FORBIDDEN, e);
    }

    private ResponseEntity<Object> respond(HttpStatus status, CustomException e) {
        log.debug("[feed] {} code={}", status.value(), e.getCode());
        return ResponseEntity.status(status)
                .body(
                        ApiResult.builder()
                                .code(e.getCode())
                                .message(resolveMessage(e.getMessage()))
                                .build());
    }

    private String resolveMessage(String messageOrKey) {
        if (messageSource == null) {
            return messageOrKey;
        }
        Locale locale = LocaleContextHolder.getLocale();
        return messageSource.getMessage(messageOrKey, null, messageOrKey, locale);
    }
}
