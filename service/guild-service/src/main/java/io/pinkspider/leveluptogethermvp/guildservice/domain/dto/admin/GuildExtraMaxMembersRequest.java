package io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * LUT-962: 길드 추가 정원 설정 요청. 정원 = 레벨 정원 + {@code extra_max_members}.
 *
 * <p>범위(0 ~ {@code guild.extra-max-members.max})는 상한이 설정값이라 Bean Validation 이 아니라 서비스가 검사한다 — 비었거나
 * 범위 밖이면 400 {@code 040102}.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record GuildExtraMaxMembersRequest(Integer extraMaxMembers) {}
