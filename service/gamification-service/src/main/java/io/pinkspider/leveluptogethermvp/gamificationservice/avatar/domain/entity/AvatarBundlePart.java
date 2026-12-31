package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/** 아바타 묶음에 든 부위 한 개 — 묶음마다 같은 부위는 한 번만 든다 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "avatar_bundle_part",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_avatar_bundle_part",
                        columnNames = {"bundle_id", "part_id"}),
        indexes = @Index(name = "idx_avatar_bundle_part_part", columnList = "part_id"))
@Comment("아바타 묶음에 든 부위")
public class AvatarBundlePart {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("ID")
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bundle_id", nullable = false)
    @Comment("묶음 ID")
    private AvatarBundle bundle;

    @NotNull
    @Column(name = "part_id", nullable = false, updatable = false)
    @Comment("든 부위 avatar_part.id")
    private Long partId;

    AvatarBundlePart(AvatarBundle bundle, Long partId) {
        this.bundle = bundle;
        this.partId = partId;
    }
}
