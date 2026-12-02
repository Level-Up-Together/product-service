package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestriction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftRestrictionLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionAction;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftRestrictionSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftFundingRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRestrictionLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRestrictionRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-887: 선물 기능 제한 — 제한된 유저는 선물을 보낼 수 없다(받는 것은 막지 않는다).
 *
 * <ul>
 *   <li><b>자동 제한</b>: 선물 관련 환불 건수(그 유저의 선물에 쓰인 결제 건 중 환불된 것, 중복 없이)가 {@link
 *       #AUTO_RESTRICT_REFUND_COUNT} 이상이면 건다. 이미 제한 중이면 그대로 둔다.
 *   <li><b>운영자 제한·해제</b>: 제한 중인 유저를 또 제한하면 409(121018), 제한 중이 아닌 유저를 해제하면 404(121017).
 * </ul>
 *
 * <p>현재 상태는 유저당 1행({@code shop_gift_restriction}), 제한·해제가 있을 때마다 이력 행({@code
 * shop_gift_restriction_log})을 더한다.
 *
 * <p><b>이 빈은 {@code UserQueryFacade} 에 기대지 않는다</b> — 환불 처리({@code DiamondRefundService})가 구독 웹훅·자가
 * 치유를 거쳐 {@code GamificationQueryFacadeService} 에서 닿는 자리에 있어, 여기서 유저 파사드를 주입하면 빈 순환(유저 파사드 → 프로필 캐시
 * → 게이미피케이션 파사드 → 구독 → 환불 → 선물 제한 → 유저 파사드)으로 서버가 뜨지 않는다. 닉네임·유저 존재 확인이 필요한 어드민 조회·요청은 {@link
 * ShopGiftRestrictionAdminService} 가 맡는다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class ShopGiftRestrictionService {

    /** 선물 관련 환불이 이 건수 이상이면 자동 제한 */
    public static final int AUTO_RESTRICT_REFUND_COUNT = 2;

    private final ShopGiftRestrictionRepository restrictionRepository;
    private final ShopGiftRestrictionLogRepository restrictionLogRepository;
    private final ShopGiftFundingRepository fundingRepository;

    public boolean isRestricted(String userId) {
        return restrictionRepository.existsByUserIdAndActiveTrue(userId);
    }

    /** 선물 관련 환불 건수 — 그 유저의 선물에 쓰인 결제 건 중 환불된 것(중복 없이) */
    public long refundCount(String userId) {
        return fundingRepository.countGiftFundingPurchases(userId, DiamondPurchaseStatus.REFUNDED);
    }

    /**
     * 환불 처리 뒤 보낸 사람의 선물 관련 환불 건수를 다시 세어 기준 이상이면 자동 제한한다.
     *
     * @return 이번에 새로 제한했으면 true (기준 미만이거나 이미 제한 중이면 false)
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public boolean restrictIfRefundLimitReached(String senderId) {
        long refundCount = refundCount(senderId);
        if (refundCount < AUTO_RESTRICT_REFUND_COUNT) {
            return false;
        }
        ShopGiftRestriction restriction = getOrCreate(senderId);
        if (restriction.isActive()) {
            return false;
        }
        String reason = "선물 관련 환불 " + refundCount + "건";
        apply(restriction, ShopGiftRestrictionSource.AUTO_REFUND, reason, null);
        log.warn("선물 자동 제한: userId={}, refundCount={}", senderId, refundCount);
        return true;
    }

    /** 운영자 수동 제한 — 이미 제한 중이면 121018 */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public ShopGiftRestriction restrictByAdmin(String userId, String reason, Long adminId) {
        ShopGiftRestriction restriction = getOrCreate(userId);
        if (restriction.isActive()) {
            throw new ShopGiftException(ShopGiftError.ALREADY_RESTRICTED);
        }
        apply(restriction, ShopGiftRestrictionSource.ADMIN, reason, adminId);
        log.info("선물 수동 제한: userId={}, adminId={}", userId, adminId);
        return restriction;
    }

    /** 운영자 해제 — 자동 제한도 운영자가 푼다. 제한 중이 아니면 121017 */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public ShopGiftRestriction liftByAdmin(String userId, String reason, Long adminId) {
        ShopGiftRestriction restriction =
                restrictionRepository
                        .findByUserId(userId)
                        .filter(ShopGiftRestriction::isActive)
                        .orElseThrow(
                                () -> new ShopGiftException(ShopGiftError.RESTRICTION_NOT_ACTIVE));
        restriction.lift(reason, adminId, LocalDateTime.now());
        restrictionLogRepository.save(
                ShopGiftRestrictionLog.of(
                        userId,
                        ShopGiftRestrictionAction.LIFT,
                        ShopGiftRestrictionSource.ADMIN,
                        reason,
                        adminId));
        log.info("선물 제한 해제: userId={}, adminId={}", userId, adminId);
        return restriction;
    }

    private void apply(
            ShopGiftRestriction restriction,
            ShopGiftRestrictionSource source,
            String reason,
            Long adminId) {
        restriction.restrict(source, reason, adminId, LocalDateTime.now());
        restrictionLogRepository.save(
                ShopGiftRestrictionLog.of(
                        restriction.getUserId(),
                        ShopGiftRestrictionAction.RESTRICT,
                        source,
                        reason,
                        adminId));
    }

    /** 행이 없으면 빈 행(제한 아님)을 만든 뒤 다시 읽는다 — 동시에 만들어도 유니크 위반 예외가 나지 않는다 */
    private ShopGiftRestriction getOrCreate(String userId) {
        return restrictionRepository
                .findByUserId(userId)
                .orElseGet(
                        () -> {
                            restrictionRepository.insertIfAbsent(userId);
                            return restrictionRepository
                                    .findByUserId(userId)
                                    .orElseThrow(
                                            () ->
                                                    new IllegalStateException(
                                                            "선물 제한 행을 만들지 못했습니다: " + userId));
                        });
    }
}
