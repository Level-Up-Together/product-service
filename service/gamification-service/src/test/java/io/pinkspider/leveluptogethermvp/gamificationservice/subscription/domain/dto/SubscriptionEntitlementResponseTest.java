package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentIssue;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionStatus;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * LUT-1013: 구독 응답의 결제 밀림({@code payment_issue})·구독한 스토어({@code platform}) — 웹이 볼 JSON 모양을 실제 직렬화기로
 * 고정한다. 기존 필드의 값·뜻은 그대로여야 한다(구 앱·구 웹).
 */
@DisplayName("SubscriptionEntitlementResponse 테스트")
class SubscriptionEntitlementResponseTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 23, 12, 0, 0);

    private final ObjectMapper objectMapper = new LmObjectMapper();

    private UserSubscription.UserSubscriptionBuilder<?, ?> android() {
        return UserSubscription.builder()
                .userId("user-1")
                .platform("android")
                .productId("membership")
                .basePlanId("1y")
                .plan(SubscriptionPlan.ANNUAL)
                .startedAt(NOW.minusDays(30))
                .autoRenew(true)
                .trialUsed(true)
                .purchaseToken("token-001");
    }

    private JsonNode json(SubscriptionEntitlementResponse response) throws Exception {
        return objectMapper.readTree(objectMapper.writeValueAsString(response));
    }

    @Test
    @DisplayName("정상 구독 — payment_issue 는 키가 있고 값이 null, platform 은 구독한 스토어")
    void activeHasNullPaymentIssueKey() throws Exception {
        SubscriptionEntitlementResponse response =
                SubscriptionEntitlementResponse.of(
                        android().expiresAt(NOW.plusDays(300)).build(), NOW);

        assertThat(response.paymentIssue()).isNull();
        assertThat(response.platform()).isEqualTo("android");
        JsonNode node = json(response);
        assertThat(node.has("payment_issue")).isTrue();
        assertThat(node.get("payment_issue").isNull()).isTrue();
        assertThat(node.get("platform").asText()).isEqualTo("android");
        // 기존 필드는 그대로
        assertThat(node.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(node.get("is_entitled").asBoolean()).isTrue();
        assertThat(node.get("plan").asText()).isEqualTo("ANNUAL");
        assertThat(node.get("auto_renew").asBoolean()).isTrue();
        assertThat(node.get("trial_used").asBoolean()).isTrue();
        assertThat(node.get("grace_period_expires_at").isNull()).isTrue();
        assertThat(node.get("trial").isNull()).isTrue();
    }

    @Test
    @DisplayName(
            "Android 유예 — status 는 ACTIVE 그대로, payment_issue 가 GRACE_PERIOD, 기한은"
                    + " grace_period_expires_at")
    void androidGrace() throws Exception {
        LocalDateTime graceUntil = NOW.plusDays(14);
        SubscriptionEntitlementResponse response =
                SubscriptionEntitlementResponse.of(
                        android().expiresAt(graceUntil).gracePeriodExpiresAt(graceUntil).build(),
                        NOW);

        assertThat(response.status()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(response.isEntitled()).isTrue();
        assertThat(response.paymentIssue()).isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
        JsonNode node = json(response);
        assertThat(node.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(node.get("payment_issue").asText()).isEqualTo("GRACE_PERIOD");
        assertThat(node.get("grace_period_expires_at").asText()).isEqualTo("2027-01-06T12:00:00Z");
    }

    @Test
    @DisplayName("iOS 유예 — status GRACE_PERIOD, payment_issue GRACE_PERIOD, platform ios")
    void iosGrace() throws Exception {
        SubscriptionEntitlementResponse response =
                SubscriptionEntitlementResponse.of(
                        android()
                                .platform("ios")
                                .productId("membership_1y")
                                .basePlanId(null)
                                .purchaseToken(null)
                                .originalTransactionId("orig-tx-001")
                                .expiresAt(NOW.minusDays(1))
                                .gracePeriodExpiresAt(NOW.plusDays(15))
                                .paymentHold(true)
                                .build(),
                        NOW);

        JsonNode node = json(response);
        assertThat(node.get("status").asText()).isEqualTo("GRACE_PERIOD");
        assertThat(node.get("is_entitled").asBoolean()).isTrue();
        assertThat(node.get("payment_issue").asText()).isEqualTo("GRACE_PERIOD");
        assertThat(node.get("platform").asText()).isEqualTo("ios");
    }

    @Test
    @DisplayName("보류 — status 는 EXPIRED 그대로(새 값을 더하지 않는다), payment_issue 가 ON_HOLD")
    void onHold() throws Exception {
        SubscriptionEntitlementResponse response =
                SubscriptionEntitlementResponse.of(
                        android().expiresAt(NOW.minusDays(5)).paymentHold(true).build(), NOW);

        assertThat(response.status()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(response.isEntitled()).isFalse();
        assertThat(response.paymentIssue()).isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        JsonNode node = json(response);
        assertThat(node.get("status").asText()).isEqualTo("EXPIRED");
        assertThat(node.get("is_entitled").asBoolean()).isFalse();
        assertThat(node.get("payment_issue").asText()).isEqualTo("ON_HOLD");
        assertThat(node.get("platform").asText()).isEqualTo("android");
    }

    @Test
    @DisplayName("보류 표시가 남아 있어도 만료 뒤 60일이 지나면 payment_issue 는 null")
    void onHoldExpiresAfterSixtyDays() {
        SubscriptionEntitlementResponse response =
                SubscriptionEntitlementResponse.of(
                        android().expiresAt(NOW.minusDays(61)).paymentHold(true).build(), NOW);

        assertThat(response.status()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(response.paymentIssue()).isNull();
    }

    @Test
    @DisplayName("구독 이력 없음(NONE) — payment_issue 키는 그래도 싣고(null), platform 은 null")
    void noneKeepsPaymentIssueKey() throws Exception {
        SubscriptionEntitlementResponse response = SubscriptionEntitlementResponse.none();

        assertThat(response.status()).isEqualTo(SubscriptionStatus.NONE);
        assertThat(response.paymentIssue()).isNull();
        assertThat(response.platform()).isNull();
        JsonNode node = json(response);
        assertThat(node.has("payment_issue")).isTrue();
        assertThat(node.get("payment_issue").isNull()).isTrue();
        assertThat(node.has("platform")).isTrue();
        assertThat(node.get("platform").isNull()).isTrue();
        assertThat(node.get("status").asText()).isEqualTo("NONE");
        assertThat(node.get("is_entitled").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("검증(/verify) 응답도 같은 필드를 싣는다 — 결제 건의 체험 여부와 함께")
    void verifyResponseCarriesSameFields() {
        SubscriptionEntitlementResponse response =
                SubscriptionEntitlementResponse.of(
                        android().expiresAt(NOW.plusDays(3)).build(), NOW, true);

        assertThat(response.trial()).isTrue();
        assertThat(response.paymentIssue()).isNull();
        assertThat(response.platform()).isEqualTo("android");
    }

    @Test
    @DisplayName("null 을 빼는 직렬화 설정에서도 payment_issue 키는 남는다 — 웹이 키의 유무로 서버 지원 여부를 가린다")
    void paymentIssueKeySurvivesNonNullInclusion() throws Exception {
        ObjectMapper nonNull = new LmObjectMapper();
        nonNull.setSerializationInclusion(JsonInclude.Include.NON_NULL);

        JsonNode node =
                nonNull.readTree(
                        nonNull.writeValueAsString(SubscriptionEntitlementResponse.none()));

        assertThat(node.has("payment_issue")).isTrue();
        assertThat(node.get("payment_issue").isNull()).isTrue();
        // 다른 null 필드는 그 설정을 따른다
        assertThat(node.has("plan")).isFalse();
    }

    @Test
    @DisplayName("예전 생성자(7·8 인자)는 그대로 쓸 수 있고 새 필드는 null 이다")
    void legacyConstructorsKept() {
        SubscriptionEntitlementResponse seven =
                new SubscriptionEntitlementResponse(
                        SubscriptionStatus.ACTIVE,
                        true,
                        SubscriptionPlan.MONTHLY,
                        NOW.plusDays(1),
                        null,
                        true,
                        false);
        SubscriptionEntitlementResponse eight =
                new SubscriptionEntitlementResponse(
                        SubscriptionStatus.ACTIVE,
                        true,
                        SubscriptionPlan.MONTHLY,
                        NOW.plusDays(1),
                        null,
                        true,
                        false,
                        true);

        assertThat(seven.trial()).isNull();
        assertThat(seven.paymentIssue()).isNull();
        assertThat(seven.platform()).isNull();
        assertThat(eight.trial()).isTrue();
        assertThat(eight.paymentIssue()).isNull();
        assertThat(eight.platform()).isNull();
    }
}
