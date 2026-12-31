package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPurchaseKind;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 어드민 아바타 구매 이력의 한 줄 — 구매 한 건. 키는 늘 모두 싣는다.
 *
 * @param nickname 산 유저의 닉네임 — 못 읽으면 null
 * @param excluded 통계 제외 유저인가(목록에는 그대로 나오고 통계의 수에서만 빠진다)
 * @param partId 낱개 구매면 산 부위, 묶음 구매면 null
 * @param bundleId 묶음 구매면 산 묶음, 낱개 구매면 null
 * @param itemName 산 것(부위·묶음)의 한국어 이름
 * @param price 낸 다이아({@code blueSpent + pinkSpent}) — 묶음은 이미 가진 부위의 낱개 가격을 뺀 값
 * @param grantedParts 그 구매로 받은 부위(낱개면 한 개)
 * @param createdAt 결제 시각(UTC)
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarPurchaseHistoryResponse(
        Long id,
        String userId,
        String nickname,
        boolean excluded,
        AvatarPurchaseKind kind,
        Long partId,
        Long bundleId,
        String itemName,
        int price,
        int blueSpent,
        int pinkSpent,
        List<GrantedPart> grantedParts,
        LocalDateTime createdAt) {

    /** 그 구매로 받은 부위 — 이름은 한국어 */
    @JsonNaming(SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record GrantedPart(Long partId, AvatarSlot slot, String name) {}
}
