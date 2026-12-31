package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * 아바타 상점에서 다이아로 산 기록 — 한 번 결제에 한 행. 부위 하나를 샀으면 {@code partId}, 묶음을 샀으면 {@code bundleId} 를 쓴다. 다이아
 * 원장({@code diamond_history}, 타입 {@code AVATAR_SHOP})의 {@code source_id} 가 이 행의 ID 다.
 *
 * <p>{@code (user_id, idempotency_key)} 유니크가 같은 요청의 이중 결제를 막는다(키가 없는 요청은 겹치지 않는다). 행을 먼저 넣어 ID 를
 * 얻고({@link #beginPart}), 다이아를 뺀 뒤 블루·핑크에서 나간 양을 적는다({@link #settle}) — 같은 트랜잭션 안이라 결제가 실패하면 행도 남지
 * 않는다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "avatar_purchase",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_avatar_purchase_user_key",
                        columnNames = {"user_id", "idempotency_key"}),
        indexes = {
            @Index(name = "idx_avatar_purchase_user", columnList = "user_id, id"),
            @Index(name = "idx_avatar_purchase_part", columnList = "part_id")
        })
@Comment("아바타 상점 구매 기록")
public class AvatarPurchase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("구매 기록 ID")
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false)
    @Comment("산 유저 ID")
    private String userId;

    @Column(name = "part_id")
    @Comment("산 부위 avatar_part.id (묶음 구매면 NULL)")
    private Long partId;

    @Column(name = "bundle_id")
    @Comment("산 묶음 ID (부위 하나를 샀으면 NULL)")
    private Long bundleId;

    @NotNull
    @Column(name = "price", nullable = false)
    @Comment("낸 다이아 합계")
    private Integer price;

    @NotNull
    @Column(name = "blue_spent", nullable = false)
    @Comment("블루 다이아에서 나간 양")
    private Integer blueSpent;

    @NotNull
    @Column(name = "pink_spent", nullable = false)
    @Comment("핑크 다이아에서 나간 양")
    private Integer pinkSpent;

    @Column(name = "idempotency_key", length = 64)
    @Comment("요청의 Idempotency-Key (NULL = 키 없는 요청)")
    private String idempotencyKey;

    @NotNull
    @Column(name = "created_at", nullable = false, updatable = false)
    @Comment("결제 시각(UTC)")
    private LocalDateTime createdAt;

    /** 부위 하나를 사는 기록을 연다 — 블루·핑크에서 나간 양은 다이아를 뺀 뒤 {@link #settle} 로 적는다 */
    public static AvatarPurchase beginPart(
            String userId, Long partId, int price, String idempotencyKey) {
        AvatarPurchase purchase = new AvatarPurchase();
        purchase.userId = userId;
        purchase.partId = partId;
        purchase.price = price;
        purchase.blueSpent = 0;
        purchase.pinkSpent = 0;
        purchase.idempotencyKey = idempotencyKey;
        purchase.createdAt = LocalDateTime.now();
        return purchase;
    }

    /** 묶음을 사는 기록을 연다 — {@code price} 는 묶음 가격이 아니라 이 유저가 낼 값(가진 부위의 낱개 가격을 뺀 값)이다 */
    public static AvatarPurchase beginBundle(
            String userId, Long bundleId, int price, String idempotencyKey) {
        AvatarPurchase purchase = beginPart(userId, null, price, idempotencyKey);
        purchase.bundleId = bundleId;
        return purchase;
    }

    /** 다이아를 뺀 결과를 적는다 — 블루에서 나간 양과 핑크에서 나간 양의 합이 가격이다 */
    public void settle(int blueSpent, int pinkSpent) {
        this.blueSpent = blueSpent;
        this.pinkSpent = pinkSpent;
    }
}
