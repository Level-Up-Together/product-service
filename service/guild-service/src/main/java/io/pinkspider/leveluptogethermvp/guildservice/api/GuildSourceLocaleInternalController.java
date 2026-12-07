package io.pinkspider.leveluptogethermvp.guildservice.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildSourceLocaleBackfillService;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildSourceLocaleBackfillResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-892: 길드 원문 언어 내부 API — 운영자 수동 실행용 (어드민 화면 없음, {@code /api/internal/**} 키 인증).
 *
 * <p>백필은 서버 기동 때 자동으로 돌지 않는다. 배포 뒤 운영자가 한 번 부른다(여러 번 불러도 결과가 같다).
 */
@RestController
@RequestMapping("/api/internal/guilds/source-locale")
@RequiredArgsConstructor
public class GuildSourceLocaleInternalController {

    private final GuildSourceLocaleBackfillService backfillService;

    /** 원문 언어가 비어 있는 길드(LUT-894)·길드 글·길드 댓글을 문자 종류로 판정해 채운다 (판정할 수 없는 글은 그대로) */
    @PostMapping("/backfill")
    public ApiResult<GuildSourceLocaleBackfillResponse> backfill() {
        return ApiResult.<GuildSourceLocaleBackfillResponse>builder()
                .value(backfillService.backfill())
                .build();
    }
}
