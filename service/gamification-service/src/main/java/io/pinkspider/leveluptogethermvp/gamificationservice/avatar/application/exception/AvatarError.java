package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception;

import org.springframework.http.HttpStatus;

/**
 * 아바타 오류 — 코드 앞자리 12 = gamification-service, 가운데 두 자리 11 = 아바타. 끝 두 자리 01~19 는 아이템 등록·수정·판매 상태,
 * 20~29 는 그림 올리기, 30~39 는 색 목록, 40~49 는 유저의 아바타 저장, 50~59 는 상점 구매, 60~69 는 묶음 등록, 70~79 는 묶음 구매다.
 * 번호는 화면이 사유를 가르는 데 쓰므로 바꾸지 않는다.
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
    IMAGE_SAVE_FAILED("121127", "error.avatar.image.save_failed", HttpStatus.INTERNAL_SERVER_ERROR),

    // ---- 색 목록 ----
    /** 값만 잡아 둔 종류(HAIR·EYE)의 목록을 저장하려 함 */
    PALETTE_TYPE_NOT_OPEN("121130", "error.avatar.palette.type_not_open", HttpStatus.BAD_REQUEST),
    PALETTE_INVALID_COLOR("121131", "error.avatar.palette.invalid_color", HttpStatus.BAD_REQUEST),
    PALETTE_DUPLICATE_COLOR(
            "121132", "error.avatar.palette.duplicate_color", HttpStatus.BAD_REQUEST),
    PALETTE_TOO_MANY("121133", "error.avatar.palette.too_many", HttpStatus.BAD_REQUEST),
    /** 그 종류에 없는 색 ID 를 고치려 함 */
    PALETTE_UNKNOWN_ID("121134", "error.avatar.palette.unknown_id", HttpStatus.BAD_REQUEST),
    PALETTE_DUPLICATE_ID("121135", "error.avatar.palette.duplicate_id", HttpStatus.BAD_REQUEST),
    /** 쓰는 유저가 있는 색을 지우려 함 */
    PALETTE_IN_USE("121136", "error.avatar.palette.in_use", HttpStatus.CONFLICT),

    // ---- 유저의 아바타 저장 (121140 은 쓰지 않는다 — 비워 둔다) ----
    ME_GENDER_INVALID("121141", "error.avatar.me.gender_invalid", HttpStatus.BAD_REQUEST),
    ME_SKIN_COLOR_NOT_FOUND(
            "121142", "error.avatar.me.skin_color_not_found", HttpStatus.BAD_REQUEST),
    ME_SLOT_DUPLICATE("121143", "error.avatar.me.slot_duplicate", HttpStatus.BAD_REQUEST),
    ME_SLOT_NOT_OPEN("121144", "error.avatar.me.slot_not_open", HttpStatus.BAD_REQUEST),
    ME_REQUIRED_SLOT_MISSING(
            "121145", "error.avatar.me.required_slot_missing", HttpStatus.BAD_REQUEST),
    /** 없는 부위·준비 중(DRAFT) 부위 */
    ME_PART_NOT_FOUND("121146", "error.avatar.me.part_not_found", HttpStatus.NOT_FOUND),
    ME_PART_SLOT_MISMATCH("121147", "error.avatar.me.part_slot_mismatch", HttpStatus.BAD_REQUEST),
    ME_PART_NOT_OWNED("121148", "error.avatar.me.part_not_owned", HttpStatus.FORBIDDEN),
    ME_PART_GENDER_UNAVAILABLE(
            "121149", "error.avatar.me.part_gender_unavailable", HttpStatus.BAD_REQUEST),

    // ---- 아바타 상점 구매 ----
    /** Idempotency-Key 형식이 틀렸거나(영숫자·하이픈 8~64자), 다른 것을 살 때 이미 쓴 키다 */
    SHOP_KEY_INVALID("121150", "error.avatar.shop.key_invalid", HttpStatus.BAD_REQUEST),
    /** 같은 키의 요청이 처리 중이다 — {@code value.in_progress} */
    SHOP_IN_PROGRESS("121151", "error.avatar.shop.in_progress", HttpStatus.CONFLICT),
    /** 없는 부위·준비 중인 부위 */
    SHOP_PART_NOT_FOUND("121152", "error.avatar.shop.part_not_found", HttpStatus.NOT_FOUND),
    /** 판매가 끝난 부위 */
    SHOP_NOT_ON_SALE("121153", "error.avatar.shop.not_on_sale", HttpStatus.BAD_REQUEST),
    /** 살 수 없는 종류(기본 제공·레벨 획득) */
    SHOP_NOT_PURCHASABLE("121154", "error.avatar.shop.not_purchasable", HttpStatus.BAD_REQUEST),
    /** 이미 가진 부위 — {@code value.owned} */
    SHOP_ALREADY_OWNED("121155", "error.avatar.shop.already_owned", HttpStatus.CONFLICT),
    /** 내 레벨이 필요한 레벨보다 낮다 — {@code value.required_level}·{@code level} */
    SHOP_LEVEL_LOCKED("121156", "error.avatar.shop.level_locked", HttpStatus.FORBIDDEN),
    /** 블루 + 핑크가 가격보다 적다 — {@code value.shortage}·{@code price}·{@code balance} */
    SHOP_INSUFFICIENT_DIAMONDS(
            "121157", "error.avatar.shop.insufficient_diamonds", HttpStatus.BAD_REQUEST),

    // ---- 아바타 묶음 등록·수정·판매 상태 ----
    BUNDLE_NOT_FOUND("121160", "error.avatar.bundle.not_found", HttpStatus.NOT_FOUND),
    /** 든 부위가 너무 많다 — {@code value.max}·{@code count} */
    BUNDLE_TOO_MANY_PARTS("121161", "error.avatar.bundle.too_many_parts", HttpStatus.BAD_REQUEST),
    /** 같은 부위가 두 번 — {@code value.part_ids} */
    BUNDLE_PART_DUPLICATE("121162", "error.avatar.bundle.part_duplicate", HttpStatus.BAD_REQUEST),
    /** 없는 부위 — {@code value.part_ids} */
    BUNDLE_PART_NOT_FOUND("121163", "error.avatar.bundle.part_not_found", HttpStatus.BAD_REQUEST),
    /** 다이아 구매 부위가 아닌 것이 있다 — {@code value.part_ids} */
    BUNDLE_PART_NOT_PURCHASE(
            "121164", "error.avatar.bundle.part_not_purchase", HttpStatus.BAD_REQUEST),
    /** 같은 슬롯의 부위가 둘 이상 — {@code value.part_ids}·{@code slot} */
    BUNDLE_PART_SLOT_DUPLICATE(
            "121165", "error.avatar.bundle.part_slot_duplicate", HttpStatus.BAD_REQUEST),
    BUNDLE_INVALID_STATUS_TRANSITION(
            "121166", "error.avatar.bundle.invalid_transition", HttpStatus.BAD_REQUEST),
    /** 판매 조건이 모자람 — {@code value.missing}(+ 판매 중이 아닌 부위가 있으면 {@code part_ids}) */
    BUNDLE_NOT_READY_FOR_SALE("121167", "error.avatar.bundle.not_ready", HttpStatus.BAD_REQUEST),
    BUNDLE_DELETE_NOT_DRAFT("121168", "error.avatar.bundle.delete_not_draft", HttpStatus.CONFLICT),
    /** 묶음에 든 부위는 지울 수 없다 — {@code value.bundle_ids} */
    PART_IN_BUNDLE("121169", "error.avatar.part.in_bundle", HttpStatus.CONFLICT),

    // ---- 아바타 묶음 구매 (키·처리 중·레벨·다이아 부족은 낱개 구매의 코드를 함께 쓴다) ----
    /** 없는 묶음·준비 중인 묶음 */
    SHOP_BUNDLE_NOT_FOUND("121170", "error.avatar.shop.bundle_not_found", HttpStatus.NOT_FOUND),
    /** 판매 중이 아닌 묶음, 또는 든 부위 중 판매 중이 아닌 것이 있다 */
    SHOP_BUNDLE_NOT_ON_SALE(
            "121171", "error.avatar.shop.bundle_not_on_sale", HttpStatus.BAD_REQUEST),
    /** 든 부위를 모두 가졌다 — {@code value.owned} */
    SHOP_BUNDLE_ALL_OWNED("121172", "error.avatar.shop.bundle_all_owned", HttpStatus.CONFLICT),

    // ---- 아바타 통계·구매 이력 (어드민) ----
    /** 기간의 시작·끝 중 하나만 줬다 — {@code value.field} 에 빠진 쪽 */
    STATS_PERIOD_INCOMPLETE(
            "121180", "error.avatar.stats.period_incomplete", HttpStatus.BAD_REQUEST),
    /** 기간이 꼭 있어야 하는 조회(요약)에 기간이 없다 — {@code value.field} */
    STATS_PERIOD_REQUIRED("121181", "error.avatar.stats.period_required", HttpStatus.BAD_REQUEST),
    /** 기간이 너무 길다 — {@code value.max_days}·{@code value.days} */
    STATS_PERIOD_TOO_LONG("121182", "error.avatar.stats.period_too_long", HttpStatus.BAD_REQUEST);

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
