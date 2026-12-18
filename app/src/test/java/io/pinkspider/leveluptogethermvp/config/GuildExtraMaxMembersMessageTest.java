package io.pinkspider.leveluptogethermvp.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

/**
 * LUT-962: 길드 추가 정원 설정 거절 문구 — 어드민 화면은 서버가 준 문구를 그대로 보여 주므로 숫자(범위·지금 길드원 수)가 문구 안에 들어가야 한다. 5개 언어
 * 번들을 실제 {@code MessageConfig} 와 같은 설정으로, 예외가 실제로 넘기는 인자로 렌더링해 확인한다.
 *
 * <p>인자는 <b>문자열</b>이다 — 숫자로 넘기면 MessageFormat 이 언어에 따라 자릿수 구분 기호("1,234")·아랍 숫자로 바꾼다.
 */
class GuildExtraMaxMembersMessageTest {

    private static ReloadableResourceBundleMessageSource messageSource() {
        ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
        source.setBasenames("classpath:i18n/errors");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        source.setUseCodeAsDefaultMessage(true);
        return source;
    }

    private static String render(GuildCapacityException e, String language) {
        return messageSource()
                .getMessage(e.getMessage(), e.getMessageArgs(), Locale.forLanguageTag(language));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(
            value = {
                "ko|추가 정원은 0에서 500 사이의 숫자로 정해 주세요.",
                "en|Extra capacity must be a number from 0 to 500.",
                "ja|追加定員は0から500までの数字で指定してください。",
                "ar|يجب أن تكون السعة الإضافية رقمًا بين 0 و500.",
                "zh|额外名额请设置为 0 到 500 之间的数字。"
            },
            delimiter = '|')
    @DisplayName("범위 밖(040102) 문구는 5개 언어 모두 하한·상한을 보여 준다")
    void outOfRange(String language, String expected) {
        assertThat(render(GuildCapacityException.extraOutOfRange(500), language))
                .isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(
            value = {
                "ko|지금 길드원이 1234명이라 정원을 14명으로 할 수 없습니다. 추가 정원을 1224 이상으로 정해 주세요.",
                "en|This guild has 1234 members now, so its capacity cannot be set to 14. Set the"
                        + " extra capacity to 1224 or more.",
                "ja|現在のギルドメンバーは1234人のため、定員を14人にすることはできません。追加定員を1224以上にしてください。",
                "ar|تضم النقابة الآن 1234 عضوًا، لذلك لا يمكن جعل السعة 14. يرجى تعيين السعة"
                        + " الإضافية إلى 1224 أو أكثر.",
                "zh|该公会现有 1234 名成员，无法将名额上限设为 14 人。请将额外名额设为 1224 或以上。"
            },
            delimiter = '|')
    @DisplayName("길드원 수보다 작은 정원(040103) 문구는 5개 언어 모두 지금 길드원 수·요청 정원·가장 작은 추가 정원을 보여 준다")
    void belowMemberCount(String language, String expected) {
        assertThat(render(GuildCapacityException.belowMemberCount(1234, 10, 4), language))
                .isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0}: 길드 없음 문구가 있다")
    @CsvSource({"ko", "en", "ja", "ar", "zh"})
    @DisplayName("길드 없음(040101) 문구는 5개 언어 모두 번들에 있다")
    void guildNotFound(String language) {
        GuildCapacityException e = GuildCapacityException.guildNotFound();

        assertThat(render(e, language)).isNotBlank().isNotEqualTo(e.getMessage());
    }
}
