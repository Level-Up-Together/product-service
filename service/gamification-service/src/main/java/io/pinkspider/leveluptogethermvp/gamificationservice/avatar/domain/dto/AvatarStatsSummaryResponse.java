package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.LocalDate;
import java.util.List;

/**
 * 아바타 통계 요약 — 기간 합계와 날짜별 줄. 날짜 경계는 한국 시간(KST)이고 통계 제외 유저는 모든 수에서 뺀다. {@code daily} 는 기간의 모든 날짜를
 * 싣는다(0 포함, 날짜 오름차순).
 *
 * @param notes 수를 읽는 법(요청 언어의 문장) — 날짜 기준·제외 유저, 테스트 결제 핑크를 뺀 방법, 조회 시점의 값
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarStatsSummaryResponse(
        LocalDate from, LocalDate to, Totals totals, List<Daily> daily, List<String> notes) {

    /**
     * 기간 합계.
     *
     * @param purchaseCount 구매 건수(낱개 + 묶음)
     * @param diamondsSpent {@code blueSpent + pinkSpent}
     * @param pinkSpent 쓴 핑크 — 테스트 결제로 산 핑크는 뺀 값
     * @param buyerCount 기간 안에 하나라도 산 유저 수(중복 없이)
     * @param levelGrantCount 레벨 보상으로 지급된 부위 수
     * @param levelGrantUserCount 레벨 보상을 받은 유저 수
     * @param avatarCreatedUserCount 기간 안에 아바타를 처음 만든 유저 수
     * @param avatarUserTotal 지금까지 아바타를 만든 유저 전체(조회 시점 — 기간과 상관없다)
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Totals(
            long purchaseCount,
            long partPurchaseCount,
            long bundlePurchaseCount,
            long diamondsSpent,
            long blueSpent,
            long pinkSpent,
            long buyerCount,
            long levelGrantCount,
            long levelGrantUserCount,
            long avatarCreatedUserCount,
            long avatarUserTotal) {}

    /**
     * 하루(KST)의 수.
     *
     * @param buyerCount 그날 산 유저 수 — 날짜끼리 더하면 합계의 {@code buyerCount} 보다 클 수 있다
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Daily(
            LocalDate date,
            long purchaseCount,
            long diamondsSpent,
            long blueSpent,
            long pinkSpent,
            long buyerCount,
            long levelGrantCount,
            long avatarCreatedUserCount) {}
}
