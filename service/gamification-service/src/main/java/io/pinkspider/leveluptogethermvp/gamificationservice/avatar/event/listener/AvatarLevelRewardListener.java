package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.event.listener;

import io.pinkspider.global.event.UserLevelUpEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarLevelRewardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 레벨이 오르면 그 레벨까지의 아바타 레벨 보상을 준다. 경험치 트랜잭션이 커밋된 뒤에 같은 스레드에서 돈다 — 레벨업 응답이 나가기 전에 부위가 들어가 있다.
 *
 * <p>지급이 실패해도 레벨업은 이미 끝난 일이라 예외를 삼킨다(error 로그). 놓친 보상은 그 유저가 내 아바타·상점 목록을 열 때 채워진다(알림 없음).
 *
 * <p>{@code fallbackExecution = true}: 이 이벤트가 트랜잭션 밖이나 다른 커밋 뒤 콜백 안에서 발행돼도 받는다(끄면 그런 이벤트는 오류 없이
 * 버려진다).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AvatarLevelRewardListener {

    private final AvatarLevelRewardService levelRewardService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLevelUp(UserLevelUpEvent event) {
        try {
            levelRewardService.grantOnLevelUp(event.userId(), event.newLevel());
        } catch (Exception e) {
            log.error(
                    "아바타 레벨 보상 지급 실패 — 레벨업은 그대로 둔다(조회 때 채워진다): userId={}, level {}->{}",
                    event.userId(),
                    event.previousLevel(),
                    event.newLevel(),
                    e);
        }
    }
}
