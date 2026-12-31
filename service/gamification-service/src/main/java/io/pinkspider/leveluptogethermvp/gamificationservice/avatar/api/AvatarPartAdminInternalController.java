package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartImageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin 내부 API — 아바타 아이템(부위) 등록·수정·판매 상태와 그림 올리기. 인증 불필요(SecurityConfig 에서 /api/internal/**
 * permitAll — InternalApiKeyFilter 가 방어). 거절은 {@code AvatarExceptionHandler} 가 4xx {@code 1211xx} 로
 * 응답한다.
 */
@RestController
@RequestMapping("/api/internal/avatar/parts")
@RequiredArgsConstructor
public class AvatarPartAdminInternalController {

    private final AvatarPartAdminService avatarPartAdminService;
    private final AvatarPartImageService avatarPartImageService;

    /** 목록 — 부위·판매 상태로 거르고 이름(5개 언어)으로 찾는다. 정렬은 부위 → 정렬 순서 → ID. 캐시에 담지 않는다 */
    @GetMapping
    public ApiResult<AvatarPartPageResponse> search(
            @RequestParam(required = false) AvatarSlot slot,
            @RequestParam(name = "sale_status", required = false) AvatarSaleStatus saleStatus,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResult.<AvatarPartPageResponse>builder()
                .value(avatarPartAdminService.search(slot, saleStatus, keyword, page, size))
                .build();
    }

    /** 등록 — 판매 상태는 늘 준비 중(DRAFT)으로 시작한다 */
    @PostMapping
    public ApiResult<AvatarPartResponse> create(@Valid @RequestBody AvatarPartRequest request) {
        return ApiResult.<AvatarPartResponse>builder()
                .value(avatarPartAdminService.create(request))
                .build();
    }

    @GetMapping("/{id}")
    public ApiResult<AvatarPartResponse> get(@PathVariable Long id) {
        return ApiResult.<AvatarPartResponse>builder()
                .value(avatarPartAdminService.get(id))
                .build();
    }

    /** 수정 — 그림 목록은 보낸 것으로 통째로 바꾼다. 부위는 바꿀 수 없다 */
    @PutMapping("/{id}")
    public ApiResult<AvatarPartResponse> update(
            @PathVariable Long id, @Valid @RequestBody AvatarPartRequest request) {
        return ApiResult.<AvatarPartResponse>builder()
                .value(avatarPartAdminService.update(id, request))
                .build();
    }

    /** 삭제 — 준비 중인 아이템만(판매 중·판매 끝은 409) */
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        avatarPartAdminService.delete(id);
        return ApiResult.<Void>builder().build();
    }

    /** 판매 상태 변경 — DRAFT → ON_SALE, ON_SALE ↔ ENDED 만. 같은 상태는 그대로 성공 */
    @PutMapping("/{id}/status")
    public ApiResult<AvatarPartResponse> changeStatus(
            @PathVariable Long id, @Valid @RequestBody AvatarPartStatusRequest request) {
        return ApiResult.<AvatarPartResponse>builder()
                .value(avatarPartAdminService.changeStatus(id, request))
                .build();
    }

    /** 그림 올리기 — 캔버스 크기의 투명 배경 PNG 만. 응답의 url 을 layers[].image_url 로 쓴다 */
    @PostMapping("/images")
    public ApiResult<AvatarPartImageUploadResponse> uploadImage(
            @RequestPart("file") MultipartFile file) {
        return ApiResult.<AvatarPartImageUploadResponse>builder()
                .value(avatarPartImageService.upload(file))
                .build();
    }
}
