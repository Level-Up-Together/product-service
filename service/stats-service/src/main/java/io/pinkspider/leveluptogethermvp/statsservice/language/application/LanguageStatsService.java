package io.pinkspider.leveluptogethermvp.statsservice.language.application;

import io.pinkspider.global.translation.ContentLocaleResolver;
import io.pinkspider.leveluptogethermvp.statsservice.activity.config.UserActivityProperties;
import io.pinkspider.leveluptogethermvp.statsservice.api.exception.StatsInvalidParamException;
import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.ExcludedUsers;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageDailyCount;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse.DailyLanguageUsers;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse.LanguageUsers;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageUserCount;
import io.pinkspider.leveluptogethermvp.statsservice.language.infrastructure.UserDailyLanguageRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-900: 기간 언어별 사용자 수 — {@code user_daily_language} 를 요청 때 집계한다(스냅샷 없음, 표가 작다).
 *
 * <p>기간은 KST {@code from}~{@code to}(양끝 포함), from>to 는 바꿔 받고, 한 번에 최대 {@value #MAX_DAYS}일 — 넘으면 400
 * {@code 100101}(미션 통계 LUT-790 과 같은 규칙: 잘라서 다른 기간을 답하면 화면 숫자가 고른 기간과 어긋난다). 제외 유저는 조회 때도 뺀다 — 목록에
 * 나중에 더한 유저의 지난 기록까지 빠진다(KPI 와 같은 규칙).
 */
@Service
@RequiredArgsConstructor
@Transactional(transactionManager = "statsTransactionManager", readOnly = true)
public class LanguageStatsService {

    public static final int MAX_DAYS = 400;

    static final int SHARE_SCALE = 4;
    static final int AVG_DAU_SCALE = 2;

    private final UserDailyLanguageRepository repository;
    private final UserActivityProperties activityProperties;

    public LanguageStatsResponse languages(LocalDate from, LocalDate to) {
        LocalDate start = from.isAfter(to) ? to : from;
        LocalDate end = from.isAfter(to) ? from : to;
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > MAX_DAYS) {
            throw new StatsInvalidParamException("to", "from 부터 " + MAX_DAYS + "일 이내");
        }

        Collection<String> excluded =
                ExcludedUsers.of(activityProperties.getExcludedUserIds()).sqlValues();
        long totalUsers = repository.countDistinctUsers(start, end, excluded);
        List<LanguageUserCount> byLanguage = repository.countUsersByLanguage(start, end, excluded);
        List<LanguageDailyCount> dailyRows =
                repository.countDailyUsersByLanguage(start, end, excluded);
        LocalDate dataSince = repository.findMinActivityDate().orElse(null);

        Map<String, Map<LocalDate, Long>> dailyByLanguage = new HashMap<>();
        Map<String, Long> dailySumByLanguage = new HashMap<>();
        for (LanguageDailyCount row : dailyRows) {
            dailyByLanguage
                    .computeIfAbsent(row.language(), k -> new HashMap<>())
                    .put(row.date(), row.users());
            dailySumByLanguage.merge(row.language(), row.users(), Long::sum);
        }

        List<LanguageUsers> languages =
                byLanguage.stream()
                        .sorted(
                                Comparator.comparingLong(LanguageUserCount::users)
                                        .reversed()
                                        .thenComparing(LanguageUserCount::language))
                        .map(
                                c ->
                                        new LanguageUsers(
                                                c.language(),
                                                c.users(),
                                                ratio(c.users(), totalUsers, SHARE_SCALE),
                                                ratio(
                                                        dailySumByLanguage.getOrDefault(
                                                                c.language(), 0L),
                                                        days,
                                                        AVG_DAU_SCALE),
                                                ContentLocaleResolver.isUiLanguageTarget(
                                                        c.language())))
                        .toList();

        List<DailyLanguageUsers> daily = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            for (LanguageUsers language : languages) {
                long users =
                        dailyByLanguage
                                .getOrDefault(language.language(), Map.of())
                                .getOrDefault(date, 0L);
                daily.add(new DailyLanguageUsers(date, language.language(), users));
            }
        }
        return new LanguageStatsResponse(start, end, dataSince, totalUsers, languages, daily);
    }

    /** numerator ÷ denominator 를 scale 자리에서 반올림. 분모 0 이면 0 */
    static double ratio(long numerator, long denominator, int scale) {
        if (denominator <= 0) {
            return 0d;
        }
        return BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), scale, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
