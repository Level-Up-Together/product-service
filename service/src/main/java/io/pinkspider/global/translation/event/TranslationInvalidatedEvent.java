package io.pinkspider.global.translation.event;

import io.pinkspider.global.translation.enums.ContentType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * LUT-947: 원문 글이 지워졌거나 고쳐졌다 — 원문 트랜잭션이 커밋된 뒤 그 글들의 번역문(meta_db {@code content_translation} + Redis
 * 사본)을 지운다({@link io.pinkspider.global.translation.TranslationInvalidationListener}).
 *
 * <p>예전에는 지우는 메서드({@code TranslationService.deleteTranslationCache})만 있고 부르는 곳이 없어서, 원문을 지워도 번역문이
 * DB 에 계속 남았다. 원문을 지우거나 고치는 곳은 이 이벤트를 낸다. 일괄 삭제·DB 연쇄 삭제처럼 지운 ID 를 모르는 경로는 매일 도는 원문 없는 번역문
 * 정리({@code TranslationOrphanCleanupService})가 맡는다.
 *
 * @param contentType 번역 캐시 종류
 * @param contentIds 번역문을 지울 글 ID (null 은 빼고, 중복은 리스너가 정리한다)
 */
public record TranslationInvalidatedEvent(ContentType contentType, List<Long> contentIds) {

    public TranslationInvalidatedEvent {
        Objects.requireNonNull(contentType, "contentType");
        contentIds =
                contentIds == null
                        ? List.of()
                        : contentIds.stream().filter(Objects::nonNull).distinct().toList();
    }

    public static TranslationInvalidatedEvent of(ContentType contentType, Long... contentIds) {
        return new TranslationInvalidatedEvent(
                contentType, contentIds == null ? List.of() : Arrays.asList(contentIds));
    }

    public static TranslationInvalidatedEvent of(
            ContentType contentType, Collection<Long> contentIds) {
        return new TranslationInvalidatedEvent(
                contentType, contentIds == null ? List.of() : new ArrayList<>(contentIds));
    }
}
