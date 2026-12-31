package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import jakarta.validation.constraints.NotNull;

/** 판매 상태 변경 요청 — {@code DRAFT → ON_SALE}, {@code ON_SALE ↔ ENDED} 만 된다 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPartStatusRequest(@NotNull AvatarSaleStatus saleStatus) {}
