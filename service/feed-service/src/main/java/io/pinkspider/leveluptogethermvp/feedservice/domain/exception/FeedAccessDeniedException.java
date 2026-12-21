package io.pinkspider.leveluptogethermvp.feedservice.domain.exception;

import io.pinkspider.global.api.ApiStatus;
import io.pinkspider.global.exception.CustomException;

/**
 * LUT-954: 볼 수 없는 피드(친구·길드 공개 피드를 권한 없는 사람·비로그인이 열 때). {@link
 * io.pinkspider.leveluptogethermvp.feedservice.api.exception.FeedExceptionHandler} 가 403 으로 응답한다.
 *
 * <p>본문의 {@code code}(000720)·{@code message}(error.feed.access_denied)는 예전과 같다.
 */
public class FeedAccessDeniedException extends CustomException {

    public FeedAccessDeniedException() {
        super(ApiStatus.INVALID_ACCESS.getResultCode(), "error.feed.access_denied");
    }
}
