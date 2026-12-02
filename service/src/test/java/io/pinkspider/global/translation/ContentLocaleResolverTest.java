package io.pinkspider.global.translation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("ContentLocaleResolver — 기기·브라우저 언어 → Google 대상 언어 (LUT-895)")
class ContentLocaleResolverTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
        // 대부분 주 언어만, 소문자
        "es, es",
        "es-MX, es",
        "ES-mx, es",
        "pt-BR, pt",
        "pt_BR, pt",
        "pt-PT, pt",
        "fr-CA, fr",
        "de-DE, de",
        "sr-Latn-RS, sr",
        "'  vi-VN  ', vi",
        // 4개 언어도 그대로 받는다
        "ko, ko",
        "en-GB, en",
        "ja-JP, ja",
        "ar-SA, ar",
        // 중국어 — 번체·간체
        "zh-TW, zh-TW",
        "zh-tw, zh-TW",
        "zh-Hant, zh-TW",
        "zh-Hant-HK, zh-TW",
        "zh-HK, zh-TW",
        "zh-MO, zh-TW",
        "zh, zh-CN",
        "zh-CN, zh-CN",
        "zh-Hans, zh-CN",
        "zh-Hans-TW, zh-CN",
        "zh-SG, zh-CN",
        "zh_Hant_TW, zh-TW",
        // 옛 코드·Google 이 다른 코드로 받는 언어
        "iw, he",
        "he-IL, he",
        "in, id",
        "ji, yi",
        "jw, jv",
        "fil, tl",
        "fil-PH, tl",
        "nb-NO, no",
        "nn, no",
        "ckb, ckb",
        "haw, haw"
    })
    @DisplayName("정규화")
    void normalize(String tag, String expected) {
        assertThat(ContentLocaleResolver.normalize(tag)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "[{0}] → 무효")
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "   ",
                "../",
                "es/../../etc",
                "e",
                "es-",
                "-es",
                "abcd",
                "es-MX-x-private",
                "es,en;q=0.9",
                "es;q=0.9",
                "한국어",
                "es MX",
                "es-M",
                "xx",
                "tlh",
                "mni-Mtei",
                "aaa-aaaaaaaaa"
            })
    @DisplayName("형식이 틀렸거나 Google 지원 목록 밖이면 null")
    void invalid(String tag) {
        assertThat(ContentLocaleResolver.normalize(tag)).isNull();
    }

    @Test
    @DisplayName("너무 긴 값은 형식과 상관없이 무효")
    void tooLong() {
        assertThat(ContentLocaleResolver.normalize("es-" + "a".repeat(40))).isNull();
        assertThat(ContentLocaleResolver.normalize(" ".repeat(10) + "es")).isEqualTo("es");
    }

    @ParameterizedTest(name = "X-Content-Language={0}, Accept-Language={1} → {2}")
    @CsvSource({
        "es-MX, en, es",
        "zh-Hant, ko, zh-TW",
        "ja, en, ja",
        ", ko-KR, ko",
        ", 'ko-KR,ko;q=0.9,en;q=0.8', ko",
        "../, ja, ja",
        "tlh, ko, ko",
        ", , en",
        ", es, en"
    })
    @DisplayName("대상 언어 — 유효한 X-Content-Language, 아니면 Accept-Language 의 4개 언어(모르면 영어)")
    void resolve(String contentLanguage, String acceptLanguage, String expected) {
        assertThat(ContentLocaleResolver.resolve(contentLanguage, acceptLanguage))
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("번역 대상으로 보낼 수 있는 코드 — 정규화된 값만")
    void isTranslatable() {
        assertThat(ContentLocaleResolver.isTranslatable("es")).isTrue();
        assertThat(ContentLocaleResolver.isTranslatable("zh-TW")).isTrue();
        assertThat(ContentLocaleResolver.isTranslatable("ko")).isTrue();
        assertThat(ContentLocaleResolver.isTranslatable("es-MX")).isFalse();
        assertThat(ContentLocaleResolver.isTranslatable("xx")).isFalse();
        assertThat(ContentLocaleResolver.isTranslatable(null)).isFalse();
    }

    @Test
    @DisplayName("지원 목록 — 133개에서 메이테이어를 뺀 132개, 중국어 2개 말고는 소문자 주 언어")
    void googleLanguages() {
        assertThat(ContentLocaleResolver.GOOGLE_LANGUAGES).hasSize(132);
        assertThat(ContentLocaleResolver.GOOGLE_LANGUAGES)
                .contains("ko", "en", "ja", "ar", "es", "pt", "zh-CN", "zh-TW", "he", "tl", "no")
                .doesNotContain("iw", "fil", "zh", "mni-Mtei");
        assertThat(ContentLocaleResolver.GOOGLE_LANGUAGES)
                .filteredOn(code -> !code.startsWith("zh-"))
                .allMatch(code -> code.matches("[a-z]{2,3}"));
    }
}
