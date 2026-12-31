package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

/**
 * 아바타 상점 구매(부위 하나·묶음). 트랜잭션 밖에서 Idempotency-Key 형식을 보고 {@link AvatarPurchaseTxService} 에 넘긴다.
 *
 * <p>같은 유저의 지출이 겹치면 그 트랜잭션은 통째로 되돌아가므로, 처음 시도를 포함해 3번까지 처음부터 다시 돌린다 — 다시 돌 때는 확인부터 다시 한다(그사이 갖게 됐으면
 * "이미 보유"로 끝나고, 묶음은 그사이 갖게 된 부위를 뺀 값으로 다시 계산한다). 겹침은 둘이다: 다이아 지출이 겹침({@code UserDiamond} 낙관적 락) ·
 * 묶음과 그 안의 낱개를 동시에 삼({@link AvatarPurchaseConflictException}).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AvatarPurchaseService {

    static final int MAX_ATTEMPTS = 3;

    private final AvatarPurchaseTxService purchaseTxService;

    public AvatarPurchaseResponse purchasePart(
            String userId, Long partId, String idempotencyKeyHeader) {
        String idempotencyKey = AvatarShopRule.normalizeKey(idempotencyKeyHeader);
        return withRetry(
                userId, () -> purchaseTxService.purchasePart(userId, partId, idempotencyKey));
    }

    public AvatarBundlePurchaseResponse purchaseBundle(
            String userId, Long bundleId, String idempotencyKeyHeader) {
        String idempotencyKey = AvatarShopRule.normalizeKey(idempotencyKeyHeader);
        return withRetry(
                userId, () -> purchaseTxService.purchaseBundle(userId, bundleId, idempotencyKey));
    }

    private <T> T withRetry(String userId, Supplier<T> attempt) {
        for (int tried = 1; ; tried++) {
            try {
                return attempt.get();
            } catch (ObjectOptimisticLockingFailureException e) {
                if (tried >= MAX_ATTEMPTS) {
                    log.warn("아바타 구매 다이아 차감 낙관적 락 충돌 — 재시도 소진: userId={}", userId);
                    throw e;
                }
                log.info("아바타 구매 다이아 차감 낙관적 락 충돌 — 재시도: userId={}, attempt={}", userId, tried);
            } catch (AvatarPurchaseConflictException e) {
                if (tried >= MAX_ATTEMPTS) {
                    // 세 번 모두 다른 구매와 부딪혔다 — 오류가 아니라 "처리 중"으로 답한다(차감은 없다)
                    log.warn("아바타 구매가 다른 구매와 겹침 — 재시도 소진: userId={}", userId);
                    throw AvatarException.of(
                            AvatarError.SHOP_IN_PROGRESS, null, "in_progress", true);
                }
                log.info("아바타 구매가 다른 구매와 겹침 — 재시도: userId={}, attempt={}", userId, tried);
            }
            backoff(tried);
        }
    }

    private static void backoff(int attempt) {
        try {
            Thread.sleep(50L * attempt);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
