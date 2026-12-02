package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRevokeReason;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

/**
 * LUT-887: 상점 아이템 선물 원장 — 보낸 사람·받는 사람·아이템·차감 핑크 다이아·메시지·상태.
 *
 * <p>{@code (sender_id, idempotency_key)} 유니크가 같은 요청의 이중 처리를 막는다(키가 없는 요청은 겹치지 않는다). 회수는 행을 지우지 않고
 * {@code REVOKED} 로 남긴다 — 어느 결제 건 환불로 회수됐는지({@code revoked_purchase_id})가 운영 기록이다.
 */
@Entity
@Getter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "shop_gift",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_shop_gift_sender_key",
                        columnNames = {"sender_id", "idempotency_key"}),
        indexes = {
            @Index(name = "idx_shop_gift_sender", columnList = "sender_id, created_at"),
            @Index(name = "idx_shop_gift_recipient", columnList = "recipient_id, created_at")
        })
@Comment("상점 아이템 선물 원장")
public class ShopGift extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("선물 ID")
    private Long id;

    @NotNull
    @Column(name = "sender_id", nullable = false)
    @Comment("보낸 사람 유저 ID")
    private String senderId;

    @NotNull
    @Column(name = "recipient_id", nullable = false)
    @Comment("받는 사람 유저 ID")
    private String recipientId;

    @NotNull
    @Column(name = "shop_item_id", nullable = false)
    @Comment("선물한 상점 아이템 ID")
    private Long shopItemId;

    @NotNull
    @Column(name = "price_pink", nullable = false)
    @Comment("보낸 사람에게서 차감한 핑크 다이아")
    private Integer pricePink;

    @Column(name = "message", length = 120)
    @Comment("한 줄 메시지 (금칙어를 가린 뒤 문장)")
    private String message;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Comment("상태 (DELIVERED/REVOKED)")
    @Builder.Default
    private ShopGiftStatus status = ShopGiftStatus.DELIVERED;

    @Column(name = "idempotency_key", length = 64)
    @Comment("보낸 사람이 붙인 Idempotency-Key")
    private String idempotencyKey;

    @Column(name = "opened_at")
    @Comment("받는 사람이 선물 상자를 연 시각")
    private LocalDateTime openedAt;

    @Column(name = "revoked_at")
    @Comment("회수 시각")
    private LocalDateTime revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revoke_reason", length = 20)
    @Comment("회수 사유 (REFUND)")
    private ShopGiftRevokeReason revokeReason;

    @Column(name = "revoked_purchase_id")
    @Comment("회수를 일으킨 환불 결제 건 ID")
    private Long revokedPurchaseId;

    public static ShopGift deliver(
            String senderId,
            String recipientId,
            Long shopItemId,
            int pricePink,
            String message,
            String idempotencyKey) {
        return ShopGift.builder()
                .senderId(senderId)
                .recipientId(recipientId)
                .shopItemId(shopItemId)
                .pricePink(pricePink)
                .message(message)
                .idempotencyKey(idempotencyKey)
                .status(ShopGiftStatus.DELIVERED)
                .build();
    }

    public boolean isDelivered() {
        return this.status == ShopGiftStatus.DELIVERED;
    }

    /** 선물 상자 열기 — 처음 연 시각만 남긴다(여러 번 불러도 같은 값) */
    public void open(LocalDateTime now) {
        if (this.openedAt == null) {
            this.openedAt = now;
        }
    }

    /** 환불 회수 — 이미 회수된 선물은 처음 기록을 그대로 둔다 */
    public void revokeByRefund(Long purchaseId, LocalDateTime now) {
        if (this.status == ShopGiftStatus.REVOKED) {
            return;
        }
        this.status = ShopGiftStatus.REVOKED;
        this.revokedAt = now;
        this.revokeReason = ShopGiftRevokeReason.REFUND;
        this.revokedPurchaseId = purchaseId;
    }
}
