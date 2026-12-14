package io.pinkspider.leveluptogethermvp.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

/**
 * 출석 응답 {@code bonus_reasons} 문구 — 예전엔 서버가 한국어 문장("3일 연속 출석 보너스!")을 코드에 박아 내려서 다른 언어 화면의 출석 모달에
 * 한국어가 섞였다. 5개 언어 번들을 실제 {@code MessageConfig} 와 같은 설정으로 렌더링해 문장과 숫자 표기를 확인한다.
 *
 * <p>경험치는 서비스가 <b>문자열</b>로 넘긴다 — 숫자로 넘기면 MessageFormat 이 언어에 따라 자릿수 구분 기호("1,000")·아랍 숫자("١٠")로
 * 바꾼다.
 */
class AttendanceBonusMessageTest {

    private static final String KEY = "attendance.bonus.streak";

    private static ReloadableResourceBundleMessageSource messageSource() {
        ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
        source.setBasenames("classpath:i18n/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        source.setUseCodeAsDefaultMessage(true);
        return source;
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(
            value = {
                "ko|연속 출석 보너스 +10 EXP",
                "en|Streak bonus +10 EXP",
                "ja|連続出席ボーナス +10 EXP",
                "ar|مكافأة الحضور المتتالي +10 EXP",
                "zh|连续签到奖励 +10 EXP"
            },
            delimiter = '|')
    @DisplayName("연속 출석 보너스 문구는 5개 언어 모두 보너스 경험치를 서양 숫자로 보여 준다")
    void rendersBonusExpInEveryLanguage(String language, String expected) {
        String rendered =
                messageSource()
                        .getMessage(KEY, new Object[] {"10"}, Locale.forLanguageTag(language));

        assertThat(rendered).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0}: 1000 은 자릿수 구분 기호 없이 그대로")
    @CsvSource({"ko", "en", "ja", "ar", "zh"})
    @DisplayName("큰 보너스도 숫자를 바꾸지 않는다")
    void keepsDigitsAsGiven(String language) {
        String rendered =
                messageSource()
                        .getMessage(KEY, new Object[] {"1000"}, Locale.forLanguageTag(language));

        assertThat(rendered).contains("+1000 EXP").doesNotContain("{0}").isNotEqualTo(KEY);
    }
}
