package io.pinkspider.leveluptogethermvp.statsservice.language.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.statsservice.language.domain.entity.UserDailyLanguage;
import io.pinkspider.leveluptogethermvp.statsservice.language.infrastructure.UserDailyLanguageRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserLanguageFlushService 테스트 (LUT-900)")
class UserLanguageFlushServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 2);
    private static final String INDEX = "active:lang:2026-12-02";

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private SetOperations<String, String> setOperations;
    @Mock private UserDailyLanguageRepository repository;

    @InjectMocks private UserLanguageFlushService service;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
    }

    @SuppressWarnings("unchecked")
    private List<UserDailyLanguage> captureSaved() {
        ArgumentCaptor<List<UserDailyLanguage>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("색인이 비어 있거나 키가 없으면(null) 0 을 돌려주고 DB 를 건드리지 않는다")
    void emptyIndex() {
        when(setOperations.members(INDEX)).thenReturn(Set.of()).thenReturn(null);

        assertThat(service.flush(DATE)).isZero();
        assertThat(service.flush(DATE)).isZero();

        verify(repository, never()).findAllByActivityDate(any());
        verify(repository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("언어별 집합의 유저마다 (유저, 날짜, 언어) 행을 만든다 — 한 유저가 두 언어면 2행")
    void insertsRowsPerLanguage() {
        when(setOperations.members(INDEX)).thenReturn(Set.of("ko", "es"));
        when(setOperations.members(INDEX + ":ko")).thenReturn(Set.of("u1", "u2"));
        when(setOperations.members(INDEX + ":es")).thenReturn(Set.of("u1"));
        when(repository.findAllByActivityDate(DATE)).thenReturn(List.of());

        assertThat(service.flush(DATE)).isEqualTo(3);

        List<UserDailyLanguage> saved = captureSaved();
        assertThat(saved)
                .extracting(UserDailyLanguage::getUserId, UserDailyLanguage::getLanguage)
                .containsExactlyInAnyOrder(tuple("u1", "es"), tuple("u1", "ko"), tuple("u2", "ko"));
        assertThat(saved).allSatisfy(row -> assertThat(row.getActivityDate()).isEqualTo(DATE));
    }

    @Test
    @DisplayName("이미 적재된 (유저, 언어) 는 건너뛴다 — 다시 돌려도 결과가 같다(멱등)")
    void skipsExistingRows() {
        when(setOperations.members(INDEX)).thenReturn(Set.of("ko", "zh-TW"));
        when(setOperations.members(INDEX + ":ko")).thenReturn(Set.of("u1", "u2"));
        when(setOperations.members(INDEX + ":zh-TW")).thenReturn(Set.of("u3"));
        when(repository.findAllByActivityDate(DATE))
                .thenReturn(
                        List.of(
                                UserDailyLanguage.create("u1", DATE, "ko"),
                                UserDailyLanguage.create("u3", DATE, "zh-TW"),
                                // 같은 유저의 다른 언어 행은 다른 행이다
                                UserDailyLanguage.create("u2", DATE, "es")));

        assertThat(service.flush(DATE)).isEqualTo(1);

        assertThat(captureSaved())
                .singleElement()
                .satisfies(
                        row -> {
                            assertThat(row.getUserId()).isEqualTo("u2");
                            assertThat(row.getLanguage()).isEqualTo("ko");
                        });
    }

    @Test
    @DisplayName("모두 이미 있으면 빈 목록을 저장하고 0")
    void allExisting() {
        when(setOperations.members(INDEX)).thenReturn(Set.of("en"));
        when(setOperations.members(INDEX + ":en")).thenReturn(Set.of("u1"));
        when(repository.findAllByActivityDate(DATE))
                .thenReturn(List.of(UserDailyLanguage.create("u1", DATE, "en")));

        assertThat(service.flush(DATE)).isZero();
        assertThat(captureSaved()).isEmpty();
    }

    @Test
    @DisplayName("저장할 수 없는 언어 코드(비었거나 10자 초과)는 건너뛰고, 언어 집합이 사라졌으면(null) 행이 없다")
    void skipsUnstorableLanguageAndMissingSet() {
        when(setOperations.members(INDEX)).thenReturn(Set.of(" ", "abcdefghijk", "ja"));
        when(setOperations.members(INDEX + ":ja")).thenReturn(null);
        when(repository.findAllByActivityDate(DATE)).thenReturn(List.of());

        assertThat(service.flush(DATE)).isZero();

        verify(setOperations, never()).members(INDEX + ": ");
        verify(setOperations, never()).members(INDEX + ":abcdefghijk");
        assertThat(captureSaved()).isEmpty();
    }

    @Test
    @DisplayName("색인 외의 키는 읽지 않는다(KEYS·SCAN 없음)")
    void readsOnlyIndexedKeys() {
        when(setOperations.members(INDEX)).thenReturn(Set.of("ar"));
        when(setOperations.members(INDEX + ":ar")).thenReturn(Set.of("u9"));
        when(repository.findAllByActivityDate(DATE)).thenReturn(List.of());

        service.flush(DATE);

        verify(redisTemplate, never()).keys(anyString());
    }
}
