package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api.exception;

import com.fasterxml.jackson.databind.JsonMappingException;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * 아바타 아이템 API 의 거절을 4xx 로 응답한다. 플랫폼 {@code RestExceptionHandler}(HIGHEST_PRECEDENCE+1)는 {@code
 * CustomException} 을 500 으로, 파라미터 형식 오류({@link MethodArgumentTypeMismatchException})와 파일 파트 누락도 500
 * 으로 낸다. 그래서 아바타 패키지 컨트롤러로 범위를 한정한 {@code HIGHEST_PRECEDENCE} 어드바이스를 둔다(선물 {@code
 * ShopGiftExceptionHandler}·탑 {@code TowerExceptionHandler} 와 같은 구조).
 *
 * <p>본문은 다른 오류와 같은 {@code ApiResult} — {@code code} + 요청 언어의 {@code message} + 세부 값 {@code value}.
 * 요청 검증(Bean Validation)·본문 형식·파라미터 형식 오류는 모두 400 {@code 121102} 이고 {@code value.field} 에 틀린 필드 이름을
 * 싣는다(알 수 있을 때).
 */
@RestControllerAdvice(basePackages = "io.pinkspider.leveluptogethermvp.gamificationservice.avatar")
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class AvatarExceptionHandler {

    /** 틀린 필드를 알 수 없을 때 문구에 넣는 값 */
    static final String UNKNOWN_FIELD = "body";

    @Nullable private final MessageSource messageSource;

    public AvatarExceptionHandler(@Nullable MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(AvatarException.class)
    public ResponseEntity<Object> handle(AvatarException e) {
        if (e.getStatus().is5xxServerError()) {
            log.error("[avatar] 요청 실패: status={} code={}", e.getStatus().value(), e.getCode(), e);
        } else {
            // 정상적인 거절(입력 오류·조건 미충족)이라 error 가 아닌 info
            log.info("[avatar] 요청 거절: status={} code={}", e.getStatus().value(), e.getCode());
        }
        return respond(e.getError(), e.getMessageArgs(), e.getDetail());
    }

    /** 요청 검증(Bean Validation) — 처음 걸린 필드 하나를 알려 준다 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Object> handleInvalidBody(MethodArgumentNotValidException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        return invalidRequest(fieldError == null ? null : snakeCase(fieldError.getField()));
    }

    /** 본문이 JSON 이 아니거나 값의 형식이 틀림(모르는 enum 값·숫자 자리에 글자) */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Object> handleUnreadableBody(HttpMessageNotReadableException e) {
        return invalidRequest(
                e.getCause() instanceof JsonMappingException mapping ? pathOf(mapping) : null);
    }

    /** 쿼리·경로 값의 형식이 틀림(모르는 부위·판매 상태, 숫자가 아닌 ID·페이지) */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Object> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return invalidRequest(e.getName());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Object> handleMissingParameter(
            MissingServletRequestParameterException e) {
        return invalidRequest(e.getParameterName());
    }

    /** 그림 올리기 요청에 file 파트가 없거나 multipart 요청이 아님 */
    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public ResponseEntity<Object> handleMissingFile(Exception e) {
        log.info("[avatar] 그림 파일 없음: {}", e.getMessage());
        return respond(AvatarError.IMAGE_FILE_REQUIRED, null, null);
    }

    private ResponseEntity<Object> invalidRequest(@Nullable String field) {
        log.info("[avatar] 요청 형식 오류: field={}", field);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("field", field);
        return respond(
                AvatarError.INVALID_REQUEST,
                new Object[] {field == null ? UNKNOWN_FIELD : field},
                detail);
    }

    private ResponseEntity<Object> respond(
            AvatarError error, @Nullable Object[] messageArgs, @Nullable Object detail) {
        return ResponseEntity.status(error.status())
                .body(
                        ApiResult.builder()
                                .code(error.code())
                                .message(resolveMessage(error.messageKey(), messageArgs))
                                .value(detail)
                                .build());
    }

    private String resolveMessage(String key, @Nullable Object[] args) {
        if (messageSource == null) {
            return key;
        }
        return messageSource.getMessage(key, args, key, LocaleContextHolder.getLocale());
    }

    /** JSON 경로를 {@code layers[0].gender} 모양으로 — 이름은 요청에 적힌 그대로(snake_case)다 */
    private static String pathOf(JsonMappingException e) {
        StringBuilder path = new StringBuilder();
        for (JsonMappingException.Reference reference : e.getPath()) {
            if (reference.getFieldName() == null) {
                path.append('[').append(reference.getIndex()).append(']');
                continue;
            }
            if (path.length() > 0) {
                path.append('.');
            }
            path.append(reference.getFieldName());
        }
        return path.length() == 0 ? null : path.toString();
    }

    /** 자바 필드 경로({@code layers[0].imageUrl})를 요청의 이름({@code layers[0].image_url})으로 */
    static String snakeCase(String javaPath) {
        return javaPath.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
    }
}
