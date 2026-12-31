package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.avatar.event.AvatarLevelRewardGrantedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireSource;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 레벨 달성 보상의 <b>지급 규칙 — 여기 한 곳</b>. 레벨업 때·읽을 때 채우기·이미 넘은 유저 채우기가 모두 {@link #grantMissing} 을 부른다.
 *
 * <p>규칙: 판매 중인 레벨 획득 부위 중 획득 레벨이 그 유저의 레벨 이하이고 아직 안 가진 것을 모두 준다. 준비 중·판매 끝 부위는 주지 않는다. 레벨은 내려가지
 * 않으므로 준 부위를 거두는 길은 없다.
 *
 * <p>늘 <b>새 트랜잭션</b>으로 돈다({@code REQUIRES_NEW}). 레벨업 리스너는 경험치 트랜잭션의 커밋 뒤 콜백 안에서 부르는데, 거기서 그냥 쓰면 이미
 * 끝난 트랜잭션에 합류해 저장되지 않는다. 읽는 경로의 읽기 전용 트랜잭션에 합류해도 마찬가지다.
 */
@Service
@RequiredArgsConstructor
public class AvatarLevelRewardTxService {

    /** 알림에 이름을 실을 대표 부위 — 받은 것 중 획득 레벨이 가장 높은 것(같으면 상점에 보이는 순서로 앞선 것) */
    private static final Comparator<AvatarPart> REPRESENTATIVE_FIRST =
            Comparator.comparing(AvatarPart::getAcquireLevel)
                    .reversed()
                    .thenComparing(AvatarShopRule.PART_ORDER);

    private final AvatarPartRepository partRepository;
    private final UserAvatarPartRepository userAvatarPartRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 그 레벨까지의 레벨 보상 중 빠진 것을 모두 준다. 몇 번 불러도 결과가 같다 — 보유 행은 "없으면" 넣고, <b>실제로 새로 들어간 부위만</b> 돌려준다(같은
     * 지급이 겹치면 한쪽만 그 부위를 돌려받는다).
     *
     * @param level 그 유저의 레벨
     * @param notify 새로 받은 부위가 있으면 알림 이벤트를 한 건 낸다(부위가 여러 개여도 한 건). 커밋 뒤에 나간다
     * @return 이번에 새로 받은 부위의 ID(획득 레벨 → ID 순). 없으면 빈 목록
     */
    @Transactional(
            transactionManager = "gamificationTransactionManager",
            propagation = Propagation.REQUIRES_NEW)
    public List<Long> grantMissing(String userId, int level, boolean notify) {
        List<AvatarPart> missing = partRepository.findMissingLevelRewards(userId, level);
        if (missing.isEmpty()) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now();
        List<AvatarPart> granted = new ArrayList<>();
        for (AvatarPart part : missing) {
            int inserted =
                    userAvatarPartRepository.insertIfAbsent(
                            userId, part.getId(), AvatarAcquireSource.LEVEL.name(), now);
            if (inserted > 0) {
                granted.add(part);
            }
        }
        if (notify && !granted.isEmpty()) {
            eventPublisher.publishEvent(grantedEvent(userId, level, granted));
        }
        return granted.stream().map(AvatarPart::getId).toList();
    }

    private static AvatarLevelRewardGrantedEvent grantedEvent(
            String userId, int level, List<AvatarPart> granted) {
        AvatarPart representative = granted.stream().min(REPRESENTATIVE_FIRST).orElseThrow();
        return new AvatarLevelRewardGrantedEvent(
                userId,
                level,
                representative.getId(),
                representative.getName(),
                representative.getNameEn(),
                representative.getNameAr(),
                representative.getNameJa(),
                representative.getNameZh(),
                granted.size() - 1);
    }
}
