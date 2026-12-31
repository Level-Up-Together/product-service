package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

/**
 * 아바타 부위 구매. 트랜잭션 밖에서 Idempotency-Key 형식을 보고 {@link AvatarPurchaseTxService} 에 넘긴다.
 *
 * <p>같은 유저의 다이아 지출이 겹치면(프로필 상점 구매·선물·다른 아바타 구매) {@code UserDiamond} 낙관적 락이 충돌한다. 그 트랜잭션은 통째로 되돌아가므로
 * 처음 시도를 포함해 3번까지 처음부터 다시 돌린다 — 다시 돌 때는 확인부터 다시 한다(그사이 갖게 됐으면 "이미 보유"로 끝난다).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AvatarPurchaseService {

    static final int OPTIMISTIC_LOCK_MAX_ATTEMPTS = 3;

    private final AvatarPurchaseTxService purchaseTxService;

    public AvatarPurchaseResponse purchasePart(
            String userId, Long partId, String idempotencyKeyHeader) {
        String idempotencyKey = AvatarShopRule.normalizeKey(idempotencyKeyHeader);
        for (int attempt = 1; ; attempt++) {
            try {
                return purchaseTxService.purchasePart(userId, partId, idempotencyKey);
            } catch (ObjectOptimisticLockingFailureException e) {
                if (attempt >= OPTIMISTIC_LOCK_MAX_ATTEMPTS) {
                    log.warn("아바타 구매 다이아 차감 낙관적 락 충돌 — 재시도 소진: userId={}", userId);
                    throw e;
                }
                log.info("아바타 구매 다이아 차감 낙관적 락 충돌 — 재시도: userId={}, attempt={}", userId, attempt);
                backoff(attempt);
            }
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
