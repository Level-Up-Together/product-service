package io.pinkspider.leveluptogethermvp.statsservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import io.pinkspider.leveluptogethermvp.statsservice.kpi.domain.ExcludedUsers;
import io.pinkspider.leveluptogethermvp.statsservice.language.application.LanguageStatsService;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageDailyCount;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse.LanguageUsers;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageUserCount;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.entity.UserDailyLanguage;
import io.pinkspider.leveluptogethermvp.statsservice.language.infrastructure.UserDailyLanguageRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-900: 언어별 사용자 수 JPQL({@code UserDailyLanguageRepository}) 검증 — 서로 다른 유저 수, 두 언어 유저, 제외 유저(센티널
 * 포함), 날짜 범위, 유니크(유저·날짜·언어).
 *
 * <p>집계·조건이 쿼리 안에 있어 Mockito 단위 테스트로는 검증되지 않는다. 실제 SQL 실행 결과를 H2 로 확인한다(공용 컨텍스트, 롤백).
 *
 * <p>H2 테스트 환경 주의: 컨텍스트가 뜨는 도중 JVM 기본 시간대가 UTC 로 바뀌어({@code LevelUpTogetherMvpApplication}) H2 가 앞서
 * 잡아 둔 시간대와 어긋나면, 쿼리가 <b>읽어 온</b> DATE 값이 하루 당겨진다(저장·조건 바인딩은 맞다 — 운영 PostgreSQL 은 해당 없음). 그래서 읽은
 * 날짜는 {@link #asRead(LocalDate)} 로 같은 기준에 맞춰 비교한다(어긋남이 없는 환경이면 그대로).
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "statsTransactionManager")
class UserDailyLanguageQueryIntegrationTest {

    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate D2 = LocalDate.of(2026, 12, 2);
    private static final LocalDate D3 = LocalDate.of(2026, 12, 3);
    private static final Collection<String> NO_EXCLUDED = ExcludedUsers.none().sqlValues();

    @Autowired private UserDailyLanguageRepository repository;
    @Autowired private LanguageStatsService languageStatsService;

    private void save(String userId, LocalDate date, String language) {
        repository.saveAndFlush(UserDailyLanguage.create(userId, date, language));
    }

    /** 저장한 날짜가 쿼리 결과로 읽힐 때의 값 — seed() 뒤에만 부른다(가장 이른 저장일 D1 을 기준으로 어긋남을 잰다) */
    private LocalDate asRead(LocalDate stored) {
        LocalDate readMin = repository.findMinActivityDate().orElseThrow();
        return stored.plusDays(ChronoUnit.DAYS.between(D1, readMin));
    }

    /** u1 = ko(D1·D2) + es(D2), u2 = ko(D1), u3 = zh-TW(D3), bot = ko(D2), 범위 밖 u4 = es(D3+1) */
    private void seed() {
        save("lut900-u1", D1, "ko");
        save("lut900-u1", D2, "ko");
        save("lut900-u1", D2, "es");
        save("lut900-u2", D1, "ko");
        save("lut900-u3", D3, "zh-TW");
        save("lut900-bot", D2, "ko");
        save("lut900-u4", D3.plusDays(1), "es");
    }

    @Test
    @DisplayName("기간 안 서로 다른 유저 수 — 두 언어·여러 날 기록된 유저도 1명, 제외 유저·범위 밖은 빠진다")
    void countDistinctUsers() {
        seed();

        assertThat(repository.countDistinctUsers(D1, D3, NO_EXCLUDED)).isEqualTo(4);
        assertThat(
                        repository.countDistinctUsers(
                                D1, D3, ExcludedUsers.of(Set.of("lut900-bot")).sqlValues()))
                .isEqualTo(3);
        assertThat(repository.countDistinctUsers(D2, D2, NO_EXCLUDED)).isEqualTo(2);
    }

    @Test
    @DisplayName("언어별 서로 다른 유저 수 — 두 언어 유저는 양쪽에 센다")
    void countUsersByLanguage() {
        seed();

        List<LanguageUserCount> rows =
                repository.countUsersByLanguage(
                        D1, D3, ExcludedUsers.of(Set.of("lut900-bot")).sqlValues());

        assertThat(rows)
                .extracting(LanguageUserCount::language, LanguageUserCount::users)
                .containsExactlyInAnyOrder(tuple("ko", 2L), tuple("es", 1L), tuple("zh-TW", 1L));
    }

    @Test
    @DisplayName("날짜 × 언어 유저 수 — 기록이 있는 조합만")
    void countDailyUsersByLanguage() {
        seed();

        List<LanguageDailyCount> rows = repository.countDailyUsersByLanguage(D1, D3, NO_EXCLUDED);

        assertThat(rows)
                .extracting(
                        LanguageDailyCount::date,
                        LanguageDailyCount::language,
                        LanguageDailyCount::users)
                .containsExactlyInAnyOrder(
                        tuple(asRead(D1), "ko", 2L),
                        tuple(asRead(D2), "ko", 2L),
                        tuple(asRead(D2), "es", 1L),
                        tuple(asRead(D3), "zh-TW", 1L));
    }

    @Test
    @DisplayName("기록 첫 날짜 — 없으면 비어 있고, 더 이른 날짜가 들어오면 그날로 바뀐다(기간과 무관한 전체 기준)")
    void findMinActivityDate() {
        assertThat(repository.findMinActivityDate()).isEmpty();

        seed();
        LocalDate first = repository.findMinActivityDate().orElseThrow();
        save("lut900-early", D1.minusDays(10), "fr");

        assertThat(repository.findMinActivityDate()).contains(first.minusDays(10));
    }

    @Test
    @DisplayName("(유저, 날짜, 언어) 는 유일하다 — 같은 날 다른 언어는 들어간다")
    void uniquePerUserDateLanguage() {
        save("lut900-dup", D1, "ko");
        save("lut900-dup", D1, "es");

        assertThatThrownBy(() -> save("lut900-dup", D1, "ko"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("서비스 전체 경로 — share·avg_dau·data_since·0 채운 일별")
    void serviceEndToEnd() {
        seed();

        LanguageStatsResponse response = languageStatsService.languages(D3, D1);

        // test 프로필은 제외 유저 없음 → bot 포함 4명
        assertThat(response.from()).isEqualTo(D1);
        assertThat(response.totalUsers()).isEqualTo(4);
        assertThat(response.dataSince()).isEqualTo(asRead(D1));
        assertThat(response.languages())
                .extracting(
                        LanguageUsers::language,
                        LanguageUsers::users,
                        LanguageUsers::share,
                        LanguageUsers::avgDau,
                        LanguageUsers::uiLanguage)
                .containsExactly(
                        tuple("ko", 3L, 0.75, 1.33, true),
                        tuple("es", 1L, 0.25, 0.33, false),
                        tuple("zh-TW", 1L, 0.25, 0.33, false));
        assertThat(response.daily()).hasSize(9);
    }
}
