package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

/**
 * LUT-887: 선물 기능 제한 — 유저당 1행으로 지금 상태만 든다. 제한·해제가 있을 때마다 {@link ShopGiftRestrictionLog} 에 이력 행을 더한다.
 * 제한된 유저는 선물을 보낼 수 없다(받는 것은 막지 않는다).
 */
@Entity
@Getter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "shop_gift_restriction",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_shop_gift_restriction_user",
                        columnNames = {"user_id"}))
@Comment("선물 기능 제한 (현재 상태)")
public class ShopGiftRestriction extends LocalDateTimeBaseEntity {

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
    @Column(name = "active", nullable = false)
    @Comment("지금 제한 중인가")
    @Builder.Default
    private Boolean active = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", length = 20)
    @Comment("마지막 제한의 출처 (AUTO_REFUND/ADMIN)")
    private ShopGiftRestrictionSource source;

    @Column(name = "reason")
    @Comment("마지막 제한·해제 사유")
    private String reason;

    @Column(name = "admin_id")
    @Comment("마지막으로 제한·해제한 운영자 ID")
    private Long adminId;

    @Column(name = "restricted_at")
    @Comment("제한 시각")
    private LocalDateTime restrictedAt;

    @Column(name = "lifted_at")
    @Comment("해제 시각")
    private LocalDateTime liftedAt;

    public boolean isActive() {
        return Boolean.TRUE.equals(this.active);
    }

    public void restrict(
            ShopGiftRestrictionSource source, String reason, Long adminId, LocalDateTime now) {
        this.active = true;
        this.source = source;
        this.reason = reason;
        this.adminId = adminId;
        this.restrictedAt = now;
        this.liftedAt = null;
    }

    /** 해제 — 어떤 제한이었는지(source·restricted_at)는 남기고 사유·운영자·해제 시각을 덮어쓴다 */
    public void lift(String reason, Long adminId, LocalDateTime now) {
        this.active = false;
        this.reason = reason;
        this.adminId = adminId;
        this.liftedAt = now;
    }
}
