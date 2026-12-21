package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.origin.TranslationOriginLookup;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-939: 선물 메시지의 원문이 아직 있는지 — 원문 없는 번역문 정리(LUT-947)용. 선물 행은 회수·탈퇴 뒤에도 남기므로(환불 근거) 행이 있으면 원문이 있다.
 */
@Component
@RequiredArgsConstructor
public class GiftMessageTranslationOriginLookup implements TranslationOriginLookup {

    private final ShopGiftRepository giftRepository;

    @Override
    public Set<ContentType> contentTypes() {
        return Set.of(ContentType.GIFT_MESSAGE);
    }

    @Override
    @Transactional(transactionManager = "gamificationTransactionManager", readOnly = true)
    public Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids) {
        if (contentType != ContentType.GIFT_MESSAGE) {
            throw new IllegalArgumentException("선물이 답하지 않는 종류: " + contentType);
        }
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(giftRepository.findExistingIds(ids));
    }
}
