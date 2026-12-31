package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.List;

/** 입을 수 있는 부위 하나 — {@code name} 은 요청 언어의 이름(없으면 한국어). 그림은 겹치는 순서 → 방향 → 성별 순 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarWearablePartResponse(
        Long id,
        AvatarSlot slot,
        String name,
        AvatarAcquireType acquireType,
        AvatarSaleStatus saleStatus,
        int sortOrder,
        List<AvatarWearableLayerResponse> layers) {}
