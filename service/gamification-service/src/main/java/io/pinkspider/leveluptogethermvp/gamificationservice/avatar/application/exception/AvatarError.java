package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception;

import org.springframework.http.HttpStatus;

/**
 * 아바타 아이템 오류 — 코드 앞자리 12 = gamification-service, 가운데 두 자리 11 = 아바타. 끝 두 자리 01~19 는 아이템 등록·수정·판매 상태,
 * 20~ 은 그림 올리기다. 번호는 어드민 화면이 사유를 가르는 데 쓰므로 바꾸지 않는다.
 */
public enum AvatarError {
    PART_NOT_FOUND("121101", "error.avatar.part.not_found", HttpStatus.NOT_FOUND),
    /** 요청 검증(Bean Validation)·본문 형식·파라미터 형식 오류 */
    INVALID_REQUEST("121102", "error.avatar.request.invalid", HttpStatus.BAD_REQUEST),
    SLOT_NOT_OPEN("121103", "error.avatar.slot.not_open", HttpStatus.BAD_REQUEST),
    SLOT_IMMUTABLE("121104", "error.avatar.slot.immutable", HttpStatus.BAD_REQUEST),
    INVALID_NUMBER("121105", "error.avatar.acquire.invalid_number", HttpStatus.BAD_REQUEST),
    FREE_TO_PAID("121106", "error.avatar.acquire.free_to_paid", HttpStatus.BAD_REQUEST),
    LAYER_IMAGE_NOT_OWNED("121107", "error.avatar.layer.image_not_owned", HttpStatus.BAD_REQUEST),
    LAYER_DUPLICATE("121108", "error.avatar.layer.duplicate", HttpStatus.BAD_REQUEST),
    LAYER_POSITION_NOT_ALLOWED(
            "121109", "error.avatar.layer.position_not_allowed", HttpStatus.BAD_REQUEST),
    LAYER_UNISEX_CONFLICT("121110", "error.avatar.layer.unisex_conflict", HttpStatus.BAD_REQUEST),
    INVALID_STATUS_TRANSITION(
            "121111", "error.avatar.status.invalid_transition", HttpStatus.BAD_REQUEST),
    NOT_READY_FOR_SALE("121112", "error.avatar.status.not_ready", HttpStatus.BAD_REQUEST),
    DELETE_NOT_DRAFT("121113", "error.avatar.part.delete_not_draft", HttpStatus.CONFLICT),

    // ---- 그림 올리기 ----
    IMAGE_FILE_REQUIRED("121120", "error.avatar.image.file_required", HttpStatus.BAD_REQUEST),
    IMAGE_NOT_PNG("121121", "error.avatar.image.not_png", HttpStatus.BAD_REQUEST),
    IMAGE_TOO_LARGE("121122", "error.avatar.image.too_large", HttpStatus.BAD_REQUEST),
    IMAGE_CANVAS_MISMATCH("121123", "error.avatar.image.canvas_mismatch", HttpStatus.BAD_REQUEST),
    IMAGE_NO_ALPHA("121124", "error.avatar.image.no_alpha", HttpStatus.BAD_REQUEST),
    IMAGE_CORNER_NOT_TRANSPARENT(
            "121125", "error.avatar.image.corner_not_transparent", HttpStatus.BAD_REQUEST),
    IMAGE_EMPTY("121126", "error.avatar.image.empty", HttpStatus.BAD_REQUEST),
    IMAGE_SAVE_FAILED("121127", "error.avatar.image.save_failed", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String code;
    private final String messageKey;
    private final HttpStatus status;

    AvatarError(String code, String messageKey, HttpStatus status) {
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
