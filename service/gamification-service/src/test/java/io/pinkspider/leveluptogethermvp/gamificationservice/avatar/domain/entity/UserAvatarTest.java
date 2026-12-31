package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("UserAvatar 엔티티")
class UserAvatarTest {

    private static Map<AvatarSlot, Long> worn(Object... slotsAndParts) {
        Map<AvatarSlot, Long> worn = new EnumMap<>(AvatarSlot.class);
        for (int i = 0; i < slotsAndParts.length; i += 2) {
            worn.put((AvatarSlot) slotsAndParts[i], (Long) slotsAndParts[i + 1]);
        }
        return worn;
    }

    @Test
    @DisplayName("빈 행(version 0)은 아직 만들지 않은 아바타다 — 저장하면 버전이 1 오르고 만든 아바타가 된다")
    void configuredAfterFirstSave() {
        UserAvatar avatar = UserAvatarFixtures.blank("user-1", AvatarGender.MALE);
        assertThat(avatar.isConfigured()).isFalse();
        assertThat(avatar.getSlots()).isEmpty();

        avatar.save(AvatarGender.FEMALE, 3L, worn(AvatarSlot.TOP, 12L, AvatarSlot.BOTTOM, 14L));

        assertThat(avatar.isConfigured()).isTrue();
        assertThat(avatar.getVersion()).isEqualTo(1);
        assertThat(avatar.getUserId()).isEqualTo("user-1");
        assertThat(avatar.getGender()).isEqualTo(AvatarGender.FEMALE);
        assertThat(avatar.getSkinPaletteId()).isEqualTo(3L);
        assertThat(avatar.slotsInOrder())
                .extracting(UserAvatarSlot::getSlot)
                .containsExactly(AvatarSlot.TOP, AvatarSlot.BOTTOM);
        assertThat(avatar.getSlots()).allSatisfy(s -> assertThat(s.getAvatar()).isSameAs(avatar));
    }

    @Test
    @DisplayName("다시 저장 — 같은 슬롯은 그 행의 부위만 바꾸고, 빠진 슬롯은 지우고, 새 슬롯은 더한다(지우고 다시 넣지 않는다)")
    void saveMergesSlots() {
        UserAvatar avatar =
                UserAvatarFixtures.saved(
                        "user-1",
                        AvatarGender.FEMALE,
                        3L,
                        1,
                        worn(AvatarSlot.TOP, 12L, AvatarSlot.BOTTOM, 14L, AvatarSlot.SHOES, 17L));
        UserAvatarSlot top =
                avatar.getSlots().stream()
                        .filter(s -> s.getSlot() == AvatarSlot.TOP)
                        .findFirst()
                        .orElseThrow();
        UserAvatarSlot shoes =
                avatar.getSlots().stream()
                        .filter(s -> s.getSlot() == AvatarSlot.SHOES)
                        .findFirst()
                        .orElseThrow();
        TestReflectionUtils.setId(top, 101L);
        TestReflectionUtils.setId(shoes, 103L);

        // 상의는 다른 부위로, 신발은 벗고, 모자를 쓴다. 성별도 바꾸고 피부색은 고르지 않는다
        avatar.save(
                AvatarGender.MALE,
                null,
                worn(AvatarSlot.TOP, 13L, AvatarSlot.BOTTOM, 14L, AvatarSlot.HAT, 20L));

        assertThat(avatar.getVersion()).isEqualTo(2);
        assertThat(avatar.getGender()).isEqualTo(AvatarGender.MALE);
        assertThat(avatar.getSkinPaletteId()).isNull();
        // 같은 행(ID 그대로)의 부위만 바뀐다 — 지우고 다시 넣으면 유니크 제약에 걸린다
        assertThat(avatar.getSlots()).contains(top).doesNotContain(shoes);
        assertThat(top.getId()).isEqualTo(101L);
        assertThat(top.getPartId()).isEqualTo(13L);
        assertThat(avatar.slotsInOrder())
                .extracting(s -> s.getSlot() + "=" + s.getPartId())
                .containsExactly("TOP=13", "BOTTOM=14", "HAT=20");
        UserAvatarSlot hat = avatar.slotsInOrder().get(2);
        assertThat(hat.getId()).isNull();
    }

    @Test
    @DisplayName("입은 부위는 저장한 순서와 상관없이 슬롯 순서로 읽는다")
    void slotsInOrder() {
        UserAvatar avatar =
                UserAvatarFixtures.saved(
                        "user-1",
                        AvatarGender.MALE,
                        null,
                        4,
                        worn(
                                AvatarSlot.HAT, 20L,
                                AvatarSlot.BOTTOM, 14L,
                                AvatarSlot.BODY, 1L,
                                AvatarSlot.TOP, 12L));

        assertThat(avatar.getVersion()).isEqualTo(4);
        assertThat(avatar.slotsInOrder())
                .extracting(UserAvatarSlot::getSlot)
                .containsExactly(
                        AvatarSlot.BODY, AvatarSlot.TOP, AvatarSlot.BOTTOM, AvatarSlot.HAT);
    }

    @Test
    @DisplayName("가진 부위 — 얻은 길·낸 다이아·얻은 시각을 남긴다")
    void ownedPart() {
        LocalDateTime acquiredAt = LocalDateTime.of(2026, 12, 31, 3, 0);

        UserAvatarPart owned =
                new UserAvatarPart("user-1", 17L, AvatarAcquireSource.PURCHASE, 30, acquiredAt);

        assertThat(owned.getId()).isNull();
        assertThat(owned.getUserId()).isEqualTo("user-1");
        assertThat(owned.getPartId()).isEqualTo(17L);
        assertThat(owned.getAcquireSource()).isEqualTo(AvatarAcquireSource.PURCHASE);
        assertThat(owned.getPaidPrice()).isEqualTo(30);
        assertThat(owned.getAcquiredAt()).isEqualTo(acquiredAt);
        // 구매가 아닌 길로 얻은 부위는 구매 기록이 없다
        assertThat(owned.getPurchaseId()).isNull();
        assertThat(AvatarAcquireSource.values())
                .containsExactly(
                        AvatarAcquireSource.PURCHASE,
                        AvatarAcquireSource.BUNDLE,
                        AvatarAcquireSource.LEVEL,
                        AvatarAcquireSource.ADMIN);
        // 묶음으로 얻은 부위 — 낸 값은 없고 구매 기록을 가리킨다
        UserAvatarPart bundled =
                new UserAvatarPart(
                        "user-1", 18L, AvatarAcquireSource.BUNDLE, null, acquiredAt, 700L);
        assertThat(bundled.getAcquireSource()).isEqualTo(AvatarAcquireSource.BUNDLE);
        assertThat(bundled.getPaidPrice()).isNull();
        assertThat(bundled.getPurchaseId()).isEqualTo(700L);
    }
}
