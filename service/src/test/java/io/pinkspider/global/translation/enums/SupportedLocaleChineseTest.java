package io.pinkspider.global.translation.enums;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("SupportedLocale — 5번째 기본 언어 중국어(간체) (LUT-918)")
class SupportedLocaleChineseTest {

    @Test
    @DisplayName("zh 는 기본 언어다 — 코드 zh, 이름 简体中文")
    void chineseIsSupported() {
        assertThat(SupportedLocale.isSupported("zh")).isTrue();
        assertThat(SupportedLocale.isSupported("ZH")).isTrue();
        assertThat(SupportedLocale.fromCode("zh")).contains(SupportedLocale.CHINESE);
        assertThat(SupportedLocale.CHINESE.getDisplayName()).isEqualTo("简体中文");
        // 지역이 붙은 값은 코드가 아니다 — 설정 언어(preferred_locale)는 zh 만 받는다
        assertThat(SupportedLocale.isSupported("zh-TW")).isFalse();
        assertThat(SupportedLocale.isSupported("zh-CN")).isFalse();
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
        "zh, zh",
        "ZH, zh",
        "zh-CN, zh",
        "zh-SG, zh",
        "zh-Hans, zh",
        "zh-Hans-CN, zh",
        "zh-Hans-TW, zh",
        "'zh-CN,zh;q=0.9,en;q=0.8', zh",
        "zh-TW, en",
        "zh-HK, en",
        "zh-MO, en",
        "zh-Hant, en",
        "zh-Hant-CN, en",
        "zh-hant-tw, en",
        "'zh-TW,zh;q=0.9', en",
        "ko-KR, ko",
        "ja, ja",
        "es, en",
        // 구분자만 있는 잘못된 헤더 — 예외 없이 기본 언어
        "'-', en",
        "'--', en",
        "',', en",
        "',,', en"
    })
    @DisplayName("Accept-Language: 간체는 zh, 번체는 지금처럼 기본 언어(영어)")
    void extractLanguageCode(String acceptLanguage, String expected) {
        assertThat(SupportedLocale.extractLanguageCode(acceptLanguage)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"zh-TW", "zh_TW", "zh-HK", "zh-MO", "zh-Hant", "ZH-hant-cn", " zh-TW "})
    @DisplayName("번체: 문자 Hant 또는 지역 TW·HK·MO")
    void traditional(String tag) {
        assertThat(SupportedLocale.isTraditionalChinese(tag)).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(
            strings = {"zh", "zh-CN", "zh-SG", "zh-Hans", "zh-Hans-TW", "ko", "ja-JP", "en-TW", ""})
    @DisplayName("번체가 아닌 것: 간체·지역 없는 zh·다른 언어·빈 값")
    void notTraditional(String tag) {
        assertThat(SupportedLocale.isTraditionalChinese(tag)).isFalse();
    }
}
