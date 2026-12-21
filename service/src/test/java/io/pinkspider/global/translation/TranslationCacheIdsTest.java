package io.pinkspider.global.translation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 문자열 ID → 번역 캐시 ID (LUT-894 탑 채팅·LUT-937 자기소개) */
class TranslationCacheIdsTest {

    @Test
    @DisplayName("같은 ID 는 늘 같은 양수, 다른 ID 는 다른 값")
    void stablePositive() {
        long first = TranslationCacheIds.ofString("1f6d2c1e-0000-4000-8000-000000000001");

        assertThat(first).isPositive();
        assertThat(TranslationCacheIds.ofString("1f6d2c1e-0000-4000-8000-000000000001"))
                .isEqualTo(first);
        assertThat(TranslationCacheIds.ofString("1f6d2c1e-0000-4000-8000-000000000002"))
                .isNotEqualTo(first);
    }
}
