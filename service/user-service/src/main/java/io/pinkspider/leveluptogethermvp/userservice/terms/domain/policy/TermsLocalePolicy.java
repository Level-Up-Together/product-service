package io.pinkspider.leveluptogethermvp.userservice.terms.domain.policy;

import io.pinkspider.global.translation.enums.SupportedLocale;

/**
 * LUT-950: 약관을 어느 언어로 보여 줄지 정하는 규칙 (순수 함수).
 *
 * <ul>
 *   <li>한국어가 정본이다. 번역본은 같은 버전의 사본이다.
 *   <li>요청 언어 = 쿼리 {@code lang}(스토어 링크용) → {@code Accept-Language} → 기본 언어(영어). 화면 언어
 *       5개(ko·en·ja·ar·zh) 중 하나로 맞춘다 — 그 밖 언어(베트남어·번체 중국어 등)는 영어다({@link
 *       SupportedLocale#extractLanguageCode}).
 *   <li>그 언어 번역이 없으면 영어, 영어도 없으면 한국어 정본. 공용 {@code LocaleUtils} 는 바로 한국어로 돌아가서 쓰지 않는다 — 영어 사용자가 아닌
 *       외국어 사용자도 한국어보다 영어를 읽을 가능성이 크다.
 * </ul>
 */
public final class TermsLocalePolicy {

    /** 한국어 정본의 언어 코드 */
    public static final String ORIGINAL = SupportedLocale.KOREAN.getCode();

    private static final String ENGLISH = SupportedLocale.ENGLISH.getCode();

    private TermsLocalePolicy() {}

    /**
     * 보여 줄 언어를 고른다 — 쿼리 {@code lang} 이 있으면 그것, 없으면 {@code Accept-Language}. 결과는 늘 화면 언어 5개 중 하나.
     */
    public static String requestedLocale(String lang, String acceptLanguage) {
        if (lang != null && !lang.isBlank()) {
            return SupportedLocale.extractLanguageCode(lang);
        }
        return SupportedLocale.extractLanguageCode(acceptLanguage);
    }

    /**
     * 요청 언어의 글을 고른다. 비어 있으면 영어, 영어도 비면 한국어 정본.
     *
     * @return 고른 글과 그 글의 실제 언어
     */
    public static Localized pick(
            String requested, String ko, String en, String ja, String ar, String zh) {
        String wanted = requested == null ? ORIGINAL : requested;
        String value =
                switch (wanted) {
                    case "en" -> en;
                    case "ja" -> ja;
                    case "ar" -> ar;
                    case "zh" -> zh;
                    default -> null;
                };
        if (!ORIGINAL.equals(wanted) && hasText(value)) {
            return new Localized(value, wanted);
        }
        if (!ORIGINAL.equals(wanted) && hasText(en)) {
            return new Localized(en, ENGLISH);
        }
        return new Localized(ko, ORIGINAL);
    }

    /**
     * 동의 요청에 실려 온 언어를 저장할 값으로 맞춘다. 화면 언어 5개 중 하나가 아니면(비었거나 모르는 값) NULL — 기록하지 않는다. {@code en-US} 처럼
     * 지역이 붙어도 주 언어로 받는다.
     */
    public static String normalizeAgreedLocale(String locale) {
        if (!hasText(locale)) {
            return null;
        }
        String primary = locale.trim().split("[-_]")[0];
        return SupportedLocale.fromCode(primary).map(SupportedLocale::getCode).orElse(null);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** 고른 글과 그 글의 실제 언어 */
    public record Localized(String text, String locale) {

        /** 정본(한국어)이 아니면 번역본 */
        public boolean isTranslation() {
            return !ORIGINAL.equals(locale);
        }
    }
}
