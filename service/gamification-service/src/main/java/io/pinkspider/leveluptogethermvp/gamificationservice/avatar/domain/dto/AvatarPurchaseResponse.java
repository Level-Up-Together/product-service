package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * 부위 구매의 결과. 같은 Idempotency-Key 의 재요청에는 저장된 구매의 값({@code paid_price}·{@code blue_spent}·{@code
 * pink_spent})과 <b>지금</b> 잔액을 싣는다.
 *
 * @param blueSpent 블루 다이아에서 나간 양(블루를 먼저 쓴다)
 * @param pinkSpent 핑크 다이아에서 나간 양(블루가 모자란 만큼)
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarPurchaseResponse(
        Long partId, int paidPrice, int blueSpent, int pinkSpent, Balance balance) {

    /** 다이아 잔액 — 블루·핑크·합계 */
    public record Balance(int blue, int pink, int total) {

        public static Balance of(int blue, int pink) {
            return new Balance(blue, pink, blue + pink);
        }
    }
}
