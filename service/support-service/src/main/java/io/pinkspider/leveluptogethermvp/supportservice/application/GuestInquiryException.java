package io.pinkspider.leveluptogethermvp.supportservice.application;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 비로그인 문의 접수의 요청 거절 — 응답 {@code code}·HTTP 상태·문구 키를 함께 싣는다(플랫폼 {@code CustomException} 은 늘 500 이라
 * 쓰지 않는다). 코드 체계는 전역(00) + 카테고리 03(고객 문의).
 */
@Getter
public class GuestInquiryException extends RuntimeException {

    /** 답변 받을 이메일이 없거나 형식이 틀림 */
    public static final String CODE_EMAIL_REQUIRED = "000301";

    /** 같은 IP·같은 이메일의 접수 횟수 초과 */
    public static final String CODE_RATE_LIMITED = "000302";

    /** 내용이 너무 김 */
    public static final String CODE_CONTENT_TOO_LONG = "000303";

    public static final String KEY_EMAIL_REQUIRED = "error.inquiry.guest_email_required";
    public static final String KEY_RATE_LIMITED = "error.inquiry.guest_rate_limited";
    public static final String KEY_CONTENT_TOO_LONG = "error.inquiry.content_too_long";

    private final String code;
    private final String messageKey;
    private final HttpStatus status;

    public GuestInquiryException(String code, String messageKey, HttpStatus status) {
        super(messageKey);
        this.code = code;
        this.messageKey = messageKey;
        this.status = status;
    }

    public static GuestInquiryException emailRequired() {
        return new GuestInquiryException(
                CODE_EMAIL_REQUIRED, KEY_EMAIL_REQUIRED, HttpStatus.BAD_REQUEST);
    }

    public static GuestInquiryException rateLimited() {
        return new GuestInquiryException(
                CODE_RATE_LIMITED, KEY_RATE_LIMITED, HttpStatus.TOO_MANY_REQUESTS);
    }

    public static GuestInquiryException contentTooLong() {
        return new GuestInquiryException(
                CODE_CONTENT_TOO_LONG, KEY_CONTENT_TOO_LONG, HttpStatus.BAD_REQUEST);
    }
}
