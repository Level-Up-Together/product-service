package io.pinkspider.leveluptogethermvp.notificationservice.application;

import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.NotificationPreference;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationPreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 유저의 알림 설정 행(기본값)을 호출자와 <b>분리된 트랜잭션</b>에서 만든다. 구조는 {@link NotificationCreator}·gamification 의
 * {@code UserStatsCreator} 와 같다.
 *
 * <p>알림 설정 행은 유저당 하나(유니크 {@code user_id})이고 그 유저의 첫 알림을 만들 때 "없으면" 만든다. 예전에는 알림을 저장하는 트랜잭션 안에서
 * 만들었는데, 설정 행이 없는 유저에게 알림 두 건이 동시에 만들어지면(레벨업 한 번에 레벨업 알림과 아바타 레벨 보상 알림이 함께 나간다) 늦은 쪽이 유니크 제약에 걸려 그
 * 알림 트랜잭션 전체가 되돌아갔다 — 알림 한 건이 오류 로그만 남기고 사라졌다. 만드는 일을 여기로 떼어 내, 진 쪽은 예외만 받고 다시 읽어 이어 간다.
 *
 * <p>중복 예외는 삼키지 않고 호출자에게 던진다(삼키면 이 트랜잭션이 되돌리기 전용으로 표시된 채 커밋을 시도한다). 호출자는 반환 값을 쓰지 말고 다시 조회할 것 — 여기서
 * 만든 엔티티는 호출자의 영속성 컨텍스트에 없다.
 */
@Service
@RequiredArgsConstructor
public class NotificationPreferenceCreator {

    private final NotificationPreferenceRepository preferenceRepository;

    /**
     * @throws org.springframework.dao.DataIntegrityViolationException 다른 요청이 먼저 만들었다(유니크 제약)
     */
    @Transactional(
            transactionManager = "notificationTransactionManager",
            propagation = Propagation.REQUIRES_NEW)
    public void create(String userId) {
        preferenceRepository.saveAndFlush(NotificationPreference.createDefault(userId));
    }
}
