package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * 색 목록 저장 요청의 색 하나. {@code id} 가 있으면 그 색을 고치고(그 종류에 없는 ID 는 400), 없으면 새 색이다. {@code color} 는 {@code
 * #rrggbb} — 대문자로 보내도 소문자로 저장한다. 형식은 서비스가 본다(400 {@code 121131}).
 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPaletteColorRequest(Long id, String color) {}
