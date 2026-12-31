package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import java.util.Collection;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 유저의 아바타 표가 아직 없어 어느 색도 쓰이지 않는다 — 늘 빈 결과를 답한다. 유저의 아바타 저장을 만들 때 이 클래스를 그 표를 세는 구현으로 바꾼다({@link
 * AvatarPaletteUsageReader} 의 구현은 하나만 둔다).
 */
@Component
public class NoAvatarPaletteUsageReader implements AvatarPaletteUsageReader {

    @Override
    public Map<Long, Long> countUsersByPaletteId(Collection<Long> paletteIds) {
        return Map.of();
    }
}
