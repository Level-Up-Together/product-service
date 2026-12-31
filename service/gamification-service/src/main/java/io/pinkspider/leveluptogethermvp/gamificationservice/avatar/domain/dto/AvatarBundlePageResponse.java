package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;
import org.springframework.data.domain.Page;

/** 어드민 아바타 묶음 목록의 페이지 응답 — 아바타 아이템 목록과 같은 쪽 모양 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarBundlePageResponse(
        List<AvatarBundleResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {

    public static AvatarBundlePageResponse from(Page<?> page, List<AvatarBundleResponse> content) {
        return new AvatarBundlePageResponse(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast());
    }
}
