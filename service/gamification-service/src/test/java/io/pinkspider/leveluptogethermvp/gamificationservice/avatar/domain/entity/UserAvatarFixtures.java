package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.Map;

/** 테스트용 유저 아바타 — 실제로는 행을 네이티브 insert 로 만들어서 엔티티에 공개 생성자가 없다 */
public final class UserAvatarFixtures {

    private UserAvatarFixtures() {}

    /** {@code UserAvatarCreator} 가 만든 직후의 빈 행 (version 0) */
    public static UserAvatar blank(String userId, AvatarGender gender) {
        UserAvatar avatar = new UserAvatar();
        TestReflectionUtils.setField(avatar, "userId", userId);
        TestReflectionUtils.setField(avatar, "gender", gender);
        TestReflectionUtils.setField(avatar, "version", 0);
        return avatar;
    }

    /** {@code version} 번 저장을 끝낸 아바타 */
    public static UserAvatar saved(
            String userId,
            AvatarGender gender,
            Long skinPaletteId,
            int version,
            Map<AvatarSlot, Long> wornParts) {
        UserAvatar avatar = blank(userId, gender);
        TestReflectionUtils.setField(avatar, "version", version - 1);
        avatar.save(gender, skinPaletteId, wornParts);
        return avatar;
    }
}
