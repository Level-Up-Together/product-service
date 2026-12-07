package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.SubscriptionPlanMapping;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.AppleSubscriptionNotification;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.GoogleSubscriptionState;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * LUT-452: 스토어 구독 웹훅 수신 처리 — ASSN V2 / Google RTDN.
 *
 * <p><b>응답 규약</b>: 영구 실패(서명 불량·파싱 불가·미매칭·매핑 없는 상품 120801)는 여기서 삼키고 정상 반환한다 — 스토어가 재전송해도 결과가 같아 재시도가
 * 무의미하기 때문. DB 오류 등 일시 실패만 예외를 전파해 5xx 로 재전송을 받는다. 상태 적용은 전부 수렴형이라 at-least-once 멱등.
 *
 * <p>LUT-887: 환불 알림이 다이아 묶음(소모성·일회성) 거래의 것이면 다이아 환불로 넘긴다 — Apple 은 {@code REFUND}·{@code REVOKE} 의
 * 거래가 구독 행에 없고 다이아 결제 건에 있을 때, Google 은 {@code voidedPurchaseNotification.productType = 2}(또는 구독 행이
 * 없는 환불)일 때. 응답 규약은 같다(일시 실패만 5xx).
 *
 * <p><b>인증</b>: JWT 없이 열린 경로(permitAll) — Apple 은 signedPayload JWS 서명 검증이 인증이고, Google 은 페이로드를
 * 신뢰하지 않고 purchaseToken 으로 Play API 를 재조회해 위조를 무력화한다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SubscriptionWebhookService {

    // Google RTDN subscriptionNotification.notificationType
    static final int GOOGLE_TYPE_PRICE_CHANGE_CONFIRMED = 8;
    static final int GOOGLE_TYPE_REVOKED = 12;

    /** Google RTDN voidedPurchaseNotification.productType — 2 = 일회성 상품(다이아 묶음), 1 = 구독 */
    static final int GOOGLE_PRODUCT_TYPE_ONE_TIME = 2;

    private final SubscriptionVerificationService verificationService;
    private final SubscriptionWebhookTxService webhookTxService;
    private final RtdnMetrics metrics;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /** ASSN V2 — signedPayload 서명 검증 후 이벤트 적용 */
    public void handleAppleNotification(String signedPayload) {
        if (signedPayload == null || signedPayload.isBlank()) {
            log.warn("ASSN 빈 payload — 스킵");
            return;
        }
        AppleSubscriptionNotification notification;
        try {
            notification = verificationService.decodeAppleNotification(signedPayload);
        } catch (CustomException e) {
            // 서명 불량 — 재전송해도 같으니 정상 응답으로 재시도를 멈춘다
            log.error("ASSN 서명 검증 실패 — 폐기");
            return;
        }
        if ("TEST".equals(notification.notificationType())) {
            log.info("ASSN TEST 알림 수신 확인");
            return;
        }
        try {
            webhookTxService.applyAppleNotification(notification);
        } catch (CustomException e) {
            if (!isUnknownProduct(e)) {
                throw e;
            }
            // LUT-661: 매핑 없는 상품 — 코드에 플랜 매핑을 넣기 전까지 재전송해도 같으니 폐기한다(500 이면 Apple 이 계속 재전송)
            log.error(
                    "ASSN 매핑 없는 상품 — 폐기: type={}, productId={}",
                    notification.notificationType(),
                    notification.transaction() == null
                            ? null
                            : notification.transaction().getProductId());
        }
    }

    /** 매핑에 없는 상품(120801) — 웹훅에서는 영구 실패로 보고 폐기한다 (LUT-661) */
    private static boolean isUnknownProduct(CustomException e) {
        return SubscriptionPlanMapping.UNKNOWN_PRODUCT_CODE.equals(e.getCode());
    }

    /**
     * Google RTDN — base64 DeveloperNotification 파싱 후 Play API 재조회로 상태 적용.
     *
     * <p>LUT-617: 재조회의 <b>일시</b> 실패({@link StoreTransientException})는 잡지 않는다 — 5xx 로 응답해 Pub/Sub 가
     * 백오프 재시도한다. 예전엔 모든 실패를 폐기해 Google 장애 구간의 갱신이 원장에서 사라졌다. 수신·폐기는 {@link RtdnMetrics} 카운터로 남긴다.
     */
    public void handleGoogleNotification(String base64Data) {
        JsonNode notification = parseGoogleNotification(base64Data);
        if (notification == null) {
            return;
        }
        if (notification.has("testNotification")) {
            metrics.received("test");
            log.info("RTDN 테스트 알림 수신 확인");
            return;
        }

        // 환불(취소) 알림 — 별도 페이로드로 온다
        JsonNode voided = notification.path("voidedPurchaseNotification");
        if (voided.hasNonNull("purchaseToken")) {
            String voidedToken = voided.path("purchaseToken").asText();
            if (voided.path("productType").asInt(-1) == GOOGLE_PRODUCT_TYPE_ONE_TIME) {
                // LUT-887: 일회성 상품(다이아 묶음) 환불 — 결제 건 환불 표시 + 그 핑크가 쓰인 선물 회수
                metrics.received("voided-product");
                if (!webhookTxService.refundGoogleDiamondPurchase(voidedToken)) {
                    metrics.dropped("voided_product_unmatched");
                    log.warn("RTDN 일회성 상품 환불 매칭 결제 건 없음 — 스킵");
                }
                return;
            }
            metrics.received("voided");
            // LUT-663: 주문 ID 로 환불액(Orders API)을 찾는다 — 없으면 null
            // LUT-887: 구독 행이 없으면 다이아 묶음 결제인지도 본다(productType 이 없는 알림 대비)
            webhookTxService.revokeByPurchaseToken(
                    voidedToken, voided.path("orderId").asText(null));
            return;
        }

        JsonNode sub = notification.path("subscriptionNotification");
        if (!sub.hasNonNull("purchaseToken")) {
            metrics.received("other");
            metrics.dropped("not_subscription");
            log.info("RTDN 구독 알림 아님 — 스킵");
            return;
        }
        String purchaseToken = sub.path("purchaseToken").asText();
        int type = sub.path("notificationType").asInt(-1);
        metrics.received("subscription-" + type);

        if (type == GOOGLE_TYPE_REVOKED) {
            webhookTxService.revokeByPurchaseToken(purchaseToken);
            return;
        }
        if (type == GOOGLE_TYPE_PRICE_CHANGE_CONFIRMED) {
            log.info("RTDN 가격 변경 동의 수신");
            // 상태 변화는 없지만 최신 상태로 동기화해 둔다 (아래 공통 경로)
        }

        // RTDN 은 트리거 — 진실은 Play API 재조회 (페이로드 위조 방어 겸용)
        GoogleSubscriptionState state;
        try {
            state = verificationService.fetchGoogleSubscription(purchaseToken);
        } catch (CustomException e) {
            // 잘못된 토큰 등 영구 실패로 보고 폐기 — 재전송해도 같은 결과
            metrics.dropped("refetch_rejected");
            log.error("RTDN 상태 재조회 실패 — 폐기: type={}", type);
            return;
        }
        // LUT-617: 이벤트 발생 시각 — 주문 조회가 안 될 때 결제 이력 occurred_at 의 폴백 (처리 시점 now 보다 정확)
        try {
            webhookTxService.applyGoogleState(purchaseToken, state, parseEventTime(notification));
        } catch (CustomException e) {
            if (!isUnknownProduct(e)) {
                throw e;
            }
            // LUT-661: 매핑 없는 상품 — 500 이면 Pub/Sub 가 보존 기간 내내 재시도하므로 카운터만 남기고 폐기
            metrics.dropped("unknown_product");
            log.error(
                    "RTDN 매핑 없는 상품 — 폐기: type={}, productId={}, basePlanId={}",
                    type,
                    state.productId(),
                    state.basePlanId());
        }
    }

    /**
     * DeveloperNotification.eventTimeMillis(문자열 epoch millis) → UTC LocalDateTime, 없거나 이상하면 null
     */
    static LocalDateTime parseEventTime(JsonNode notification) {
        long millis = notification.path("eventTimeMillis").asLong(0);
        if (millis <= 0) {
            return null;
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC);
    }

    private JsonNode parseGoogleNotification(String base64Data) {
        if (base64Data == null || base64Data.isBlank()) {
            metrics.dropped("empty");
            log.warn("RTDN 빈 data — 스킵");
            return null;
        }
        try {
            String json =
                    new String(Base64.getDecoder().decode(base64Data), StandardCharsets.UTF_8);
            return objectMapper.readTree(json);
        } catch (Exception e) {
            metrics.dropped("unparseable");
            log.error("RTDN 페이로드 파싱 실패 — 폐기: {}", e.getMessage());
            return null;
        }
    }
}
