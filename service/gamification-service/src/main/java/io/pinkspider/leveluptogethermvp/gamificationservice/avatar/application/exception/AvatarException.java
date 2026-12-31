package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception;

import io.pinkspider.global.exception.CustomException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 아바타 아이템 거절 — 상태 코드를 들고 있어 {@code AvatarExceptionHandler} 가 플랫폼 500 대신 그 코드(400·404·409)로 응답한다(선물
 * {@code ShopGiftException}·탑 {@code TowerException} 과 같은 구조).
 *
 * <p>{@link #getMessageArgs()} 는 문구의 {@code {0}}… 자리에 들어가는 값이고 {@link #getDetail()} 은 응답 {@code
 * value} 로 나가는 세부 값이다. 문구 인자는 <b>문자열</b>로 넘긴다 — 숫자로 넘기면 MessageFormat 이 언어에 따라 자릿수 구분 기호·아랍 숫자로
 * 바꾼다.
 */
public class AvatarException extends CustomException {

    private final AvatarError error;
    private final transient Object[] messageArgs;
    private final transient Map<String, Object> detail;

    public AvatarException(AvatarError error) {
        this(error, null, null);
    }

    public AvatarException(AvatarError error, Object[] messageArgs, Map<String, Object> detail) {
        super(error.code(), error.messageKey());
        this.error = error;
        this.messageArgs = messageArgs;
        this.detail = detail;
    }

    public static AvatarException of(AvatarError error) {
        return new AvatarException(error);
    }

    /** 문구 인자와 응답 {@code value}(키·값을 번갈아 — 키는 snake_case 문자열)를 함께 싣는다 */
    public static AvatarException of(AvatarError error, Object[] messageArgs, Object... detail) {
        return new AvatarException(error, messageArgs, detailOf(detail));
    }

    private static Map<String, Object> detailOf(Object... keysAndValues) {
        if (keysAndValues == null || keysAndValues.length == 0) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keysAndValues.length; i += 2) {
            map.put(String.valueOf(keysAndValues[i]), keysAndValues[i + 1]);
        }
        return map;
    }

    public AvatarError getError() {
        return error;
    }

    public HttpStatus getStatus() {
        return error.status();
    }

    public Object[] getMessageArgs() {
        return messageArgs;
    }

    public Map<String, Object> getDetail() {
        return detail;
    }
}
