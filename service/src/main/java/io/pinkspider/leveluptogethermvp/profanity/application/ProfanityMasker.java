package io.pinkspider.leveluptogethermvp.profanity.application;

import io.pinkspider.leveluptogethermvp.profanity.domain.enums.ProfanitySeverity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 금칙어 가림 규칙 — 한 줄 글(탑 채팅 LUT-633, 선물 메시지 LUT-887)이 같이 쓰는 순수 함수. 단어 목록은 호출하는 쪽이 넘긴다({@link
 * ProfanityValidationService#getActiveProfanityWordsWithSeverity}).
 *
 * <ul>
 *   <li>비교는 공백·특수문자를 지운 소문자 문장으로 한다(기본 우회 방지: "ㅅ ㅂ", "s.h.i.t").
 *   <li>LOW·MEDIUM — 그 단어만 {@code **} 로 가린다.
 *   <li>HIGH — 글 전체를 거절한다({@code rejected}, {@code content} 는 null).
 * </ul>
 */
public final class ProfanityMasker {

    public static final String MASK = "**";
    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]");

    private ProfanityMasker() {}

    public record Result(
            String content,
            boolean masked,
            boolean rejected,
            ProfanitySeverity maxSeverity,
            List<String> matchedWords) {
        public static Result clean(String content) {
            return new Result(content, false, false, null, List.of());
        }
    }

    /**
     * @param words 금칙어 → 심각도 이름(LOW/MEDIUM/HIGH, 모르는 값·null 은 MEDIUM)
     */
    public static Result moderate(String content, Map<String, String> words) {
        if (content == null || content.isBlank()) {
            return Result.clean(content);
        }
        if (words == null || words.isEmpty()) {
            return Result.clean(content);
        }
        String normalized = normalize(content);
        List<String> matched = new ArrayList<>();
        ProfanitySeverity max = null;
        String processed = content;
        for (Map.Entry<String, String> entry : words.entrySet()) {
            String word = entry.getKey();
            String normalizedWord = normalize(word);
            if (normalizedWord.isEmpty() || !normalized.contains(normalizedWord)) {
                continue;
            }
            ProfanitySeverity severity = parseSeverity(entry.getValue());
            matched.add(word);
            if (max == null || severity.ordinal() > max.ordinal()) {
                max = severity;
            }
            if (severity != ProfanitySeverity.HIGH) {
                processed = mask(processed, normalizedWord);
            }
        }
        if (matched.isEmpty()) {
            return Result.clean(content);
        }
        if (max == ProfanitySeverity.HIGH) {
            return new Result(null, false, true, max, matched);
        }
        return new Result(processed, !processed.equals(content), false, max, matched);
    }

    /** 소문자 + 글자·숫자만 */
    public static String normalize(String text) {
        return NON_ALNUM.matcher(text.toLowerCase(Locale.ROOT)).replaceAll("");
    }

    /** 원문에서 글자 사이 공백·특수문자를 허용하며 단어를 찾아 {@code **} 로 바꾼다 */
    public static String mask(String content, String normalizedWord) {
        StringBuilder regex = new StringBuilder();
        int[] codePoints = normalizedWord.codePoints().toArray();
        for (int i = 0; i < codePoints.length; i++) {
            regex.append(Pattern.quote(new String(Character.toChars(codePoints[i]))));
            if (i < codePoints.length - 1) {
                regex.append("[^\\p{L}\\p{N}]*");
            }
        }
        Pattern pattern =
                Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        Matcher matcher = pattern.matcher(content);
        return matcher.replaceAll(Matcher.quoteReplacement(MASK));
    }

    private static ProfanitySeverity parseSeverity(String raw) {
        try {
            return raw == null ? ProfanitySeverity.MEDIUM : ProfanitySeverity.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return ProfanitySeverity.MEDIUM;
        }
    }
}
