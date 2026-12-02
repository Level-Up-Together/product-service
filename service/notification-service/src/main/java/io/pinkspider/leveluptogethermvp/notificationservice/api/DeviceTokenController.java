package io.pinkspider.leveluptogethermvp.notificationservice.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.notificationservice.application.DeviceTokenService;
import io.pinkspider.leveluptogethermvp.notificationservice.application.FcmPushService;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.DeviceTokenRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.DeviceTokenResponse;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.PushMessageRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 디바이스 토큰 관리 API */
@Slf4j
@RestController
@RequestMapping("/api/v1/device-tokens")
@RequiredArgsConstructor
public class DeviceTokenController {

    private final DeviceTokenService deviceTokenService;
    private final FcmPushService fcmPushService;

    /** 디바이스 토큰 등록 */
    @PostMapping
    public ResponseEntity<ApiResult<DeviceTokenResponse>> registerToken(
            @CurrentUser String userId, @Valid @RequestBody DeviceTokenRequest request) {
        log.info("Register device token request from user: {}", userId);
        DeviceTokenResponse response = deviceTokenService.registerToken(userId, request);
        return ResponseEntity.ok(ApiResult.<DeviceTokenResponse>builder().value(response).build());
    }

    /** 디바이스 토큰 해제 */
    @DeleteMapping
    public ResponseEntity<ApiResult<Void>> unregisterToken(
            @CurrentUser String userId, @RequestParam("fcm_token") String fcmToken) {
        log.info("Unregister device token request from user: {}", userId);
        deviceTokenService.unregisterToken(userId, fcmToken);
        return ResponseEntity.ok(ApiResult.<Void>builder().build());
    }

    /** 모든 디바이스 토큰 해제 (로그아웃) */
    @DeleteMapping("/all")
    public ResponseEntity<ApiResult<Void>> unregisterAllTokens(@CurrentUser String userId) {
        log.info("Unregister all device tokens request from user: {}", userId);
        deviceTokenService.unregisterAllTokens(userId);
        return ResponseEntity.ok(ApiResult.<Void>builder().build());
    }

    /** 등록된 토큰 목록 조회 */
    @GetMapping
    public ResponseEntity<ApiResult<List<DeviceTokenResponse>>> getTokens(
            @CurrentUser String userId) {
        List<DeviceTokenResponse> tokens = deviceTokenService.getTokensByUserId(userId);
        return ResponseEntity.ok(
                ApiResult.<List<DeviceTokenResponse>>builder().value(tokens).build());
    }

    /**
     * 앱 아이콘 숫자를 실제 미읽음 수로 맞추기 (앱 접속 시 호출). 경로 이름은 reset 이지만 0 으로 만들지 않는다 — 카운터 = 알림 summary 의
     * unread_count, 같은 수의 badge-only 푸시를 응답 뒤 보낸다 (LUT-891).
     */
    @PostMapping("/badge/reset")
    public ResponseEntity<ApiResult<Void>> resetBadgeCount(@CurrentUser String userId) {
        log.info("Reset badge count request from user: {}", userId);
        try {
            deviceTokenService.resetBadgeCount(userId);
            return ResponseEntity.ok(ApiResult.<Void>builder().build());
        } catch (Exception e) {
            log.error(
                    "Failed to reset badge count for user: {}, error: {}",
                    userId,
                    e.getMessage(),
                    e);
            throw e;
        }
    }

    /** 테스트 푸시 알림 발송 (디버깅용) — 인앱 알림 행이 없어 앱 아이콘 숫자를 올리지 않는다 (LUT-891) */
    @PostMapping("/test-push")
    public ResponseEntity<ApiResult<String>> sendTestPush(@CurrentUser String userId) {
        log.info("Test push notification request from user: {}", userId);
        try {
            PushMessageRequest pushRequest =
                    PushMessageRequest.of(
                            "테스트 알림", "FCM 푸시 테스트입니다. 시간: " + java.time.LocalDateTime.now());
            fcmPushService.sendToUser(userId, pushRequest);
            return ResponseEntity.ok(
                    ApiResult.<String>builder().value("Push sent to user: " + userId).build());
        } catch (Exception e) {
            log.error(
                    "Failed to send test push for user: {}, error: {}", userId, e.getMessage(), e);
            return ResponseEntity.ok(
                    ApiResult.<String>builder().value("Failed: " + e.getMessage()).build());
        }
    }
}
