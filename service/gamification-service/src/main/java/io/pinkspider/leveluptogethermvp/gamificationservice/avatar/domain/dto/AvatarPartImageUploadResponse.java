package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * 아바타 아이템 그림 올리기 결과. {@code url} 을 등록·수정 요청의 {@code layers[].image_url} 에 넣는다.
 *
 * <p>{@code content_bounds} 는 보이는 픽셀(알파 &gt; 0)이 있는 범위다 — 양끝 포함, 픽셀 좌표(왼쪽 위가 0,0). {@code bottom} 이
 * 발끝 위치라 어드민이 그림이 캔버스의 제자리에 놓였는지 확인하는 데 쓴다.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record AvatarPartImageUploadResponse(
        String url, int width, int height, long sizeBytes, ContentBounds contentBounds) {

    /** 보이는 픽셀이 있는 범위 (양끝 포함) */
    @JsonNaming(SnakeCaseStrategy.class)
    public record ContentBounds(int left, int top, int right, int bottom) {}
}
