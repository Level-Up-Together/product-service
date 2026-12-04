package io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.policy;

import java.util.Locale;
import java.util.Set;

/**
 * LUT-904: 닉네임 옆 국기용 국가 코드 규칙 — ISO 3166-1 alpha-2 대문자 두 글자, {@link Locale#getISOCountries()} 에 있는
 * 값만 받는다. 요청 값은 앞뒤 공백을 지우고 대문자로 바꿔 받는다(소문자 "kr" = "KR"). 비었거나 공백뿐이면 "국가 없음"(null).
 */
public final class CountryCodePolicy {

    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());

    private CountryCodePolicy() {}

    /**
     * 요청 값 → 비교·저장할 값. null·빈 값 = null(국가 지움), 그 밖은 공백 제거 + 대문자. 목록에 있는지는 {@link #isKnown} 으로 본다
     */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.strip().toUpperCase(Locale.ROOT);
    }

    /** ISO 3166-1 alpha-2 목록에 있는 대문자 두 글자인가 */
    public static boolean isKnown(String code) {
        return code != null && ISO_COUNTRIES.contains(code);
    }
}
