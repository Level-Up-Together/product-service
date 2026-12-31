package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 아바타 아이템 등록·수정 요청. 판매 상태는 여기서 받지 않는다 — 등록은 늘 준비 중(DRAFT)이고 바꾸는 길은 {@code PUT /{id}/status} 하나다.
 *
 * <ul>
 *   <li>{@code slot} — 등록 뒤에는 바꿀 수 없다(수정 요청의 값이 다르면 400).
 *   <li>{@code price}·{@code required_level} 은 {@code PURCHASE}, {@code acquire_level} 은 {@code
 *       LEVEL} 일 때만 저장한다(그 밖에는 보내도 버린다). 숫자의 범위는 서비스가 본다(400 {@code 121105}).
 *   <li>{@code sort_order} — 비우면 등록은 0, 수정은 그대로.
 *   <li>{@code layers} — 꼭 보낸다(그림이 없으면 빈 배열). 수정은 보낸 목록으로 통째로 바꾼다.
 * </ul>
 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPartRequest(
        @NotNull AvatarSlot slot,
        @NotBlank @Size(max = 50) String name,
        @Size(max = 50) String nameEn,
        @Size(max = 50) String nameAr,
        @Size(max = 50) String nameJa,
        @Size(max = 50) String nameZh,
        @Size(max = 2000) String description,
        @Size(max = 2000) String descriptionEn,
        @Size(max = 2000) String descriptionAr,
        @Size(max = 2000) String descriptionJa,
        @Size(max = 2000) String descriptionZh,
        @NotNull AvatarAcquireType acquireType,
        Integer price,
        Integer requiredLevel,
        Integer acquireLevel,
        Integer sortOrder,
        @NotNull @Size(max = MAX_LAYERS) List<@NotNull @Valid AvatarPartLayerRequest> layers) {

    /** 한 아이템의 그림 수 상한 — 성별 3 × 방향 2 × 자리(부위당 최대 2)보다 넉넉하게 */
    public static final int MAX_LAYERS = 24;
}
