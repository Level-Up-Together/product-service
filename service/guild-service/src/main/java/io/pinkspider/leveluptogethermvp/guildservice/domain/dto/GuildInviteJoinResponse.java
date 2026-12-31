package io.pinkspider.leveluptogethermvp.guildservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildInviteJoinStatus;
import java.util.Objects;

/**
 * 길드 초대 링크 참여 응답 DTO.
 *
 * <p>공개 + 승인 가입 길드는 링크로 참여해도 바로 가입되지 않고 승인 대기 신청이 만들어진다 — 그래서 결과를 {@code status} 로 가른다. 예전에는 어떤 길드든
 * 바로 가입돼 {@code guild_id} 하나만 있었다(LUT-1027). 그 필드는 그대로이고 나머지는 추가 필드다.
 *
 * @param guildId 링크가 가리키는 길드 ID — 프론트가 길드 상세로 이동할 때 사용
 * @param status 참여 결과. <b>늘 싣는다</b> — 생성자가 null 을 받지 않는다
 * @param joinRequestId 승인 대기({@code PENDING})일 때만 그 가입 신청의 ID
 */
public record GuildInviteJoinResponse(
        @JsonProperty("guild_id") Long guildId,
        @JsonProperty("status") GuildInviteJoinStatus status,
        @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("join_request_id")
                Long joinRequestId) {

    public GuildInviteJoinResponse {
        Objects.requireNonNull(status, "status");
    }

    /** 바로 가입됐거나 이미 길드원이다. */
    public static GuildInviteJoinResponse joined(Long guildId) {
        return new GuildInviteJoinResponse(guildId, GuildInviteJoinStatus.JOINED, null);
    }

    /** 마스터 승인 대기 — 이번에 만든 신청 또는 이미 대기 중이던 신청. */
    public static GuildInviteJoinResponse pending(Long guildId, Long joinRequestId) {
        return new GuildInviteJoinResponse(guildId, GuildInviteJoinStatus.PENDING, joinRequestId);
    }
}
