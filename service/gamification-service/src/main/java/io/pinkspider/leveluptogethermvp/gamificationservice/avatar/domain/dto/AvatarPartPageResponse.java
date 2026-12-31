package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;
import org.springframework.data.domain.Page;

/** 어드민 아바타 아이템 목록의 페이지 응답 — 필드 이름은 선물 내역·다이아 결제 이력과 같다 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPartPageResponse(
        List<AvatarPartResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {

    public static AvatarPartPageResponse from(Page<?> page, List<AvatarPartResponse> content) {
        return new AvatarPartPageResponse(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast());
    }
}
