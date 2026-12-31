package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 유저의 <b>아바타 구성</b>을 지운다 — 아바타 행({@code user_avatar})과 지금 입은 부위({@code user_avatar_slot}). 회원 탈퇴 때
 * 부른다: 탈퇴한 유저의 프로필에서 아바타가 보이지 않고, 색을 쓰는 유저 수·지금 착용한 유저 수·아바타를 만든 유저 수에서 빠진다.
 *
 * <p><b>가진 부위({@code user_avatar_part})·구매 기록({@code avatar_purchase})·다이아 원장은 지우지 않는다</b> — 다이아를 쓴
 * 근거다(탈퇴는 다른 기록처럼 익명으로 남긴다. 행까지 지우는 것은 완전 삭제 스크립트의 일이다).
 *
 * <p>늘 새 트랜잭션으로 돈다({@code REQUIRES_NEW}) — 탈퇴 트랜잭션의 커밋 뒤 콜백 안에서 부르므로, 어느 트랜잭션이 스레드에 남아 있든 여기의 삭제가
 * 따로 커밋된다. 몇 번 불러도 결과가 같다(이미 없으면 아무 일도 없다).
 */
@Service
@RequiredArgsConstructor
public class UserAvatarRemover {

    private final UserAvatarRepository userAvatarRepository;

    /**
     * @return 아바타 행을 지웠는가(만든 적이 없거나 이미 지웠으면 false)
     */
    @Transactional(
            transactionManager = "gamificationTransactionManager",
            propagation = Propagation.REQUIRES_NEW)
    public boolean removeConfiguration(String userId) {
        // 입은 부위가 아바타 행을 가리키므로 먼저 지운다
        userAvatarRepository.deleteSlotsByUserId(userId);
        return userAvatarRepository.deleteByUserIdInBulk(userId) > 0;
    }
}
