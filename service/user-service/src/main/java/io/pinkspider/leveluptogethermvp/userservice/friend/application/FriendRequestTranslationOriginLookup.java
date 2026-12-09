package io.pinkspider.leveluptogethermvp.userservice.friend.application;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.origin.TranslationOriginLookup;
import io.pinkspider.leveluptogethermvp.userservice.friend.infrastructure.FriendshipRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-938: 친구 요청 메시지의 원문이 아직 있는지 — 원문 없는 번역문 정리(LUT-947)용. 요청을 거절·취소하거나 친구를 끊어 관계 행이 지워지면 그 메시지의
 * 번역문은 다음 정리 때 지워진다.
 */
@Component
@RequiredArgsConstructor
public class FriendRequestTranslationOriginLookup implements TranslationOriginLookup {

    private final FriendshipRepository friendshipRepository;

    @Override
    public Set<ContentType> contentTypes() {
        return Set.of(ContentType.FRIEND_REQUEST);
    }

    @Override
    @Transactional(transactionManager = "userTransactionManager", readOnly = true)
    public Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids) {
        if (contentType != ContentType.FRIEND_REQUEST) {
            throw new IllegalArgumentException("친구 요청이 답하지 않는 종류: " + contentType);
        }
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(friendshipRepository.findExistingIds(ids));
    }
}
