package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPartLayer;

/**
 * 그림에서 보이는 픽셀(알파 &gt; 0)이 있는 범위 — 캔버스 좌표(왼쪽 위가 0,0), 양끝 포함. 화면은 목록 칸에 그 부위만 잘라 크게 보여 주는 데 쓴다(모자·신발이
 * 점처럼 작게 보이지 않게). 재지 못한 그림은 응답에 {@code null} 로 나가고, 그때 화면은 캔버스 전체로 본다.
 */
public record AvatarContentBounds(int left, int top, int right, int bottom) {

    /** 그림에 재 둔 범위 — 없으면 null */
    public static AvatarContentBounds of(AvatarPartLayer layer) {
        if (!layer.hasContentBounds()) {
            return null;
        }
        return new AvatarContentBounds(
                layer.getContentLeft(),
                layer.getContentTop(),
                layer.getContentRight(),
                layer.getContentBottom());
    }
}
