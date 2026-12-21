package io.pinkspider.global.translation.origin;

import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.repository.ContentTranslationRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * LUT-947: 원문 없는 번역문 정리.
 *
 * <p>원문을 지우는 곳은 {@code TranslationInvalidatedEvent} 로 번역문을 바로 지우지만, 지운 ID 를 모르는 경로(미션 삭제 때 피드 일괄
 * 삭제, 피드를 지우면 DB 가 함께 지우는 댓글 등)와 이벤트가 실패한 경우가 남는다. 이 정리가 번역문이 있는 글 ID 를 종류별로 훑어, 원문을 가진 서비스({@link
 * TranslationOriginLookup})가 "있다" 고 답하지 않은 글의 번역문을 지운다.
 *
 * <ul>
 *   <li>원문 확인이 실패한 종류는 건너뛴다(지우지 않는다).
 *   <li>탑 채팅은 원문이 Redis 최근 50건뿐이라 확인할 수 없다 — 만든 지 {@link #TOWER_CHAT_RETENTION} 지난 번역문을 지운다(Redis
 *       사본도 같은 기간 TTL).
 * </ul>
 *
 * 매일 {@code TranslationOrphanCleanupScheduler} 가 부른다. 여러 번 돌려도 같다.
 */
@Slf4j
@Service
public class TranslationOrphanCleanupService {

    /** 한 번에 원문을 확인하는 글 수 */
    static final int BATCH_SIZE = 500;

    /** 탑 채팅 번역문 보관 기간 */
    static final Duration TOWER_CHAT_RETENTION = Duration.ofDays(7);

    private final ContentTranslationRepository translationRepository;
    private final TranslationService translationService;
    private final Map<ContentType, TranslationOriginLookup> lookups;

    public TranslationOrphanCleanupService(
            ContentTranslationRepository translationRepository,
            TranslationService translationService,
            List<TranslationOriginLookup> lookupBeans) {
        this.translationRepository = translationRepository;
        this.translationService = translationService;
        Map<ContentType, TranslationOriginLookup> byType = new EnumMap<>(ContentType.class);
        for (TranslationOriginLookup lookup : lookupBeans) {
            for (ContentType type : lookup.contentTypes()) {
                if (byType.putIfAbsent(type, lookup) != null) {
                    throw new IllegalStateException("번역 원문 확인 구현이 둘 이상인 종류: " + type);
                }
            }
        }
        this.lookups = byType;
    }

    /**
     * 정리 결과.
     *
     * @param deletedRows 종류별로 지운 번역문 행 수 (원문 확인을 한 종류만)
     * @param failedTypes 원문 확인이 실패해 건너뛴 종류
     * @param towerChatRows 보관 기간이 지나 지운 탑 채팅 번역문 행 수
     */
    public record Result(
            Map<ContentType, Integer> deletedRows,
            List<ContentType> failedTypes,
            int towerChatRows) {}

    public Result cleanup() {
        return cleanup(LocalDateTime.now());
    }

    Result cleanup(LocalDateTime now) {
        Map<ContentType, Integer> deleted = new EnumMap<>(ContentType.class);
        List<ContentType> failed = new ArrayList<>();
        lookups.forEach(
                (type, lookup) -> {
                    try {
                        deleted.put(type, cleanupType(type, lookup));
                    } catch (Exception e) {
                        failed.add(type);
                        log.error("원문 없는 번역문 정리 실패 — 이 종류는 건너뜀: contentType={}", type, e);
                    }
                });
        int towerChatRows =
                translationService.deleteTranslationsCreatedBefore(
                        ContentType.TOWER_CHAT, now.minus(TOWER_CHAT_RETENTION));
        log.info(
                "원문 없는 번역문 정리: deleted={}, failedTypes={}, towerChatRows={}",
                deleted,
                failed,
                towerChatRows);
        return new Result(deleted, failed, towerChatRows);
    }

    private int cleanupType(ContentType type, TranslationOriginLookup lookup) {
        int deleted = 0;
        long afterId = 0L;
        while (true) {
            List<Long> ids =
                    translationRepository.findContentIdsAfter(
                            type, afterId, PageRequest.of(0, BATCH_SIZE));
            if (ids.isEmpty()) {
                return deleted;
            }
            Set<Long> live = lookup.findLiveIds(type, ids);
            List<Long> orphans = ids.stream().filter(id -> !live.contains(id)).toList();
            if (!orphans.isEmpty()) {
                deleted += translationService.deleteTranslationCaches(type, orphans);
            }
            afterId = ids.get(ids.size() - 1);
            if (ids.size() < BATCH_SIZE) {
                return deleted;
            }
        }
    }
}
