package io.pinkspider.global.translation;

import java.util.concurrent.Executor;

/**
 * LUT-895: 이 요청의 {@value ContentLocaleResolver#HEADER}(기기·브라우저 언어) — {@code LocaleContextHolder}(화면
 * 언어)와 짝이다. {@code LocaleInterceptor} 가 요청 처음에 담고 끝에 비운다.
 *
 * <p>사용자 글을 번역하는 곳은 대상 언어를 {@link #targetLocale(String)} 한 곳에서 정한다 — 피드·피드 댓글·길드 글·길드 댓글·길드·미션·채팅
 * 묶음 번역. 화면 문구(카테고리명·칭호 등)는 여기 값을 쓰지 않고 지금처럼 {@code Accept-Language} 다.
 *
 * <p>값이 스레드에 묶여 있어 다른 스레드에서 번역하면 보이지 않는다 — BFF 처럼 실행기(executor)로 나눠 조회하는 곳은 그 실행기를 {@link
 * #propagating(Executor)} 로 감싼다(맡길 때의 값을 작업 스레드에 옮긴다). 값이 없으면 {@code Accept-Language} 로 번역할 뿐 오류는
 * 없다.
 */
public final class ContentLocaleContextHolder {

    /** 정규화된 기기·브라우저 언어 (없거나 무효면 비어 있음) */
    private static final ThreadLocal<String> REQUESTED = new ThreadLocal<>();

    private ContentLocaleContextHolder() {}

    /** {@value ContentLocaleResolver#HEADER} 헤더 값을 정규화해 담는다 — 없거나 무효면 비운다 */
    public static void setFromHeader(String headerValue) {
        set(ContentLocaleResolver.normalize(headerValue));
    }

    /** 정규화된 기기·브라우저 언어 (없으면 null) */
    public static String getRequested() {
        return REQUESTED.get();
    }

    public static void reset() {
        REQUESTED.remove();
    }

    /**
     * 사용자 글 번역 대상 언어 — 이 요청의 유효한 {@value ContentLocaleResolver#HEADER}, 없으면 {@code Accept-Language}
     * 의 기본 언어 5개 중 하나(모르면 영어, 화면 언어 중국어(간체)는 {@code zh-CN} — LUT-918).
     *
     * @param acceptLanguage {@code Accept-Language} 헤더 값 또는 이미 고른 기본 언어 코드
     */
    public static String targetLocale(String acceptLanguage) {
        return ContentLocaleResolver.resolve(REQUESTED.get(), acceptLanguage);
    }

    /** 작업을 맡기는 스레드의 값을 작업 스레드로 옮기는 실행기. 작업이 끝나면 작업 스레드의 원래 값을 되돌린다(같은 스레드에서 바로 실행하는 실행기여도 안전). */
    public static Executor propagating(Executor delegate) {
        return task -> {
            String captured = REQUESTED.get();
            delegate.execute(
                    () -> {
                        String previous = REQUESTED.get();
                        set(captured);
                        try {
                            task.run();
                        } finally {
                            set(previous);
                        }
                    });
        };
    }

    private static void set(String normalized) {
        if (normalized == null) {
            REQUESTED.remove();
        } else {
            REQUESTED.set(normalized);
        }
    }
}
