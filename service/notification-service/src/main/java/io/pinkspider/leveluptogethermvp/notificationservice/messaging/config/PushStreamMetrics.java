package io.pinkspider.leveluptogethermvp.notificationservice.messaging.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.stream.PendingMessagesSummary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * LUT-931: 푸시 스트림 {@code stream:app-push} 게이지 — 길이(XLEN)와 소비자 그룹의 처리 대기 수(XPENDING).
 *
 * <p>길이는 LUT-930 의 24시간 자르기가 동작하는지, 처리 대기 수는 LUT-932 수동 확인 뒤 처리하지 못하고 남은 메시지가 쌓이는지 본다. 스크레이프마다
 * Redis 를 치지 않도록 {@link #CACHE_TTL} 동안 캐시한다. 조회 실패는 삼키고 NaN 을 내보낸다 — 지표 수집이 스크레이프를 실패시키면 안 되고, NaN
 * 은 Prometheus 에서 "값 없음" 으로 빠진다({@code KpiMetricsExporter} 와 같은 방식). 두 값은 따로 읽어 한쪽 실패가 다른 쪽을 지우지
 * 않는다.
 *
 * <p>MeterRegistry 가 없는 컨텍스트에서는 게이지를 등록하지 않는다.
 */
@Slf4j
@Component
public class PushStreamMetrics {

    static final String LENGTH = "lut.push.stream.length";
    static final String PENDING = "lut.push.stream.pending";
    static final Duration CACHE_TTL = Duration.ofSeconds(30);

    private final StringRedisTemplate stringRedisTemplate;
    private final LongSupplier clock;
    private final AtomicReference<Snapshot> cache = new AtomicReference<>();

    @Autowired
    public PushStreamMetrics(
            StringRedisTemplate stringRedisTemplate,
            ObjectProvider<MeterRegistry> registryProvider) {
        this(stringRedisTemplate, registryProvider.getIfAvailable(), System::currentTimeMillis);
    }

    PushStreamMetrics(
            StringRedisTemplate stringRedisTemplate, MeterRegistry registry, LongSupplier clock) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.clock = clock;
        if (registry != null) {
            Gauge.builder(LENGTH, this, PushStreamMetrics::length)
                    .description("푸시 스트림 stream:app-push 기록 수 (XLEN)")
                    .register(registry);
            Gauge.builder(PENDING, this, PushStreamMetrics::pending)
                    .description("푸시 스트림 소비자 그룹의 처리 대기 수 (XPENDING)")
                    .register(registry);
        }
    }

    double length() {
        return snapshot().length();
    }

    double pending() {
        return snapshot().pending();
    }

    private Snapshot snapshot() {
        long now = clock.getAsLong();
        Snapshot cached = cache.get();
        if (cached != null && now - cached.readAt() < CACHE_TTL.toMillis()) {
            return cached;
        }
        Snapshot fresh = new Snapshot(readLength(), readPending(), now);
        cache.set(fresh);
        return fresh;
    }

    private double readLength() {
        try {
            Long size = stringRedisTemplate.opsForStream().size(RedisStreamConfig.STREAM_KEY);
            return size == null ? Double.NaN : size.doubleValue();
        } catch (Exception e) {
            log.debug("푸시 스트림 길이 조회 실패: {}", e.getMessage());
            return Double.NaN;
        }
    }

    private double readPending() {
        try {
            PendingMessagesSummary summary =
                    stringRedisTemplate
                            .opsForStream()
                            .pending(RedisStreamConfig.STREAM_KEY, RedisStreamConfig.GROUP_NAME);
            return summary == null ? Double.NaN : summary.getTotalPendingMessages();
        } catch (Exception e) {
            log.debug("푸시 스트림 처리 대기 수 조회 실패: {}", e.getMessage());
            return Double.NaN;
        }
    }

    private record Snapshot(double length, double pending, long readAt) {}
}
