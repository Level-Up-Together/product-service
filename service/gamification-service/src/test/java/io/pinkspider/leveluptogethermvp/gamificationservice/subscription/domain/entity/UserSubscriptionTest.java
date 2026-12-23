package io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPaymentIssue;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionStatus;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class UserSubscriptionTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 9, 4, 12, 0, 0);

    private UserSubscription.UserSubscriptionBuilder<?, ?> base() {
        return UserSubscription.builder()
                .userId("user-1")
                .platform("ios")
                .productId("membership_1m")
                .plan(SubscriptionPlan.MONTHLY)
                .startedAt(NOW.minusMonths(3))
                .autoRenew(true)
                .trialUsed(false);
    }

    @Test
    @DisplayName("만료 시각 전이면 ACTIVE — 권한 있음")
    void activeBeforeExpiry() {
        UserSubscription subscription = base().expiresAt(NOW.plusDays(10)).build();

        assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscription.isEntitled(NOW)).isTrue();
    }

    @Test
    @DisplayName("만료됐지만 유예기간 내면 GRACE_PERIOD — 권한 유지")
    void gracePeriodAfterExpiry() {
        UserSubscription subscription =
                base().expiresAt(NOW.minusDays(1)).gracePeriodExpiresAt(NOW.plusDays(15)).build();

        assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.GRACE_PERIOD);
        assertThat(subscription.isEntitled(NOW)).isTrue();
    }

    @Test
    @DisplayName("만료 + 유예기간도 지났으면 EXPIRED — 권한 없음")
    void expiredAfterGracePeriod() {
        UserSubscription subscription =
                base().expiresAt(NOW.minusDays(30)).gracePeriodExpiresAt(NOW.minusDays(14)).build();

        assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(subscription.isEntitled(NOW)).isFalse();
    }

    @Test
    @DisplayName("만료 + 유예기간 없음이면 EXPIRED")
    void expiredWithoutGracePeriod() {
        UserSubscription subscription = base().expiresAt(NOW.minusMinutes(1)).build();

        assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.EXPIRED);
    }

    @Test
    @DisplayName("만료 시각과 정확히 같은 시각은 ACTIVE가 아니다 (경계)")
    void exactExpiryIsNotActive() {
        UserSubscription subscription = base().expiresAt(NOW).build();

        assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.EXPIRED);
    }

    @Test
    @DisplayName("renew는 만료를 연장하고 유예기간을 해제한다")
    void renewExtendsAndClearsGrace() {
        UserSubscription subscription =
                base().expiresAt(NOW.minusDays(1)).gracePeriodExpiresAt(NOW.plusDays(15)).build();

        subscription.renew(NOW.plusMonths(1));

        assertThat(subscription.getExpiresAt()).isEqualTo(NOW.plusMonths(1));
        assertThat(subscription.getGracePeriodExpiresAt()).isNull();
        assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    @DisplayName("enterGracePeriod는 유예기간 종료 시각을 설정한다")
    void enterGracePeriodSetsDeadline() {
        UserSubscription subscription = base().expiresAt(NOW.minusHours(1)).build();

        subscription.enterGracePeriod(NOW.plusDays(15));

        assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.GRACE_PERIOD);
    }

    // 결제가 밀린 상태 — 화면의 "결제 수단을 확인해 주세요" 안내용. 예전엔 유예·보류를 알릴 값이 없어, 결제가 거절된 사용자가
    // 안내 없이 "구독이 취소됐다"고 느꼈다 (LUT-1013)
    @Nested
    @DisplayName("결제 밀림 판정 (resolvePaymentIssue)")
    class PaymentIssueTest {

        @Test
        @DisplayName("결제 보류 표시는 기본 false 다")
        void paymentHoldDefaultsFalse() {
            assertThat(base().expiresAt(NOW.plusDays(10)).build().getPaymentHold()).isFalse();
        }

        @Test
        @DisplayName("Android 유예 — 만료·유예 종료가 같은 미래 값이라 상태는 ACTIVE 지만 결제 밀림은 GRACE_PERIOD")
        void androidGraceIsActiveStatusButGraceIssue() {
            LocalDateTime graceUntil = NOW.plusDays(14);
            UserSubscription subscription =
                    base().platform("android")
                            .expiresAt(graceUntil)
                            .gracePeriodExpiresAt(graceUntil)
                            .build();

            assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.ACTIVE);
            assertThat(subscription.isEntitled(NOW)).isTrue();
            assertThat(subscription.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
        }

        @Test
        @DisplayName("iOS 유예 — 만료는 지났고 유예 종료는 미래: 상태 GRACE_PERIOD, 결제 밀림 GRACE_PERIOD")
        void iosGraceIsGraceStatusAndGraceIssue() {
            UserSubscription subscription =
                    base().expiresAt(NOW.minusDays(1))
                            .gracePeriodExpiresAt(NOW.plusDays(15))
                            .build();

            assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.GRACE_PERIOD);
            assertThat(subscription.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
        }

        @Test
        @DisplayName("유예 중에는 결제 보류 표시가 켜져 있어도 GRACE_PERIOD 다 (iOS 는 결제 실패 알림부터 표시가 켜진다)")
        void graceWinsOverPaymentHold() {
            UserSubscription subscription =
                    base().expiresAt(NOW.minusDays(1))
                            .gracePeriodExpiresAt(NOW.plusDays(15))
                            .paymentHold(true)
                            .build();

            assertThat(subscription.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.GRACE_PERIOD);
        }

        @Test
        @DisplayName("유예 종료 시각과 정확히 같은 시각은 유예가 아니다 (경계)")
        void exactGraceEndIsNotGrace() {
            UserSubscription subscription =
                    base().expiresAt(NOW.minusDays(16)).gracePeriodExpiresAt(NOW).build();

            assertThat(subscription.resolvePaymentIssue(NOW)).isNull();
        }

        @Test
        @DisplayName("보류 — 권한이 없고 결제 보류 표시가 켜져 있으면 ON_HOLD (상태는 EXPIRED 그대로)")
        void onHoldWhenNotEntitledAndPaymentHold() {
            UserSubscription subscription =
                    base().expiresAt(NOW.minusDays(3)).paymentHold(true).build();

            assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.EXPIRED);
            assertThat(subscription.isEntitled(NOW)).isFalse();
            assertThat(subscription.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        }

        @Test
        @DisplayName("유예가 시간이 지나 끝났고 결제 보류 표시가 켜져 있으면 알림 없이도 ON_HOLD 로 넘어간다")
        void graceEndedByTimeBecomesOnHold() {
            UserSubscription subscription =
                    base().expiresAt(NOW.minusDays(17))
                            .gracePeriodExpiresAt(NOW.minusDays(1))
                            .paymentHold(true)
                            .build();

            assertThat(subscription.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
        }

        @Test
        @DisplayName("보류 안내는 만료 뒤 60일 안에서만 — 60일이 되는 순간부터는 null (스토어의 종료 알림을 놓쳐도 끝없이 뜨지 않는다)")
        void onHoldOnlyWithinSixtyDaysAfterExpiry() {
            assertThat(UserSubscription.PAYMENT_HOLD_NOTICE_DAYS).isEqualTo(60);

            UserSubscription justInside =
                    base().expiresAt(NOW.minusDays(60).plusSeconds(1)).paymentHold(true).build();
            UserSubscription exactlySixtyDays =
                    base().expiresAt(NOW.minusDays(60)).paymentHold(true).build();
            UserSubscription outside =
                    base().expiresAt(NOW.minusDays(61)).paymentHold(true).build();

            assertThat(justInside.resolvePaymentIssue(NOW))
                    .isEqualTo(SubscriptionPaymentIssue.ON_HOLD);
            assertThat(exactlySixtyDays.resolvePaymentIssue(NOW)).isNull();
            assertThat(outside.resolvePaymentIssue(NOW)).isNull();
            // 상태·권한은 이 판정과 무관하게 그대로다
            assertThat(outside.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.EXPIRED);
        }

        @Test
        @DisplayName("결제 보류 표시가 켜져 있어도 권한이 있으면(만료 전) null — 표시는 안내용일 뿐 권한을 바꾸지 않는다")
        void paymentHoldIgnoredWhileEntitled() {
            UserSubscription subscription =
                    base().expiresAt(NOW.plusDays(10)).paymentHold(true).build();

            assertThat(subscription.resolveStatus(NOW)).isEqualTo(SubscriptionStatus.ACTIVE);
            assertThat(subscription.isEntitled(NOW)).isTrue();
            assertThat(subscription.resolvePaymentIssue(NOW)).isNull();
        }

        @Test
        @DisplayName("정상 ACTIVE·그냥 만료(EXPIRED)·유예가 지난 만료는 null")
        void noIssueForActiveAndPlainExpired() {
            assertThat(base().expiresAt(NOW.plusDays(10)).build().resolvePaymentIssue(NOW))
                    .isNull();
            assertThat(base().expiresAt(NOW.minusDays(3)).build().resolvePaymentIssue(NOW))
                    .isNull();
            assertThat(
                            base().expiresAt(NOW.minusDays(30))
                                    .gracePeriodExpiresAt(NOW.minusDays(14))
                                    .build()
                                    .resolvePaymentIssue(NOW))
                    .isNull();
        }
    }
}
