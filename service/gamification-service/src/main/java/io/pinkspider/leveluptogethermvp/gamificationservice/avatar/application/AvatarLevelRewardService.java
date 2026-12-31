package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 레벨 달성 보상을 주는 두 경로 — 레벨업 때({@link #grantOnLevelUp})와 읽을 때 채우기({@link #fillOnRead}). 무엇을 주는가는
 * {@link AvatarLevelRewardTxService#grantMissing} 한 곳이 정한다. 이미 그 레벨을 넘은 유저를 한꺼번에 채우는 일은 {@link
 * AvatarLevelRewardBackfillService} 가 한다.
 *
 * <p>이 클래스에는 트랜잭션을 걸지 않는다 — 지급은 늘 따로 커밋된다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AvatarLevelRewardService {

    private final AvatarLevelRewardTxService txService;
    private final AvatarPartRepository partRepository;
    private final UserExperienceService userExperienceService;

    /**
     * 레벨이 올랐다 — 새 레벨까지의 보상 중 빠진 것을 모두 주고(한 번에 여러 레벨이 올라도 빠뜨리지 않는다), 새로 받은 것이 있으면 알림을 한 건 낸다.
     *
     * @return 이번에 새로 받은 부위의 ID
     */
    public List<Long> grantOnLevelUp(String userId, int newLevel) {
        List<Long> granted = txService.grantMissing(userId, newLevel, true);
        if (!granted.isEmpty()) {
            log.info("아바타 레벨 보상 지급: userId={}, level={}, parts={}", userId, newLevel, granted);
        }
        return granted;
    }

    /**
     * 읽을 때 채우기 — 로그인한 사람이 내 아바타·상점 목록을 열 때 지금 레벨로 받아야 하는데 빠진 부위를 채운다(레벨업 처리를 놓쳤거나, 어드민이 레벨 획득 부위를
     * 나중에 판매 중으로 바꾼 경우). <b>알림은 내지 않는다.</b>
     *
     * <p>빠진 것이 없으면 조회 한 번으로 끝난다(쓰기 없음). 실패해도 조회는 응답해야 하므로 예외를 밖으로 내지 않는다. 읽기 전용 트랜잭션이 시작되기 전에 부를 것
     * — 그 안에서 부르면 여기의 조회 실패가 그 트랜잭션까지 되돌린다.
     *
     * @param userId 요청한 사람(비로그인이면 null — 아무것도 하지 않는다)
     */
    public void fillOnRead(String userId) {
        if (userId == null) {
            return;
        }
        try {
            if (partRepository.countMissingLevelRewardsAtCurrentLevel(userId) == 0) {
                return;
            }
            int level = userExperienceService.getUserLevel(userId);
            List<Long> granted = txService.grantMissing(userId, level, false);
            log.info("아바타 레벨 보상 채움(조회 때): userId={}, level={}, parts={}", userId, level, granted);
        } catch (RuntimeException e) {
            log.warn("아바타 레벨 보상 채우기 실패 — 조회는 그대로 응답한다: userId={}", userId, e);
        }
    }
}
