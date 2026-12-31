package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import java.util.Collection;
import java.util.Map;

/**
 * 색 목록의 색을 쓰는 유저 수를 답한다 — 어드민 목록의 {@code in_use_count} 와 "쓰는 유저가 있는 색은 지울 수 없다" 판정의 원천.
 *
 * <p>유저의 아바타 표가 생기기 전이라 지금 구현({@link NoAvatarPaletteUsageReader})은 늘 "쓰는 유저 없음"이다. 유저의 아바타 저장이 생기면
 * <b>이 인터페이스의 구현만</b> 그 표를 세는 것으로 바꾼다 — 색 목록 서비스는 그대로다.
 */
public interface AvatarPaletteUsageReader {

    /**
     * @param paletteIds 색 ID 목록
     * @return 색 ID → 그 색을 쓰는 유저 수. 쓰는 유저가 없는 색은 빠져 있어도 된다(0 으로 본다)
     */
    Map<Long, Long> countUsersByPaletteId(Collection<Long> paletteIds);
}
