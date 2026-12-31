package io.pinkspider.leveluptogethermvp.guildservice.api.exception;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildException;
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
 * LUT-962: 길드 요청 거절({@link GuildException})을 예외가 가진 상태 코드(400·404)로 응답한다. 플랫폼 {@code
 * RestExceptionHandler} 는 모든 {@code CustomException} 을 500 으로 바꾸므로 guildservice 패키지 한정 {@code
 * HIGHEST_PRECEDENCE} 어드바이스를 둔다(탑 {@code TowerExceptionHandler} 와 같은 구조).
 *
 * <p>{@link GuildException} 만 받는다 — 길드 서비스의 예전 오류({@code CustomException("404", ...)} = 500, {@code
 * IllegalStateException} = 400)는 지금처럼 플랫폼이 처리한다.
 */
@RestControllerAdvice(basePackages = "io.pinkspider.leveluptogethermvp.guildservice")
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class GuildExceptionHandler {

    @Nullable private final MessageSource messageSource;

    public GuildExceptionHandler(@Nullable MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(GuildException.class)
    public ResponseEntity<Object> handle(GuildException e) {
        // 정상적인 거절(입력 오류·조건 미충족)이라 error 가 아닌 info
        log.info("[guild] 요청 거절: status={} code={}", e.getStatus().value(), e.getCode());
        return ResponseEntity.status(e.getStatus())
                .body(
                        ApiResult.builder()
                                .code(e.getCode())
                                .message(resolveMessage(e.getMessage(), e.getMessageArgs()))
                                .value(e.getDetail())
                                .build());
    }

    private String resolveMessage(String key, Object[] args) {
        if (messageSource == null) {
            return key;
        }
        return messageSource.getMessage(key, args, key, LocaleContextHolder.getLocale());
    }
}
