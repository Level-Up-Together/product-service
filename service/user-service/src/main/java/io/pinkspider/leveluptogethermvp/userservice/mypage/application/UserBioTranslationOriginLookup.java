package io.pinkspider.leveluptogethermvp.userservice.mypage.application;

import io.pinkspider.global.translation.TranslationCacheIds;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.origin.TranslationOriginLookup;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-937: 자기소개의 원문이 아직 있는지 — 원문 없는 번역문 정리(LUT-947)용.
 *
 * <p>캐시 ID 가 유저 ID 의 해시라 거꾸로 찾을 수 없다. 그래서 자기소개가 있는 활성 유저 ID 를 모두 읽어 같은 해시로 바꾼 뒤 비교한다(유저 수만큼 읽는다 —
 * 지금 규모에서는 충분하고, 커지면 자기소개 번역 행에 유저 ID 를 따로 남기는 방식으로 바꾼다).
 */
@Component
@RequiredArgsConstructor
public class UserBioTranslationOriginLookup implements TranslationOriginLookup {

    private final UserRepository userRepository;

    @Override
    public Set<ContentType> contentTypes() {
        return Set.of(ContentType.USER_BIO);
    }

    @Override
    @Transactional(transactionManager = "userTransactionManager", readOnly = true)
    public Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids) {
        if (contentType != ContentType.USER_BIO) {
            throw new IllegalArgumentException("자기소개가 답하지 않는 종류: " + contentType);
        }
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        Set<Long> liveCacheIds =
                userRepository.findIdsWithBio().stream()
                        .map(TranslationCacheIds::ofString)
                        .collect(Collectors.toSet());
        Set<Long> live = new HashSet<>(ids);
        live.retainAll(liveCacheIds);
        return live;
    }
}
