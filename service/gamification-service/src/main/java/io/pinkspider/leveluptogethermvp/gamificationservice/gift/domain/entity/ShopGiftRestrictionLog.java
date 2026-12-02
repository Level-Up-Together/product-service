package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionAction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

/** LUT-887: 선물 제한·해제 이력 — 추가만 한다. 시각은 {@code created_at}. */
@Entity
@Getter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "shop_gift_restriction_log",
        indexes = @Index(name = "idx_shop_gift_restriction_log_user", columnList = "user_id, id"))
@Comment("선물 제한·해제 이력")
public class ShopGiftRestrictionLog extends LocalDateTimeBaseEntity {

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
    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 20)
    @Comment("동작 (RESTRICT/LIFT)")
    private ShopGiftRestrictionAction action;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    @Comment("출처 (AUTO_REFUND/ADMIN)")
    private ShopGiftRestrictionSource source;

    @Column(name = "reason")
    @Comment("사유")
    private String reason;

    @Column(name = "admin_id")
    @Comment("운영자 ID (자동 제한은 NULL)")
    private Long adminId;

    public static ShopGiftRestrictionLog of(
            String userId,
            ShopGiftRestrictionAction action,
            ShopGiftRestrictionSource source,
            String reason,
            Long adminId) {
        return ShopGiftRestrictionLog.builder()
                .userId(userId)
                .action(action)
                .source(source)
                .reason(reason)
                .adminId(adminId)
                .build();
    }
}
