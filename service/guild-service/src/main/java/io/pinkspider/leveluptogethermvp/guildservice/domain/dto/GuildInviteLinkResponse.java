package io.pinkspider.leveluptogethermvp.guildservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

/**
 * 길드 초대 링크 응답 DTO (LUT-519).
 *
 * <p>{@code code} 는 길드당 1개·불변. {@code invitePath} 는 프론트가 origin 을 붙여 완성할 상대 경로.
 *
 * @param requiresApproval 이 링크로 참여하면 마스터 승인을 거치는가(공개 + 승인 가입 길드). 늘 싣는다 — 웹이 초대하기를 누른 길드원에게 "링크로 온
 *     사람도 승인을 거친다" 안내를 띄우는 데 쓴다
 */
@Builder
public record GuildInviteLinkResponse(
        @JsonProperty("code") String code,
        @JsonProperty("invite_path") String invitePath,
        @JsonProperty("requires_approval") boolean requiresApproval) {}
