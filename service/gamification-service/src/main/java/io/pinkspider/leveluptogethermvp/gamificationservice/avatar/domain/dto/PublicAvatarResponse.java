package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;

/**
 * 남의 아바타 — 그릴 것만 싣는다(가진 부위 목록·색 목록은 없다). 아바타가 없는 유저(만들지 않음·없는 유저·내가 차단한 유저)는 {@link
 * #notConfigured}. <b>키는 늘 모두 싣는다</b>.
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record PublicAvatarResponse(
        boolean configured,
        AvatarGender gender,
        AvatarSkinColorResponse skinColor,
        int version,
        AvatarRenderResponse render,
        AvatarCanvasResponse canvas) {

    public static PublicAvatarResponse notConfigured(AvatarCanvasResponse canvas) {
        return new PublicAvatarResponse(false, null, null, 0, null, canvas);
    }
}
