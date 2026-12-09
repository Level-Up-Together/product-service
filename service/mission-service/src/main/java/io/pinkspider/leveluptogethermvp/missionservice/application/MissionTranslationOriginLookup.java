package io.pinkspider.leveluptogethermvp.missionservice.application;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.origin.TranslationOriginLookup;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** LUT-947: 미션의 원문이 아직 있는지 — 원문 없는 번역문 정리용. 삭제된 미션은 원문이 없는 것으로 본다. */
@Component
@RequiredArgsConstructor
public class MissionTranslationOriginLookup implements TranslationOriginLookup {

    private final MissionRepository missionRepository;

    @Override
    public Set<ContentType> contentTypes() {
        return Set.of(ContentType.MISSION);
    }

    @Override
    @Transactional(transactionManager = "missionTransactionManager", readOnly = true)
    public Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids) {
        if (contentType != ContentType.MISSION) {
            throw new IllegalArgumentException("미션이 답하지 않는 종류: " + contentType);
        }
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(missionRepository.findLiveIds(ids));
    }
}
