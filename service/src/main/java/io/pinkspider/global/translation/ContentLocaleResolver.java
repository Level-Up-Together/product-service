package io.pinkspider.global.translation;

import io.pinkspider.global.translation.enums.SupportedLocale;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * LUT-895: 사용자 글 번역의 대상 언어를 정한다 — 순수 함수(요청·스레드 상태 없음). 요청마다의 값은 {@link ContentLocaleContextHolder}
 * 가 담는다.
 *
 * <p>화면 문구는 ko·en·ja·ar·zh(간체, LUT-918) 5개 언어라 그 밖의 언어 사용자는 화면이 영어다(번체 중국어 포함). 웹·앱은 기기·브라우저 언어가 기본
 * 언어 밖일 때만 {@value #HEADER} 헤더(BCP-47 태그, 예 {@code es}·{@code es-MX}·{@code zh-TW})를 붙이고, 서버는 사용자
 * 글을 그 언어로 번역한다. 헤더가 없거나 무효면 지금처럼 {@code Accept-Language}(4개 중 하나, 모르면 영어). 화면 문구·오류 메시지
 * 언어(MessageSource)는 그대로 {@code Accept-Language} 다.
 *
 * <p>정규화 — Google Cloud Translation v2 가 받는 코드로 맞춘다:
 *
 * <ul>
 *   <li>형식: {@code ^[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8}){0,2}$}(밑줄은 하이픈으로), {@value #MAX_LENGTH}자 이하.
 *       아니면 무효
 *   <li>대부분 주 언어만 소문자로: {@code es-MX} → {@code es}, {@code pt-BR} → {@code pt}, {@code sr-Latn} →
 *       {@code sr}
 *   <li>중국어는 번체·간체를 지킨다: {@code Hant} 문자 또는 지역 TW·HK·MO → {@code zh-TW}, 그 밖({@code zh}·{@code
 *       Hans}·CN·SG) → {@code zh-CN}
 *   <li>옛 코드·같은 언어 다른 코드: {@code iw} → {@code he}, {@code in} → {@code id}, {@code ji} → {@code
 *       yi}, {@code jw} → {@code jv}, {@code fil} → {@code tl}, {@code nb}·{@code nn} → {@code no}
 *   <li>Google 지원 목록({@link #GOOGLE_LANGUAGES}, 정적)에 없으면 무효 → {@code Accept-Language} 로 돌아간다(티켓
 *       요구사항 "Google 이 지원하지 않는 언어면 지금처럼"). 목록에 있는데도 Google 이 400 을 주면 {@link TranslationService} 가
 *       그 요청을 "번역 안 됨"으로 둔다(오류 없음)
 * </ul>
 */
public final class ContentLocaleResolver {

    /** 기기·브라우저 언어 헤더 — CORS 허용목록({@code SecurityConfig})에도 있다 (LUT-587) */
    public static final String HEADER = "X-Content-Language";

    /** 헤더 값 길이 상한 (형식상 최대 21자, 여유) */
    static final int MAX_LENGTH = 35;

    private static final Pattern TAG = Pattern.compile("^[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8}){0,2}$");

    /** 옛 ISO 코드·Google 이 다른 코드로 받는 언어 */
    private static final Map<String, String> ALIASES =
            Map.of(
                    "iw", "he",
                    "in", "id",
                    "ji", "yi",
                    "jw", "jv",
                    "fil", "tl",
                    "nb", "no",
                    "nn", "no");

    private static final String CHINESE_SIMPLIFIED = "zh-CN";
    private static final String CHINESE_TRADITIONAL = "zh-TW";

    /**
     * Google Cloud Translation v2 대상 언어 코드 — 2022년까지 지원된 133개(확실한 것만). 2024년에 더해진 언어는 넣지 않았다(목록 밖
     * 언어는 지금처럼 화면 언어로 번역된다 — 틀린 코드를 보내 번역이 안 되는 것보다 낫다). 메이테이어({@code mni-Mtei})는 문자 표기가 필요한 코드라
     * 뺐다.
     */
    static final Set<String> GOOGLE_LANGUAGES =
            Set.of(
                    "af",
                    "ak",
                    "am",
                    "ar",
                    "as",
                    "ay",
                    "az",
                    "be",
                    "bg",
                    "bho",
                    "bm",
                    "bn",
                    "bs",
                    "ca",
                    "ceb",
                    "ckb",
                    "co",
                    "cs",
                    "cy",
                    "da",
                    "de",
                    "doi",
                    "dv",
                    "ee",
                    "el",
                    "en",
                    "eo",
                    "es",
                    "et",
                    "eu",
                    "fa",
                    "fi",
                    "fr",
                    "fy",
                    "ga",
                    "gd",
                    "gl",
                    "gn",
                    "gom",
                    "gu",
                    "ha",
                    "haw",
                    "he",
                    "hi",
                    "hmn",
                    "hr",
                    "ht",
                    "hu",
                    "hy",
                    "id",
                    "ig",
                    "ilo",
                    "is",
                    "it",
                    "ja",
                    "jv",
                    "ka",
                    "kk",
                    "km",
                    "kn",
                    "ko",
                    "kri",
                    "ku",
                    "ky",
                    "la",
                    "lb",
                    "lg",
                    "ln",
                    "lo",
                    "lt",
                    "lus",
                    "lv",
                    "mai",
                    "mg",
                    "mi",
                    "mk",
                    "ml",
                    "mn",
                    "mr",
                    "ms",
                    "mt",
                    "my",
                    "ne",
                    "nl",
                    "no",
                    "nso",
                    "ny",
                    "om",
                    "or",
                    "pa",
                    "pl",
                    "ps",
                    "pt",
                    "qu",
                    "ro",
                    "ru",
                    "rw",
                    "sa",
                    "sd",
                    "si",
                    "sk",
                    "sl",
                    "sm",
                    "sn",
                    "so",
                    "sq",
                    "sr",
                    "st",
                    "su",
                    "sv",
                    "sw",
                    "ta",
                    "te",
                    "tg",
                    "th",
                    "ti",
                    "tk",
                    "tl",
                    "tr",
                    "ts",
                    "tt",
                    "ug",
                    "uk",
                    "ur",
                    "uz",
                    "vi",
                    "xh",
                    "yi",
                    "yo",
                    "zu",
                    CHINESE_SIMPLIFIED,
                    CHINESE_TRADITIONAL);

    private ContentLocaleResolver() {}

    /**
     * {@value #HEADER} 값 → Google 대상 언어 코드. 형식이 틀렸거나 Google 지원 목록 밖이면 null.
     *
     * @param tag BCP-47 태그 하나 (예 {@code es-MX}, {@code zh-Hant-TW})
     */
    public static String normalize(String tag) {
        if (tag == null) {
            return null;
        }
        String value = tag.strip().replace('_', '-');
        if (value.isEmpty() || value.length() > MAX_LENGTH || !TAG.matcher(value).matches()) {
            return null;
        }
        String[] parts = value.split("-");
        String primary = parts[0].toLowerCase(Locale.ROOT);
        primary = ALIASES.getOrDefault(primary, primary);
        String code = "zh".equals(primary) ? chinese(value) : primary;
        return GOOGLE_LANGUAGES.contains(code) ? code : null;
    }

    /**
     * 사용자 글 번역 대상 언어 — 유효한 {@value #HEADER} 가 있으면 그 언어, 없거나 무효면 {@code Accept-Language} 의 기본 언어 5개
     * 중 하나(모르면 영어).
     *
     * @param contentLanguage {@value #HEADER} 헤더 값 (없으면 null)
     * @param acceptLanguage {@code Accept-Language} 헤더 값 또는 이미 고른 기본 언어 코드
     */
    public static String resolve(String contentLanguage, String acceptLanguage) {
        String requested = normalize(contentLanguage);
        return requested != null
                ? requested
                : translationTarget(SupportedLocale.extractLanguageCode(acceptLanguage));
    }

    /**
     * LUT-918: 화면 언어 코드를 번역 대상 코드로 — 중국어(간체) {@code zh} 는 Google 코드 {@value #CHINESE_SIMPLIFIED} 로
     * 바꾼다({@code zh} 는 {@link #GOOGLE_LANGUAGES} 에 없고, 헤더로 온 간체 독자와 번역 캐시를 함께 쓴다). 나머지는 그대로.
     */
    public static String translationTarget(String languageCode) {
        return SupportedLocale.CHINESE.getCode().equals(languageCode)
                ? CHINESE_SIMPLIFIED
                : languageCode;
    }

    /**
     * 번역 대상 코드가 화면 언어(기본 언어 5개)의 것인가 — 언어 통계의 {@code ui_language} 표시(LUT-900·918). 중국어(간체) 사용자는
     * {@code zh-CN} 으로 기록된다.
     */
    public static boolean isUiLanguageTarget(String code) {
        if (code == null) {
            return false;
        }
        for (SupportedLocale locale : SupportedLocale.values()) {
            if (translationTarget(locale.getCode()).equals(code)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 번역 대상으로 보낼 수 있는 코드인가 (정규화된 값 그대로 — 기본 언어 포함. 화면 언어 {@code zh} 는 {@link #translationTarget} 으로
     * {@code zh-CN} 이 된 뒤에 온다)
     */
    public static boolean isTranslatable(String code) {
        return code != null && GOOGLE_LANGUAGES.contains(code);
    }

    /**
     * 중국어: 문자(Hant·Hans)가 지역보다 우선, 둘 다 없으면 간체 — 판정은 {@link SupportedLocale#isTraditionalChinese} 한
     * 곳
     */
    private static String chinese(String tag) {
        return SupportedLocale.isTraditionalChinese(tag) ? CHINESE_TRADITIONAL : CHINESE_SIMPLIFIED;
    }
}
