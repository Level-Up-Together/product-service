package io.pinkspider.leveluptogethermvp.userservice.terms.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.userservice.terms.domain.policy.TermsLocalePolicy.Localized;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("TermsLocalePolicy 테스트 (LUT-950)")
class TermsLocalePolicyTest {

    @ParameterizedTest(name = "lang={0}, Accept-Language={1} → {2}")
    @CsvSource(
            nullValues = "NULL",
            value = {
                "en, ko-KR, en", // lang 이 우선
                "NULL, 'ja-JP,ja;q=0.9', ja",
                "'', ar, ar", // 빈 lang 은 없는 것
                "NULL, zh-CN, zh",
                "NULL, zh-TW, en", // 번체는 기본 언어가 아니다 → 영어
                "NULL, vi-VN, en", // 화면 언어 밖 → 영어
                "NULL, NULL, en",
                "ko, en, ko"
            })
    @DisplayName("보여 줄 언어 = lang → Accept-Language → 영어, 화면 언어 5개 중 하나")
    void requestedLocale(String lang, String acceptLanguage, String expected) {
        assertThat(TermsLocalePolicy.requestedLocale(lang, acceptLanguage)).isEqualTo(expected);
    }

    @Test
    @DisplayName("요청 언어 번역이 있으면 그 언어")
    void pick_requested() {
        Localized picked = TermsLocalePolicy.pick("ja", "한국어", "English", "日本語", "عربي", "中文");

        assertThat(picked).isEqualTo(new Localized("日本語", "ja"));
        assertThat(picked.isTranslation()).isTrue();
    }

    @Test
    @DisplayName("요청 언어 번역이 비었거나 공백뿐이면 영어")
    void pick_blankFallsBackToEnglish() {
        assertThat(TermsLocalePolicy.pick("zh", "한국어", "English", null, null, "  "))
                .isEqualTo(new Localized("English", "en"));
        assertThat(TermsLocalePolicy.pick("ar", "한국어", "English", null, null, null))
                .isEqualTo(new Localized("English", "en"));
    }

    @Test
    @DisplayName("영어도 없으면 한국어 정본 — 번역본 아님")
    void pick_fallsBackToOriginal() {
        Localized picked = TermsLocalePolicy.pick("en", "한국어", " ", null, null, null);

        assertThat(picked).isEqualTo(new Localized("한국어", "ko"));
        assertThat(picked.isTranslation()).isFalse();
    }

    @Test
    @DisplayName("한국어 요청·언어 없음은 번역이 있어도 정본")
    void pick_korean() {
        assertThat(TermsLocalePolicy.pick("ko", "한국어", "English", null, null, null))
                .isEqualTo(new Localized("한국어", "ko"));
        assertThat(TermsLocalePolicy.pick(null, "한국어", "English", null, null, null))
                .isEqualTo(new Localized("한국어", "ko"));
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(
            nullValues = "NULL",
            value = {
                "ko, ko",
                "EN, en",
                "ja-JP, ja",
                "zh_CN, zh",
                "' ar ', ar",
                "vi, NULL", // 화면 언어 밖은 기록하지 않는다
                "'', NULL",
                "NULL, NULL"
            })
    @DisplayName("동의 언어는 화면 언어 5개 중 하나로만 기록한다")
    void normalizeAgreedLocale(String input, String expected) {
        assertThat(TermsLocalePolicy.normalizeAgreedLocale(input)).isEqualTo(expected);
    }
}
