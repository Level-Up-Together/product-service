package io.pinkspider.leveluptogethermvp.notificationservice.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationPreferenceRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationPreferenceResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.NotificationSummaryResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    // 알림 목록 조회
    @GetMapping
    public ResponseEntity<ApiResult<Page<NotificationResponse>>> getNotifications(
            @CurrentUser String userId, @PageableDefault(size = 20) Pageable pageable) {
        Page<NotificationResponse> responses =
                notificationService.getNotifications(userId, pageable);
        return ResponseEntity.ok(
                ApiResult.<Page<NotificationResponse>>builder().value(responses).build());
    }

    // 읽지 않은 알림 조회
    @GetMapping("/unread")
    public ResponseEntity<ApiResult<List<NotificationResponse>>> getUnreadNotifications(
            @CurrentUser String userId) {
        List<NotificationResponse> responses = notificationService.getUnreadNotifications(userId);
        return ResponseEntity.ok(
                ApiResult.<List<NotificationResponse>>builder().value(responses).build());
    }

    // 알림 요약 (읽지 않은 개수)
    @GetMapping("/summary")
    public ResponseEntity<ApiResult<NotificationSummaryResponse>> getNotificationSummary(
            @CurrentUser String userId) {
        NotificationSummaryResponse response = notificationService.getNotificationSummary(userId);
        return ResponseEntity.ok(
                ApiResult.<NotificationSummaryResponse>builder().value(response).build());
    }

    // 알림 읽음 처리
    @PostMapping("/{notificationId}/read")
    public ResponseEntity<ApiResult<NotificationResponse>> markAsRead(
            @CurrentUser String userId, @PathVariable Long notificationId) {
        NotificationResponse response = notificationService.markAsRead(userId, notificationId);
        return ResponseEntity.ok(ApiResult.<NotificationResponse>builder().value(response).build());
    }

    // 모든 알림 읽음 처리
    @PostMapping("/read-all")
    public ResponseEntity<ApiResult<Integer>> markAllAsRead(@CurrentUser String userId) {
        int count = notificationService.markAllAsRead(userId);
        return ResponseEntity.ok(ApiResult.<Integer>builder().value(count).build());
    }

    // 알림 삭제
    @DeleteMapping("/{notificationId}")
    public ResponseEntity<ApiResult<Void>> deleteNotification(
            @CurrentUser String userId, @PathVariable Long notificationId) {
        notificationService.deleteNotification(userId, notificationId);
        return ResponseEntity.ok(ApiResult.getBase());
    }

    // 알림 전체 삭제 (LUT-929) — 지운 개수를 돌려준다
    @DeleteMapping
    public ResponseEntity<ApiResult<Integer>> deleteAllNotifications(@CurrentUser String userId) {
        int count = notificationService.deleteAllNotifications(userId);
        return ResponseEntity.ok(ApiResult.<Integer>builder().value(count).build());
    }

    // 알림 설정 조회
    @GetMapping("/preferences")
    public ResponseEntity<ApiResult<NotificationPreferenceResponse>> getPreferences(
            @CurrentUser String userId) {
        NotificationPreferenceResponse response = notificationService.getPreferences(userId);
        return ResponseEntity.ok(
                ApiResult.<NotificationPreferenceResponse>builder().value(response).build());
    }

    // 알림 설정 수정
    @PutMapping("/preferences")
    public ResponseEntity<ApiResult<NotificationPreferenceResponse>> updatePreferences(
            @CurrentUser String userId, @RequestBody NotificationPreferenceRequest request) {
        NotificationPreferenceResponse response =
                notificationService.updatePreferences(userId, request);
        return ResponseEntity.ok(
                ApiResult.<NotificationPreferenceResponse>builder().value(response).build());
    }
}
