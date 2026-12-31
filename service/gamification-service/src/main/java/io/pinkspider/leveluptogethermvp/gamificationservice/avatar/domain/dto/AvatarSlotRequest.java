package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import jakarta.validation.constraints.NotNull;

/** 저장 요청의 슬롯 하나 — {@code {"slot": "TOP", "part_id": 12}} */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarSlotRequest(@NotNull AvatarSlot slot, @NotNull Long partId) {}
