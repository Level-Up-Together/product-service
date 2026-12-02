package io.pinkspider.global.translation.message;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * LUT-894: 묶음 번역 API 의 요청 거절 — 응답 {@code code}·HTTP 상태·문구 키를 함께 싣는다(플랫폼 {@code CustomException} 은 늘
 * 500 이라 쓰지 않는다). 코드 체계는 전역(00) + 카테고리 02(번역).
 */
@Getter
public class MessageTranslationException extends RuntimeException {

    /** 요청 형식 오류 — 종류·scope_id·ids 누락, 모르는 종류, ids 50개 초과 */
    public static final String CODE_INVALID_REQUEST = "000201";

    /** 로그인 필요 — 길드 채팅·DM 은 로그인 유저만 (탑 채팅만 방문객 허용) */
    public static final String CODE_LOGIN_REQUIRED = "000202";

    /** 볼 수 없는 scope — 길드원 아님·대화 당사자 아님·그 탑 방에 없음 */
    public static final String CODE_FORBIDDEN = "000203";

    public static final String KEY_INVALID_REQUEST = "error.translation.invalid_request";
    public static final String KEY_LOGIN_REQUIRED = "error.translation.login_required";
    public static final String KEY_FORBIDDEN = "error.translation.forbidden";

    private final String code;
    private final String messageKey;
    private final HttpStatus status;

    public MessageTranslationException(String code, String messageKey, HttpStatus status) {
        super(messageKey);
        this.code = code;
        this.messageKey = messageKey;
        this.status = status;
    }

    public static MessageTranslationException invalidRequest() {
        return new MessageTranslationException(
                CODE_INVALID_REQUEST, KEY_INVALID_REQUEST, HttpStatus.BAD_REQUEST);
    }

    public static MessageTranslationException loginRequired() {
        return new MessageTranslationException(
                CODE_LOGIN_REQUIRED, KEY_LOGIN_REQUIRED, HttpStatus.UNAUTHORIZED);
    }

    public static MessageTranslationException forbidden() {
        return new MessageTranslationException(CODE_FORBIDDEN, KEY_FORBIDDEN, HttpStatus.FORBIDDEN);
    }
}
