package io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondRefundResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftRevokeService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRevokeResult;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-887: 다이아 결제 건 환불 처리 — 환불 표시 + 선물 회수, 멱등, 없는 결제 건. */
@ExtendWith(MockitoExtension.class)
class DiamondRefundServiceTest {

    private static final Long PURCHASE_ID = 11L;

    @Mock private DiamondBundlePurchaseRepository purchaseRepository;
    @Mock private ShopGiftRevokeService giftRevokeService;

    @InjectMocks private DiamondRefundService service;

    private static DiamondBundlePurchase purchase(DiamondPurchaseStatus status) {
        DiamondBundlePurchase purchase =
                DiamondBundlePurchase.builder()
                        .userId("sender-1")
                        .bundleId(1L)
                        .platform("ios")
                        .storeProductId("diamond_box_1")
                        .storeTransactionId("2000001")
                        .diamondCount(100)
                        .status(status)
                        .build();
        setId(purchase, PURCHASE_ID);
        return purchase;
    }

    @Test
    @DisplayName("결제 건을 환불로 표시한 뒤(먼저 flush) 그 핑크가 쓰인 선물을 회수한다")
    void refundsAndRevokes() {
        DiamondBundlePurchase purchase = purchase(DiamondPurchaseStatus.PAID);
        when(purchaseRepository.findByIdForUpdate(PURCHASE_ID)).thenReturn(Optional.of(purchase));
        when(giftRevokeService.revokeForRefundedPurchase(PURCHASE_ID))
                .thenReturn(new ShopGiftRevokeResult(List.of(501L, 502L), List.of("sender-1")));

        DiamondRefundResponse response =
                service.refundByPurchaseId(PURCHASE_ID, "admin").orElseThrow();

        assertThat(response.purchaseId()).isEqualTo(PURCHASE_ID);
        assertThat(response.alreadyRefunded()).isFalse();
        assertThat(response.revokedGiftIds()).containsExactly(501L, 502L);
        assertThat(response.restrictedUserIds()).containsExactly("sender-1");
        assertThat(purchase.getStatus()).isEqualTo(DiamondPurchaseStatus.REFUNDED);
        assertThat(purchase.getRefundedAt()).isNotNull();

        // 선물 관련 환불 건수 집계가 이 건을 세도록 환불 표시가 회수보다 먼저 반영된다
        InOrder order = inOrder(purchaseRepository, giftRevokeService);
        order.verify(purchaseRepository).saveAndFlush(purchase);
        order.verify(giftRevokeService).revokeForRefundedPurchase(PURCHASE_ID);
    }

    @Test
    @DisplayName("이미 환불 처리된 건이면 아무것도 하지 않는다 (멱등)")
    void alreadyRefunded() {
        DiamondBundlePurchase purchase = purchase(DiamondPurchaseStatus.REFUNDED);
        LocalDateTime firstRefundedAt = LocalDateTime.of(2026, 12, 1, 0, 0);
        purchase.setRefundedAt(firstRefundedAt);
        when(purchaseRepository.findByIdForUpdate(PURCHASE_ID)).thenReturn(Optional.of(purchase));

        DiamondRefundResponse response =
                service.refundByPurchaseId(PURCHASE_ID, "admin").orElseThrow();

        assertThat(response.alreadyRefunded()).isTrue();
        assertThat(response.revokedGiftIds()).isEmpty();
        assertThat(response.restrictedUserIds()).isEmpty();
        assertThat(purchase.getRefundedAt()).isEqualTo(firstRefundedAt);
        verify(purchaseRepository, never()).saveAndFlush(any());
        verifyNoInteractions(giftRevokeService);
    }

    @Test
    @DisplayName("없는 결제 건은 빈 값 — 회수도 없다")
    void purchaseNotFound() {
        when(purchaseRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        assertThat(service.refundByPurchaseId(999L, "admin")).isEmpty();
        verifyNoInteractions(giftRevokeService);
    }

    @Test
    @DisplayName("스토어 거래 ID 로 찾아 환불한다 — 스토어가 알려 준 환불 시각을 남긴다")
    void refundByStoreTransactionId() {
        DiamondBundlePurchase purchase = purchase(DiamondPurchaseStatus.PAID);
        LocalDateTime storeRefundedAt = LocalDateTime.of(2026, 12, 2, 4, 30);
        when(purchaseRepository.findByStoreTransactionIdForUpdate("2000001"))
                .thenReturn(Optional.of(purchase));
        when(giftRevokeService.revokeForRefundedPurchase(PURCHASE_ID))
                .thenReturn(ShopGiftRevokeResult.none());

        DiamondRefundResponse response =
                service.refundByStoreTransactionId("2000001", storeRefundedAt, "apple")
                        .orElseThrow();

        assertThat(response.alreadyRefunded()).isFalse();
        assertThat(response.revokedGiftIds()).isEmpty();
        assertThat(purchase.getStatus()).isEqualTo(DiamondPurchaseStatus.REFUNDED);
        assertThat(purchase.getRefundedAt()).isEqualTo(storeRefundedAt);
    }

    @Test
    @DisplayName("거래 ID 가 비었거나 다이아 결제 건이 아니면 빈 값 (구독 등 다른 거래)")
    void storeTransactionNotDiamond() {
        when(purchaseRepository.findByStoreTransactionIdForUpdate("sub-token"))
                .thenReturn(Optional.empty());

        assertThat(service.refundByStoreTransactionId(null, null, "google")).isEmpty();
        assertThat(service.refundByStoreTransactionId("  ", null, "google")).isEmpty();
        assertThat(service.refundByStoreTransactionId("sub-token", null, "google")).isEmpty();
        verify(giftRevokeService, never()).revokeForRefundedPurchase(anyLong());
    }
}
