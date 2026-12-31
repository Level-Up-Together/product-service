package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;

/**
 * 슬롯과 그 슬롯의 부위 — {@code {"slot": "TOP", "part_id": 12}}. 저장한 구성({@code slots})과 기본 구성({@code
 * defaults})에 쓴다
 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarSlotRef(AvatarSlot slot, Long partId) {}
