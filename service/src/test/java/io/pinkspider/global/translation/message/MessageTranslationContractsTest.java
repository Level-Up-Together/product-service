package io.pinkspider.global.translation.message;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.translation.enums.ContentType;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("묶음 번역 공용 계약 — 종류·요청자·숫자 ID·거절 (LUT-894)")
class MessageTranslationContractsTest {

    @Test
    @DisplayName("채팅 종류마다 번역 캐시 구분자가 따로 있다")
    void typeContentTypes() {
        assertThat(MessageTranslationType.GUILD_CHAT.getContentType())
                .isEqualTo(ContentType.GUILD_CHAT);
        assertThat(MessageTranslationType.DM.getContentType()).isEqualTo(ContentType.DM);
        assertThat(MessageTranslationType.TOWER_CHAT.getContentType())
                .isEqualTo(ContentType.TOWER_CHAT);
    }

    @Test
    @DisplayName("로그인 여부 — userId 가 비어 있으면 비로그인(방문객)")
    void requesterLoggedIn() {
        assertThat(new MessageTranslationRequester("user-1", null).isLoggedIn()).isTrue();
        assertThat(new MessageTranslationRequester(null, "key").isLoggedIn()).isFalse();
        assertThat(new MessageTranslationRequester("  ", null).isLoggedIn()).isFalse();
    }

    @Test
    @DisplayName("숫자 ID 만 골라낸다 — 앞뒤 공백은 허용, 숫자가 아니면 빠진다")
    void numericIds() {
        assertThat(MessageTranslationSource.numericIds(List.of("12", " 34 ", "abc", "9e9", "")))
                .containsExactly(12L, 34L);
    }

    @Test
    @DisplayName("거절 — 400 000201 · 401 000202 · 403 000203 과 문구 키")
    void exceptions() {
        MessageTranslationException invalid = MessageTranslationException.invalidRequest();
        assertThat(invalid.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getCode()).isEqualTo("000201");
        assertThat(invalid.getMessageKey()).isEqualTo("error.translation.invalid_request");

        MessageTranslationException login = MessageTranslationException.loginRequired();
        assertThat(login.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(login.getCode()).isEqualTo("000202");
        assertThat(login.getMessage()).isEqualTo("error.translation.login_required");

        MessageTranslationException forbidden = MessageTranslationException.forbidden();
        assertThat(forbidden.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forbidden.getCode()).isEqualTo("000203");
    }
}
