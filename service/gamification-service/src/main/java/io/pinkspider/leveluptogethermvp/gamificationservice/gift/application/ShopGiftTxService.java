package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import io.pinkspider.global.event.ShopGiftReceivedEvent;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.policy.LevelRarityPolicy;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.application.DiamondService;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto.UserDiamondBalanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.enums.DiamondPurchaseStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.PinkFundingAllocator.Allocation;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.PinkFundingAllocator.Lot;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGiftFunding;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftFundingRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.application.ShopService;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.dto.ShopItemResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.UserItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.UserItemRepository;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-887: 선물 한 건을 한 트랜잭션으로 처리한다 — 확인 → 핑크 다이아 차감 → 선물 원장 → 핑크 출처 → 받는 사람 인벤토리 지급. 어느 단계든 실패하면 전부
 * 되돌아가 차감만 남는 일이 없다. 알림({@code GIFT_RECEIVED})은 커밋 뒤 리스너가 보낸다.
 *
 * <p><b>확인은 전부 차감 전에 끝낸다</b>(순서 고정 — 화면이 먼저 걸리는 사유를 보여 준다): 자기 자신(121010) → 받는 사람 없음·탈퇴·정지(121011)
 * → 보내는 사람 선물 제한(121007) → 차단 관계(121002, 문구는 121001 과 같다) → 친구 아님(121001) → 판매 중이 아닌 아이템(121015) →
 * 메시지 길이(121009)·금칙어(121008) → 받는 사람이 이미 보유(121003) → 보내는 사람 잠금(121004) → 받는 사람 잠금(121005) → 핑크
 * 부족(121006) → 환불된 결제의 핑크(121019).
 *
 * <p><b>환불된 결제의 핑크로는 선물할 수 없다</b>(121019): 이 선물의 핑크 출처에 이미 환불({@code REFUNDED})된 결제 건이 하나라도 걸리면
 * 거절한다. 환불 처리는 그 시점에 걸린 선물만 회수하고 끝나므로, 환불 뒤에 남은 핑크로 보낸 선물은 회수할 길이 없기 때문이다. 그 핑크는 본인 구매에는 쓸 수 있고, 다
 * 쓰여 출처 구간이 다음 결제 건으로 넘어가면 다시 선물할 수 있다. 판정 전에 보낸 사람의 결제 건을 잠가 환불 처리와 줄을 세운다({@code
 * DiamondBundlePurchaseRepository.findByUserIdForUpdate} 주석).
 *
 * <p><b>결제 재화는 핑크 다이아만</b> — 블루가 있어도 쓰지 않는다(일반 구매의 "블루 먼저" 와 다르다). 가격은 상점 표시가 그대로, 잠금은 상점과 같은 규칙을
 * 보내는 사람·받는 사람 각자의 레벨로 판정한다.
 *
 * <p><b>같은 요청 두 번</b>: 같은 보낸 사람·같은 Idempotency-Key 의 선물이 이미 있으면 차감·지급 없이 그 선물로 응답한다(잔액은 지금 값). 동시에
 * 두 번 오면 {@code (sender_id, idempotency_key)} 유니크가 한 건만 통과시키고 진 쪽은 121013(409) — 트랜잭션이 통째로 되돌아간다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ShopGiftTxService {

    private final ShopGiftRepository giftRepository;
    private final ShopGiftFundingRepository fundingRepository;
    private final ShopItemRepository shopItemRepository;
    private final UserItemRepository userItemRepository;
    private final DiamondBundlePurchaseRepository purchaseRepository;
    private final DiamondService diamondService;
    private final ShopService shopService;
    private final UserExperienceService userExperienceService;
    private final ShopGiftRestrictionService restrictionService;
    private final ShopGiftMessagePolicy messagePolicy;
    private final UserQueryFacade userQueryFacade;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(transactionManager = "gamificationTransactionManager")
    public ShopGiftSendResponse send(
            String senderId, ShopGiftSendRequest request, String idempotencyKey) {
        if (idempotencyKey != null) {
            Optional<ShopGift> processed =
                    giftRepository.findBySenderIdAndIdempotencyKey(senderId, idempotencyKey);
            if (processed.isPresent()) {
                log.info(
                        "선물 재요청 — 저장된 선물로 응답: senderId={}, giftId={}",
                        senderId,
                        processed.get().getId());
                return toResponse(processed.get(), diamondService.getBalances(senderId));
            }
        }

        String recipientId = request.recipientUserId().trim();
        Long itemId = request.itemId();

        if (senderId.equals(recipientId)) {
            throw new ShopGiftException(ShopGiftError.SELF_GIFT);
        }
        if (userQueryFacade.getActiveUserIds(List.of(recipientId)).isEmpty()) {
            throw new ShopGiftException(ShopGiftError.USER_NOT_FOUND);
        }
        if (restrictionService.isRestricted(senderId)) {
            throw new ShopGiftException(ShopGiftError.SENDER_RESTRICTED);
        }
        if (userQueryFacade.isBlockedBetween(senderId, recipientId)) {
            throw new ShopGiftException(ShopGiftError.BLOCKED);
        }
        if (!userQueryFacade.areFriends(senderId, recipientId)) {
            throw new ShopGiftException(ShopGiftError.NOT_FRIEND);
        }
        ShopItem item =
                shopItemRepository
                        .findById(itemId)
                        .filter(found -> Boolean.TRUE.equals(found.getIsActive()))
                        .orElseThrow(() -> new ShopGiftException(ShopGiftError.ITEM_NOT_AVAILABLE));
        String message = messagePolicy.prepare(request.message());
        if (userItemRepository.existsByUserIdAndShopItemId(recipientId, itemId)) {
            throw new ShopGiftException(ShopGiftError.RECIPIENT_ALREADY_OWNS);
        }
        // 잠금은 상점과 같은 규칙(등급·섹션 안 가격 순번)을 두 사람 각자의 레벨로 본다 — 화면 표시는 믿지 않는다
        int rank = shopService.rankInSection(item);
        if (LevelRarityPolicy.isLocked(
                userExperienceService.getUserLevel(senderId), item.getRarity(), rank)) {
            throw new ShopGiftException(ShopGiftError.SENDER_LOCKED);
        }
        if (LevelRarityPolicy.isLocked(
                userExperienceService.getUserLevel(recipientId), item.getRarity(), rank)) {
            throw new ShopGiftException(ShopGiftError.RECIPIENT_LOCKED);
        }
        int price = ShopItemResponse.fixedPrice(item);
        if (diamondService.getBalances(senderId).getPinkBalance() < price) {
            throw new ShopGiftException(ShopGiftError.INSUFFICIENT_PINK);
        }

        // 핑크 출처는 차감 전 원장으로 계산한다(이 선물 전에 쓴 양이 기준). 환불된 결제의 핑크가 걸리면 여기서 거절한다
        List<Allocation> allocations = allocateFunding(senderId, price);

        // ---- 여기부터 쓰기 ----

        UserDiamondBalanceResponse balances;
        try {
            balances = diamondService.spendPinkForGift(senderId, price, itemId, item.getName());
        } catch (IllegalStateException e) {
            // 확인과 차감 사이에 잔액이 줄었다 — 트랜잭션이 되돌아간다
            throw new ShopGiftException(ShopGiftError.INSUFFICIENT_PINK);
        }

        ShopGift gift = saveGift(senderId, recipientId, itemId, price, message, idempotencyKey);
        for (Allocation allocation : allocations) {
            fundingRepository.save(
                    ShopGiftFunding.of(gift.getId(), allocation.purchaseId(), allocation.amount()));
        }

        try {
            userItemRepository.saveAndFlush(
                    UserItem.builder()
                            .userId(recipientId)
                            .shopItem(item)
                            .acquiredAt(LocalDateTime.now())
                            .build());
        } catch (DataIntegrityViolationException e) {
            // 확인과 지급 사이에 받는 사람이 그 아이템을 갖게 됐다 — 예외로 전체를 되돌려 차감도 복구한다
            throw new ShopGiftException(ShopGiftError.RECIPIENT_ALREADY_OWNS);
        }

        eventPublisher.publishEvent(
                new ShopGiftReceivedEvent(
                        recipientId,
                        gift.getId(),
                        senderId,
                        userQueryFacade.getUserNickname(senderId),
                        itemId,
                        item.getName(),
                        item.getNameEn(),
                        item.getNameAr(),
                        item.getNameJa(),
                        item.getNameZh(),
                        message));

        log.info(
                "선물 전달: giftId={}, senderId={}, recipientId={}, shopItemId={}, pink={}",
                gift.getId(),
                senderId,
                recipientId,
                itemId,
                price);
        return toResponse(gift, balances);
    }

    /**
     * 이 선물의 핑크가 어느 결제 건에서 왔는지 — 먼저 들어온 핑크부터 쓴 것으로 본다({@link PinkFundingAllocator}).
     *
     * <p>보낸 사람의 결제 건을 잠그고 읽는다(환불 처리와 같은 행 — 둘 중 먼저 온 쪽이 끝난 뒤의 상태를 본다). 출처에 환불된 결제 건이 하나라도 걸리면
     * 121019 로 거절한다.
     */
    private List<Allocation> allocateFunding(String senderId, int price) {
        if (price <= 0) {
            return List.of();
        }
        // 잠금은 ID 순, 핑크가 들어온 순서는 결제 시각(같으면 ID) 순
        List<DiamondBundlePurchase> purchases =
                purchaseRepository.findByUserIdForUpdate(senderId).stream()
                        .sorted(
                                Comparator.comparing(
                                                DiamondBundlePurchase::getCreatedAt,
                                                Comparator.nullsFirst(Comparator.naturalOrder()))
                                        .thenComparing(DiamondBundlePurchase::getId))
                        .toList();
        List<Lot> lots =
                purchases.stream().map(p -> new Lot(p.getId(), p.getDiamondCount())).toList();
        List<Allocation> allocations =
                PinkFundingAllocator.allocate(
                        lots, diamondService.getSpentPinkTotal(senderId), price);

        Set<Long> refundedPurchaseIds =
                purchases.stream()
                        .filter(p -> p.getStatus() == DiamondPurchaseStatus.REFUNDED)
                        .map(DiamondBundlePurchase::getId)
                        .collect(Collectors.toSet());
        boolean fundedByRefunded =
                allocations.stream()
                        .anyMatch(
                                a ->
                                        a.purchaseId() != null
                                                && refundedPurchaseIds.contains(a.purchaseId()));
        if (fundedByRefunded) {
            throw new ShopGiftException(ShopGiftError.REFUNDED_PINK);
        }
        return allocations;
    }

    private ShopGift saveGift(
            String senderId,
            String recipientId,
            Long itemId,
            int price,
            String message,
            String idempotencyKey) {
        try {
            return giftRepository.saveAndFlush(
                    ShopGift.deliver(
                            senderId, recipientId, itemId, price, message, idempotencyKey));
        } catch (DataIntegrityViolationException e) {
            if (idempotencyKey == null) {
                throw e;
            }
            // 같은 키의 요청이 동시에 처리 중 — 유니크 제약이 한 건만 통과시킨다
            throw new ShopGiftException(ShopGiftError.IN_PROGRESS);
        }
    }

    private static ShopGiftSendResponse toResponse(
            ShopGift gift, UserDiamondBalanceResponse balances) {
        return new ShopGiftSendResponse(
                gift.getId(),
                gift.getShopItemId(),
                gift.getRecipientId(),
                gift.getPricePink(),
                balances.getBalance(),
                balances.getBlueBalance(),
                balances.getPinkBalance());
    }
}
