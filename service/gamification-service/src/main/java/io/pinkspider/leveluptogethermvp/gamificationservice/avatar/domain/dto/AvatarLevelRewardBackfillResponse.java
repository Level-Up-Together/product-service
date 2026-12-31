package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * 아바타 레벨 보상 채우기의 결과. 다시 부르면 {@code granted_users}·{@code granted_parts} 가 0 이다(이미 준 것은 다시 주지 않는다).
 *
 * @param lowestAcquireLevel 판매 중인 레벨 획득 부위의 가장 낮은 획득 레벨 — 이 레벨 이상인 유저만 훑는다. 그런 부위가 없으면 null(아무도 훑지
 *     않는다)
 * @param scannedUsers 훑은 유저 수(그 레벨 이상인 유저 — 건너뛴 유저 포함)
 * @param skippedUsers 활성 유저가 아니어서(탈퇴·정지) 건너뛴 유저 수
 * @param grantedUsers 부위를 하나라도 새로 받은 유저 수
 * @param grantedParts 새로 넣은 보유 행 수
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarLevelRewardBackfillResponse(
        Integer lowestAcquireLevel,
        long scannedUsers,
        long skippedUsers,
        long grantedUsers,
        long grantedParts) {}
