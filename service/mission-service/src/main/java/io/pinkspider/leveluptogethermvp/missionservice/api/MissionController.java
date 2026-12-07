package io.pinkspider.leveluptogethermvp.missionservice.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionCommentService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionIdempotencyService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionService;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionCommentRequest;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionCommentResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionCreateRequest;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionReorderRequest;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionTemplateResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionUpdateRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/missions")
@RequiredArgsConstructor
public class MissionController {

    private final MissionService missionService;
    private final MissionCommentService missionCommentService;
    private final MissionIdempotencyService missionIdempotencyService;

    /**
     * 미션 생성. LUT-577: {@code Idempotency-Key}(UUID) 헤더가 있으면 같은 유저의 같은 키 재요청에 새로 만들지 않고 저장된 응답을 돌려준다
     * (24시간). 헤더가 없으면 기존처럼 매번 생성(구버전 앱 호환). 상태 코드는 기존 200 유지.
     */
    @PostMapping
    public ResponseEntity<ApiResult<MissionResponse>> createMission(
            @CurrentUser String userId,
            @RequestHeader(value = MissionIdempotencyService.HEADER_NAME, required = false)
                    String idempotencyKey,
            @Valid @RequestBody MissionCreateRequest request) {

        MissionResponse response =
                missionIdempotencyService.createMission(userId, idempotencyKey, request);
        return ResponseEntity.ok(ApiResult.<MissionResponse>builder().value(response).build());
    }

