package io.pinkspider.leveluptogethermvp.feedservice.domain.exception;

import io.pinkspider.global.api.ApiStatus;
import io.pinkspider.global.exception.CustomException;

/**
 * LUT-954: 피드가 없다(삭제됐거나 없는 ID). {@link
 * io.pinkspider.leveluptogethermvp.feedservice.api.exception.FeedExceptionHandler} 가 404 로 응답한다.
 *
 * <p>예전엔 일반 {@code CustomException} 이라 플랫폼 처리기가 500 으로 냈고, 웹은 "없는 글"과 서버 오류를 구분하지 못했다. 본문의 {@code
 * code}(000600)·{@code message}(error.feed.not_found)는 예전과 같다 — 코드를 보던 클라이언트는 그대로 동작한다.
 */
public class FeedNotFoundException extends CustomException {

    public FeedNotFoundException() {
        super(ApiStatus.CLIENT_ERROR.getResultCode(), "error.feed.not_found");
    }
}
