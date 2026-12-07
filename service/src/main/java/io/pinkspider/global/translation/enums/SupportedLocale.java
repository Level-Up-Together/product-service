package io.pinkspider.global.translation.enums;

import io.pinkspider.global.util.ChineseScriptUtils;
import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 지원 언어 목록 */
@Getter
@RequiredArgsConstructor
public enum SupportedLocale {
    KOREAN("ko", "한국어"),
    ENGLISH("en", "English"),
    ARABIC("ar", "العربية"),
    JAPANESE("ja", "日本語"),
    /**
     * LUT-918: 중국어 — <b>간체</b>다. 번체({@code zh-TW}·{@code zh-HK}·{@code zh-MO}·{@code zh-Hant})는 기본
     * 언어가 아니다
     */
    CHINESE("zh", "简体中文");

    private final String code;
    private final String displayName;

    /** 기본 언어 (영어) */
    public static final SupportedLocale DEFAULT = ENGLISH;

    /** 언어 코드로 SupportedLocale 조회 */
    public static Optional<SupportedLocale> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(locale -> locale.getCode().equalsIgnoreCase(code))
                .findFirst();
    }

    /** 지원하는 언어인지 확인 */
    public static boolean isSupported(String code) {
        return fromCode(code).isPresent();
    }

    /**
     * 언어 태그 하나가 번체 중국어인가 — 문자 {@code Hant} 또는 지역 TW·HK·MO. 문자가 지역보다 우선이고({@code zh-Hans-TW} 는 간체),
     * 둘 다 없으면 간체다. 중국어가 아니면 false. 밑줄({@code zh_TW})도 받는다. 판정은 platform kernel {@link
     * ChineseScriptUtils} 한 곳(공통 코드 DTO 와 함께 쓴다).
     */
    public static boolean isTraditionalChinese(String languageTag) {
        return ChineseScriptUtils.isTraditional(languageTag);
    }

    /**
     * Accept-Language 헤더에서 언어 코드 추출 예: "ko-KR,ko;q=0.9,en;q=0.8" -> "ko". LUT-918: 중국어는 간체만 기본 언어라
     * "zh"·"zh-CN"·"zh-SG"·"zh-Hans" -> "zh", 번체("zh-TW"·"zh-HK"·"zh-MO"·"zh-Hant")는 지금처럼 기본
     * 언어(영어).
     */
    public static String extractLanguageCode(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return DEFAULT.getCode();
        }

        // 첫 번째 언어 코드 추출 (ko-KR -> ko)
        // "," ·"-" 처럼 구분자만 있는 헤더는 split 결과가 비어 있다 — 기본 언어로 둔다(예외 대신)
        String[] tags = acceptLanguage.split(",");
        if (tags.length == 0) {
            return DEFAULT.getCode();
        }
        String firstTag = tags[0];
        if (isTraditionalChinese(firstTag)) {
            return DEFAULT.getCode();
        }
        String[] parts = firstTag.split("-");
        if (parts.length == 0) {
            return DEFAULT.getCode();
        }
        String primaryLang = parts[0].trim().toLowerCase();

        // 지원하는 언어인지 확인
        return fromCode(primaryLang).map(SupportedLocale::getCode).orElse(DEFAULT.getCode());
    }
}
