package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 아바타 묶음 등록·수정 요청. 형식(필수·길이·범위)은 여기서, 든 부위의 규칙(같은 부위 두 번·다이아 구매 부위만·슬롯마다 하나·10개까지)은 서버가 판정한다.
 *
 * <ul>
 *   <li>{@code price} — 묶음 가격(다이아), 1 이상. 꼭 보낸다.
 *   <li>{@code sort_order} — 0 이상. 비우면 등록은 0, 수정은 그대로.
 *   <li>{@code part_ids} — 든 부위의 ID. <b>꼭 보낸다</b>(없으면 빈 배열 — 필드가 빠진 요청으로 든 부위를 비우지 않는다). 수정에서는 보낸
 *       목록으로 통째로 바꾼다.
 * </ul>
 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarBundleRequest(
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
        @NotNull @Min(1) Integer price,
        @Min(0) Integer sortOrder,
        @NotNull @Size(max = MAX_PART_IDS) List<@NotNull Long> partIds) {

    /** 요청 크기의 상한 — 든 부위 수의 규칙(10개까지)은 서버가 따로 본다 */
    public static final int MAX_PART_IDS = 50;
}
