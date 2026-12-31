package io.pinkspider.global.idempotency;

/**
 * 지급 이력(유저 경험치·길드 경험치)의 멱등 키 규칙.
 *
 * <p>멱등 키는 "같은 지급인지" 알아보는 값이다. 키가 있는 지급은 이력 표의 유니크 인덱스로 한 번만 반영된다. 지급을 되돌리면 키를 "사용 끝" 값으로 바꾼다 — 같은
 * 수행은 다시 완료될 수 있어서(완료 취소·Saga 보상), 되돌린 뒤에는 같은 키로 다시 지급할 수 있어야 한다.
 */
public final class IdempotencyKeys {

    /** 키 길이 상한. 이력 표의 칸은 150자이고 "사용 끝" 값은 키 뒤에 {@code :R{행 ID}}(최대 21자)가 붙는다. */
    public static final int MAX_LENGTH = 120;

    private static final String RELEASED_MARK = ":R";

    private IdempotencyKeys() {}

    /** 키로 쓸 수 있는 값인가 — 비어 있지 않고 길이 상한 안 */
    public static boolean isValid(String idempotencyKey) {
        return idempotencyKey != null
                && !idempotencyKey.isBlank()
                && idempotencyKey.length() <= MAX_LENGTH;
    }

    /** 되돌린 지급 행에 남기는 "사용 끝" 값 — 원래 키를 추적할 수 있게 뒤에 행 ID 를 붙인다 */
    public static String released(String idempotencyKey, Long historyId) {
        return idempotencyKey + RELEASED_MARK + historyId;
    }
}
