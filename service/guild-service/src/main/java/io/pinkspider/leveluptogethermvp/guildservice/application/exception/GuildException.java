package io.pinkspider.leveluptogethermvp.guildservice.application.exception;

import io.pinkspider.global.exception.CustomException;
import org.springframework.http.HttpStatus;

/**
 * 길드 요청 거절의 공통 부모 — 상태 코드를 들고 있어 {@code GuildExceptionHandler} 가 플랫폼 500 대신 그 코드로 응답한다(탑 {@code
 * TowerException} 과 같은 구조). 코드 앞자리 04 = guild-service, 가운데 두 자리 01 = 정원(LUT-962).
 *
 * <p>길드 서비스의 예전 오류({@code CustomException("404", ...)}·{@code IllegalStateException} 등)는 이 예외가 아니라
 * 지금처럼 플랫폼 처리를 탄다. 새로 4xx 로 내야 하는 거절만 이 예외를 상속한다.
 */
public abstract class GuildException extends CustomException {

    private final HttpStatus status;
    private final Object[] messageArgs;
    private final Object detail;

    /**
     * @param messageArgs 문구 인자({0}, {1} …). 숫자는 문자열로 넘긴다 — 숫자 그대로 넘기면 MessageFormat 이 언어에 따라 아랍
     *     숫자·자릿수 구분 기호로 바꾼다.
     * @param detail 응답 {@code value} 로 내려 줄 세부 값 (없으면 null)
     */
    protected GuildException(
            String code,
            String messageKey,
            HttpStatus status,
            Object[] messageArgs,
            Object detail) {
        super(code, messageKey);
        this.status = status;
        this.messageArgs = messageArgs;
        this.detail = detail;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public Object[] getMessageArgs() {
        return messageArgs;
    }

    public Object getDetail() {
        return detail;
    }
}