    @GetMapping("/{missionId}")
    public ResponseEntity<ApiResult<MissionResponse>> getMission(
            @PathVariable Long missionId,
            @CurrentUser(required = false) String userId,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {
        // LUT-894: 다른 사람이 만든 미션은 읽는 사람 언어로 번역해 translation 에 싣는다
        MissionResponse response = missionService.getMission(missionId, acceptLanguage, userId);
        return ResponseEntity.ok(ApiResult.<MissionResponse>builder().value(response).build());
    }

    @GetMapping("/my")
    public ResponseEntity<ApiResult<List<MissionResponse>>> getMyMissions(
            @CurrentUser String userId,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {

        List<MissionResponse> responses = missionService.getMyMissions(userId, acceptLanguage);
        return ResponseEntity.ok(
                ApiResult.<List<MissionResponse>>builder().value(responses).build());
    }

    /** QA-71: 내 미션 목록 드래그앤드롭 순서 일괄 변경. ordered_mission_ids 순서대로 user_order 를 0..N-1 로 저장한다. */
    @PatchMapping("/my/reorder")
    public ResponseEntity<ApiResult<List<MissionResponse>>> reorderMyMissions(
            @CurrentUser String userId,
            @Valid @RequestBody MissionReorderRequest request,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {

        missionService.reorderMyMissions(userId, request.getOrderedMissionIds());
        List<MissionResponse> responses = missionService.getMyMissions(userId, acceptLanguage);
        return ResponseEntity.ok(
                ApiResult.<List<MissionResponse>>builder().value(responses).build());
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResult<List<MissionResponse>>> getUserMissions(
            @PathVariable String userId,
            @CurrentUser(required = false) String currentUserId,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {

        List<MissionResponse> responses =
                missionService.getUserMissions(userId, currentUserId, acceptLanguage);
        return ResponseEntity.ok(
                ApiResult.<List<MissionResponse>>builder().value(responses).build());
    }

    @GetMapping("/public")
    public ResponseEntity<ApiResult<Page<MissionResponse>>> getPublicOpenMissions(
            @PageableDefault(size = 20) Pageable pageable,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {

        Page<MissionResponse> responses =
                missionService.getPublicOpenMissions(pageable, acceptLanguage);
        return ResponseEntity.ok(
                ApiResult.<Page<MissionResponse>>builder().value(responses).build());
    }

    @GetMapping("/guild/{guildId}")
    public ResponseEntity<ApiResult<List<MissionResponse>>> getGuildMissions(
            @PathVariable String guildId,
            @CurrentUser String userId,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {

        // LUT-849: 요청자 기준 in_my_missions·can_rejoin 을 함께 내린다
        List<MissionResponse> responses =
                missionService.getGuildMissions(guildId, acceptLanguage, userId);
        return ResponseEntity.ok(
                ApiResult.<List<MissionResponse>>builder().value(responses).build());
    }

    /** 시스템 미션 템플릿 목록 조회 (미션북용) */
    @GetMapping("/system")
    public ResponseEntity<ApiResult<Page<MissionTemplateResponse>>> getSystemMissions(
            @CurrentUser(required = false) String userId,
            @PageableDefault(size = 20) Pageable pageable,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {

        Page<MissionTemplateResponse> responses =
                missionService.getSystemMissions(userId, pageable, acceptLanguage);
        return ResponseEntity.ok(
                ApiResult.<Page<MissionTemplateResponse>>builder().value(responses).build());
    }

    /** 미션 템플릿으로부터 개인 미션 추가 (미션북) */
    @PostMapping("/templates/{templateId}/add")
    public ResponseEntity<ApiResult<MissionResponse>> addMissionFromTemplate(
            @PathVariable Long templateId, @CurrentUser String userId) {

        MissionResponse response = missionService.createMissionFromTemplate(templateId, userId);
        return ResponseEntity.ok(ApiResult.<MissionResponse>builder().value(response).build());
    }

    /** 카테고리별 시스템 미션 템플릿 목록 조회 */
    @GetMapping("/system/category/{categoryId}")
    public ResponseEntity<ApiResult<Page<MissionTemplateResponse>>> getSystemMissionsByCategory(
            @PathVariable Long categoryId,
            @CurrentUser(required = false) String userId,
            @PageableDefault(size = 20) Pageable pageable,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {

        Page<MissionTemplateResponse> responses =
                missionService.getSystemMissionsByCategory(
                        userId, categoryId, pageable, acceptLanguage);
        return ResponseEntity.ok(
                ApiResult.<Page<MissionTemplateResponse>>builder().value(responses).build());
    }

    @PutMapping("/{missionId}")
    public ResponseEntity<ApiResult<MissionResponse>> updateMission(
            @PathVariable Long missionId,
            @CurrentUser String userId,
            @Valid @RequestBody MissionUpdateRequest request) {

        MissionResponse response = missionService.updateMission(missionId, userId, request);
        return ResponseEntity.ok(ApiResult.<MissionResponse>builder().value(response).build());
    }

    @PatchMapping("/{missionId}/open")
    public ResponseEntity<ApiResult<MissionResponse>> openMission(
            @PathVariable Long missionId, @CurrentUser String userId) {

        MissionResponse response = missionService.openMission(missionId, userId);
        return ResponseEntity.ok(ApiResult.<MissionResponse>builder().value(response).build());
    }

    @PatchMapping("/{missionId}/start")
    public ResponseEntity<ApiResult<MissionResponse>> startMission(
            @PathVariable Long missionId, @CurrentUser String userId) {

        MissionResponse response = missionService.startMission(missionId, userId);
        return ResponseEntity.ok(ApiResult.<MissionResponse>builder().value(response).build());
    }

    @PatchMapping("/{missionId}/complete")
    public ResponseEntity<ApiResult<MissionResponse>> completeMission(
            @PathVariable Long missionId, @CurrentUser String userId) {

        MissionResponse response = missionService.completeMission(missionId, userId);
        return ResponseEntity.ok(ApiResult.<MissionResponse>builder().value(response).build());
    }

    @PatchMapping("/{missionId}/cancel")
    public ResponseEntity<ApiResult<MissionResponse>> cancelMission(
            @PathVariable Long missionId, @CurrentUser String userId) {

        MissionResponse response = missionService.cancelMission(missionId, userId);
        return ResponseEntity.ok(ApiResult.<MissionResponse>builder().value(response).build());
    }

    @DeleteMapping("/{missionId}")
    public ResponseEntity<ApiResult<Void>> deleteMission(
            @PathVariable Long missionId, @CurrentUser String userId) {

        missionService.deleteMission(missionId, userId);
        return ResponseEntity.ok(ApiResult.getBase());
    }

    // ===== 댓글 API =====

    /** 댓글 목록 조회 */
    @GetMapping("/{missionId}/comments")
    public ResponseEntity<ApiResult<Page<MissionCommentResponse>>> getComments(
            @PathVariable Long missionId,
            @CurrentUser(required = false) String currentUserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Page<MissionCommentResponse> comments =
                missionCommentService.getComments(missionId, currentUserId, page, size);
        return ResponseEntity.ok(
                ApiResult.<Page<MissionCommentResponse>>builder().value(comments).build());
    }

    /** 댓글 작성 */
    @PostMapping("/{missionId}/comments")
    public ResponseEntity<ApiResult<MissionCommentResponse>> addComment(
            @PathVariable Long missionId,
            @CurrentUser String userId,
            @Valid @RequestBody MissionCommentRequest request) {

        MissionCommentResponse comment =
                missionCommentService.addComment(missionId, userId, request);
        return ResponseEntity.ok(
                ApiResult.<MissionCommentResponse>builder().value(comment).build());
    }

    /** 댓글 삭제 */
    @DeleteMapping("/{missionId}/comments/{commentId}")
    public ResponseEntity<ApiResult<Void>> deleteComment(
            @PathVariable Long missionId,
            @PathVariable Long commentId,
            @CurrentUser String userId) {

        missionCommentService.deleteComment(missionId, commentId, userId);
        return ResponseEntity.ok(ApiResult.<Void>builder().build());
    }
}
