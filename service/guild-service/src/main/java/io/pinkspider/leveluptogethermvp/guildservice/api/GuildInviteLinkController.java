package io.pinkspider.leveluptogethermvp.guildservice.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildInviteLinkService;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteJoinResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInviteLinkResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildInvitePreviewResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 길드 초대 링크 API 컨트롤러 (LUT-519).
 *
 * <p>길드당 1개·불변 코드 기반 초대 링크. 미리보기 GET 만 비로그인 허용({@code SecurityConfig}), 링크 조회와 참여는 인증이 필요하다.
 *
 * <p>공개 + 승인 가입 길드는 링크로 참여해도 바로 가입되지 않고 승인 대기 신청이 만들어진다 — 세 응답이 그 사실을 싣는다(조회·미리보기 {@code
 * requires_approval}, 참여 {@code status}).
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class GuildInviteLinkController {

    private final GuildInviteLinkService guildInviteLinkService;

    /**
     * 길드 초대 링크 조회 (길드원 전용, 없으면 지연 발급) GET /api/v1/guilds/{guildId}/invite-link
     *
     * <p>{@code requires_approval} = 이 링크로 온 사람이 마스터 승인을 거치는가.
     */
    @GetMapping("/guilds/{guildId}/invite-link")
    public ResponseEntity<ApiResult<GuildInviteLinkResponse>> getInviteLink(
            @PathVariable Long guildId, @CurrentUser String userId) {

        GuildInviteLinkResponse response =
                guildInviteLinkService.getOrCreateInviteLink(guildId, userId);
        return ResponseEntity.ok(
                ApiResult.<GuildInviteLinkResponse>builder().value(response).build());
    }

    /**
     * 초대 링크 미리보기 (비로그인 허용) GET /api/v1/guild-invite-links/{code}
     *
     * <p>길드 이름·소개 번역({@code guild.translation})은 읽는 사람 언어로 싣는다 — 비로그인도 같다. {@code
     * requires_approval} (참여하면 승인 대기가 되는가)·{@code join_request_pending}(로그인한 내가 이미 대기 중인가)은 늘 싣는다.
     */
    @GetMapping("/guild-invite-links/{code}")
    public ResponseEntity<ApiResult<GuildInvitePreviewResponse>> getPreview(
            @PathVariable String code,
            @CurrentUser(required = false) String userId,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {

        GuildInvitePreviewResponse response =
                guildInviteLinkService.getPreview(code, userId, acceptLanguage);
        return ResponseEntity.ok(
                ApiResult.<GuildInvitePreviewResponse>builder().value(response).build());
    }

    /**
     * 초대 링크로 참여 (인증 필요, 멱등) POST /api/v1/guild-invite-links/{code}/join
     *
     * <p>{@code status}: {@code JOINED}(바로 가입됐거나 이미 길드원) / {@code PENDING}(승인 대기 — {@code
     * join_request_id} 가 그 신청).
     */
    @PostMapping("/guild-invite-links/{code}/join")
    public ResponseEntity<ApiResult<GuildInviteJoinResponse>> join(
            @PathVariable String code, @CurrentUser String userId) {

        GuildInviteJoinResponse response = guildInviteLinkService.join(code, userId);
        return ResponseEntity.ok(
                ApiResult.<GuildInviteJoinResponse>builder().value(response).build());
    }
}
