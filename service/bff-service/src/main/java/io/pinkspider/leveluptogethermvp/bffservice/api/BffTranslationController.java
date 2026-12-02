package io.pinkspider.leveluptogethermvp.bffservice.api;

import io.pinkspider.global.annotation.CurrentUser;
import io.pinkspider.global.api.ApiResult;
import io.pinkspider.global.ratelimit.PerUserRateLimit;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MessageTranslationRequest;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MessageTranslationResponse;
import io.pinkspider.leveluptogethermvp.bffservice.application.BffMessageTranslationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * LUT-894: 채팅 묶음 번역 — 길드 채팅·DM·탑 채팅. 웹이 화면에 보이는 메시지(DM 은 "번역 보기" 를 누른 메시지)만 모아 부른다.
 *
 * <p>비로그인 허용 경로다(탑 방문객이 {@code visitor_key} 로 부른다) — 길드 채팅·DM 의 로그인 요구(401 {@code 000202})·권한(403
 * {@code 000203})은 서비스가 본다. 로그인 유저는 1분에 {@value #RATE_LIMIT_PER_MINUTE}회까지(넘으면 429).
 */
@RestController
@RequestMapping("/api/v1/translations")
@RequiredArgsConstructor
public class BffTranslationController {

    static final int RATE_LIMIT_PER_MINUTE = 60;

    private final BffMessageTranslationService messageTranslationService;

    @PostMapping
    @PerUserRateLimit(
            name = "messageTranslation",
            limit = RATE_LIMIT_PER_MINUTE,
            windowSeconds = 60)
    public ResponseEntity<ApiResult<MessageTranslationResponse>> translate(
            @CurrentUser(required = false) String userId,
            @Valid @RequestBody MessageTranslationRequest request,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                    String acceptLanguage) {
        MessageTranslationResponse response =
                messageTranslationService.translate(request, userId, acceptLanguage);
        return ResponseEntity.ok(
                ApiResult.<MessageTranslationResponse>builder().value(response).build());
    }
}
