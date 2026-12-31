package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Comment;

/**
 * 유저가 가진 부위 — 구매·레벨 보상·운영 지급으로 얻은 것만 행이 있다. 기본 제공 부위(판매 중·판매 끝)는 행 없이 모든 유저가 가진 것으로 본다({@code
 * AvatarOutfitRule.ownedByEveryone}).
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "user_avatar_part",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_user_avatar_part",
                        columnNames = {"user_id", "part_id"}),
        indexes = @Index(name = "idx_user_avatar_part_part", columnList = "part_id"))
@Comment("유저가 가진 부위")
public class UserAvatarPart {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("ID")
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false)
    @Comment("유저 ID")
    private String userId;

    @NotNull
    @Column(name = "part_id", nullable = false)
    @Comment("부위 ID")
    private Long partId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "acquire_source", nullable = false, length = 20)
    @Comment("얻은 길 (PURCHASE|LEVEL|ADMIN)")
    private AvatarAcquireSource acquireSource;

    @Column(name = "paid_price")
    @Comment("낸 다이아 (구매가 아니면 NULL)")
    private Integer paidPrice;

    @NotNull
    @Column(name = "acquired_at", nullable = false)
    @Comment("얻은 시각")
    private LocalDateTime acquiredAt;

    @Column(name = "purchase_id")
    @Comment("이 부위를 얻은 구매 기록 avatar_purchase.id (구매가 아니면 NULL)")
    private Long purchaseId;

    /** 구매가 아닌 길(레벨 보상·운영 지급)로 얻은 부위 */
    public UserAvatarPart(
            String userId,
            Long partId,
            AvatarAcquireSource acquireSource,
            Integer paidPrice,
            LocalDateTime acquiredAt) {
        this(userId, partId, acquireSource, paidPrice, acquiredAt, null);
    }

    /**
     * @param paidPrice 낱개로 사며 낸 값(묶음으로 얻었으면 null — 값은 구매 기록에 있다)
     * @param purchaseId 이 부위를 얻은 구매 기록(구매가 아니면 null)
     */
    public UserAvatarPart(
            String userId,
            Long partId,
            AvatarAcquireSource acquireSource,
            Integer paidPrice,
            LocalDateTime acquiredAt,
            Long purchaseId) {
        this.userId = userId;
        this.partId = partId;
        this.acquireSource = acquireSource;
        this.paidPrice = paidPrice;
        this.acquiredAt = acquiredAt;
        this.purchaseId = purchaseId;
    }
}
