package io.pinkspider.leveluptogethermvp.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.guildservice.api.exception.GuildExceptionHandler;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * 길드 정원 초과(040104) 안내 문구 — 화면은 서버가 준 문구를 전역 오류 모달에 그대로 띄우므로 5개 언어 번들에 모두 있어야 한다. 예전(LUT-1005 이전)엔
 * 서버가 한국어 문구를 박은 {@code IllegalStateException} 을 던져 영어·일본어·아랍어·중국어 화면에도 한국어가 보였다.
 *
 * <p>실제 번들을 {@code MessageConfig} 와 같은 설정으로 읽어, 실제 {@code GuildExceptionHandler} 가 요청 언어별로 내는 응답을
 * 확인한다. 한국어 문구는 예전 문구와 글자 하나까지 같아야 한다(구 클라이언트 화면이 바뀌지 않게).
 */
class GuildFullMessageTest {

    private static ReloadableResourceBundleMessageSource messageSource() {
        ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
        source.setBasenames("classpath:i18n/errors");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        source.setUseCodeAsDefaultMessage(true);
        return source;
    }

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(
            value = {
                "ko|길드 인원이 가득 찼습니다.",
                "en|Guild is full.",
                "ja|ギルドの定員に達しています。",
                "ar|النقابة ممتلئة.",
                "zh|公会人数已满。"
            },
            delimiter = '|')
    @DisplayName("정원 초과는 400 040104 — 5개 언어 모두 그 언어의 문구로 나간다")
    void guildFull(String language, String expected) throws Exception {
        // LocaleInterceptor 가 Accept-Language 로 정해 두는 값과 같은 모양
        LocaleContextHolder.setLocale(Locale.forLanguageTag(language));
        GuildExceptionHandler handler = new GuildExceptionHandler(messageSource());

        ResponseEntity<Object> response = handler.handle(GuildCapacityException.guildFull());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        ApiResult<?> body = (ApiResult<?>) response.getBody();
        assertThat(body.getCode()).isEqualTo("040104");
        assertThat(body.getMessage()).isEqualTo(expected);
        assertThat(body.getValue()).isNull();
    }
}
