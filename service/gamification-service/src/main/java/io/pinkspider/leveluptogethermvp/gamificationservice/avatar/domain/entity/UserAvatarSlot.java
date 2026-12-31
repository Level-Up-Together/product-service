package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Comment;

/** 유저가 지금 입은 부위 — 슬롯마다 한 행. {@link UserAvatar} 가 만들고 고치고 지운다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "user_avatar_slot",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_user_avatar_slot",
                        columnNames = {"user_id", "slot"}),
        indexes = @Index(name = "idx_user_avatar_slot_part", columnList = "part_id"))
@Comment("유저가 지금 입은 부위")
public class UserAvatarSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("ID")
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @Comment("유저 ID")
    private UserAvatar avatar;

    /** 만든 뒤에는 바꾸지 않는다 — 다른 부위로 갈아입으면 같은 행의 부위만 바뀐다 */
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "slot", nullable = false, length = 20, updatable = false)
    @Comment("슬롯")
    private AvatarSlot slot;

    @NotNull
    @Column(name = "part_id", nullable = false)
    @Comment("입은 부위 ID")
    private Long partId;

    UserAvatarSlot(UserAvatar avatar, AvatarSlot slot, Long partId) {
        this.avatar = avatar;
        this.slot = slot;
        this.partId = partId;
    }

    void changePart(Long partId) {
        this.partId = partId;
    }
}
