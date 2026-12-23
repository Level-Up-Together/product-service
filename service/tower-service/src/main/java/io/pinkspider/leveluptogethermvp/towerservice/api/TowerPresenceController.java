package io.pinkspider.leveluptogethermvp.towerservice.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.towerservice.application.TowerMissionTranslationService;
import io.pinkspider.leveluptogethermvp.towerservice.application.TowerPresenceQueryService;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerMissionTranslationResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerPresenceSnapshotResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-631: 입장 스냅샷. 비로그인 허용 GET(방문객은 {@code visitor_key} 쿼리) — 그 방의 점유자가 아니면 403 {@code 150205}.
 * 클라이언트는 토픽 구독·join 뒤에 부른다(사이 이벤트는 upsert 로 흡수).
 *
 * <p>LUT-1006: '미션 중' 카드의 미션 이름 번역 조회 — 같은 권한(그 방의 점유자만, 방문객은 {@code visitor_key}). 스냅샷·브로드캐스트의 이름은
 * 방 전체에 같은 값이 나가므로, 화면이 보이는 점유자의 번역만 따로 조회한다.
 */
@RestController
@RequestMapping("/api/v1/tower")
@RequiredArgsConstructor
public class TowerPresenceController {

    private final TowerPresenceQueryService presenceQueryService;
    private final TowerMissionTranslationService missionTranslationService;

    @GetMapping("/instances/{instanceId}/presence")
    public ApiResult<TowerPresenceSnapshotResponse> snapshot(
            @CurrentUser(required = false) String userId,
            @PathVariable Long instanceId,
            @RequestParam(name = "visitor_key", required = false) String visitorKey) {
        return ApiResult.<TowerPresenceSnapshotResponse>builder()
                .value(presenceQueryService.snapshot(instanceId, userId, visitorKey))
                .build();
    }

    /**
     * LUT-1006: 다른 사람의 '미션 중' 카드 이름을 읽는 사람 언어로. {@code occupant_ids} = 쉼표로 구분한 점유자 ID 1~50개 — 형식이
     * 틀리면 400 {@code 150211}(스프링의 값 변환 오류는 플랫폼이 500 으로 내므로 문자열로 받아 직접 읽는다). 번역할 것이 없는 점유자는 그 항목만
     * 빠진다.
     */
    @GetMapping("/instances/{instanceId}/mission-translations")
    public ApiResult<TowerMissionTranslationResponse> missionTranslations(
            @CurrentUser(required = false) String userId,
            @PathVariable Long instanceId,
            @RequestParam(name = "occupant_ids", required = false) String occupantIds,
            @RequestParam(name = "visitor_key", required = false) String visitorKey,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        return ApiResult.<TowerMissionTranslationResponse>builder()
                .value(
                        missionTranslationService.translate(
                                instanceId, userId, visitorKey, occupantIds, acceptLanguage))
                .build();
    }
}
