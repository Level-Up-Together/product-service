package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 색 목록 저장 요청 — 그 종류의 목록을 보낸 것으로 <b>통째로</b> 바꾼다. 목록의 순서가 보이는 순서다. 목록에 없는 색은 지운다(빈 배열 = 모두 지움).
 * {@code colors} 는 꼭 보낸다 — 필드가 빠진 요청으로 목록을 지우지 않게.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPaletteReplaceRequest(
        @NotNull AvatarPaletteType type,
        @NotNull List<@NotNull AvatarPaletteColorRequest> colors) {}
