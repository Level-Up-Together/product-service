package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.event.AvatarPartPurchasedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse.Balance;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.UserAvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.DiamondSpendResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.UserDiamondBalanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 아바타 상점 구매의 트랜잭션 — 부위 하나({@link #purchasePart})와 묶음({@link #purchaseBundle}). 두 구매는 뼈대가 같다: 확인 →
 * 구매 기록({@link #begin}) → 다이아 차감 + 원장({@link #pay}) → 보유 행({@link #grant}) → 알림 이벤트. 한 트랜잭션이라 하나라도
 * 실패하면 전부 되돌아간다.
 *
 * <p><b>확인은 모두 차감 전</b>이고 순서가 곧 화면에 먼저 보이는 사유다: (같은 키의 저장된 구매가 있으면 그대로 응답) → 없음·판매 중 아님 → 이미 가짐 →
 * 레벨 부족 → 다이아 부족. 판정은 상점 목록과 같은 {@link AvatarShopRule}·{@link AvatarBundleRule} 을 쓴다.
 *
 * <p><b>결제는 블루 먼저, 모자란 만큼 핑크</b>(프로필 상점 구매와 같은 규칙) — {@code DiamondService.spendForAvatar} 가 원장에
 * 핑크에서 나간 양을 음수로 남긴다. 묶음에서 낼 값이 0 이면 잔액은 그대로이고 원장에는 0 인 행이 남는다(프로필 상점·선물의 "가격 0" 과 같은 관례).
 *
 * <p><b>같은 요청 두 번</b>: 같은 유저·같은 Idempotency-Key 의 구매가 이미 있으면 차감·지급 없이 그 구매로 응답한다(잔액은 지금 값). 동시에 두 번
 * 오면 {@code (user_id, idempotency_key)} 유니크가 한 건만 통과시키고 진 쪽은 409 {@code 121151}. 키 없이 두 번 누르면 보유 행의
 * 유니크({@code uk_user_avatar_part})가 한 건만 통과시킨다 — 낱개 구매의 진 쪽은 409 {@code 121155}, 묶음 구매의 진 쪽은 처음부터
 * 다시 돈다({@link AvatarPurchaseConflictException} — 다 가졌으면 409 {@code 121172}, 일부만 가졌으면 그 부위를 뺀 값으로
 * 산다). 어느 쪽이든 진 쪽의 트랜잭션은 통째로 되돌아간다(차감도 복구).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AvatarPurchaseTxService {

    private final AvatarPartRepository partRepository;
    private final AvatarBundleRepository bundleRepository;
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
        Optional<AvatarPurchase> processed = findProcessed(userId, idempotencyKey);
        if (processed.isPresent()) {
            AvatarPurchase stored =
                    replayable(processed.get(), partId.equals(processed.get().getPartId()));
            return toResponse(stored, currentBalance(userId));
        }

        AvatarPart part = partRepository.findById(partId).orElse(null);
        int price = AvatarShopRule.requireForSale(part);
        AvatarShopRule.requireNotOwned(
                userAvatarPartRepository.existsByUserIdAndPartId(userId, partId));
        AvatarShopRule.requireLevel(part, userExperienceService.getUserLevel(userId));
        int balanceBefore = diamondService.getBalances(userId).getBalance();
        AvatarShopRule.requireAffordable(price, balanceBefore);

        // ---- 여기부터 쓰기 ----

        AvatarPurchase purchase =
                begin(AvatarPurchase.beginPart(userId, partId, price, idempotencyKey));
        Balance balance = pay(purchase, part.getName(), balanceBefore);
        // 확인과 지급 사이에 같은 부위를 갖게 됐으면(키 없이 두 번 누름) 이미 보유로 끝낸다 — 예외로 전체를 되돌려 차감도 복구한다
        grant(
                purchase,
                List.of(partId),
                AvatarAcquireSource.PURCHASE,
                price,
                conflict -> AvatarShopRule.alreadyOwned());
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
                purchase.getBlueSpent(),
                purchase.getPinkSpent());
        return toResponse(purchase, balance);
    }

    /**
     * 묶음 구매 — 낼 값은 묶음 가격에서 이미 가진 부위의 낱개 가격을 뺀 값(0 이상)이고 그 순간 다시 계산한다. 아직 안 가진 부위만 받는다.
     *
     * @param idempotencyKey 형식을 확인한 키(없으면 null — 멱등 처리 없음)
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public AvatarBundlePurchaseResponse purchaseBundle(
            String userId, Long bundleId, String idempotencyKey) {
        Optional<AvatarPurchase> processed = findProcessed(userId, idempotencyKey);
        if (processed.isPresent()) {
            AvatarPurchase stored =
                    replayable(processed.get(), bundleId.equals(processed.get().getBundleId()));
            return toResponse(
                    stored,
                    userAvatarPartRepository.findPartIdsByPurchaseId(stored.getId()),
                    currentBalance(userId));
        }

        AvatarBundle bundle = bundleRepository.findWithParts(bundleId).orElse(null);
        if (bundle == null || bundle.getSaleStatus() == AvatarSaleStatus.DRAFT) {
            throw AvatarException.of(AvatarError.SHOP_BUNDLE_NOT_FOUND);
        }
        List<Long> partIds = bundle.partIds();
        List<AvatarPart> parts = partRepository.findAllById(partIds);
        // 묶음의 판매가 끝났거나, 든 부위 중 판매 중이 아닌 것이 있으면 살 수 없다
        if (bundle.getSaleStatus() != AvatarSaleStatus.ON_SALE
                || parts.size() != partIds.size()
                || !AvatarBundleRule.unsellablePartIds(parts).isEmpty()) {
            throw AvatarException.of(AvatarError.SHOP_BUNDLE_NOT_ON_SALE);
        }
        Set<Long> ownedPartIds =
                new HashSet<>(userAvatarPartRepository.findPartIdsByUserId(userId));
        if (AvatarBundleRule.ownedAll(parts, ownedPartIds)) {
            throw AvatarException.of(AvatarError.SHOP_BUNDLE_ALL_OWNED, null, "owned", true);
        }
        AvatarBundleRule.requireLevel(parts, userExperienceService.getUserLevel(userId));
        int price = AvatarBundleRule.myPrice(bundle.getPrice(), parts, ownedPartIds);
        int balanceBefore = diamondService.getBalances(userId).getBalance();
        AvatarShopRule.requireAffordable(price, balanceBefore);

        // ---- 여기부터 쓰기 ----

        AvatarPurchase purchase =
                begin(AvatarPurchase.beginBundle(userId, bundleId, price, idempotencyKey));
        Balance balance = pay(purchase, bundle.getName(), balanceBefore);
        List<Long> grantedPartIds =
                parts.stream()
                        .filter(part -> !AvatarShopRule.owned(part, ownedPartIds))
                        .map(AvatarPart::getId)
                        .sorted()
                        .toList();
        // 확인과 지급 사이에 든 부위를 낱개로 갖게 됐으면 처음부터 다시 돈다 — 그 부위를 뺀 값으로 다시 계산해야 한다
        grant(
                purchase,
                grantedPartIds,
                AvatarAcquireSource.BUNDLE,
                null,
                AvatarPurchaseConflictException::new);
        eventPublisher.publishEvent(
                new AvatarPartPurchasedEvent(
                        userId,
                        purchase.getId(),
                        null,
                        bundle.getName(),
                        bundle.getNameEn(),
                        bundle.getNameAr(),
                        bundle.getNameJa(),
                        bundle.getNameZh()));

        log.info(
                "아바타 묶음 구매: purchaseId={}, userId={}, bundleId={}, price={}, blue={}, pink={},"
                        + " granted={}",
                purchase.getId(),
                userId,
                bundleId,
                price,
                purchase.getBlueSpent(),
                purchase.getPinkSpent(),
                grantedPartIds);
        return toResponse(purchase, grantedPartIds, balance);
    }

    // ---------- 두 구매가 함께 쓰는 뼈대 ----------

    /** 같은 유저·같은 키로 이미 끝낸 구매(키가 없으면 찾지 않는다) */
    private Optional<AvatarPurchase> findProcessed(String userId, String idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return purchaseRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
    }

    /**
     * 저장된 구매로 답해도 되는가 — 그 키가 지금 사려는 것을 산 키여야 한다. 다른 것을 살 때 쓴 키면 400 {@code 121150}(저장된 구매를 다른 것의
     * 결과로 돌려주지 않는다).
     */
    private static AvatarPurchase replayable(AvatarPurchase stored, boolean sameTarget) {
        if (!sameTarget) {
            log.warn(
                    "아바타 구매 — 다른 것을 산 Idempotency-Key 재사용: userId={}, purchaseId={}",
                    stored.getUserId(),
                    stored.getId());
            throw AvatarException.of(AvatarError.SHOP_KEY_INVALID);
        }
        log.info(
                "아바타 구매 재요청 — 저장된 구매로 응답: userId={}, purchaseId={}",
                stored.getUserId(),
                stored.getId());
        return stored;
    }

    /** 구매 기록을 먼저 넣어 ID 를 얻는다 — 원장의 source_id 와 보유 행의 purchase_id 가 이 ID 다 */
    private AvatarPurchase begin(AvatarPurchase purchase) {
        try {
            return purchaseRepository.saveAndFlush(purchase);
        } catch (DataIntegrityViolationException e) {
            if (purchase.getIdempotencyKey() == null) {
                throw e;
            }
            // 같은 키의 요청이 동시에 처리 중 — 유니크 제약이 한 건만 통과시킨다
            throw AvatarException.of(AvatarError.SHOP_IN_PROGRESS, null, "in_progress", true);
        }
    }

    /** 다이아를 빼고(원장 포함) 블루·핑크에서 나간 양을 구매 기록에 적는다 */
    private Balance pay(AvatarPurchase purchase, String itemName, int balanceBefore) {
        DiamondSpendResult spent;
        try {
            spent =
                    diamondService.spendForAvatar(
                            purchase.getUserId(), purchase.getPrice(), purchase.getId(), itemName);
        } catch (IllegalStateException e) {
            // 확인과 차감 사이에 잔액이 줄었다 — 트랜잭션이 되돌아간다
            throw AvatarShopRule.insufficient(purchase.getPrice(), balanceBefore);
        }
        purchase.settle(spent.blueSpent(), spent.pinkSpent());
        return Balance.of(spent.blueBalance(), spent.pinkBalance());
    }

    /**
     * 보유 행을 만든다. 그사이 같은 부위를 갖게 돼 유니크 제약에 걸리면 {@code onConflict} 가 만든 예외로 트랜잭션 전체를 되돌린다.
     *
     * @param paidPrice 낱개로 사며 낸 값(묶음이면 null)
     */
    private void grant(
            AvatarPurchase purchase,
            List<Long> partIds,
            AvatarAcquireSource source,
            Integer paidPrice,
            Function<DataIntegrityViolationException, RuntimeException> onConflict) {
        LocalDateTime now = LocalDateTime.now();
        try {
            for (Long partId : partIds) {
                userAvatarPartRepository.save(
                        new UserAvatarPart(
                                purchase.getUserId(),
                                partId,
                                source,
                                paidPrice,
                                now,
                                purchase.getId()));
            }
            userAvatarPartRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw onConflict.apply(e);
        }
    }

    private Balance currentBalance(String userId) {
        UserDiamondBalanceResponse balances = diamondService.getBalances(userId);
        return Balance.of(balances.getBlueBalance(), balances.getPinkBalance());
    }

    private static AvatarPurchaseResponse toResponse(AvatarPurchase purchase, Balance balance) {
        return new AvatarPurchaseResponse(
                purchase.getPartId(),
                purchase.getPrice(),
                purchase.getBlueSpent(),
                purchase.getPinkSpent(),
                balance);
    }

    private static AvatarBundlePurchaseResponse toResponse(
            AvatarPurchase purchase, List<Long> grantedPartIds, Balance balance) {
        return new AvatarBundlePurchaseResponse(
                purchase.getBundleId(),
                grantedPartIds,
                purchase.getPrice(),
                purchase.getBlueSpent(),
                purchase.getPinkSpent(),
                balance);
    }
}
