package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.apple.itunes.storekit.model.JWSTransactionDecodedPayload;
import io.pinkspider.global.exception.CustomException;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.AppleSubscriptionNotification;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto.GoogleSubscriptionState;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionWebhookService 테스트 (LUT-452)")
class SubscriptionWebhookServiceTest {

    @Mock private SubscriptionVerificationService verificationService;

    @Mock private SubscriptionWebhookTxService webhookTxService;

    @Mock private RtdnMetrics metrics;

    @InjectMocks private SubscriptionWebhookService webhookService;

    private static String b64(String json) {
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    @Nested
    @DisplayName("Apple (ASSN V2)")
    class AppleTest {

        @Test
        @DisplayName("서명 검증 통과 알림은 적용 서비스로 넘긴다")
        void validNotificationApplied() {
            AppleSubscriptionNotification notification =
                    new AppleSubscriptionNotification(
                            "DID_RENEW",
                            null,
                            new JWSTransactionDecodedPayload().originalTransactionId("orig-tx-001"),
                            null);
            when(verificationService.decodeAppleNotification("signed")).thenReturn(notification);

            webhookService.handleAppleNotification("signed");

            verify(webhookTxService).applyAppleNotification(notification);
        }

        @Test
        @DisplayName("매핑 없는 상품(120801)은 삼키고 정상 반환한다 — 재전송해도 같은 결과 (LUT-661)")
        void unknownProductDiscarded() {
            AppleSubscriptionNotification notification =
                    new AppleSubscriptionNotification(
                            "SUBSCRIBED",
                            null,
                            new JWSTransactionDecodedPayload().productId("membership_promo"),
                            null);
            when(verificationService.decodeAppleNotification("signed")).thenReturn(notification);
            doThrow(new CustomException("120801", "error.subscription.unknown_product"))
                    .when(webhookTxService)
                    .applyAppleNotification(notification);

            assertThatCode(() -> webhookService.handleAppleNotification("signed"))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("그 밖의 적용 실패는 그대로 전파한다 — 5xx 로 재전송을 받는다")
        void otherApplyFailurePropagates() {
            AppleSubscriptionNotification notification =
                    new AppleSubscriptionNotification("DID_RENEW", null, null, null);
            when(verificationService.decodeAppleNotification("signed")).thenReturn(notification);
            doThrow(new CustomException("120702", "error.iap.verification_failed"))
                    .when(webhookTxService)
                    .applyAppleNotification(notification);

            assertThatThrownBy(() -> webhookService.handleAppleNotification("signed"))
                    .isInstanceOf(CustomException.class);
        }

        @Test
        @DisplayName("서명 검증 실패는 삼키고 정상 반환한다 — 재전송 무의미")
        void signatureFailureAcked() {
            when(verificationService.decodeAppleNotification("bad"))
                    .thenThrow(new CustomException("120702", "error.iap.verification_failed"));

            assertThatCode(() -> webhookService.handleAppleNotification("bad"))
                    .doesNotThrowAnyException();
            verify(webhookTxService, never()).applyAppleNotification(any());
        }

        @Test
        @DisplayName("TEST 알림은 적용 없이 수신만 확인한다")
        void testNotificationAcked() {
            when(verificationService.decodeAppleNotification("signed"))
                    .thenReturn(new AppleSubscriptionNotification("TEST", null, null, null));

            webhookService.handleAppleNotification("signed");

            verify(webhookTxService, never()).applyAppleNotification(any());
        }

        @Test
        @DisplayName("빈 payload는 스킵한다")
        void blankPayloadSkipped() {
            webhookService.handleAppleNotification(" ");

            verify(webhookTxService, never()).applyAppleNotification(any());
        }
    }

    @Nested
    @DisplayName("Google (RTDN)")
    class GoogleTest {

        @Test
        @DisplayName("구독 알림은 Play API 재조회 후 상태를 적용한다 (RTDN은 트리거)")
        void subscriptionNotificationRefetchesAndApplies() {
            GoogleSubscriptionState state =
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            LocalDateTime.now().plusMonths(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE");
            when(verificationService.fetchGoogleSubscription("token-001")).thenReturn(state);

            webhookService.handleGoogleNotification(
                    b64(
                            "{\"version\":\"1.0\",\"packageName\":\"pkg\","
                                + "\"subscriptionNotification\":{\"version\":\"1.0\",\"notificationType\":2,"
                                + "\"purchaseToken\":\"token-001\",\"subscriptionId\":\"membership\"}}"));

            verify(webhookTxService).applyGoogleState(eq("token-001"), eq(state), any());
        }

        @Test
        @DisplayName("매핑 없는 상품(120801)은 dropped(unknown_product) 로 폐기한다 — Pub/Sub 재시도 중단 (LUT-661)")
        void unknownProductDroppedWithMetric() {
            GoogleSubscriptionState state =
                    new GoogleSubscriptionState(
                            "membership_promo",
                            "3m",
                            null,
                            LocalDateTime.now().plusMonths(3),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE");
            when(verificationService.fetchGoogleSubscription("token-001")).thenReturn(state);
            doThrow(new CustomException("120801", "error.subscription.unknown_product"))
                    .when(webhookTxService)
                    .applyGoogleState(eq("token-001"), eq(state), any());

            assertThatCode(
                            () ->
                                    webhookService.handleGoogleNotification(
                                            b64(
                                                    "{\"version\":\"1.0\",\"packageName\":\"pkg\","
                                                        + "\"subscriptionNotification\":{\"version\":\"1.0\",\"notificationType\":4,"
                                                        + "\"purchaseToken\":\"token-001\",\"subscriptionId\":\"membership_promo\"}}")))
                    .doesNotThrowAnyException();

            verify(metrics).dropped("unknown_product");
        }

        @Test
        @DisplayName("그 밖의 적용 실패는 전파한다 — dropped 카운터 없이 5xx 재시도")
        void otherApplyFailurePropagates() {
            GoogleSubscriptionState state =
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            LocalDateTime.now().plusMonths(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE");
            when(verificationService.fetchGoogleSubscription("token-001")).thenReturn(state);
            doThrow(new CustomException("120702", "error.iap.verification_failed"))
                    .when(webhookTxService)
                    .applyGoogleState(eq("token-001"), eq(state), any());

            assertThatThrownBy(
                            () ->
                                    webhookService.handleGoogleNotification(
                                            b64(
                                                    "{\"version\":\"1.0\",\"packageName\":\"pkg\","
                                                        + "\"subscriptionNotification\":{\"version\":\"1.0\",\"notificationType\":2,"
                                                        + "\"purchaseToken\":\"token-001\",\"subscriptionId\":\"membership\"}}")))
                    .isInstanceOf(CustomException.class);
            verify(metrics, never()).dropped(anyString());
        }

        @Test
        @DisplayName("REVOKED(12)는 재조회 없이 즉시 권한 종료한다")
        void revokedEndsImmediately() {
            webhookService.handleGoogleNotification(
                    b64(
                            "{\"subscriptionNotification\":{\"notificationType\":12,"
                                    + "\"purchaseToken\":\"token-001\"}}"));

            verify(webhookTxService).revokeByPurchaseToken("token-001");
            verify(verificationService, never()).fetchGoogleSubscription(anyString());
        }

        @Test
        @DisplayName("voidedPurchaseNotification(환불)은 권한을 종료한다")
        void voidedPurchaseRevokes() {
            webhookService.handleGoogleNotification(
                    b64(
                            "{\"voidedPurchaseNotification\":{\"purchaseToken\":\"token-001\","
                                    + "\"orderId\":\"GPA.1234\",\"productType\":1}}"));

            verify(webhookTxService).revokeByPurchaseToken("token-001", "GPA.1234");
        }

        @Test
        @DisplayName("LUT-887: 일회성 상품(productType 2) 환불은 다이아 환불로 넘긴다 — 구독 환불 경로를 타지 않는다")
        void voidedOneTimeProductRefundsDiamondPurchase() {
            when(webhookTxService.refundGoogleDiamondPurchase("token-diamond")).thenReturn(true);

            webhookService.handleGoogleNotification(
                    b64(
                            "{\"voidedPurchaseNotification\":{\"purchaseToken\":\"token-diamond\","
                                + "\"orderId\":\"GPA.5678\",\"productType\":2,\"refundType\":1}}"));

            verify(webhookTxService).refundGoogleDiamondPurchase("token-diamond");
            verify(webhookTxService, never()).revokeByPurchaseToken(any(), any());
            verify(metrics).received("voided-product");
            verify(metrics, never()).dropped(anyString());
        }

        @Test
        @DisplayName("LUT-887: 일회성 상품 환불인데 맞는 결제 건이 없으면 폐기 카운터만 남긴다 (200 응답)")
        void voidedOneTimeProductUnmatched() {
            when(webhookTxService.refundGoogleDiamondPurchase("token-unknown")).thenReturn(false);

            webhookService.handleGoogleNotification(
                    b64(
                            "{\"voidedPurchaseNotification\":{\"purchaseToken\":\"token-unknown\","
                                    + "\"productType\":2}}"));

            verify(metrics).received("voided-product");
            verify(metrics).dropped("voided_product_unmatched");
        }

        @Test
        @DisplayName("LUT-887: productType 이 없는 환불 알림은 예전처럼 구독 환불 경로로 간다")
        void voidedWithoutProductTypeGoesToSubscriptionPath() {
            webhookService.handleGoogleNotification(
                    b64("{\"voidedPurchaseNotification\":{\"purchaseToken\":\"token-001\"}}"));

            verify(webhookTxService).revokeByPurchaseToken("token-001", null);
            verify(webhookTxService, never()).refundGoogleDiamondPurchase(anyString());
            verify(metrics).received("voided");
        }

        @Test
        @DisplayName("가격 변경 동의(8)도 최신 상태로 동기화한다")
        void priceChangeConfirmedSyncs() {
            GoogleSubscriptionState state =
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            LocalDateTime.now().plusMonths(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE");
            when(verificationService.fetchGoogleSubscription("token-001")).thenReturn(state);

            webhookService.handleGoogleNotification(
                    b64(
                            "{\"subscriptionNotification\":{\"notificationType\":8,"
                                    + "\"purchaseToken\":\"token-001\"}}"));

            verify(webhookTxService).applyGoogleState(eq("token-001"), eq(state), any());
        }

        @Test
        @DisplayName("테스트 알림은 수신만 확인한다")
        void testNotificationAcked() {
            webhookService.handleGoogleNotification(
                    b64("{\"testNotification\":{\"version\":\"1.0\"}}"));

            verify(webhookTxService, never()).applyGoogleState(anyString(), any(), any());
        }

        @Test
        @DisplayName("잘못된 base64/JSON은 삼키고 정상 반환한다 — 재전송 무의미")
        void malformedPayloadAcked() {
            assertThatCode(() -> webhookService.handleGoogleNotification("!!not-base64!!"))
                    .doesNotThrowAnyException();
            assertThatCode(() -> webhookService.handleGoogleNotification(null))
                    .doesNotThrowAnyException();
            verify(webhookTxService, never()).applyGoogleState(anyString(), any(), any());
        }

        @Test
        @DisplayName("재조회 실패(잘못된 토큰)는 삼키고 정상 반환한다")
        void refetchFailureAcked() {
            when(verificationService.fetchGoogleSubscription("token-001"))
                    .thenThrow(new CustomException("120702", "error.iap.verification_failed"));

            assertThatCode(
                            () ->
                                    webhookService.handleGoogleNotification(
                                            b64(
                                                    "{\"subscriptionNotification\":{\"notificationType\":2,"
                                                        + "\"purchaseToken\":\"token-001\"}}")))
                    .doesNotThrowAnyException();
            verify(webhookTxService, never()).applyGoogleState(anyString(), any(), any());
        }

        @Test
        @DisplayName("LUT-617: eventTimeMillis 를 UTC 시각으로 넘긴다 — 결제 이력 occurred_at 폴백")
        void eventTimePassedThrough() {
            GoogleSubscriptionState state =
                    new GoogleSubscriptionState(
                            "membership",
                            "1m",
                            null,
                            LocalDateTime.now().plusMonths(1),
                            true,
                            false,
                            "SUBSCRIPTION_STATE_ACTIVE");
            when(verificationService.fetchGoogleSubscription("token-001")).thenReturn(state);

            // 2026-10-26T03:32:00Z
            webhookService.handleGoogleNotification(
                    b64(
                            "{\"version\":\"1.0\",\"packageName\":\"pkg\",\"eventTimeMillis\":\"1792985520000\","
                                + "\"subscriptionNotification\":{\"notificationType\":2,"
                                + "\"purchaseToken\":\"token-001\"}}"));

            ArgumentCaptor<LocalDateTime> eventTime = ArgumentCaptor.forClass(LocalDateTime.class);
            verify(webhookTxService)
                    .applyGoogleState(eq("token-001"), eq(state), eventTime.capture());
            assertThat(eventTime.getValue()).isEqualTo(LocalDateTime.of(2026, 10, 26, 3, 32));
            verify(metrics).received("subscription-2");
        }

        @Test
        @DisplayName("LUT-617: 재조회 일시 실패(5xx·네트워크)는 삼키지 않는다 — 5xx 응답으로 Pub/Sub 재시도")
        void transientRefetchFailurePropagates() {
            when(verificationService.fetchGoogleSubscription("token-001"))
                    .thenThrow(new StoreTransientException("503", null));

            assertThatThrownBy(
                            () ->
                                    webhookService.handleGoogleNotification(
                                            b64(
                                                    "{\"subscriptionNotification\":{\"notificationType\":2,"
                                                        + "\"purchaseToken\":\"token-001\"}}")))
                    .isInstanceOf(StoreTransientException.class);
            verify(webhookTxService, never()).applyGoogleState(anyString(), any(), any());
            verify(metrics, never()).dropped(anyString());
        }

        @Test
        @DisplayName("LUT-617: 영구 실패·빈 페이로드·구독 아님은 폐기 사유 카운터를 남긴다")
        void dropsAreCounted() {
            when(verificationService.fetchGoogleSubscription("token-001"))
                    .thenThrow(new CustomException("120702", "error.iap.verification_failed"));
            webhookService.handleGoogleNotification(
                    b64(
                            "{\"subscriptionNotification\":{\"notificationType\":2,"
                                    + "\"purchaseToken\":\"token-001\"}}"));
            webhookService.handleGoogleNotification("");
            webhookService.handleGoogleNotification("!!not-base64!!");
            webhookService.handleGoogleNotification(b64("{\"oneTimeProductNotification\":{}}"));

            verify(metrics).dropped("refetch_rejected");
            verify(metrics).dropped("empty");
            verify(metrics).dropped("unparseable");
            verify(metrics).dropped("not_subscription");
            verify(metrics).received("other");
        }

        @Test
        @DisplayName("LUT-617: eventTimeMillis 가 없거나 0 이면 null")
        void parseEventTimeEdgeCases() throws Exception {
            com.fasterxml.jackson.databind.ObjectMapper om =
                    new com.fasterxml.jackson.databind.ObjectMapper();
            assertThat(SubscriptionWebhookService.parseEventTime(om.readTree("{}"))).isNull();
            assertThat(
                            SubscriptionWebhookService.parseEventTime(
                                    om.readTree("{\"eventTimeMillis\":\"0\"}")))
                    .isNull();
            assertThat(
                            SubscriptionWebhookService.parseEventTime(
                                    om.readTree("{\"eventTimeMillis\":\"abc\"}")))
                    .isNull();
        }
    }
}
