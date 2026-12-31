package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarLevelRewardBackfillService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarLevelRewardBackfillResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 아바타 레벨 보상 내부 API — 이미 그 레벨을 넘은 유저에게 레벨 획득 부위를 채운다. 운영자가 배포 뒤 한 번 부른다(서버 기동 때 자동 실행 없음). 알림은 보내지
 * 않는다.
 */
@RestController
@RequestMapping("/api/internal/avatar/level-rewards")
@RequiredArgsConstructor
public class AvatarLevelRewardInternalController {

    private final AvatarLevelRewardBackfillService backfillService;

    /** 이미 넘은 유저 채우기 — 요청 한 번에 끝까지 돈다. 다시 불러도 같은 결과다(받은 유저·부위 수 0) */
    @PostMapping("/backfill")
    public ApiResult<AvatarLevelRewardBackfillResponse> backfill() {
        return ApiResult.<AvatarLevelRewardBackfillResponse>builder()
                .value(backfillService.backfill())
                .build();
    }
}
