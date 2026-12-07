package io.pinkspider.leveluptogethermvp.statsservice.activity.application;

import io.pinkspider.leveluptogethermvp.statsservice.activity.domain.UserActivityKeys;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * LUT-598: Redis {@code active:{KST날짜}} / {@code active:{KST날짜}:{deviceType}} 집합에 userId 를 넣는다.
 *
 * <p>LUT-900: 그 요청의 언어도 {@code active:lang:{KST날짜}:{언어}} 집합에 넣고, 그날 나온 언어 코드를 {@code
 * active:lang:{KST날짜}} 색인에 남긴다 — 4개 밖 언어 수요 측정.
 *
 * <p>요청 스레드를 붙잡지 않도록 비동기({@code taskExecutor})로 돈다. Redis 장애 시 그 구간의 DAU 는 결측으로 남고(허용), 예외는 로그로만
 * 남는다.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class UserActivityRecorder {

    private final StringRedisTemplate redisTemplate;

    /**
     * @param deviceType 기기 종류 (없으면 기기 키를 건너뛴다)
     * @param language 정규화된 언어 코드 (없으면 언어 키를 건너뛴다)
     */
    @Async
    public void recordAsync(String userId, String deviceType, String language) {
        record(userId, deviceType, language, LocalDate.now(UserActivityKeys.KST));
    }

    void record(String userId, String deviceType, String language, LocalDate date) {
        try {
            addWithTtl(UserActivityKeys.dailyKey(date), userId);
            if (hasText(deviceType)) {
                addWithTtl(UserActivityKeys.deviceKey(date, deviceType), userId);
            }
            // 언어는 DAU 다음에 — 언어 기록이 실패해도 DAU 는 이미 남아 있다
            if (hasText(language)) {
                addWithTtl(UserActivityKeys.languageKey(date, language), userId);
                addWithTtl(UserActivityKeys.languageIndexKey(date), language);
            }
        } catch (Exception e) {
            log.warn("활동 기록 실패(무시): userId={}, date={}, cause={}", userId, date, e.toString());
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** 새 멤버가 들어갔을 때만 TTL 을 건다 — 키마다 첫 적재 시 1회면 충분하고, 재설정도 무해하다 */
    private void addWithTtl(String key, String member) {
        Long added = redisTemplate.opsForSet().add(key, member);
        if (added != null && added > 0) {
            redisTemplate.expire(key, UserActivityKeys.TTL);
        }
    }
}
