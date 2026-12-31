package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 색 목록 저장 규칙(순수 함수 — DB 를 보지 않는다). 어기면 {@link AvatarException}(400)이다. "쓰는 유저가 있는 색은 지울 수 없다"는 유저
 * 수를 읽어야 해서 서비스가 본다.
 */
final class AvatarPaletteRule {

    /** 한 종류에 등록할 수 있는 색의 수 */
    static final int MAX_COLORS = 20;

    /** {@code #rrggbb} — 대문자도 받는다(저장할 때 소문자로 바꾼다) */
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    private AvatarPaletteRule() {}

    /** 값만 잡아 둔 종류의 목록은 저장할 수 없다 */
    static void requireOpenType(AvatarPaletteType type) {
        if (!type.isOpen()) {
            throw AvatarException.of(
                    AvatarError.PALETTE_TYPE_NOT_OPEN,
                    new Object[] {type.name()},
                    "type",
                    type.name());
        }
    }

    /** 저장할 색 하나 — {@code id} 가 null 이면 새 색. {@code color} 는 소문자로 다듬은 값 */
    record PaletteColor(Long id, String color) {}

    /**
     * 요청 목록을 저장할 모양으로 다듬고 검사한다(순서는 그대로 — 목록의 순서가 보이는 순서다): ① {@value #MAX_COLORS}개까지 ② 색은 {@code
     * #rrggbb} ③ 같은 색은 한 번(대소문자만 다른 것도 같은 색) ④ 같은 ID 는 한 번 ⑤ ID 는 그 종류에 지금 있는 색의 것.
     *
     * @param existingIds 그 종류에 지금 있는 색의 ID
     */
    static List<PaletteColor> normalize(
            List<AvatarPaletteColorRequest> requested, Set<Long> existingIds) {
        if (requested.size() > MAX_COLORS) {
            throw AvatarException.of(
                    AvatarError.PALETTE_TOO_MANY,
                    new Object[] {String.valueOf(MAX_COLORS)},
                    "max",
                    MAX_COLORS,
                    "count",
                    requested.size());
        }
        List<PaletteColor> colors = new ArrayList<>();
        Set<String> seenColors = new HashSet<>();
        Set<Long> seenIds = new HashSet<>();
        for (int index = 0; index < requested.size(); index++) {
            AvatarPaletteColorRequest item = requested.get(index);
            String color = normalizeColor(item.color(), index);
            if (!seenColors.add(color)) {
                throw AvatarException.of(
                        AvatarError.PALETTE_DUPLICATE_COLOR, new Object[] {color}, "color", color);
            }
            Long id = item.id();
            if (id != null) {
                if (!seenIds.add(id)) {
                    throw AvatarException.of(
                            AvatarError.PALETTE_DUPLICATE_ID,
                            new Object[] {String.valueOf(id)},
                            "id",
                            id);
                }
                if (!existingIds.contains(id)) {
                    throw AvatarException.of(
                            AvatarError.PALETTE_UNKNOWN_ID,
                            new Object[] {String.valueOf(id)},
                            "id",
                            id);
                }
            }
            colors.add(new PaletteColor(id, color));
        }
        return colors;
    }

    private static String normalizeColor(String raw, int index) {
        String trimmed = raw == null ? "" : raw.trim();
        if (!COLOR.matcher(trimmed).matches()) {
            throw AvatarException.of(
                    AvatarError.PALETTE_INVALID_COLOR,
                    new Object[] {trimmed.isEmpty() ? "-" : trimmed},
                    "index",
                    index,
                    "color",
                    raw);
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }
}
