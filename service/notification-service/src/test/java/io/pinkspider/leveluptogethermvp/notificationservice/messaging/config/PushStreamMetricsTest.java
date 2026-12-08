package io.pinkspider.leveluptogethermvp.notificationservice.messaging.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.stream.PendingMessagesSummary;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

@DisplayName("PushStreamMetrics — 푸시 스트림 길이·처리 대기 수 게이지 (LUT-931)")
class PushStreamMetricsTest {

    private static final String KEY = RedisStreamConfig.STREAM_KEY;
    private static final String GROUP = RedisStreamConfig.GROUP_NAME;

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @SuppressWarnings("unchecked")
    private final StreamOperations<String, Object, Object> stream = mock(StreamOperations.class);

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final AtomicLong now = new AtomicLong(1_000_000L);

    @BeforeEach
    @SuppressWarnings({"unchecked", "rawtypes"})
    void setUp() {
        when(redis.opsForStream()).thenReturn((StreamOperations) stream);
    }

    private PushStreamMetrics create() {
        return new PushStreamMetrics(redis, registry, now::get);
    }

    private static PendingMessagesSummary pending(long total) {
        PendingMessagesSummary summary = mock(PendingMessagesSummary.class);
        when(summary.getTotalPendingMessages()).thenReturn(total);
        return summary;
    }

    private double gauge(String name) {
        return registry.get(name).gauge().value();
    }

    @Test
    @DisplayName("스트림 길이(XLEN)와 처리 대기 수(XPENDING)를 게이지로 낸다")
    void exposesLengthAndPending() {
        when(stream.size(KEY)).thenReturn(120L);
        PendingMessagesSummary summary = pending(3);
        when(stream.pending(KEY, GROUP)).thenReturn(summary);
        create();

        assertThat(gauge(PushStreamMetrics.LENGTH)).isEqualTo(120);
        assertThat(gauge(PushStreamMetrics.PENDING)).isEqualTo(3);
    }

    @Test
    @DisplayName("캐시 시간 안에는 Redis 를 다시 읽지 않고, 지나면 다시 읽는다")
    void cachesWithinTtl() {
        when(stream.size(KEY)).thenReturn(10L, 20L);
        PendingMessagesSummary summary = pending(0);
        when(stream.pending(KEY, GROUP)).thenReturn(summary);
        create();

        assertThat(gauge(PushStreamMetrics.LENGTH)).isEqualTo(10);
        assertThat(gauge(PushStreamMetrics.PENDING)).isZero();
        now.addAndGet(PushStreamMetrics.CACHE_TTL.toMillis() - 1);
        assertThat(gauge(PushStreamMetrics.LENGTH)).isEqualTo(10);
        verify(stream, times(1)).size(KEY);

        now.addAndGet(1);
        assertThat(gauge(PushStreamMetrics.LENGTH)).isEqualTo(20);
        verify(stream, times(2)).size(KEY);
    }

    @Test
    @DisplayName("한쪽 조회가 실패하면 그 값만 NaN 이고 다른 값은 그대로다")
    void failureIsNaNPerValue() {
        when(stream.size(KEY)).thenThrow(new RuntimeException("redis down"));
        PendingMessagesSummary summary = pending(5);
        when(stream.pending(KEY, GROUP)).thenReturn(summary);
        create();

        assertThat(gauge(PushStreamMetrics.LENGTH)).isNaN();
        assertThat(gauge(PushStreamMetrics.PENDING)).isEqualTo(5);
    }

    @Test
    @DisplayName("소비자 그룹이 없어 처리 대기 수 조회가 실패하면 NaN")
    void pendingFailureIsNaN() {
        when(stream.size(KEY)).thenReturn(1L);
        when(stream.pending(KEY, GROUP)).thenThrow(new RuntimeException("NOGROUP"));
        create();

        assertThat(gauge(PushStreamMetrics.PENDING)).isNaN();
        assertThat(gauge(PushStreamMetrics.LENGTH)).isEqualTo(1);
    }

    @Test
    @DisplayName("Redis 가 null 을 돌려주면 NaN")
    void nullResultIsNaN() {
        when(stream.size(KEY)).thenReturn(null);
        when(stream.pending(KEY, GROUP)).thenReturn(null);
        create();

        assertThat(gauge(PushStreamMetrics.LENGTH)).isNaN();
        assertThat(gauge(PushStreamMetrics.PENDING)).isNaN();
    }

    @Test
    @DisplayName("MeterRegistry 가 없으면 게이지를 등록하지 않는다")
    @SuppressWarnings("unchecked")
    void noRegistry_registersNothing() {
        ObjectProvider<MeterRegistry> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);

        PushStreamMetrics metrics = new PushStreamMetrics(redis, provider);

        assertThat(registry.getMeters()).isEmpty();
        assertThat(metrics).isNotNull();
    }
}
