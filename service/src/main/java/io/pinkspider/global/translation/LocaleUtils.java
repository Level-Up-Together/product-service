package io.pinkspider.global.translation;

import io.pinkspider.global.translation.enums.SupportedLocale;

/** 다국어 필드 선택 유틸리티 DB 다국어 컬럼 방식에서 locale에 따라 적절한 값을 반환 */
public class LocaleUtils {

    private LocaleUtils() {
        // Utility class
    }

    /**
     * locale에 따라 적절한 텍스트 반환 (5개 언어, LUT-918 — 중국어는 간체) - 해당 locale 값이 있으면 반환 - 없으면 기본값(한국어) 반환. 번체
     * 중국어({@code zh-TW} 등)는 기본 언어가 아니라 영어 값을 쓴다({@link SupportedLocale#extractLanguageCode}).
     */
    public static String getLocalizedText(
            String defaultValue,
            String enValue,
            String arValue,
            String jaValue,
            String zhValue,
            String locale) {
        if (locale == null || locale.isBlank()) {
            return defaultValue;
        }

        String langCode = SupportedLocale.extractLanguageCode(locale);

        return switch (langCode) {
            case "en" -> enValue != null && !enValue.isBlank() ? enValue : defaultValue;
            case "ar" -> arValue != null && !arValue.isBlank() ? arValue : defaultValue;
            case "ja" -> jaValue != null && !jaValue.isBlank() ? jaValue : defaultValue;
            case "zh" -> zhValue != null && !zhValue.isBlank() ? zhValue : defaultValue;
            default -> defaultValue;
        };
    }

    /** locale에 따라 적절한 텍스트 반환 (4개 언어 — 중국어 값이 없는 곳, 기존 호환) */
    public static String getLocalizedText(
            String defaultValue, String enValue, String arValue, String jaValue, String locale) {
        return getLocalizedText(defaultValue, enValue, arValue, jaValue, null, locale);
    }

    /** locale에 따라 적절한 텍스트 반환 (3개 언어 — 기존 호환) */
    public static String getLocalizedText(
            String defaultValue, String enValue, String arValue, String locale) {
        return getLocalizedText(defaultValue, enValue, arValue, null, locale);
    }

    /** 단순 2개 언어 버전 (기본값 + 영어만) */
    public static String getLocalizedText(String defaultValue, String enValue, String locale) {
        return getLocalizedText(defaultValue, enValue, null, null, locale);
    }
}
