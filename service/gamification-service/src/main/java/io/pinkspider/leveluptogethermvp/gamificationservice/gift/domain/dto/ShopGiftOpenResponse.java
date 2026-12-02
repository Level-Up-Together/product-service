package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.LocalDateTime;

/** LUT-887: 선물 상자 열기 결과 — 처음 연 시각(여러 번 불러도 같은 값) */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftOpenResponse(Long giftId, LocalDateTime openedAt) {}
