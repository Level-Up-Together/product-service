package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;
import org.springframework.data.domain.Page;

/** 어드민 아바타 구매 이력의 페이지 응답 — 아바타 아이템 목록과 같은 쪽 모양. 최신 구매가 먼저다 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPurchaseHistoryPageResponse(
        List<AvatarPurchaseHistoryResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {

    public static AvatarPurchaseHistoryPageResponse from(
            Page<?> page, List<AvatarPurchaseHistoryResponse> content) {
        return new AvatarPurchaseHistoryPageResponse(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast());
    }
}
