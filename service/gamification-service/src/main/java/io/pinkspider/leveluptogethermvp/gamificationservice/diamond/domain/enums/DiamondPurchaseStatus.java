package io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * LUT-401: 다이아 묶음상품 IAP 구매 건의 결제 상태.
 *
 * <p>구매 시점에는 항상 {@code PAID}로 저장된다. {@code REFUNDED} 전환은 LUT-887 의 {@code DiamondRefundService} 가
 * 한다 — 스토어 환불 알림(Apple Server Notifications V2 / Google RTDN voidedPurchase) 또는 운영자 수동 처리(내부 API).
 */
@Getter
@RequiredArgsConstructor
public enum DiamondPurchaseStatus {
    PAID("결제완료"),
    REFUNDED("환불됨");

    private final String description;
}
