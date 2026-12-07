package io.pinkspider.leveluptogethermvp.missionservice.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionSourceLocaleBackfillService;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionSourceLocaleBackfillResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-894: 미션 원문 언어 내부 API — 운영자 수동 실행용 (어드민 화면 없음, {@code /api/internal/**} 키 인증).
 *
 * <p>백필은 서버 기동 때 자동으로 돌지 않는다. 배포 뒤 운영자가 한 번 부른다(여러 번 불러도 결과가 같다).
 */
@RestController
@RequestMapping("/api/internal/missions/source-locale")
@RequiredArgsConstructor
public class MissionSourceLocaleInternalController {

    private final MissionSourceLocaleBackfillService backfillService;

    /** 원문 언어가 비어 있는 미션을 문자 종류로 판정해 채운다 (판정할 수 없는 미션은 그대로) */
    @PostMapping("/backfill")
    public ApiResult<MissionSourceLocaleBackfillResponse> backfill() {
        return ApiResult.<MissionSourceLocaleBackfillResponse>builder()
                .value(backfillService.backfill())
                .build();
    }
}
