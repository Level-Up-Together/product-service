package io.pinkspider.leveluptogethermvp.statsservice.language.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.statsservice.activity.config.UserActivityProperties;
import io.pinkspider.leveluptogethermvp.statsservice.api.exception.StatsInvalidParamException;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageDailyCount;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse.DailyLanguageUsers;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageStatsResponse.LanguageUsers;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto.LanguageUserCount;
import io.pinkspider.leveluptogethermvp.statsservice.language.infrastructure.UserDailyLanguageRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("LanguageStatsService 테스트 (LUT-900)")
class LanguageStatsServiceTest {

    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate D2 = LocalDate.of(2026, 12, 2);
    private static final LocalDate D3 = LocalDate.of(2026, 12, 3);

    @Mock private UserDailyLanguageRepository repository;

    private UserActivityProperties properties;
    private LanguageStatsService service;

    @BeforeEach
    void setUp() {
        properties = new UserActivityProperties();
        service = new LanguageStatsService(repository, properties);
    }

    private void stub(
            LocalDate from,
            LocalDate to,
            long total,
            List<LanguageUserCount> byLanguage,
            List<LanguageDailyCount> daily,
            LocalDate dataSince) {
        when(repository.countDistinctUsers(eq(from), eq(to), anyCollection())).thenReturn(total);
        when(repository.countUsersByLanguage(eq(from), eq(to), anyCollection()))
                .thenReturn(byLanguage);
        when(repository.countDailyUsersByLanguage(eq(from), eq(to), anyCollection()))
                .thenReturn(daily);
        when(repository.findMinActivityDate()).thenReturn(Optional.ofNullable(dataSince));
    }

    @Test
    @DisplayName("언어별 유저 수·비율·일평균을 내고, 두 언어로 기록된 유저는 양쪽에 세서 share 합이 1 을 넘을 수 있다")
    void aggregates() {
        // 3일, 전체 3명: u1 = ko·es(두 언어), u2 = ko, u3 = es
        stub(
                D1,
                D3,
                3,
                List.of(new LanguageUserCount("ko", 2), new LanguageUserCount("es", 2)),
                List.of(
                        new LanguageDailyCount(D1, "ko", 2),
                        new LanguageDailyCount(D2, "ko", 1),
                        new LanguageDailyCount(D2, "es", 2)),
                D1);

        LanguageStatsResponse response = service.languages(D1, D3);

        assertThat(response.from()).isEqualTo(D1);
        assertThat(response.to()).isEqualTo(D3);
        assertThat(response.dataSince()).isEqualTo(D1);
        assertThat(response.totalUsers()).isEqualTo(3);
        // 같은 users(2) 는 언어 코드 순 — es 가 ko 앞
        assertThat(response.languages())
                .extracting(
                        LanguageUsers::language,
                        LanguageUsers::users,
                        LanguageUsers::share,
                        LanguageUsers::avgDau,
                        LanguageUsers::uiLanguage)
                .containsExactly(
                        tuple("es", 2L, 0.6667, 0.67, false), tuple("ko", 2L, 0.6667, 1.0, true));
        assertThat(response.languages().stream().mapToDouble(LanguageUsers::share).sum())
                .isGreaterThan(1.0);
    }

    @Test
    @DisplayName("LUT-918: 중국어(간체) 사용자는 zh-CN 으로 기록된다 — 화면 언어로 표시하고, 번체(zh-TW)는 화면 언어가 아니다")
    void chineseSimplifiedIsUiLanguage() {
        stub(
                D1,
                D1,
                3,
                List.of(new LanguageUserCount("zh-CN", 2), new LanguageUserCount("zh-TW", 1)),
                List.of(),
                D1);

        LanguageStatsResponse response = service.languages(D1, D1);

        assertThat(response.languages())
                .extracting(LanguageUsers::language, LanguageUsers::uiLanguage)
                .containsExactly(tuple("zh-CN", true), tuple("zh-TW", false));
    }

