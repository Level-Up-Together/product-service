package io.pinkspider.global.idempotency;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class IdempotencyKeysTest {

    @Test
    @DisplayName("비어 있지 않고 길이 상한 안이면 키로 쓸 수 있다")
    void isValid() {
        assertThat(IdempotencyKeys.isValid("MISSION_COMPLETE:E123")).isTrue();
        assertThat(IdempotencyKeys.isValid("k".repeat(IdempotencyKeys.MAX_LENGTH))).isTrue();
    }

    @Test
    @DisplayName("null · 빈 값 · 공백 · 상한을 넘는 값은 키로 쓸 수 없다")
    void isValid_rejects() {
        assertThat(IdempotencyKeys.isValid(null)).isFalse();
        assertThat(IdempotencyKeys.isValid("")).isFalse();
        assertThat(IdempotencyKeys.isValid("   ")).isFalse();
        assertThat(IdempotencyKeys.isValid("k".repeat(IdempotencyKeys.MAX_LENGTH + 1))).isFalse();
    }

    @Test
    @DisplayName("사용 끝 값은 원래 키 뒤에 :R{행 ID} 를 붙인다 — 원래 키와 다르고 행마다 다르다")
    void released() {
        String key = "MISSION_COMPLETE:E123";

        assertThat(IdempotencyKeys.released(key, 456L)).isEqualTo("MISSION_COMPLETE:E123:R456");
        assertThat(IdempotencyKeys.released(key, 456L)).isNotEqualTo(key);
        assertThat(IdempotencyKeys.released(key, 456L))
                .isNotEqualTo(IdempotencyKeys.released(key, 457L));
    }

    @Test
    @DisplayName("가장 긴 키의 사용 끝 값도 이력 표의 칸(150자) 안에 든다")
    void released_fitsColumn() {
        String longest = "k".repeat(IdempotencyKeys.MAX_LENGTH);

        assertThat(IdempotencyKeys.released(longest, Long.MAX_VALUE).length())
                .isLessThanOrEqualTo(150);
    }
}
