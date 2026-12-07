package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception;

import org.springframework.http.HttpStatus;

/**
 * LUT-887: 선물하기 오류 — 코드 앞자리 12 = gamification-service, 가운데 두 자리 10 = 선물. 번호는 웹·어드민 화면이 구분에 쓰므로 바꾸지
 * 않는다.
 *
 * <p>차단 관계({@link #BLOCKED})는 친구 아님({@link #NOT_FRIEND})과 <b>문구가 같다</b> — 차단 사실을 드러내지 않는다(코드는 다르다).
 */
public enum ShopGiftError {
    NOT_FRIEND("121001", "error.gift.not_friend", HttpStatus.FORBIDDEN),
    BLOCKED("121002", "error.gift.blocked", HttpStatus.FORBIDDEN),
    RECIPIENT_ALREADY_OWNS("121003", "error.gift.recipient_already_owns", HttpStatus.CONFLICT),
    SENDER_LOCKED("121004", "error.gift.sender_locked", HttpStatus.FORBIDDEN),
    RECIPIENT_LOCKED("121005", "error.gift.recipient_locked", HttpStatus.FORBIDDEN),
    INSUFFICIENT_PINK("121006", "error.gift.insufficient_pink", HttpStatus.BAD_REQUEST),
    SENDER_RESTRICTED("121007", "error.gift.restricted", HttpStatus.FORBIDDEN),
    MESSAGE_PROFANITY("121008", "error.gift.message_profanity", HttpStatus.BAD_REQUEST),
    MESSAGE_TOO_LONG("121009", "error.gift.message_too_long", HttpStatus.BAD_REQUEST),
    SELF_GIFT("121010", "error.gift.self", HttpStatus.BAD_REQUEST),
    USER_NOT_FOUND("121011", "error.gift.user_not_found", HttpStatus.NOT_FOUND),
    INVALID_IDEMPOTENCY_KEY("121012", "error.gift.invalid_idempotency_key", HttpStatus.BAD_REQUEST),
    IN_PROGRESS("121013", "error.gift.in_progress", HttpStatus.CONFLICT),
    GIFT_NOT_FOUND("121014", "error.gift.not_found", HttpStatus.NOT_FOUND),
    ITEM_NOT_AVAILABLE("121015", "error.gift.item_not_available", HttpStatus.NOT_FOUND),
    // 121016~121018 은 어드민 내부 API 전용(아래). 121019 는 유저 API — 번호는 만든 순서다
    REFUNDED_PINK("121019", "error.gift.refunded_pink", HttpStatus.FORBIDDEN),

    // ---- 어드민 내부 API 전용 ----
    PURCHASE_NOT_FOUND("121016", "error.gift.purchase_not_found", HttpStatus.NOT_FOUND),
    RESTRICTION_NOT_ACTIVE("121017", "error.gift.restriction_not_active", HttpStatus.NOT_FOUND),
    ALREADY_RESTRICTED("121018", "error.gift.already_restricted", HttpStatus.CONFLICT);

    private final String code;
    private final String messageKey;
    private final HttpStatus status;

    ShopGiftError(String code, String messageKey, HttpStatus status) {
        this.code = code;
        this.messageKey = messageKey;
        this.status = status;
    }

    public String code() {
        return code;
    }

    public String messageKey() {
        return messageKey;
    }

    public HttpStatus status() {
        return status;
    }
}
