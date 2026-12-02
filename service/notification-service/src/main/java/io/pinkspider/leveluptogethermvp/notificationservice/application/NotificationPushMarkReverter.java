package io.pinkspider.leveluptogethermvp.notificationservice.application;

import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-891: 커밋 뒤 푸시 스트림 적재가 실패한 알림의 is_pushed 마킹을 <b>새 트랜잭션</b>에서 되돌린다.
 *
 * <p>{@code NotificationService} 는 알림 행이 커밋된 뒤에 푸시를 적재한다 — 컨슈머가 아이콘 숫자(미읽음 수)를 셀 때 이 알림이 이미 들어 있어야
 * 하기 때문이다. 그래서 is_pushed 는 커밋 전에 미리 마킹하고, 적재가 실패하면 afterCommit 콜백에서 이 빈으로 되돌린다. afterCommit 안의 데이터
 * 접근은 이미 커밋된 원래 트랜잭션에 "참여"해 반영되지 않으므로 REQUIRES_NEW 로 분리한다(자기 호출이면 프록시를 타지 않아 별도 빈).
 */
@Service
@RequiredArgsConstructor
public class NotificationPushMarkReverter {

    private final NotificationRepository notificationRepository;

    @Transactional(
            transactionManager = "notificationTransactionManager",
            propagation = Propagation.REQUIRES_NEW)
    public void revert(Long notificationId) {
        notificationRepository.revertPushMark(notificationId);
    }
}
