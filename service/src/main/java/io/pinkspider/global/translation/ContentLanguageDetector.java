package io.pinkspider.global.translation;

import java.util.Locale;

/**
 * LUT-892: 사용자 글의 원문 언어를 <b>문자 종류(유니코드 스크립트)</b>로 판정한다 — 라이브러리·네트워크 없이 서버 안에서 바로 끝나는 순수 함수.
 *
 * <p>지원 언어가 ko·en·ja·ar 4개라 한글·가나·아랍 문자로 거의 확정할 수 있다. 글자(letter)만 종류별로 세고 가장 많은 종류로 정한다.
 *
 * <ul>
 *   <li>한글 → {@code ko}
 *   <li>가나(히라가나·가타카나)가 한자+가나 중 {@value #MIN_KANA_PERCENT}% 이상 → {@code ja} (한자는 일본어 쪽으로 센다)
 *   <li>아랍 문자 → {@code ar}. 단 페르시아어·우르두어 전용 글자(پ چ ژ گ ک ی 등)가 섞이면 모름
 *   <li>라틴 문자만·한자만(가나 부족)·그 밖의 문자가 가장 많음·동률·글자가 {@value #MIN_LETTERS}개 미만 → {@code null}(모름)
 * </ul>
 *
 * <p>LUT-893: 판정·번역 대상 기준은 <b>글자(유니코드 letter, 코드포인트 기준) {@value #MIN_LETTERS}개 이상</b>이다(예전엔 앞뒤 공백을
 * 뺀 길이 10자 — 짧은 댓글 대부분이 번역도 판정도 되지 않았다). 그래서 "좋아요"·"ㅋㅋ"(한글 호환 자모도 letter) 같은 짧은 한국어도 {@code ko} 로
 * 판정돼 한국어 독자에게는 Google 을 부르지 않는다. 이모지·숫자·기호·공백만 있는 글은 글자가 없어 판정·번역하지 않는다.
 *
 * <p>라틴 문자를 {@code en} 으로 단정하지 않는다 — 스페인어 등 다른 라틴 언어를 영어로 잘못 단정하면 영어 독자에게 번역을 건너뛰게 된다. 모르는 글은 번역 때
 * Google 이 감지한 값을 번역 캐시({@code content_translation.source_locale})에 남긴다.
 */
public final class ContentLanguageDetector {

    /**
     * 글자(유니코드 letter, 코드포인트 기준)가 이보다 적은 글은 판정하지 않는다 — 번역 대상 기준과 같다({@link #hasEnoughLetters}).
     * 이모지·숫자·기호·공백은 글자가 아니다 (LUT-893, 예전엔 길이 10자)
     */
    public static final int MIN_LETTERS = 2;

    /** 한자+가나 중 가나가 이 비율(%) 이상이어야 일본어로 본다 (중국어 글에 섞인 の 한두 개를 일본어로 잡지 않게) */
    static final int MIN_KANA_PERCENT = 10;

    private ContentLanguageDetector() {}

    /**
     * 글의 원문 언어를 판정한다. 여러 조각(제목·본문)은 합쳐서 판정한다.
     *
     * @return {@code ko}·{@code ja}·{@code ar}, 판정할 수 없으면 null
     */
    public static String detect(String... parts) {
        String text = join(parts);
        if (!hasEnoughLetters(text)) {
            return null;
        }

        int hangul = 0;
        int kana = 0;
        int han = 0;
        int arabic = 0;
        int arabicNonArabicLanguage = 0;
        int latin = 0;
        int other = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (!Character.isLetter(cp)) {
                continue;
            }
            switch (Character.UnicodeScript.of(cp)) {
                case HANGUL -> hangul++;
                case HIRAGANA, KATAKANA -> kana++;
                case HAN -> han++;
                case ARABIC -> {
                    arabic++;
                    if (isPersianOrUrduLetter(cp)) {
                        arabicNonArabicLanguage++;
                    }
                }
                case LATIN -> latin++;
                case COMMON, INHERITED -> {
                    // 장음 부호(ー)·아랍 타트윌(ـ) 같은 여러 문자 공용 글자는 세지 않는다
                }
                default -> other++;
            }
        }

        boolean japanese = kana > 0 && kana * 100 >= (kana + han) * MIN_KANA_PERCENT;
        int ko = hangul;
        int ja = japanese ? kana + han : 0;
        int ar = arabicNonArabicLanguage > 0 ? 0 : arabic;
        int unknown =
                Math.max(
                        latin,
                        Math.max(
                                japanese ? 0 : kana + han,
                                other + (arabicNonArabicLanguage > 0 ? arabic : 0)));

        int best = Math.max(ko, Math.max(ja, ar));
        if (best == 0 || best <= unknown) {
            return null;
        }
        int winners = (ko == best ? 1 : 0) + (ja == best ? 1 : 0) + (ar == best ? 1 : 0);
        if (winners > 1) {
            return null;
        }
        if (ko == best) {
            return "ko";
        }
        return ja == best ? "ja" : "ar";
    }

    /**
     * 번역·원문 언어 판정 대상인가 — 글자(유니코드 letter, 코드포인트 기준)가 {@value #MIN_LETTERS}개 이상. 한글 호환 자모(ㅋ·ㅎ)도
     * letter 다. null·빈 값·이모지·숫자·기호·공백만 있는 글은 false.
     */
    public static boolean hasEnoughLetters(String text) {
        if (text == null) {
            return false;
        }
        int letters = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isLetter(cp) && ++letters >= MIN_LETTERS) {
                return true;
            }
        }
        return false;
    }

    /**
     * 언어 코드의 주 언어 부분 (소문자). {@code ko-KR}·{@code ko_KR} → {@code ko}, {@code zh-TW} → {@code zh},
     * {@code haw} → {@code haw}. 비었으면 null.
     */
    public static String primaryLanguage(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String trimmed = code.strip();
        int cut = indexOfSeparator(trimmed);
        String primary = cut < 0 ? trimmed : trimmed.substring(0, cut);
        return primary.isEmpty() ? null : primary.toLowerCase(Locale.ROOT);
    }

    /** 두 언어 코드가 같은 언어인가 (지역 표기 무시). 한쪽이라도 모르면 false */
    public static boolean isSameLanguage(String a, String b) {
        String left = primaryLanguage(a);
        return left != null && left.equals(primaryLanguage(b));
    }

    private static String join(String... parts) {
        if (parts == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part != null && !part.isBlank()) {
                if (!sb.isEmpty()) {
                    sb.append('\n');
                }
                sb.append(part.strip());
            }
        }
        return sb.toString();
    }

    private static int indexOfSeparator(String code) {
        int dash = code.indexOf('-');
        int underscore = code.indexOf('_');
        if (dash < 0) {
            return underscore;
        }
        return underscore < 0 ? dash : Math.min(dash, underscore);
    }

    /** 페르시아어·우르두어에만 쓰는 아랍 문자 (아랍어 글에는 거의 나오지 않는다) */
    private static boolean isPersianOrUrduLetter(int cp) {
        return switch (cp) {
            case 0x067E, // پ
                            0x0686, // چ
                            0x0698, // ژ
                            0x06AF, // گ
                            0x06A9, // ک (페르시아 카프)
                            0x06CC, // ی (페르시아 야)
                            0x0679, // ٹ
                            0x0688, // ڈ
                            0x0691, // ڑ
                            0x06BA, // ں
                            0x06BE, // ھ
                            0x06C1, // ہ
                            0x06D2 // ے
                    ->
                    true;
            default -> false;
        };
    }
}
