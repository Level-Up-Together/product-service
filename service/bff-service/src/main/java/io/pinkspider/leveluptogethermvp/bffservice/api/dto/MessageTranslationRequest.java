package io.pinkspider.leveluptogethermvp.bffservice.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.message.MessageTranslationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * LUT-894: 채팅 묶음 번역 요청.
 *
 * @param type 채팅 종류
 * @param scopeId GUILD_CHAT = 길드 ID, DM = 대화방 ID, TOWER_CHAT = 탑 인스턴스 ID
 * @param ids 번역할 메시지 ID (문자열 — 탑 채팅 ID 가 문자열이라 통일), 1~{@value #MAX_IDS}개
 * @param visitorKey 탑 방문객(비로그인)의 세션 키 — TOWER_CHAT 에서만 쓴다
 */
@JsonNaming(SnakeCaseStrategy.class)
public record MessageTranslationRequest(
        @NotNull MessageTranslationType type,
        @NotNull Long scopeId,
        @NotEmpty @Size(max = MAX_IDS) List<@NotBlank @Size(max = 64) String> ids,
        String visitorKey) {

    /** 요청당 최대 메시지 수 — 넘으면 400 */
    public static final int MAX_IDS = 50;
}
