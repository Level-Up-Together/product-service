package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.entity.DiamondBundlePurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.diamond.infrastructure.DiamondBundlePurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftAdminResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftPageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-887: 어드민 선물 내역 조회(내부 API, admin-service 전달은 LUT-889).
 *
 * <p>검색: 유저(보낸 사람이거나 받는 사람)·보낸 사람·받는 사람·닉네임(보낸 사람이나 받는 사람의 닉네임 부분 일치 — 다른 결제 이력 화면처럼 유저 ID 목록으로 바꿔
 * 찾는다)·상태·기간(KST 날짜, 양끝 포함). 최신 먼저. 닉네임·아이템 이름·회수를 일으킨 결제 건 정보는 페이지에 든 행만 모아서 한 번씩 읽는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class ShopGiftAdminService {

    static final ZoneId KST = ZoneId.of("Asia/Seoul");

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 200;

    private final ShopGiftRepository giftRepository;
    private final ShopItemRepository shopItemRepository;
    private final DiamondBundlePurchaseRepository purchaseRepository;
    private final UserQueryFacade userQueryFacade;

    public ShopGiftPageResponse<ShopGiftAdminResponse> search(
            @Nullable String userId,
            @Nullable String senderId,
            @Nullable String recipientId,
            @Nullable String nickname,
            @Nullable ShopGiftStatus status,
            @Nullable LocalDate from,
            @Nullable LocalDate to,
            int page,
            int size) {
        Pageable pageable =
                PageRequest.of(
                        Math.max(page, 0),
                        clampSize(size),
                        Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        if (from != null && to != null && from.isAfter(to)) {
            LocalDate swap = from;
            from = to;
            to = swap;
        }

        List<String> nicknameUserIds = null;
        String trimmedNickname = blankToNull(nickname);
        if (trimmedNickname != null) {
            nicknameUserIds = userQueryFacade.findUserIdsByNicknameContaining(trimmedNickname);
            if (nicknameUserIds.isEmpty()) {
                return ShopGiftPageResponse.from(Page.empty(pageable), List.of());
            }
        }

        Page<ShopGift> gifts =
                giftRepository.findAll(
                        specification(
                                blankToNull(userId),
                                blankToNull(senderId),
                                blankToNull(recipientId),
                                nicknameUserIds,
                                status,
                                from,
                                to),
                        pageable);
        return ShopGiftPageResponse.from(gifts, toResponses(gifts.getContent()));
    }

    private List<ShopGiftAdminResponse> toResponses(List<ShopGift> gifts) {
        if (gifts.isEmpty()) {
            return List.of();
        }
        List<String> userIds =
                gifts.stream()
                        .flatMap(g -> Stream.of(g.getSenderId(), g.getRecipientId()))
                        .distinct()
                        .toList();
        Map<String, UserProfileInfo> profiles = userQueryFacade.getUserProfiles(userIds);
        Map<Long, ShopItem> items =
                shopItemRepository
                        .findAllById(
                                gifts.stream()
                                        .map(ShopGift::getShopItemId)
                                        .collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(ShopItem::getId, Function.identity()));
        Map<Long, DiamondBundlePurchase> purchases =
                purchaseRepository
                        .findAllById(
                                gifts.stream()
                                        .map(ShopGift::getRevokedPurchaseId)
                                        .filter(Objects::nonNull)
                                        .collect(Collectors.toSet()))
                        .stream()
                        .collect(
                                Collectors.toMap(
                                        DiamondBundlePurchase::getId, Function.identity()));

        return gifts.stream()
                .map(
                        gift -> {
                            ShopItem item = items.get(gift.getShopItemId());
                            return ShopGiftAdminResponse.of(
                                    gift,
                                    nickname(profiles, gift.getSenderId()),
                                    nickname(profiles, gift.getRecipientId()),
                                    item == null ? null : item.getName(),
                                    gift.getRevokedPurchaseId() == null
                                            ? null
                                            : purchases.get(gift.getRevokedPurchaseId()));
                        })
                .toList();
    }

    static Specification<ShopGift> specification(
            @Nullable String userId,
            @Nullable String senderId,
            @Nullable String recipientId,
            @Nullable List<String> nicknameUserIds,
            @Nullable ShopGiftStatus status,
            @Nullable LocalDate from,
            @Nullable LocalDate to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (userId != null) {
                predicates.add(
                        cb.or(
                                cb.equal(root.get("senderId"), userId),
                                cb.equal(root.get("recipientId"), userId)));
            }
            if (senderId != null) {
                predicates.add(cb.equal(root.get("senderId"), senderId));
            }
            if (recipientId != null) {
                predicates.add(cb.equal(root.get("recipientId"), recipientId));
            }
            if (nicknameUserIds != null) {
                predicates.add(
                        cb.or(
                                root.get("senderId").in(nicknameUserIds),
                                root.get("recipientId").in(nicknameUserIds)));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), kstStartUtc(from)));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), kstStartUtc(to.plusDays(1))));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** 페이지 크기를 1~200 으로 맞춘다 (0 이하면 기본 20) */
    static int clampSize(int size) {
        if (size < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    /** KST 날짜 0시 → UTC 저장 시각 */
    static LocalDateTime kstStartUtc(LocalDate kstDate) {
        return kstDate.atStartOfDay(KST).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static String nickname(Map<String, UserProfileInfo> profiles, String userId) {
        UserProfileInfo profile = profiles.get(userId);
        return profile == null ? null : profile.nickname();
    }
}
