package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatsResponse.PartStat;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse.Daily;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarStatsSummaryResponse.Totals;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPurchase;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPurchaseRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarPartRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.UserAvatarRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 아바타 통계(어드민) — 요약({@link #summary})과 아이템별({@link #parts}). <b>스냅샷 표 없이 요청 때 집계한다</b>(아바타 표들은 작다).
 *
 * <ul>
 *   <li>날짜 경계는 한국 시간({@link AvatarStatsPeriod} — KPI 와 같은 규칙). DB 의 날짜 함수는 쓰지 않는다: UTC 구간을 자바에서 계산해
 *       넘기고 날짜별 묶기도 자바에서 한다(H2 와 PostgreSQL 에서 결과가 같다).
 *   <li>통계 제외 유저({@link AvatarStatsExcludedUsers} — KPI 와 같은 목록)는 모든 수에서 뺀다.
 *   <li>쓴 핑크에서 테스트 결제로 산 핑크를 뺀다({@link AvatarTestPinkCalculator}). 구매 건수·구매 유저 수에는 그대로 센다.
 *   <li>가진 유저 수·입은 유저 수·아바타를 만든 유저 수(전체)는 조회하는 순간의 값이다.
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class AvatarStatsService {

    /** {0} = 통계에서 뺀 유저 수 */
    static final String NOTE_BASIS = "avatar.stats.note.basis";

    /** {0} = 이 기간의 핑크 합계에서 뺀 테스트 결제 핑크 */
    static final String NOTE_TEST_PINK = "avatar.stats.note.test_pink";

    static final String NOTE_CURRENT = "avatar.stats.note.current";

    private final AvatarPurchaseRepository purchaseRepository;
    private final UserAvatarPartRepository userAvatarPartRepository;
    private final UserAvatarRepository userAvatarRepository;
    private final AvatarPartRepository partRepository;
    private final AvatarStatsExcludedUsers excludedUsers;
    private final AvatarTestPinkCalculator testPinkCalculator;
    private final MessageSource messageSource;

    /** 하루의 수를 모으는 그릇 */
    private static final class DayTally {
        private long purchaseCount;
        private long blueSpent;
        private long pinkSpent;
        private final Set<String> buyers = new HashSet<>();
        private long levelGrantCount;
        private long avatarCreatedUserCount;

        private Daily toDaily(LocalDate date) {
            return new Daily(
                    date,
                    purchaseCount,
                    blueSpent + pinkSpent,
                    blueSpent,
                    pinkSpent,
                    buyers.size(),
                    levelGrantCount,
                    avatarCreatedUserCount);
        }
    }

    /**
     * 요약 — 기간 합계와 날짜별 줄. 기간은 꼭 있어야 하고 최대 {@value AvatarStatsPeriod#MAX_DAYS}일이다(없거나 넘으면 400).
     *
     * @param from·to 한국 시간 날짜, 양끝 포함(뒤바뀌었으면 바꿔 받는다)
     */
    public AvatarStatsSummaryResponse summary(LocalDate from, LocalDate to) {
        AvatarStatsPeriod period = AvatarStatsPeriod.required(from, to);
        Collection<String> excluded = excludedUsers.sqlValues();
        Map<LocalDate, DayTally> days = new LinkedHashMap<>();
        period.dates().forEach(date -> days.put(date, new DayTally()));

        List<AvatarPurchase> purchases =
                purchaseRepository.findInPeriod(period.utcStart(), period.utcEnd(), excluded);
        Map<Long, Integer> testPink = testPinkCalculator.testPinkByPurchase(purchases);
        long bundlePurchases = 0;
        long testPinkTotal = 0;
        Set<String> buyers = new HashSet<>();
        for (AvatarPurchase purchase : purchases) {
            int testPinkOfPurchase = testPink.getOrDefault(purchase.getId(), 0);
            DayTally day = days.get(AvatarStatsPeriod.kstDateOf(purchase.getCreatedAt()));
            day.purchaseCount++;
            day.blueSpent += purchase.getBlueSpent();
            day.pinkSpent += purchase.getPinkSpent() - testPinkOfPurchase;
            day.buyers.add(purchase.getUserId());
            buyers.add(purchase.getUserId());
            testPinkTotal += testPinkOfPurchase;
            if (purchase.getBundleId() != null) {
                bundlePurchases++;
            }
        }
        for (Object[] row :
                userAvatarPartRepository.countLevelGrantsByAcquiredAt(
                        period.utcStart(), period.utcEnd(), excluded)) {
            days.get(AvatarStatsPeriod.kstDateOf((LocalDateTime) row[0])).levelGrantCount +=
                    ((Number) row[1]).longValue();
        }
        for (LocalDateTime createdAt :
                userAvatarRepository.findCreatedAtInPeriod(
                        period.utcStart(), period.utcEnd(), excluded)) {
            days.get(AvatarStatsPeriod.kstDateOf(createdAt)).avatarCreatedUserCount++;
        }

        long blueSpent = days.values().stream().mapToLong(day -> day.blueSpent).sum();
        long pinkSpent = days.values().stream().mapToLong(day -> day.pinkSpent).sum();
        Totals totals =
                new Totals(
                        purchases.size(),
                        purchases.size() - bundlePurchases,
                        bundlePurchases,
                        blueSpent + pinkSpent,
                        blueSpent,
                        pinkSpent,
                        buyers.size(),
                        days.values().stream().mapToLong(day -> day.levelGrantCount).sum(),
                        userAvatarPartRepository.countLevelGrantUsers(
                                period.utcStart(), period.utcEnd(), excluded),
                        days.values().stream().mapToLong(day -> day.avatarCreatedUserCount).sum(),
                        userAvatarRepository.countExcluding(excluded));
        List<Daily> daily =
                days.entrySet().stream()
                        .map(entry -> entry.getValue().toDaily(entry.getKey()))
                        .toList();
        return new AvatarStatsSummaryResponse(
                period.from(),
                period.to(),
                totals,
                daily,
                List.of(
                        note(NOTE_BASIS, excludedUsers.size()),
                        note(NOTE_TEST_PINK, testPinkTotal),
                        note(NOTE_CURRENT)));
    }

    /**
     * 아이템별 — 준비 중을 뺀 모든 부위의 판매 수·레벨 보상 수(기간)와 가진 유저 수·입은 유저 수(지금). 기간은 없어도 된다(둘 다 비우면 전체 기간, 하나만 주면
     * 400).
     *
     * @param slot 그 부위만(null = 전체)
     */
    public AvatarPartStatsResponse parts(LocalDate from, LocalDate to, AvatarSlot slot) {
        AvatarStatsPeriod period = AvatarStatsPeriod.optional(from, to);
        Collection<String> excluded = excludedUsers.sqlValues();
        // 부위 ID → [가진 유저 수, 기간 안 구매 지급 수, 기간 안 레벨 보상 수]
        Map<Long, long[]> owned = new HashMap<>();
        for (Object[] row :
                userAvatarPartRepository.summarizeByPart(
                        period.utcStart(), period.utcEnd(), excluded)) {
            owned.put(
                    (Long) row[0],
                    new long[] {
                        ((Number) row[1]).longValue(),
                        ((Number) row[2]).longValue(),
                        ((Number) row[3]).longValue()
                    });
        }
        Map<Long, Long> wearing = new HashMap<>();
        for (Object[] row : userAvatarRepository.countWearingByPart(excluded)) {
            wearing.put((Long) row[0], ((Number) row[1]).longValue());
        }
        List<PartStat> stats =
                partRepository.findForStats(slot).stream()
                        .map(part -> toStat(part, owned, wearing))
                        .toList();
        return new AvatarPartStatsResponse(
                period.from(),
                period.to(),
                stats,
                List.of(note(NOTE_BASIS, excludedUsers.size()), note(NOTE_CURRENT)));
    }

    private static PartStat toStat(
            AvatarPart part, Map<Long, long[]> owned, Map<Long, Long> wearing) {
        long[] counts = owned.getOrDefault(part.getId(), new long[] {0, 0, 0});
        // 기본 제공 부위는 보유 행 없이 모두가 가진 것이라 "가진 유저 수"가 없다
        Long ownerCount = part.getAcquireType() == AvatarAcquireType.DEFAULT ? null : counts[0];
        long wearingCount = wearing.getOrDefault(part.getId(), 0L);
        return new PartStat(
                part.getId(),
                part.getSlot(),
                part.getName(),
                part.getAcquireType(),
                part.getSaleStatus(),
                part.getPrice(),
                counts[1],
                counts[2],
                ownerCount,
                wearingCount,
                wearRate(wearingCount, ownerCount));
    }

    /** 입은 유저 수 ÷ 가진 유저 수, 소수 넷째 자리까지 — 가진 유저 수가 없거나 0 이면 null */
    static Double wearRate(long wearingCount, Long ownerCount) {
        if (ownerCount == null || ownerCount == 0) {
            return null;
        }
        return Math.round(wearingCount * 10_000.0 / ownerCount) / 10_000.0;
    }

    /** 수를 읽는 법 한 줄 — 요청 언어의 문장. 수는 글자로 넘긴다(숫자로 넘기면 언어에 따라 다른 숫자 글자·자릿수 구분 기호가 된다) */
    private String note(String key, long... numbers) {
        Object[] args = new Object[numbers.length];
        for (int i = 0; i < numbers.length; i++) {
            args[i] = String.valueOf(numbers[i]);
        }
        return messageSource.getMessage(key, args, LocaleContextHolder.getLocale());
    }
}
