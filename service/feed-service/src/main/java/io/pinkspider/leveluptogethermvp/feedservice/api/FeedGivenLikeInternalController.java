package io.pinkspider.leveluptogethermvp.feedservice.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.admin.FeedGivenLikeBackfillResponse;
import io.pinkspider.leveluptogethermvp.feedservice.application.FeedGivenLikeBackfillService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-890: 업적 "좋아요 주기" 내부 API — 운영자 수동 실행용 (어드민 화면 없음, {@code /api/internal/**} 키 인증).
 *
 * <p>백필은 서버 기동 때 자동으로 돌지 않는다. 배포 뒤 운영자가 한 번 부른다(여러 번 불러도 결과가 같다).
 */
@RestController
@RequestMapping("/api/internal/feeds/given-likes")
@RequiredArgsConstructor
public class FeedGivenLikeInternalController {

    private final FeedGivenLikeBackfillService backfillService;

    /** 지금 켜져 있는 피드 좋아요·댓글 좋아요(내 것 제외)로 기록·누적 수를 채운다. 업적 판정·알림 없음 */
    @PostMapping("/backfill")
    public ApiResult<FeedGivenLikeBackfillResponse> backfill() {
        return ApiResult.<FeedGivenLikeBackfillResponse>builder()
                .value(backfillService.backfill())
                .build();
    }
}
