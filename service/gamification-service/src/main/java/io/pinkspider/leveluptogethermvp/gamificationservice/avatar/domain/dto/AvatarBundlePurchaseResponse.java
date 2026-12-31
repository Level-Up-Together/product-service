package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPurchaseResponse.Balance;
import java.util.List;

/**
 * 묶음 구매의 결과. 같은 Idempotency-Key 의 재요청에는 저장된 구매의 값(그때 새로 받은 부위·낸 값)과 <b>지금</b> 잔액을 싣는다.
 *
 * @param grantedPartIds 이번에 새로 받은 부위(이미 가진 것은 빠진다, ID 가 작은 것부터)
 * @param paidPrice 낸 값 — 묶음 가격에서 이미 가진 부위의 낱개 가격을 뺀 값(0 일 수 있다)
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarBundlePurchaseResponse(
        Long bundleId,
        List<Long> grantedPartIds,
        int paidPrice,
        int blueSpent,
        int pinkSpent,
        Balance balance) {}
