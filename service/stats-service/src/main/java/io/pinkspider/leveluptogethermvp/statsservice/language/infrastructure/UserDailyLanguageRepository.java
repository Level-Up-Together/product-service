package io.pinkspider.leveluptogethermvp.statsservice.language.infrastructure;

import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageDailyCount;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageUserCount;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.entity.UserDailyLanguage;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * LUT-900: 유저 일별 요청 언어. 조회 쿼리의 {@code excluded} 는 {@code ExcludedUsers.sqlValues()} 를 넘긴다(빈 목록이면
 * 센티널 1개 — {@code NOT IN ()} 문법 오류 방지). 쿼리 결과는 app {@code
 * UserDailyLanguageQueryIntegrationTest}(H2)가 실제로 돌린다.
 */
public interface UserDailyLanguageRepository extends JpaRepository<UserDailyLanguage, Long> {

    List<UserDailyLanguage> findAllByActivityDate(LocalDate activityDate);

    /** 기간 안 서로 다른 유저 수 */
    @Query(
            "select count(distinct l.userId) from UserDailyLanguage l"
                    + " where l.activityDate between :from and :to"
                    + " and l.userId not in :excluded")
    long countDistinctUsers(
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("excluded") Collection<String> excluded);

    /** 언어별 서로 다른 유저 수 — 한 유저가 두 언어면 양쪽에 센다 */
    @Query(
            "select new io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto"
                    + ".LanguageUserCount(l.language, count(distinct l.userId))"
                    + " from UserDailyLanguage l"
                    + " where l.activityDate between :from and :to"
                    + " and l.userId not in :excluded"
                    + " group by l.language")
    List<LanguageUserCount> countUsersByLanguage(
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("excluded") Collection<String> excluded);

    /** 날짜 × 언어 유저 수 (기록이 있는 조합만) */
    @Query(
            "select new io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto"
                    + ".LanguageDailyCount(l.activityDate, l.language, count(l))"
                    + " from UserDailyLanguage l"
                    + " where l.activityDate between :from and :to"
                    + " and l.userId not in :excluded"
                    + " group by l.activityDate, l.language")
    List<LanguageDailyCount> countDailyUsersByLanguage(
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("excluded") Collection<String> excluded);

    /** 언어 기록이 시작된 날 (전체 기준) */
    @Query("select min(l.activityDate) from UserDailyLanguage l")
    Optional<LocalDate> findMinActivityDate();
}
