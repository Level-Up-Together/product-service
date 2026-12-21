package io.pinkspider.global.translation;

import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * LUT-947: 원문이 지워지거나 고쳐진 글의 번역문을 원문 트랜잭션 커밋 뒤에 지운다.
 *
 * <p>커밋 뒤라서 원문 쪽이 롤백되면 번역문도 그대로 남는다. 트랜잭션 밖에서 낸 이벤트도 바로 처리한다({@code fallbackExecution}). 번역문 삭제가
 * 실패해도 원문 삭제·수정은 이미 끝났으므로 오류 로그만 남긴다 — 남은 행은 매일 도는 원문 없는 번역문 정리가 지운다(삭제의 경우).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TranslationInvalidationListener {

    private final TranslationService translationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onInvalidated(TranslationInvalidatedEvent event) {
        if (event.contentIds().isEmpty()) {
            return;
        }
        try {
            translationService.deleteTranslationCaches(event.contentType(), event.contentIds());
        } catch (Exception e) {
            log.error(
                    "번역문 삭제 실패: contentType={}, contentIds={}",
                    event.contentType(),
                    event.contentIds(),
                    e);
        }
    }
}
