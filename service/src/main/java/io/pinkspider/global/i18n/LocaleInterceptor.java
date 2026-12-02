package io.pinkspider.global.i18n;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.ContentLocaleResolver;
import io.pinkspider.global.translation.enums.SupportedLocale;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Accept-Language 헤더에서 locale을 추출하여 LocaleContextHolder에 설정. Phase 2 이후 JWT에서 유저의 preferredLocale을
 * 읽는 방식으로 확장 가능.
 *
 * <p>LUT-895: {@code X-Content-Language}(4개 언어 밖 기기·브라우저 언어)를 {@link ContentLocaleContextHolder} 에
 * 담는다 — 사용자 글 번역 대상 언어로만 쓰고, 화면 문구 언어는 그대로 Accept-Language 다.
 */
@Component
public class LocaleInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        String acceptLanguage = request.getHeader("Accept-Language");
        String langCode = SupportedLocale.extractLanguageCode(acceptLanguage);
        LocaleContextHolder.setLocale(Locale.forLanguageTag(langCode));
        ContentLocaleContextHolder.setFromHeader(request.getHeader(ContentLocaleResolver.HEADER));
        return true;
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            Exception ex) {
        LocaleContextHolder.resetLocaleContext();
        ContentLocaleContextHolder.reset();
    }
}
