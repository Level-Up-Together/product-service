package io.pinkspider.global.messaging;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * LUT-931: 푸시 파이프라인 카운터 — {@code /showmethemoney/prometheus} 로 노출된다(ADR-012).
 *
 * <p>스트림 적재 → 소비 → FCM 전송 단계별로 센다. 예전엔 처리량·실패율 기록이 없어, 유실이 실제로 얼마나 나는지와 FCM 오류 코드별 재시도가 필요한지 판단할
 * 근거가 없었다. 라벨 값은 고정 집합(결과·FCM 오류 코드 이름)만 써 시리즈 수를 묶는다(Grafana Cloud Free 1만 한도). 성공·실패를 이름이 다른 지표로
 * 나눈다 — Prometheus 레지스트리는 같은 이름에 라벨 키가 다르면 등록을 거부한다.
 *
 * <p>MeterRegistry 가 없는 컨텍스트(슬라이스 테스트)에서는 no-op.
 */
@Component
public class PushMetrics {

    static final String PUBLISHED = "lut.push.stream.published";
    static final String CONSUMED = "lut.push.consumed";
    static final String FCM_SENT = "lut.push.fcm.sent";
    static final String FCM_FAILED = "lut.push.fcm.failed";

    /** 소비 결과 — 대상에 FCM 전송을 시도했다. */
    public static final String CONSUMED_SENT = "sent";

    /** 소비 결과 — 보낼 대상·내용이 없어 건너뛰었다. */
    public static final String CONSUMED_SKIPPED = "skipped";

    /** 소비 결과 — 다시 해도 소용없는 실패(형식 오류 등)로 끝났다. 확인 처리한다. */
    public static final String CONSUMED_FAILED = "failed";

    /** 소비 결과 — 일시 실패라 확인하지 않고 다시 처리 대상으로 남겼다(LUT-932). */
    public static final String CONSUMED_RETRY = "retry";

    /** 소비 결과 — 적재 뒤 너무 오래돼 보내지 않고 확인했다(LUT-932). */
    public static final String CONSUMED_STALE = "stale";

    /** 소비 결과 — 여러 번 받아도 처리하지 못해 포기하고 확인했다(LUT-932). */
    public static final String CONSUMED_EXHAUSTED = "exhausted";

    /** FCM 오류 코드를 알 수 없을 때의 라벨 값. */
    public static final String UNKNOWN_CODE = "UNKNOWN";

    private final MeterRegistry registry;

    @Autowired
    public PushMetrics(ObjectProvider<MeterRegistry> registryProvider) {
        this(registryProvider.getIfAvailable());
    }

    /** 테스트·수동 구성용. {@code registry} 가 null 이면 아무것도 세지 않는다. */
    public PushMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** 스트림 적재 1건 — 성공 / 실패 */
    public void published(boolean success) {
        increment(PUBLISHED, "result", success ? "success" : "failure", 1);
    }

    /**
     * 스트림 메시지 1건 소비 — {@link #CONSUMED_SENT} / {@link #CONSUMED_SKIPPED} / {@link #CONSUMED_FAILED}
     */
    public void consumed(String result) {
        increment(CONSUMED, "result", result, 1);
    }

    /** FCM 전송 성공 건수(기기 토큰·토픽 단위). 배지만 맞추는 silent push 는 세지 않는다. */
    public void fcmSent(int count) {
        if (count > 0 && registry != null) {
            Counter.builder(FCM_SENT).register(registry).increment(count);
        }
    }

    /** FCM 전송 실패 1건 — code: FCM {@code MessagingErrorCode} 이름, 모르면 {@link #UNKNOWN_CODE} */
    public void fcmFailed(String code) {
        increment(FCM_FAILED, "code", code == null ? UNKNOWN_CODE : code, 1);
    }

    private void increment(String name, String tagKey, String tagValue, int amount) {
        if (registry == null) {
            return;
        }
        Counter.builder(name).tag(tagKey, tagValue).register(registry).increment(amount);
    }
}
