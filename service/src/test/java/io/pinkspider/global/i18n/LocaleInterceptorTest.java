package io.pinkspider.global.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@DisplayName("LocaleInterceptor — 화면 언어(Accept-Language)·사용자 글 번역 언어(X-Content-Language)")
class LocaleInterceptorTest {

    private final LocaleInterceptor interceptor = new LocaleInterceptor();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
        ContentLocaleContextHolder.reset();
    }

    private static MockHttpServletRequest request(String acceptLanguage, String contentLanguage) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/feeds/public");
        if (acceptLanguage != null) {
            request.addHeader("Accept-Language", acceptLanguage);
        }
        if (contentLanguage != null) {
            request.addHeader("X-Content-Language", contentLanguage);
        }
        return request;
    }

    @Test
    @DisplayName("LUT-895: 화면 언어는 Accept-Language, 사용자 글 번역은 X-Content-Language — 끝나면 둘 다 비운다")
    void setsBothAndResets() {
        interceptor.preHandle(request("en", "es-MX"), response, new Object());

        assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.forLanguageTag("en"));
        assertThat(ContentLocaleContextHolder.getRequested()).isEqualTo("es");
        assertThat(ContentLocaleContextHolder.targetLocale("en")).isEqualTo("es");

        interceptor.afterCompletion(request("en", "es-MX"), response, new Object(), null);

        assertThat(ContentLocaleContextHolder.getRequested()).isNull();
    }

    @Test
    @DisplayName("헤더가 없거나 무효면 지금처럼 Accept-Language 로 번역 — 같은 스레드의 이전 요청 값이 남지 않는다")
    void missingHeaderClearsPreviousValue() {
        ContentLocaleContextHolder.setFromHeader("zh-TW");

        interceptor.preHandle(request("ko-KR,ko;q=0.9", null), response, new Object());
        assertThat(ContentLocaleContextHolder.getRequested()).isNull();
        assertThat(ContentLocaleContextHolder.targetLocale("ko")).isEqualTo("ko");

        interceptor.preHandle(request("ja", "../"), response, new Object());
        assertThat(ContentLocaleContextHolder.getRequested()).isNull();
        assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.forLanguageTag("ja"));
    }
}
