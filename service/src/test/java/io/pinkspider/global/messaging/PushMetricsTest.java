package io.pinkspider.global.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

@DisplayName("PushMetrics — 푸시 파이프라인 카운터 (LUT-931)")
class PushMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final PushMetrics metrics = new PushMetrics(registry);

    private double count(String name, String tagKey, String tagValue) {
        var counter = registry.find(name).tag(tagKey, tagValue).counter();
        return counter == null ? 0 : counter.count();
    }

    @Test
    @DisplayName("스트림 적재 성공·실패를 result 라벨로 나눠 센다")
    void published() {
        metrics.published(true);
        metrics.published(true);
        metrics.published(false);

        assertThat(count(PushMetrics.PUBLISHED, "result", "success")).isEqualTo(2);
        assertThat(count(PushMetrics.PUBLISHED, "result", "failure")).isEqualTo(1);
    }

    @Test
    @DisplayName("소비 결과를 result 라벨로 센다")
    void consumed() {
        metrics.consumed(PushMetrics.CONSUMED_SENT);
        metrics.consumed(PushMetrics.CONSUMED_SKIPPED);
        metrics.consumed(PushMetrics.CONSUMED_FAILED);
        metrics.consumed(PushMetrics.CONSUMED_SENT);

        assertThat(count(PushMetrics.CONSUMED, "result", "sent")).isEqualTo(2);
        assertThat(count(PushMetrics.CONSUMED, "result", "skipped")).isEqualTo(1);
        assertThat(count(PushMetrics.CONSUMED, "result", "failed")).isEqualTo(1);
    }

    @Test
    @DisplayName("FCM 성공은 건수만큼 더하고 0 이하는 무시한다")
    void fcmSent() {
        metrics.fcmSent(3);
        metrics.fcmSent(0);
        metrics.fcmSent(-1);

        assertThat(registry.get(PushMetrics.FCM_SENT).counter().count()).isEqualTo(3);
    }

    @Test
    @DisplayName("FCM 실패는 오류 코드별로 세고, 코드가 없으면 UNKNOWN")
    void fcmFailed() {
        metrics.fcmFailed("UNAVAILABLE");
        metrics.fcmFailed(null);

        assertThat(count(PushMetrics.FCM_FAILED, "code", "UNAVAILABLE")).isEqualTo(1);
        assertThat(count(PushMetrics.FCM_FAILED, "code", PushMetrics.UNKNOWN_CODE)).isEqualTo(1);
    }

    @Test
    @DisplayName("MeterRegistry 가 없으면 아무것도 세지 않고 예외도 없다")
    @SuppressWarnings("unchecked")
    void noRegistry_isNoop() {
        ObjectProvider<MeterRegistry> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        PushMetrics noop = new PushMetrics(provider);

        noop.published(true);
        noop.consumed(PushMetrics.CONSUMED_SENT);
        noop.fcmSent(2);
        noop.fcmFailed("INTERNAL");

        assertThat(registry.getMeters()).isEmpty();
    }

    @Test
    @DisplayName("ObjectProvider 로 받은 레지스트리에 센다")
    @SuppressWarnings("unchecked")
    void providerConstructor_usesRegistry() {
        ObjectProvider<MeterRegistry> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(registry);

        new PushMetrics(provider).published(true);

        assertThat(count(PushMetrics.PUBLISHED, "result", "success")).isEqualTo(1);
    }
}
