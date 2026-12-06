package io.pinkspider.global.translation;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.translation.enums.SupportedTimezone;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("LocaleUtils·ContentLocaleResolver — 중국어(간체) 값 선택과 번역 대상 (LUT-918)")
class LocaleUtilsChineseTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
        "zh, 翅膀",
        "zh-CN, 翅膀",
        "'zh-CN,zh;q=0.9', 翅膀",
        "ja, 翼",
        "ar, أجنحة",
        "en, Wings",
        "ko, 날개",
        // 번체는 기본 언어가 아니다 — 화면이 영어라 영어 값
        "zh-TW, Wings",
        "zh-Hant, Wings",
        "es, Wings"
    })
    @DisplayName("5개 언어 값 선택")
    void fiveLanguages(String locale, String expected) {
        assertThat(LocaleUtils.getLocalizedText("날개", "Wings", "أجنحة", "翼", "翅膀", locale))
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("중국어 값이 없거나 비었으면 대표 값(한국어), 언어가 없으면 대표 값")
    void chineseFallback() {
        assertThat(LocaleUtils.getLocalizedText("날개", "Wings", "أجنحة", "翼", null, "zh"))
                .isEqualTo("날개");
        assertThat(LocaleUtils.getLocalizedText("날개", "Wings", "أجنحة", "翼", " ", "zh"))
                .isEqualTo("날개");
        assertThat(LocaleUtils.getLocalizedText("날개", "Wings", "أجنحة", "翼", "翅膀", null))
                .isEqualTo("날개");
        assertThat(LocaleUtils.getLocalizedText("날개", "Wings", "أجنحة", "翼", "翅膀", " "))
                .isEqualTo("날개");
        // 중국어 값이 없는 곳(4개 언어 오버로드)은 대표 값
        assertThat(LocaleUtils.getLocalizedText("날개", "Wings", "أجنحة", "翼", "zh")).isEqualTo("날개");
        assertThat(LocaleUtils.getLocalizedText("날개", "Wings", "أجنحة", "翼", "ja")).isEqualTo("翼");
    }

    @ParameterizedTest(name = "X-Content-Language={0}, Accept-Language={1} → {2}")
    @CsvSource(
            value = {
                // 화면 언어가 중국어(간체) → Google 코드 zh-CN (헤더로 온 간체 독자와 캐시를 함께 쓴다)
                "null, zh, zh-CN",
                "null, zh-CN, zh-CN",
                "null, 'zh-CN,zh;q=0.9', zh-CN",
                // 번체 브라우저의 Accept-Language 만 오면 지금처럼 영어
                "null, zh-TW, en",
                // 번체 독자는 지금처럼 헤더로
                "zh-TW, en, zh-TW",
                "zh-Hant-HK, zh, zh-TW",
                "zh-CN, en, zh-CN",
                "null, ko, ko",
                "null, ja, ja"
            },
            nullValues = "null")
    @DisplayName("번역 대상 언어 — 화면 언어 zh 는 zh-CN")
    void translationTarget(String contentLanguage, String acceptLanguage, String expected) {
        assertThat(ContentLocaleResolver.resolve(contentLanguage, acceptLanguage))
                .isEqualTo(expected);
        assertThat(ContentLocaleResolver.isTranslatable(expected)).isTrue();
    }

    @Test
    @DisplayName("화면 언어 코드 → 번역 대상 코드, 언어 통계의 화면 언어 표시")
    void uiLanguageTargets() {
        assertThat(ContentLocaleResolver.translationTarget("zh")).isEqualTo("zh-CN");
        assertThat(ContentLocaleResolver.translationTarget("ko")).isEqualTo("ko");
        assertThat(ContentLocaleResolver.translationTarget(null)).isNull();

        assertThat(ContentLocaleResolver.isUiLanguageTarget("zh-CN")).isTrue();
        assertThat(ContentLocaleResolver.isUiLanguageTarget("ko")).isTrue();
        assertThat(ContentLocaleResolver.isUiLanguageTarget("ar")).isTrue();
        assertThat(ContentLocaleResolver.isUiLanguageTarget("zh-TW")).isFalse();
        assertThat(ContentLocaleResolver.isUiLanguageTarget("zh")).isFalse();
        assertThat(ContentLocaleResolver.isUiLanguageTarget("es")).isFalse();
        assertThat(ContentLocaleResolver.isUiLanguageTarget(null)).isFalse();
    }

    @Test
    @DisplayName("중국어 사용자의 기본 타임존")
    void timezone() {
        assertThat(SupportedTimezone.fromLocale("zh")).isEqualTo("Asia/Shanghai");
    }
}
