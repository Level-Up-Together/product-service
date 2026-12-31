package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.time.LocalDate;
import java.util.List;

/**
 * 아이템별 아바타 통계 — 준비 중을 뺀 모든 부위(판매 중·판매 끝). 순서는 부위 → 정렬 순서 → ID.
 *
 * @param from 기간의 시작(KST) — 전체 기간이면 null
 * @param to 기간의 끝(KST) — 전체 기간이면 null
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarPartStatsResponse(
        LocalDate from, LocalDate to, List<PartStat> parts, List<String> notes) {

    /**
     * @param name 한국어 이름
     * @param price 낱개 가격(다이아 구매 부위만, 그 밖은 null)
     * @param purchaseCount 기간 안에 그 부위가 구매로 지급된 수(낱개 구매 + 묶음 구매로 받은 것)
     * @param levelGrantCount 기간 안에 레벨 보상으로 지급된 수
     * @param ownerCount 지금 그 부위를 가진 유저 수 — 기본 제공 부위는 보유 행이 없어 null
     * @param wearingCount 지금 저장된 아바타에서 그 부위를 입고 있는 유저 수
     * @param wearRate {@code wearingCount / ownerCount}(소수 넷째 자리까지) — {@code ownerCount} 가 0 이거나
     *     null 이면 null
     */
    @JsonNaming(SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record PartStat(
            Long partId,
            AvatarSlot slot,
            String name,
            AvatarAcquireType acquireType,
            AvatarSaleStatus saleStatus,
            Integer price,
            long purchaseCount,
            long levelGrantCount,
            Long ownerCount,
            long wearingCount,
            Double wearRate) {}
}
