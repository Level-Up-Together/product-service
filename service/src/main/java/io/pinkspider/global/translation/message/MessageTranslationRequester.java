package io.pinkspider.global.translation.message;

import org.springframework.lang.Nullable;

/**
 * LUT-894: 묶음 번역을 요청한 사람 — 로그인 유저 또는 탑 방문객(서버가 발급한 {@code visitor_key}). 권한은 메시지 종류별 {@link
 * MessageTranslationSource} 가 본다.
 */
public record MessageTranslationRequester(@Nullable String userId, @Nullable String visitorKey) {

    public boolean isLoggedIn() {
        return userId != null && !userId.isBlank();
    }
}
