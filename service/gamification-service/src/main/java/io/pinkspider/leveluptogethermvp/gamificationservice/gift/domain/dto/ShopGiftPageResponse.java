package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;
import org.springframework.data.domain.Page;

/** LUT-887: 어드민 선물 내역·제한 목록의 페이지 응답 — 필드 이름은 다이아 결제 이력(LUT-401)과 같다 */
@JsonNaming(SnakeCaseStrategy.class)
public record ShopGiftPageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {

    public static <T> ShopGiftPageResponse<T> from(Page<?> page, List<T> content) {
        return new ShopGiftPageResponse<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast());
    }
}
