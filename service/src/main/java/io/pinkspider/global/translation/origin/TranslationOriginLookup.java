package io.pinkspider.global.translation.origin;

import io.pinkspider.global.translation.enums.ContentType;
import java.util.Collection;
import java.util.Set;

/**
 * LUT-947: 번역문의 원문이 아직 있는지 — 원문 없는 번역문 정리({@code TranslationOrphanCleanupService})가 서비스마다 묻는다.
 *
 * <p>정리 작업이 다른 서비스 저장소를 직접 보지 않도록, 원문을 가진 서비스가 구현한다(채팅 묶음 번역의 {@code MessageTranslationSource} 와 같은
 * 방식). 구현이 없는 종류(탑 채팅)는 이 정리에서 건너뛴다.
 */
public interface TranslationOriginLookup {

    /** 이 구현이 답하는 번역 캐시 종류 */
    Set<ContentType> contentTypes();

    /**
     * {@code ids} 중 원문이 있고 지워지지 않은 글 ID. 여기 없는 ID 의 번역문은 지워진다 — 확인할 수 없으면 예외를 던질 것(빈 결과를 돌려주면 모두
     * 지워진다).
     */
    Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids);
}
