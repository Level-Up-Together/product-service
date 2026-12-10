package io.pinkspider.leveluptogethermvp.feedservice.api.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.leveluptogethermvp.feedservice.domain.exception.FeedAccessDeniedException;
import io.pinkspider.leveluptogethermvp.feedservice.domain.exception.FeedNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

@DisplayName("FeedExceptionHandler (LUT-954 없는 피드 404 · 볼 수 없는 피드 403)")
class FeedExceptionHandlerTest {

    @Test
    @DisplayName("없는 피드 → 404 + 000600 + 현지화 메시지")
    void notFound_404_localized() {
        FeedExceptionHandler handler = new FeedExceptionHandler();
        MessageSource messageSource = mock(MessageSource.class);
        when(messageSource.getMessage(
                        eq("error.feed.not_found"), isNull(), eq("error.feed.not_found"), any()))
                .thenReturn("피드를 찾을 수 없습니다.");
        ReflectionTestUtils.setField(handler, "messageSource", messageSource);

        ResponseEntity<Object> res = handler.handleNotFound(new FeedNotFoundException());

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        ApiResult<?> body = (ApiResult<?>) res.getBody();
        assertThat(body.getCode()).isEqualTo("000600");
        assertThat(body.getMessage()).isEqualTo("피드를 찾을 수 없습니다.");
    }

    @Test
    @DisplayName("볼 수 없는 피드 → 403 + 000720. MessageSource 가 없으면 키를 그대로 돌려준다")
    void accessDenied_403_withoutMessageSource() {
        FeedExceptionHandler handler = new FeedExceptionHandler();

        ResponseEntity<Object> res = handler.handleAccessDenied(new FeedAccessDeniedException());

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ApiResult<?> body = (ApiResult<?>) res.getBody();
        assertThat(body.getCode()).isEqualTo("000720");
        assertThat(body.getMessage()).isEqualTo("error.feed.access_denied");
    }

    @Test
    @DisplayName("두 예외는 CustomException 이다 — 예전처럼 CustomException 으로 잡던 코드가 그대로 동작한다")
    void exceptions_areCustomException() {
        assertThat(new FeedNotFoundException()).isInstanceOf(CustomException.class);
        assertThat(new FeedAccessDeniedException()).isInstanceOf(CustomException.class);
    }
}
