package io.pinkspider.leveluptogethermvp.statsservice.guildstats.domain.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * LUT-1000: 길드 주간 성과의 비율 — 0~1, 소수 넷째 자리, 분모가 0 이면 null.
 *
 * <p>운영 집계 스크립트의 {@code "%.4f" % (part / whole)} 와 <b>같은 숫자</b>가 나와야 한다. 그 식은 나눈 값(double)을 그대로 넷째
 * 자리로 반올림하고, 정확히 가운데인 값만 짝수 쪽으로 보낸다(1/32 = 0.03125 → 0.0312). 그래서 분수를 반올림({@code HALF_UP})하지 않고
 * double 의 정확한 값을 {@code HALF_EVEN} 으로 반올림한다 — 분수로 반올림하면 넷째 자리가 스크립트와 1 어긋나는 값이 생긴다.
 */
public final class GuildWeeklyRates {

    static final int SCALE = 4;

    private GuildWeeklyRates() {}

    /** part ÷ whole */
    public static Double rate(long part, long whole) {
        if (whole <= 0) {
            return null;
        }
        return new BigDecimal((double) part / whole)
                .setScale(SCALE, RoundingMode.HALF_EVEN)
                .doubleValue();
    }
}