    @Test
    @DisplayName("daily 는 기간의 모든 날짜 × languages 의 모든 언어 — 기록 없는 날은 0, 언어 순서는 languages 와 같다")
    void dailyIsDense() {
        stub(
                D1,
                D3,
                4,
                List.of(new LanguageUserCount("ko", 3), new LanguageUserCount("zh-TW", 1)),
                List.of(
                        new LanguageDailyCount(D2, "ko", 3),
                        new LanguageDailyCount(D3, "zh-TW", 1)),
                D2);

        LanguageStatsResponse response = service.languages(D1, D3);

        assertThat(response.daily())
                .extracting(
                        DailyLanguageUsers::date,
                        DailyLanguageUsers::language,
                        DailyLanguageUsers::users)
                .containsExactly(
                        tuple(D1, "ko", 0L),
                        tuple(D1, "zh-TW", 0L),
                        tuple(D2, "ko", 3L),
                        tuple(D2, "zh-TW", 0L),
                        tuple(D3, "ko", 0L),
                        tuple(D3, "zh-TW", 1L));
        // 기록 시작(D2) 전 날짜도 0 으로 평균에 들어간다: ko 3 ÷ 3일 = 1.0
        assertThat(response.languages().get(0).avgDau()).isEqualTo(1.0);
        assertThat(response.languages().get(1).avgDau()).isEqualTo(0.33);
        assertThat(response.languages().get(1).share()).isEqualTo(0.25);
    }

    @Test
    @DisplayName("users 내림차순 — 많은 언어가 앞")
    void sortsByUsersDesc() {
        stub(
                D1,
                D1,
                10,
                List.of(
                        new LanguageUserCount("es", 1),
                        new LanguageUserCount("ko", 8),
                        new LanguageUserCount("en", 3)),
                List.of(),
                D1);

        assertThat(service.languages(D1, D1).languages())
                .extracting(LanguageUsers::language)
                .containsExactly("ko", "en", "es");
    }

    @Test
    @DisplayName("기록이 없으면 total 0·빈 목록·data_since null")
    void empty() {
        stub(D1, D2, 0, List.of(), List.of(), null);

        LanguageStatsResponse response = service.languages(D1, D2);

        assertThat(response.totalUsers()).isZero();
        assertThat(response.languages()).isEmpty();
        assertThat(response.daily()).isEmpty();
        assertThat(response.dataSince()).isNull();
    }

    @Test
    @DisplayName("from > to 면 바꿔서 조회한다")
    void swapsRange() {
        stub(D1, D3, 0, List.of(), List.of(), null);

        LanguageStatsResponse response = service.languages(D3, D1);

        assertThat(response.from()).isEqualTo(D1);
        assertThat(response.to()).isEqualTo(D3);
    }

    @Test
    @DisplayName("400일까지는 받고, 401일이면 400 100101 용 예외 — DB 를 읽지 않는다")
    void rangeLimit() {
        LocalDate from = LocalDate.of(2025, 11, 1);
        LocalDate to400 = from.plusDays(399);
        stub(from, to400, 0, List.of(), List.of(), null);

        assertThat(service.languages(from, to400).to()).isEqualTo(to400);

        LocalDate to401 = from.plusDays(400);
        assertThatThrownBy(() -> service.languages(from, to401))
                .isInstanceOf(StatsInvalidParamException.class)
                .satisfies(
                        e ->
                                assertThat(((StatsInvalidParamException) e).getName())
                                        .isEqualTo("to"));
        assertThatThrownBy(() -> service.languages(to401, from))
                .isInstanceOf(StatsInvalidParamException.class);
        verify(repository, never()).countDistinctUsers(eq(from), eq(to401), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("제외 유저 목록을 쿼리에 넘기고, 비어 있으면 센티널 1개(NOT IN () 방지)")
    void passesExcludedUsers() {
        stub(D1, D1, 0, List.of(), List.of(), null);

        service.languages(D1, D1);
        properties.setExcludedUserIds(Set.of("bot-1", "qa-2"));
        service.languages(D1, D1);

        ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(repository, times(2)).countDistinctUsers(eq(D1), eq(D1), captor.capture());
        assertThat(captor.getAllValues().get(0)).containsExactly("__none__");
        assertThat(captor.getAllValues().get(1)).containsExactlyInAnyOrder("bot-1", "qa-2");
    }

    @Test
    @DisplayName("ratio: 반올림 자리, 분모 0 이면 0")
    void ratio() {
        assertThat(LanguageStatsService.ratio(1, 3, 4)).isEqualTo(0.3333);
        assertThat(LanguageStatsService.ratio(2, 3, 2)).isEqualTo(0.67);
        assertThat(LanguageStatsService.ratio(3, 120, 4)).isEqualTo(0.025);
        assertThat(LanguageStatsService.ratio(5, 0, 4)).isZero();
    }
}
