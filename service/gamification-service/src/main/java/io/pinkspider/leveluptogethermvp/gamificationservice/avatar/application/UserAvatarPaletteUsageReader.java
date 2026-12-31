package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 색을 쓰는 유저 수 — 그 색을 피부색으로 고른 유저의 아바타({@code user_avatar.skin_palette_id}) 수. 어드민 색 목록의 {@code
 * in_use_count} 와 "쓰는 유저가 있는 색은 지울 수 없다" 판정이 이 값을 쓴다.
 */
@Component
@RequiredArgsConstructor
public class UserAvatarPaletteUsageReader implements AvatarPaletteUsageReader {

    private final UserAvatarRepository userAvatarRepository;

    @Override
    public Map<Long, Long> countUsersByPaletteId(Collection<Long> paletteIds) {
        Map<Long, Long> usage = new HashMap<>();
        if (paletteIds.isEmpty()) {
            return usage;
        }
        for (Object[] row : userAvatarRepository.countUsersBySkinPaletteId(paletteIds)) {
            usage.put((Long) row[0], ((Number) row[1]).longValue());
        }
        return usage;
    }
}
