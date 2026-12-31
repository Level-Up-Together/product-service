package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPaletteAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteListResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteReplaceRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin 내부 API — 아바타 색 목록(유저가 고를 수 있는 색, 지금은 피부색). 인증 불필요(SecurityConfig 에서 /api/internal/**
 * permitAll — InternalApiKeyFilter 가 방어). 거절은 {@code AvatarExceptionHandler} 가 4xx {@code 12113x} 로
 * 응답한다.
 */
@RestController
@RequestMapping("/api/internal/avatar/palettes")
@RequiredArgsConstructor
public class AvatarPaletteAdminInternalController {

    private final AvatarPaletteAdminService avatarPaletteAdminService;

    /** 모든 종류의 색 목록 — 쓰지 않는 종류도 빈 배열로 나간다. 캐시에 담지 않는다 */
    @GetMapping
    public ApiResult<AvatarPaletteListResponse> list() {
        return ApiResult.<AvatarPaletteListResponse>builder()
                .value(avatarPaletteAdminService.list())
                .build();
    }

    /** 한 종류의 목록을 보낸 것으로 통째로 바꾼다. 응답은 조회와 같은 모양(저장 뒤 상태) */
    @PutMapping
    public ApiResult<AvatarPaletteListResponse> replace(
            @Valid @RequestBody AvatarPaletteReplaceRequest request) {
        return ApiResult.<AvatarPaletteListResponse>builder()
                .value(avatarPaletteAdminService.replace(request))
                .build();
    }
}
