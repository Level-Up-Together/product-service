package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.MyAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.PublicAvatarResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.UserAvatarSaveRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 아바타 조회·저장(로그인 필요)과 남의 아바타 조회(비로그인 허용 — SecurityConfig 의 GET permitAll 과 짝). 거절은 {@code
 * AvatarExceptionHandler} 가 4xx {@code 12114x} 로 응답한다.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class UserAvatarController {

    private final UserAvatarService userAvatarService;

    /** 내 아바타 — 저장한 구성·그릴 그림 + 입을 수 있는 부위·기본 구성·고를 수 있는 색 */
    @GetMapping("/avatar/me")
    public ApiResult<MyAvatarResponse> getMine(
            @CurrentUser String userId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        return ApiResult.<MyAvatarResponse>builder()
                .value(userAvatarService.getMine(userId, acceptLanguage))
                .build();
    }

    /** 내 아바타 저장 — 통째로. 응답은 조회와 같은 모양(저장 뒤 상태) */
    @PutMapping("/avatar/me")
    public ApiResult<MyAvatarResponse> save(
            @CurrentUser String userId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @Valid @RequestBody UserAvatarSaveRequest request) {
        return ApiResult.<MyAvatarResponse>builder()
                .value(userAvatarService.save(userId, request, acceptLanguage))
                .build();
    }

    /** 남의 아바타 — 그릴 것만. 아바타가 없는 유저·내가 차단한 유저는 configured: false (200) */
    @GetMapping("/avatars/{userId}")
    public ApiResult<PublicAvatarResponse> getPublic(
            @CurrentUser(required = false) String viewerId, @PathVariable String userId) {
        return ApiResult.<PublicAvatarResponse>builder()
                .value(userAvatarService.getPublic(viewerId, userId))
                .build();
    }
}
