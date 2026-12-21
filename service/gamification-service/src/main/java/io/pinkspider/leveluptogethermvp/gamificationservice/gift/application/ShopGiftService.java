package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.UserProfileInfo;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.message.UserMessageTranslator;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftOpenResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftReceivedResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.dto.ShopGiftSendResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.entity.ShopGift;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums.ShopGiftStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.domain.entity.ShopItem;
import io.pinkspider.leveluptogethermvp.gamificationservice.shop.infrastructure.ShopItemRepository;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-887: 상점 아이템 선물하기 — 보내기·받은 선물(안 연 것) 조회·열기.
 *
 * <p>보내기는 트랜잭션 밖에서 Idempotency-Key 형식을 보고 {@link ShopGiftTxService} 에 넘긴다. 같은 유저의 다이아 지출이 동시에 일어나면
 * {@code UserDiamond} 낙관적 락(@Version)이 충돌하는데, 그 트랜잭션은 통째로 되돌아가므로 처음부터 다시 돌리면 핑크 출처 계산도 새 원장 기준으로 다시
 * 된다(다이아 묶음 구매 LUT-504 와 같은 재시도).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ShopGiftService {

    /** Idempotency-Key 형식 — 영숫자·하이픈 8~64자(UUID 권장) */
    static final Pattern IDEMPOTENCY_KEY = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

    /** 받은 선물(안 연 것) 조회 상한 */
    static final int UNOPENED_LIMIT = 20;

    static final int OPTIMISTIC_LOCK_MAX_ATTEMPTS = 3;

    private final ShopGiftTxService giftTxService;
    private final ShopGiftRepository giftRepository;
    private final ShopItemRepository shopItemRepository;
    private final UserQueryFacade userQueryFacade;
    private final UserMessageTranslator userMessageTranslator;

    public ShopGiftSendResponse send(
            String senderId, ShopGiftSendRequest request, String idempotencyKeyHeader) {
        String idempotencyKey = normalizeKey(idempotencyKeyHeader);
        for (int attempt = 1; ; attempt++) {
            try {
                return giftTxService.send(senderId, request, idempotencyKey);
            } catch (ObjectOptimisticLockingFailureException e) {
                if (attempt >= OPTIMISTIC_LOCK_MAX_ATTEMPTS) {
                    log.warn("선물 다이아 차감 낙관적 락 충돌 — 재시도 소진: senderId={}", senderId);
                    throw e;
                }
                log.info("선물 다이아 차감 낙관적 락 충돌 — 재시도: senderId={}, attempt={}", senderId, attempt);
                backoff(attempt);
            }
        }
    }

    /** 헤더가 없거나 비었으면 null(멱등 처리 없음), 형식이 틀리면 121012 */
    static String normalizeKey(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        String key = header.trim();
        if (!IDEMPOTENCY_KEY.matcher(key).matches()) {
            throw new ShopGiftException(ShopGiftError.INVALID_IDEMPOTENCY_KEY);
        }
        return key;
    }

    private static void backoff(int attempt) {
        try {
            Thread.sleep(50L * attempt);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 내가 받았고 아직 열지 않은 선물 — 최신 먼저 최대 20개(회수된 선물은 빠진다). LUT-939: 메시지를 받는 사람 언어로 번역해 {@code
     * translation} 에 싣는다(번역이 꺼져 있거나 실패하면 원문만).
     *
     * @param acceptLanguage 화면 언어 헤더 (기기·브라우저 언어 헤더가 있으면 번역은 그 언어로)
     */
    @Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
    public List<ShopGiftReceivedResponse> getUnopened(String userId, String acceptLanguage) {
        List<ShopGift> gifts =
                giftRepository.findUnopened(
                        userId, ShopGiftStatus.DELIVERED, PageRequest.of(0, UNOPENED_LIMIT));
        if (gifts.isEmpty()) {
            return List.of();
        }
        Map<Long, ShopItem> items =
                shopItemRepository
                        .findAllById(
                                gifts.stream()
                                        .map(ShopGift::getShopItemId)
                                        .collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(ShopItem::getId, Function.identity()));
        Map<String, UserProfileInfo> senders =
                userQueryFacade.getUserProfiles(
                        gifts.stream().map(ShopGift::getSenderId).distinct().toList());
        Map<Long, String> messages = new LinkedHashMap<>();
        for (ShopGift gift : gifts) {
            if (gift.getMessage() != null) {
                messages.put(gift.getId(), gift.getMessage());
            }
        }
        Map<Long, TranslationInfo> translations =
                userMessageTranslator.translate(ContentType.GIFT_MESSAGE, messages, acceptLanguage);
        return gifts.stream()
                .map(
                        gift -> {
                            UserProfileInfo sender = senders.get(gift.getSenderId());
                            return ShopGiftReceivedResponse.of(
                                            gift,
                                            sender == null ? null : sender.nickname(),
                                            // LUT-905: 보낸 사람 공개 국가 — 프로필 값
                                            sender == null ? null : sender.countryCode(),
                                            items.get(gift.getShopItemId()))
                                    .withTranslation(translations.get(gift.getId()));
                        })
                .toList();
    }

    /** 선물 상자 열기 — 받는 사람만(아니면 121014), 여러 번 불러도 처음 연 시각 그대로 */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public ShopGiftOpenResponse open(String userId, Long giftId) {
        ShopGift gift =
                giftRepository
                        .findById(giftId)
                        .filter(found -> found.getRecipientId().equals(userId))
                        .orElseThrow(() -> new ShopGiftException(ShopGiftError.GIFT_NOT_FOUND));
        gift.open(LocalDateTime.now());
        return new ShopGiftOpenResponse(gift.getId(), gift.getOpenedAt());
    }
}
