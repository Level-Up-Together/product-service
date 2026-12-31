package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 유저의 아바타 행을 호출자와 <b>분리된 트랜잭션</b>에서 "없으면 만든다". 같은 유저의 첫 저장이 겹쳐도(더블 탭·두 기기) 예외가 나지 않는다 — insert 가
 * {@code ON CONFLICT DO NOTHING} 이라 진 쪽은 아무것도 하지 않고, 두 요청 모두 이어서 그 행을 잠그고 읽는다({@code
 * UserAchievementCreator} 와 같은 방식).
 *
 * <p>넣는 것은 빈 행({@code version 0})이다. 호출자가 그 뒤에 실패하면 빈 행만 남는데, {@code version 0} 은 "만들지 않은 유저"로
 * 본다({@code UserAvatar.isConfigured}).
 */
@Service
@RequiredArgsConstructor
public class UserAvatarCreator {

    private final UserAvatarRepository userAvatarRepository;

    /**
     * @return true = 이번 호출이 새로 넣음, false = 이미 있어서 넣지 않음
     */
    @Transactional(
            transactionManager = "gamificationTransactionManager",
            propagation = Propagation.REQUIRES_NEW)
    public boolean createIfAbsent(String userId, AvatarGender gender) {
        return userAvatarRepository.insertIfAbsent(userId, gender.name()) > 0;
    }
}
