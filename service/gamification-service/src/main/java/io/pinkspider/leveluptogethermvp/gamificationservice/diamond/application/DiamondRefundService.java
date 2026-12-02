package io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondRefundResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.ShopGiftRevokeService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftRevokeResult;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-887: 다이아 묶음(핑크 다이아) 결제 건 환불 처리.
 *
 * <p>결제 건을 {@code REFUNDED} 로 표시하고(LUT-401 이 컬럼만 마련해 둔 것), 그 결제 건의 핑크가 쓰인 선물을 회수한다({@link
 * ShopGiftRevokeService} — 받는 사람 인벤토리 회수·알림·보낸 사람 선물 제한 판정). 한 트랜잭션이다.
 *
 * <p><b>하지 않는 것</b>: 다이아 잔액은 건드리지 않는다 — 환불된 결제로 받은 핑크 가운데 아직 남은 것을 회수하는 정책은 이번 범위 밖이다. 보낸 사람에게 추가
 * 차감도 없다.
 *
 * <p><b>멱등</b>: 이미 {@code REFUNDED} 면 아무것도 하지 않는다(스토어 알림은 여러 번 올 수 있고 운영자 수동 처리와 겹칠 수 있다). 같은 건의 동시
 * 처리는 행 잠금({@code FOR UPDATE})으로 줄 세운다.
 *
 * <p>부르는 곳 셋: Apple 서버 알림(소모성 거래의 REFUND·REVOKE), Google RTDN(일회성 상품의 voidedPurchase), 내부 API
 * {@code POST /api/internal/diamond-payments/{purchaseId}/refund}(운영자 수동·웹훅 누락 대비).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DiamondRefundService {

    private final DiamondBundlePurchaseRepository purchaseRepository;
    private final ShopGiftRevokeService giftRevokeService;

    /**
     * 결제 건 ID 로 환불 처리.
     *
     * @return 결제 건이 없으면 빈 값
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public Optional<DiamondRefundResponse> refundByPurchaseId(Long purchaseId, String source) {
        return purchaseRepository
                .findByIdForUpdate(purchaseId)
                .map(purchase -> refund(purchase, null, source));
    }

    /**
     * 스토어 거래 ID(iOS transactionId / Android purchaseToken — {@code store_transaction_id})로 환불 처리.
     *
     * @param refundedAt 스토어가 알려 준 환불 시각(UTC), 모르면 null → 지금
     * @return 그 거래의 다이아 결제 건이 없으면 빈 값(구독 등 다른 종류의 거래)
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public Optional<DiamondRefundResponse> refundByStoreTransactionId(
            String storeTransactionId, LocalDateTime refundedAt, String source) {
        if (storeTransactionId == null || storeTransactionId.isBlank()) {
            return Optional.empty();
        }
        return purchaseRepository
                .findByStoreTransactionIdForUpdate(storeTransactionId)
                .map(purchase -> refund(purchase, refundedAt, source));
    }

    private DiamondRefundResponse refund(
            DiamondBundlePurchase purchase, LocalDateTime refundedAt, String source) {
        if (purchase.getStatus() == DiamondPurchaseStatus.REFUNDED) {
            log.info("다이아 결제 환불 — 이미 처리됨: purchaseId={}, source={}", purchase.getId(), source);
            return DiamondRefundResponse.alreadyRefunded(purchase.getId());
        }
        purchase.setStatus(DiamondPurchaseStatus.REFUNDED);
        purchase.setRefundedAt(refundedAt != null ? refundedAt : LocalDateTime.now());
        // 아래 선물 관련 환불 건수 집계가 이 건을 세도록 먼저 반영한다
        purchaseRepository.saveAndFlush(purchase);

        ShopGiftRevokeResult revoked =
                giftRevokeService.revokeForRefundedPurchase(purchase.getId());
        log.info(
                "다이아 결제 환불 처리: purchaseId={}, userId={}, source={}, revokedGifts={},"
                        + " restrictedUsers={}",
                purchase.getId(),
                purchase.getUserId(),
                source,
                revoked.revokedGiftIds(),
                revoked.restrictedUserIds());
        return new DiamondRefundResponse(
                purchase.getId(), false, revoked.revokedGiftIds(), revoked.restrictedUserIds());
    }
}
