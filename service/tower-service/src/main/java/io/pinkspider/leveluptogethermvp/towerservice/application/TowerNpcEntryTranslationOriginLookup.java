package io.pinkspider.leveluptogethermvp.towerservice.application;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.origin.TranslationOriginLookup;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerNpcEntryRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-940: 탑 NPC 공개 글의 원문이 아직 있는지 — 원문 없는 번역문 정리(LUT-947)용. 숨긴 글도 행이 남아 있으면 원문이 있다(어드민이 다시 공개할 수
 * 있다). NPC·층을 지우면 글도 함께 지워지므로 다음 정리 때 번역문도 지워진다.
 */
@Component
@RequiredArgsConstructor
public class TowerNpcEntryTranslationOriginLookup implements TranslationOriginLookup {

    private final TowerNpcEntryRepository entryRepository;

    @Override
    public Set<ContentType> contentTypes() {
        return Set.of(ContentType.TOWER_NPC_ENTRY);
    }

    @Override
    @Transactional(transactionManager = "towerTransactionManager", readOnly = true)
    public Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids) {
        if (contentType != ContentType.TOWER_NPC_ENTRY) {
            throw new IllegalArgumentException("탑 NPC 글이 답하지 않는 종류: " + contentType);
        }
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(entryRepository.findExistingIds(ids));
    }
}
