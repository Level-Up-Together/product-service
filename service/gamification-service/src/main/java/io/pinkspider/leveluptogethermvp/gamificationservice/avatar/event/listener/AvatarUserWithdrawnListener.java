package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.event.listener;

import io.pinkspider.global.event.UserWithdrawnEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.UserAvatarRemover;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 회원이 탈퇴하면(본인 탈퇴·어드민 즉시 탈퇴 모두) 그 유저의 아바타 구성을 지운다 — 탈퇴한 유저의 프로필에서 아바타가 보이지 않게. 가진 부위·구매 기록은
 * 남긴다({@link UserAvatarRemover}).
 *
 * <p>탈퇴 트랜잭션이 커밋된 뒤에 같은 스레드에서 돈다(채팅 정리 리스너와 같은 방식) — 탈퇴 응답이 나갈 때는 이미 지워져 있다. 실패해도 탈퇴는 이미 끝난 일이라 예외를
 * 삼킨다(error 로그). 남은 구성은 그 유저가 다시 로그인할 수 없어 바뀌지 않고, 완전 삭제 스크립트가 지운다.
 *
 * <p>{@code fallbackExecution = true}: 이 이벤트가 트랜잭션 밖에서 발행돼도 받는다(다른 탈퇴 정리 리스너들과 같다).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AvatarUserWithdrawnListener {

    private final UserAvatarRemover userAvatarRemover;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserWithdrawn(UserWithdrawnEvent event) {
        try {
            boolean removed = userAvatarRemover.removeConfiguration(event.userId());
            log.info("회원 탈퇴 아바타 정리: userId={}, removed={}", event.userId(), removed);
        } catch (Exception e) {
            log.error("회원 탈퇴 아바타 정리 실패 — 탈퇴는 그대로 둔다: userId={}", event.userId(), e);
        }
    }
}
