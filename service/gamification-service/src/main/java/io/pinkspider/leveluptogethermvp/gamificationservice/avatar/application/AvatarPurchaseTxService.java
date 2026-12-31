package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.event.AvatarPartPurchasedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse.Balance;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondSpendResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.UserDiamondBalanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 아바타 부위 구매의 트랜잭션 — 확인 → 구매 기록 → 다이아 차감(+ 원장) → 보유 행이 한 트랜잭션이다. 하나라도 실패하면 전부 되돌아간다.
 *
 * <p><b>확인은 모두 차감 전</b>이고 순서가 곧 화면에 먼저 보이는 사유다: (같은 키의 저장된 구매가 있으면 그대로 응답) → 없는 부위·판매 중 아님·다이아로 사는
 * 종류가 아님 → 이미 가짐 → 레벨 부족 → 다이아 부족. 판정은 상점 목록과 같은 {@link AvatarShopRule} 을 쓴다.
 *
 * <p><b>결제는 블루 먼저, 모자란 만큼 핑크</b>(프로필 상점 구매와 같은 규칙) — {@code DiamondService.spendForAvatar} 가 원장에
 * 핑크에서 나간 양을 음수로 남긴다.
 *
 * <p><b>같은 요청 두 번</b>: 같은 유저·같은 Idempotency-Key 의 구매가 이미 있으면 차감·지급 없이 그 구매로 응답한다(잔액은 지금 값). 동시에 두 번
 * 오면 {@code (user_id, idempotency_key)} 유니크가 한 건만 통과시키고 진 쪽은 409 {@code 121151}. 키 없이 두 번 누르면 보유 행의
 * 유니크({@code uk_user_avatar_part})가 한 건만 통과시키고 진 쪽은 409 {@code 121155} — 어느 쪽이든 진 쪽의 트랜잭션은 통째로
 * 되돌아간다(차감도 복구).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AvatarPurchaseTxService {

    private final AvatarPartRepository partRepository;
    private final AvatarPurchaseRepository purchaseRepository;
    private final UserAvatarPartRepository userAvatarPartRepository;
    private final DiamondService diamondService;
    private final UserExperienceService userExperienceService;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * @param idempotencyKey 형식을 확인한 키(없으면 null — 멱등 처리 없음)
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public AvatarPurchaseResponse purchasePart(String userId, Long partId, String idempotencyKey) {
        if (idempotencyKey != null) {
            Optional<AvatarPurchase> processed =
                    purchaseRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
            if (processed.isPresent()) {
                return replay(processed.get(), userId, partId);
            }
        }

        AvatarPart part = partRepository.findById(partId).orElse(null);
        int price = AvatarShopRule.requireForSale(part);
        AvatarShopRule.requireNotOwned(
                userAvatarPartRepository.existsByUserIdAndPartId(userId, partId));
        AvatarShopRule.requireLevel(part, userExperienceService.getUserLevel(userId));
        int balanceBefore = diamondService.getBalances(userId).getBalance();
        AvatarShopRule.requireAffordable(price, balanceBefore);

        // ---- 여기부터 쓰기 ----

        AvatarPurchase purchase = begin(userId, partId, price, idempotencyKey);
        DiamondSpendResult spent;
        try {
            spent = diamondService.spendForAvatar(userId, price, purchase.getId(), part.getName());
        } catch (IllegalStateException e) {
            // 확인과 차감 사이에 잔액이 줄었다 — 트랜잭션이 되돌아간다
            throw AvatarShopRule.insufficient(price, balanceBefore);
        }
        purchase.settle(spent.blueSpent(), spent.pinkSpent());

        try {
            userAvatarPartRepository.saveAndFlush(
                    new UserAvatarPart(
                            userId,
                            partId,
                            AvatarAcquireSource.PURCHASE,
                            price,
                            LocalDateTime.now()));
        } catch (DataIntegrityViolationException e) {
            // 확인과 지급 사이에 같은 부위를 갖게 됐다(키 없이 두 번 누름) — 예외로 전체를 되돌려 차감도 복구한다
            throw AvatarShopRule.alreadyOwned();
        }

        eventPublisher.publishEvent(
                new AvatarPartPurchasedEvent(
                        userId,
                        purchase.getId(),
                        partId,
                        part.getName(),
                        part.getNameEn(),
                        part.getNameAr(),
                        part.getNameJa(),
                        part.getNameZh()));

        log.info(
                "아바타 부위 구매: purchaseId={}, userId={}, partId={}, price={}, blue={}, pink={}",
                purchase.getId(),
                userId,
                partId,
                price,
                spent.blueSpent(),
                spent.pinkSpent());
        return toResponse(purchase, Balance.of(spent.blueBalance(), spent.pinkBalance()));
    }

    /** 같은 키로 이미 끝낸 구매 — 차감 없이 저장된 값과 지금 잔액으로 답한다. 그 키가 다른 것을 산 키면 400 {@code 121150} */
    private AvatarPurchaseResponse replay(AvatarPurchase stored, String userId, Long partId) {
        if (!partId.equals(stored.getPartId())) {
            log.warn(
                    "아바타 구매 — 다른 것을 산 Idempotency-Key 재사용: userId={}, purchaseId={}, partId={}",
                    userId,
                    stored.getId(),
                    partId);
            throw AvatarException.of(AvatarError.SHOP_KEY_INVALID);
        }
        log.info("아바타 구매 재요청 — 저장된 구매로 응답: userId={}, purchaseId={}", userId, stored.getId());
        UserDiamondBalanceResponse balances = diamondService.getBalances(userId);
        return toResponse(stored, Balance.of(balances.getBlueBalance(), balances.getPinkBalance()));
    }

    /** 구매 기록을 먼저 넣어 ID 를 얻는다 — 원장의 source_id 가 이 ID 다 */
    private AvatarPurchase begin(String userId, Long partId, int price, String idempotencyKey) {
        try {
            return purchaseRepository.saveAndFlush(
                    AvatarPurchase.beginPart(userId, partId, price, idempotencyKey));
        } catch (DataIntegrityViolationException e) {
            if (idempotencyKey == null) {
                throw e;
            }
            // 같은 키의 요청이 동시에 처리 중 — 유니크 제약이 한 건만 통과시킨다
            throw AvatarException.of(AvatarError.SHOP_IN_PROGRESS, null, "in_progress", true);
        }
    }

    private static AvatarPurchaseResponse toResponse(AvatarPurchase purchase, Balance balance) {
        return new AvatarPurchaseResponse(
                purchase.getPartId(),
                purchase.getPrice(),
                purchase.getBlueSpent(),
                purchase.getPinkSpent(),
                balance);
    }
}
