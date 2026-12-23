package io.pinkspider.leveluptogethermvp.guildservice.api.exception;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@DisplayName("GuildExceptionHandler 테스트 (LUT-962)")
class GuildExceptionHandlerTest {

    @Test
    @DisplayName("없음은 404, 거절은 400 — MessageSource 가 없으면 메시지 키 그대로, 세부 값이 없으면 value 도 없다")
    void statusByException() throws Exception {
        GuildExceptionHandler handler = new GuildExceptionHandler(null);

        ResponseEntity<Object> notFound = handler.handle(GuildCapacityException.guildNotFound());
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        ApiResult<?> notFoundBody = (ApiResult<?>) notFound.getBody();
        assertThat(notFoundBody.getCode()).isEqualTo("040101");
        assertThat(notFoundBody.getMessage()).isEqualTo("error.guild.not_found");
        assertThat(notFoundBody.getValue()).isNull();

        ResponseEntity<Object> outOfRange =
                handler.handle(GuildCapacityException.extraOutOfRange(500));
        assertThat(outOfRange.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        ApiResult<?> outOfRangeBody = (ApiResult<?>) outOfRange.getBody();
        assertThat(outOfRangeBody.getCode()).isEqualTo("040102");
        assertThat(outOfRangeBody.getMessage())
                .isEqualTo("error.guild.extra_max_members.out_of_range");
        assertThat(outOfRangeBody.getValue())
                .isEqualTo(Map.of("min_extra_max_members", 0, "max_extra_max_members", 500));
    }

    @Test
    @DisplayName("MessageSource 가 있으면 현지화 문구에 숫자를 채운다 — 지금 길드원 수를 문구로 알 수 있다")
    void localizedWithArgs() throws Exception {
        StaticMessageSource ms = new StaticMessageSource();
        ms.addMessage(
                "error.guild.extra_max_members.below_member_count",
                Locale.KOREAN,
                "지금 길드원이 {0}명이라 정원을 {1}명으로 할 수 없습니다. 추가 정원을 {2} 이상으로 정해 주세요.");
        LocaleContextHolder.setLocale(Locale.KOREAN);
        try {
            GuildExceptionHandler handler = new GuildExceptionHandler(ms);

            ResponseEntity<Object> res =
                    handler.handle(GuildCapacityException.belowMemberCount(1234, 10, 4));

            assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            ApiResult<?> body = (ApiResult<?>) res.getBody();
            assertThat(body.getCode()).isEqualTo("040103");
            // 숫자는 문자열 인자라 자릿수 구분 기호(1,234)가 붙지 않는다
            assertThat(body.getMessage())
                    .isEqualTo("지금 길드원이 1234명이라 정원을 14명으로 할 수 없습니다. 추가 정원을 1224 이상으로 정해 주세요.");
            assertThat(body.getValue())
                    .isEqualTo(
                            Map.of(
                                    "current_member_count", 1234,
                                    "level_max_members", 10,
                                    "requested_max_members", 14,
                                    "min_extra_max_members", 1224));
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    @DisplayName("정원 초과(040104)는 400 — 요청 언어의 문구로 나가고 value 는 없다")
    void guildFullInRequestLanguage() throws Exception {
        StaticMessageSource ms = new StaticMessageSource();
        ms.addMessage("error.guild.full", Locale.KOREAN, "길드 인원이 가득 찼습니다.");
        ms.addMessage("error.guild.full", Locale.ENGLISH, "Guild is full.");
        GuildExceptionHandler handler = new GuildExceptionHandler(ms);
        try {
            LocaleContextHolder.setLocale(Locale.ENGLISH);
            ResponseEntity<Object> english = handler.handle(GuildCapacityException.guildFull());

            assertThat(english.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            ApiResult<?> englishBody = (ApiResult<?>) english.getBody();
            assertThat(englishBody.getCode()).isEqualTo("040104");
            assertThat(englishBody.getMessage()).isEqualTo("Guild is full.");
            assertThat(englishBody.getValue()).isNull();

            LocaleContextHolder.setLocale(Locale.KOREAN);
            ResponseEntity<Object> korean = handler.handle(GuildCapacityException.guildFull());

            // 한국어 문구는 예전(IllegalStateException 문구 그대로)과 같다
            assertThat(((ApiResult<?>) korean.getBody()).getMessage()).isEqualTo("길드 인원이 가득 찼습니다.");
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }
}
