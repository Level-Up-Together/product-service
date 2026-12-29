package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.UserSubscriptionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-1037: 구독자 여부(썸네일 테두리)를 유저 목록으로 한 번에 읽는 JPQL({@code
 * UserSubscriptionRepository.findEntitledUserIds}) 검증 — 피드·댓글·랭킹·홈 MVP·시즌 랭킹·길드원·DM·친구 목록의 {@code
 * is_subscriber} 가 모두 이 쿼리 하나로 정해진다({@code GamificationQueryFacade.getSubscribedUserIds}).
 *
 * <p>구독 중·체험·유예 기간·만료·이력 없음의 판정이 JPQL 안에 있어 Mockito 단위 테스트로는 검증되지 않는다. 실제 SQL 실행 결과를 H2 로 확인하고, 프로필
 * 단건 판정({@code UserSubscription.isEntitled})과 같은 답을 내는지 견준다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "gamificationTransactionManager")
class UserSubscriptionEntitledQueryIntegrationTest {

    private static final String PREFIX = "lut1037-";

    private static final String ACTIVE = PREFIX + "active";
    private static final String TRIAL = PREFIX + "trial";
    private static final String IOS_GRACE = PREFIX + "ios-grace";
    private static final String ANDROID_GRACE = PREFIX + "android-grace";
    private static final String EXPIRED = PREFIX + "expired";
    private static final String GRACE_ENDED = PREFIX + "grace-ended";
    private static final String ON_HOLD = PREFIX + "on-hold";
    private static final String EXPIRES_NOW = PREFIX + "expires-now";
    private static final String NO_HISTORY = PREFIX + "no-history";

    private static final List<String> ALL =
            List.of(
                    ACTIVE,
                    TRIAL,
                    IOS_GRACE,
                    ANDROID_GRACE,
                    EXPIRED,
                    GRACE_ENDED,
                    ON_HOLD,
                    EXPIRES_NOW,
                    NO_HISTORY);

    @Autowired private UserSubscriptionRepository userSubscriptionRepository;
    @Autowired private GamificationQueryFacade gamificationQueryFacade;

    private UserSubscription save(
            String userId,
            LocalDateTime startedAt,
            LocalDateTime expiresAt,
            LocalDateTime gracePeriodExpiresAt,
            boolean trialUsed,
            boolean paymentHold) {
        return userSubscriptionRepository.saveAndFlush(
                UserSubscription.builder()
                        .userId(userId)
                        .platform("android")
                        .productId("membership")
                        .basePlanId("1m")
                        .plan(SubscriptionPlan.MONTHLY)
                        .startedAt(startedAt)
                        .expiresAt(expiresAt)
                        .gracePeriodExpiresAt(gracePeriodExpiresAt)
                        .autoRenew(true)
                        .trialUsed(trialUsed)
                        .paymentHold(paymentHold)
                        .purchaseToken(PREFIX + UUID.randomUUID())
                        .build());
    }

    /** 상태별 구독 행을 만든다. 이력 없음({@link #NO_HISTORY})은 행을 만들지 않는다 */
    private List<UserSubscription> givenSubscriptions(LocalDateTime now) {
        return List.of(
                // 구독 중 — 만료 전
                save(ACTIVE, now.minusDays(20), now.plusDays(10), null, true, false),
                // 무료 체험 중 — 체험도 만료 전인 구독 행이다
                save(TRIAL, now.minusDays(1), now.plusDays(6), null, true, false),
                // iOS 유예 기간 — 만료는 지났고 유예 종료 전
                save(IOS_GRACE, now.minusDays(31), now.minusDays(1), now.plusDays(5), true, false),
                // Android 유예 기간 — Google 이 유예 끝 시각을 만료로 준다(만료 = 유예 종료 = 미래)
                save(
                        ANDROID_GRACE,
                        now.minusDays(31),
                        now.plusDays(3),
                        now.plusDays(3),
                        true,
                        false),
                // 만료
                save(EXPIRED, now.minusDays(40), now.minusDays(1), null, true, false),
                // 유예 기간도 끝남
                save(
                        GRACE_ENDED,
                        now.minusDays(50),
                        now.minusDays(10),
                        now.minusDays(1),
                        true,
                        false),
                // 결제 보류 — 혜택이 멈춘 상태(만료 지남, 유예 없음)
                save(ON_HOLD, now.minusDays(40), now.minusDays(2), null, true, true),
                // 만료 시각 = 지금 — 만료 "전"이 아니므로 권한 없음
                save(EXPIRES_NOW, now.minusDays(30), now, null, true, false));
    }

    @Test
    @DisplayName("구독 중·체험·유예 기간(iOS·Android)만 돌려준다 — 만료·유예 끝·결제 보류·만료 시각이 지금·이력 없음은 빠진다")
    void returnsOnlyEntitledUsers() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 29, 12, 0);
        givenSubscriptions(now);

        List<String> entitled = userSubscriptionRepository.findEntitledUserIds(ALL, now);

        assertThat(entitled).containsExactlyInAnyOrder(ACTIVE, TRIAL, IOS_GRACE, ANDROID_GRACE);
    }

    @Test
    @DisplayName("묶음 조회의 답은 유저마다 단건 판정(UserSubscription.isEntitled — 프로필의 is_subscriber)한 답과 같다")
    void sameAnswerAsPerUserEntitlement() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 29, 12, 0);
        List<UserSubscription> subscriptions = givenSubscriptions(now);

        List<String> entitled = userSubscriptionRepository.findEntitledUserIds(ALL, now);

        List<String> expected =
                subscriptions.stream()
                        .filter(subscription -> subscription.isEntitled(now))
                        .map(UserSubscription::getUserId)
                        .toList();
        assertThat(expected).isNotEmpty();
        assertThat(entitled).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    @DisplayName("요청한 유저만 돌려준다 — 목록에 없는 구독자는 섞이지 않는다")
    void returnsOnlyRequestedUsers() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 29, 12, 0);
        givenSubscriptions(now);

        List<String> entitled =
                userSubscriptionRepository.findEntitledUserIds(
                        List.of(TRIAL, EXPIRED, NO_HISTORY), now);

        assertThat(entitled).containsExactly(TRIAL);
    }

    @Test
    @DisplayName("파사드 getSubscribedUserIds 는 지금 시각 기준으로 같은 판정을 낸다 (빈 목록은 조회 없이 빈 집합)")
    void facade_getSubscribedUserIds_usesSameRule() {
        givenSubscriptions(LocalDateTime.now());

        Set<String> subscribed = gamificationQueryFacade.getSubscribedUserIds(ALL);

        // 만료 시각이 '지금'이던 행은 조회 시점에는 이미 지났다
        assertThat(subscribed).containsExactlyInAnyOrder(ACTIVE, TRIAL, IOS_GRACE, ANDROID_GRACE);
        assertThat(gamificationQueryFacade.getSubscribedUserIds(List.of())).isEmpty();
        // 단건 판정(프로필·통계 게이팅)과 같은 답
        for (String userId : ALL) {
            assertThat(gamificationQueryFacade.isSubscriptionEntitled(userId))
                    .as(userId)
                    .isEqualTo(subscribed.contains(userId));
        }
    }
}
