package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarLevelRewardBackfillResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * 이미 그 레벨을 넘은 유저에게 아바타 레벨 보상을 채운다 — <b>운영자가 배포 뒤 한 번 부른다</b>(서버 기동 때 자동 실행 없음, {@code POST
 * /api/internal/avatar/level-rewards/backfill}). 레벨 획득 부위를 새로 판매 중으로 바꾼 뒤에 다시 불러도 된다.
 *
 * <p>판매 중인 레벨 획득 부위의 가장 낮은 획득 레벨 이상인 유저를 유저 ID 순으로 {@value #PAGE_SIZE}명씩 읽어, 유저마다 레벨업 때와 같은
 * 규칙({@link AvatarLevelRewardTxService#grantMissing})으로 준다. <b>알림은 보내지 않는다</b>(배포 직후 알림이 몰리지 않게).
 * 탈퇴·정지 유저는 건너뛴다.
 *
 * <p>요청 한 번에 끝까지 돈다. 트랜잭션을 통째로 묶지 않는다 — 유저마다 따로 커밋되므로 도중에 실패하면 다시 부르면 된다(이미 준 것은 다시 주지 않는다. 다시 부르면
 * 받은 유저·부위 수가 0 이다). 경험치 행이 없는 유저(레벨 1)는 훑지 않는다 — 획득 레벨 1 인 부위는 그 유저가 내 아바타·상점 목록을 열 때 채워진다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AvatarLevelRewardBackfillService {

    static final int PAGE_SIZE = 500;

    private final AvatarPartRepository partRepository;
    private final UserExperienceRepository userExperienceRepository;
    private final UserQueryFacade userQueryFacade;
    private final AvatarLevelRewardTxService txService;

    public AvatarLevelRewardBackfillResponse backfill() {
        Integer lowestLevel = partRepository.findLowestLevelRewardLevel();
        if (lowestLevel == null) {
            log.info("아바타 레벨 보상 채우기 — 판매 중인 레벨 획득 부위가 없다");
            return new AvatarLevelRewardBackfillResponse(null, 0, 0, 0, 0);
        }
        long scanned = 0;
        long skipped = 0;
        long grantedUsers = 0;
        long grantedParts = 0;
        String afterUserId = "";
        Pageable page = PageRequest.of(0, PAGE_SIZE);
        while (true) {
            List<UserExperience> rows =
                    userExperienceRepository.findAtLeastLevelAfter(lowestLevel, afterUserId, page);
            if (rows.isEmpty()) {
                break;
            }
            Set<String> activeUserIds =
                    new HashSet<>(
                            userQueryFacade.getActiveUserIds(
                                    rows.stream().map(UserExperience::getUserId).toList()));
            for (UserExperience row : rows) {
                if (!activeUserIds.contains(row.getUserId())) {
                    skipped++;
                    continue;
                }
                int granted =
                        txService
                                .grantMissing(row.getUserId(), row.getCurrentLevel(), false)
                                .size();
                if (granted > 0) {
                    grantedUsers++;
                    grantedParts += granted;
                }
            }
            scanned += rows.size();
            afterUserId = rows.get(rows.size() - 1).getUserId();
        }
        log.info(
                "아바타 레벨 보상 채우기 완료: lowestLevel={}, scanned={}, skipped={}, grantedUsers={},"
                        + " grantedParts={}",
                lowestLevel,
                scanned,
                skipped,
                grantedUsers,
                grantedParts);
        return new AvatarLevelRewardBackfillResponse(
                lowestLevel, scanned, skipped, grantedUsers, grantedParts);
    }
}
