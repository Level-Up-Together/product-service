package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Comment;

/**
 * 유저의 아바타 — 성별·피부색·지금 입은 부위. 유저당 1행이고 처음 저장할 때 생긴다.
 *
 * <p>행은 {@code UserAvatarCreator} 가 빈 채로({@code version 0}) 먼저 만들고, 같은 요청이 {@link #save} 로 채운다. 그래서
 * <b>{@code version 0} 인 행은 "아직 만들지 않은 유저"</b>다({@link #isConfigured()}) — 저장이 중간에 실패하면 빈 행만 남는다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "user_avatar",
        indexes = @Index(name = "idx_user_avatar_skin_palette", columnList = "skin_palette_id"))
@Comment("유저의 아바타")
public class UserAvatar extends LocalDateTimeBaseEntity {

    @Id
    @Column(name = "user_id", nullable = false)
    @Comment("유저 ID")
    private String userId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false, length = 10)
    @Comment("성별 (MALE|FEMALE)")
    private AvatarGender gender;

    @Column(name = "skin_palette_id")
    @Comment("고른 피부색 avatar_palette.id (NULL = 고르지 않음)")
    private Long skinPaletteId;

    @NotNull
    @Column(name = "version", nullable = false)
    @Comment("저장할 때마다 1 오른다 (0 = 아직 저장을 끝내지 못한 빈 행)")
    private Integer version;

    @OneToMany(mappedBy = "avatar", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<UserAvatarSlot> slots = new ArrayList<>();

    /** 저장을 한 번이라도 끝냈는가 — 빈 행(version 0)은 만들지 않은 유저로 본다 */
    public boolean isConfigured() {
        return version > 0;
    }

    /**
     * 통째로 저장한다 — 성별·피부색을 바꾸고, 입은 부위를 보낸 것으로 바꾸고, 버전을 1 올린다.
     *
     * <p>입은 부위는 지우고 다시 넣지 않는다: 같은 슬롯의 행은 부위만 바꾸고, 빠진 슬롯의 행만 지우고, 새 슬롯만 넣는다. Hibernate 는 flush 때
     * INSERT 를 DELETE 보다 먼저 보내서, 같은 슬롯을 지우고 새로 넣으면 유니크 제약({@code uk_user_avatar_slot})에 걸린다.
     *
     * @param wornParts 슬롯 → 부위 ID (슬롯이 겹치지 않는다)
     */
    public void save(AvatarGender gender, Long skinPaletteId, Map<AvatarSlot, Long> wornParts) {
        this.gender = gender;
        this.skinPaletteId = skinPaletteId;
        this.version = version + 1;
        slots.removeIf(slot -> !wornParts.containsKey(slot.getSlot()));
        wornParts.forEach(
                (slot, partId) -> {
                    UserAvatarSlot existing = findSlot(slot);
                    if (existing != null) {
                        existing.changePart(partId);
                    } else {
                        slots.add(new UserAvatarSlot(this, slot, partId));
                    }
                });
    }

    private UserAvatarSlot findSlot(AvatarSlot slot) {
        for (UserAvatarSlot existing : slots) {
            if (existing.getSlot() == slot) {
                return existing;
            }
        }
        return null;
    }

    /** 입은 부위를 슬롯 순서대로 */
    public List<UserAvatarSlot> slotsInOrder() {
        return slots.stream().sorted(Comparator.comparing(UserAvatarSlot::getSlot)).toList();
    }
}
