package io.pinkspider.global.avatar.event;

import io.pinkspider.global.event.DomainEvent;
import java.time.LocalDateTime;

/**
 * 레벨 달성 보상으로 아바타 부위를 받았다 — <b>한 번의 레벨업에 한 건</b>. 여러 부위를 함께 받았으면 대표 부위 하나와 나머지 개수를 싣는다(알림 문장 "'초록
 * 후드' 외 2개"). 지급 트랜잭션이 커밋된 뒤에 받는 쪽(알림)이 처리한다.
 *
 * <p>부위 하나를 받았을 때 쓰는 platform 의 {@code AvatarPartGrantedEvent} 에는 "나머지 개수"가 없어 이 이벤트를 따로 둔다. 알림의
 * {@code referenceId} 는 대표 부위의 ID 다 — 유저는 같은 부위를 한 번만 받으므로 같은 지급이 알림 두 건이 되지 않고, 부위 ID 를 쓰는 운영 지급
 * 알림과도 겹치지 않는다.
 *
 * <p>부위 이름은 받는 사람 언어로 문구를 만들 수 있게 5개 언어를 모두 싣는다 — 그 언어 이름이 없으면({@code null}) 받는 쪽이 대표 이름({@code
 * itemName}, 한국어)을 쓴다.
 *
 * @param userId 받은 사람
 * @param reachedLevel 지급의 기준이 된 레벨(레벨업 뒤의 레벨)
 * @param partId 대표 부위 ID — 받은 것 중 획득 레벨이 가장 높은 부위
 * @param otherCount 대표 부위 말고 함께 받은 부위 수(하나만 받았으면 0)
 */
public record AvatarLevelRewardGrantedEvent(
        String userId,
        int reachedLevel,
        Long partId,
        String itemName,
        String itemNameEn,
        String itemNameAr,
        String itemNameJa,
        String itemNameZh,
        int otherCount,
        LocalDateTime occurredAt)
        implements DomainEvent {

    public AvatarLevelRewardGrantedEvent(
            String userId,
            int reachedLevel,
            Long partId,
            String itemName,
            String itemNameEn,
            String itemNameAr,
            String itemNameJa,
            String itemNameZh,
            int otherCount) {
        this(
                userId,
                reachedLevel,
                partId,
                itemName,
                itemNameEn,
                itemNameAr,
                itemNameJa,
                itemNameZh,
                otherCount,
                LocalDateTime.now());
    }
}
