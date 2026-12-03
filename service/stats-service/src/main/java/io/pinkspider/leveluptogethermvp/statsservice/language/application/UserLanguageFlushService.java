package io.pinkspider.leveluptogethermvp.statsservice.language.application;

import io.pinkspider.leveluptogethermvp.statsservice.activity.domain.UserActivityKeys;
import io.pinkspider.leveluptogethermvp.statsservice.language.domain.entity.UserDailyLanguage;
import io.pinkspider.leveluptogethermvp.statsservice.language.infrastructure.UserDailyLanguageRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-900: Redis 언어 집합({@code active:lang:{날짜}:{언어}}) → {@code user_daily_language} 적재.
 *
 * <p>활동 flush({@code UserActivityFlushService})와 같은 때(00:20 KST 스케줄러·수동 flush API) 돌지만 트랜잭션은 따로다 —
 * 언어 적재가 실패해도 DAU 적재는 남는다. (user_id, activity_date, language) 유니크라 몇 번 돌려도 결과가 같고(멱등), 이미 있는 행은
 * 건너뛴다. Redis 키는 지우지 않는다(TTL 자연 소멸). 색인({@code active:lang:{날짜}})에 있는 언어만 본다.
 */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "statsTransactionManager", readOnly = true)
public class UserLanguageFlushService {

    private final StringRedisTemplate redisTemplate;
    private final UserDailyLanguageRepository repository;

    /**
     * @return 새로 넣은 행 수
     */
    @Transactional(transactionManager = "statsTransactionManager")
    public int flush(LocalDate date) {
        Set<String> languages = members(UserActivityKeys.languageIndexKey(date));
        if (languages.isEmpty()) {
            log.info("언어 flush: date={} 기록된 언어 없음", date);
            return 0;
        }

        Set<String> existing =
                repository.findAllByActivityDate(date).stream()
                        .map(row -> rowKey(row.getUserId(), row.getLanguage()))
                        .collect(Collectors.toCollection(HashSet::new));

        List<UserDailyLanguage> toSave = new ArrayList<>();
        for (String language : new TreeSet<>(languages)) {
            if (!UserDailyLanguage.isStorableLanguage(language)) {
                log.warn("언어 flush: 저장할 수 없는 언어 코드 건너뜀 date={}, language={}", date, language);
                continue;
            }
            for (String userId : members(UserActivityKeys.languageKey(date, language))) {
                if (existing.add(rowKey(userId, language))) {
                    toSave.add(UserDailyLanguage.create(userId, date, language));
                }
            }
        }
        repository.saveAll(toSave);
        log.info("언어 flush 완료: date={}, 언어 {}개, 신규 {}건", date, languages.size(), toSave.size());
        return toSave.size();
    }

    private static String rowKey(String userId, String language) {
        return userId + '\u0000' + language;
    }

    private Set<String> members(String key) {
        Set<String> members = redisTemplate.opsForSet().members(key);
        return members == null ? Set.of() : members;
    }
}
