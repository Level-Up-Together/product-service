package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarBundleAdminService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * 아바타 묶음(한 벌) 어드민 내부 API — 부위 여러 개를 한 번에 사는 상품을 등록·관리한다. 거절은 {@code AvatarExceptionHandler} 가 4xx
 * {@code 12116x} 로 응답한다.
 */
@RestController
@RequestMapping("/api/internal/avatar/bundles")
@RequiredArgsConstructor
public class AvatarBundleAdminInternalController {

    private final AvatarBundleAdminService avatarBundleAdminService;

    /** 목록 — 판매 상태로 거르고 이름(5개 언어)으로 찾는다. 정렬은 정렬 순서 → ID. 캐시에 담지 않는다 */
    @GetMapping
    public ApiResult<AvatarBundlePageResponse> search(
            @RequestParam(name = "sale_status", required = false) AvatarSaleStatus saleStatus,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResult.<AvatarBundlePageResponse>builder()
                .value(avatarBundleAdminService.search(saleStatus, keyword, page, size))
                .build();
    }

    /** 등록 — 판매 상태는 늘 준비 중(DRAFT)으로 시작한다 */
    @PostMapping
    public ApiResult<AvatarBundleResponse> create(@Valid @RequestBody AvatarBundleRequest request) {
        return ApiResult.<AvatarBundleResponse>builder()
                .value(avatarBundleAdminService.create(request))
                .build();
    }

    @GetMapping("/{id}")
    public ApiResult<AvatarBundleResponse> get(@PathVariable Long id) {
        return ApiResult.<AvatarBundleResponse>builder()
                .value(avatarBundleAdminService.get(id))
                .build();
    }

    /** 수정 — 든 부위는 보낸 목록으로 통째로 바꾼다 */
    @PutMapping("/{id}")
    public ApiResult<AvatarBundleResponse> update(
            @PathVariable Long id, @Valid @RequestBody AvatarBundleRequest request) {
        return ApiResult.<AvatarBundleResponse>builder()
                .value(avatarBundleAdminService.update(id, request))
                .build();
    }

    /** 삭제 — 준비 중인 묶음만 */
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        avatarBundleAdminService.delete(id);
        return ApiResult.<Void>builder().build();
    }

    /** 판매 상태 변경 — DRAFT → ON_SALE, ON_SALE ↔ ENDED */
    @PutMapping("/{id}/status")
    public ApiResult<AvatarBundleResponse> changeStatus(
            @PathVariable Long id, @Valid @RequestBody AvatarPartStatusRequest request) {
        return ApiResult.<AvatarBundleResponse>builder()
                .value(avatarBundleAdminService.changeStatus(id, request))
                .build();
    }
}
