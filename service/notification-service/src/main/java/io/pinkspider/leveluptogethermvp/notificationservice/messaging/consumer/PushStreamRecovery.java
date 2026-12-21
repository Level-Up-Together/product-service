package io.pinkspider.leveluptogethermvp.notificationservice.messaging.consumer;

import io.pinkspider.global.messaging.PushMetrics;
import io.pinkspider.leveluptogethermvp.notificationservice.messaging.AppPushStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.RedisStreamCommands.XClaimOptions;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * LUT-932: 처리하지 못하고 남은 푸시 메시지를 다시 처리한다.
 *
 * <p>소비자({@link AppPushMessageConsumer})는 처리가 끝난 메시지만 확인(XACK)하므로, 일시 실패나 처리 중 서버 재시작·배포로 끝내지 못한
 * 메시지는 소비자 그룹의 대기 목록(PEL)에 남는다. {@code RedisStreamConfig} 의 30초 워치독이 {@link #recover} 를 불러 {@link
 * #MIN_IDLE} 넘게 대기 중인 메시지를 이 서버의 소비자로 가져와(XCLAIM) 다시 처리한다. 서버 이름이 바뀐(EC2 교체) 옛 소비자의 대기 메시지도 이것으로
 * 회수된다.
 *
 * <ul>
 *   <li>가져오기는 {@code MIN-IDLE} 조건을 붙인다 — 다른 서버가 먼저 가져가면 대기 시간이 0 으로 돌아가 이 서버는 못 가져간다(같은 메시지를 두 서버가
 *       동시에 처리하지 않는다). 그래서 분산 락이 필요 없다.
 *   <li>이미 {@link #MAX_DELIVERIES} 번 받은 메시지는 포기하고 확인한다(같은 실패의 무한 반복 방지, error 로그 + {@code
 *       exhausted} 지표).
 *   <li>적재 뒤 오래된 메시지는 소비자가 보내지 않고 확인한다({@link AppPushMessageConsumer#STALE_AFTER}).
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PushStreamRecovery {

    /** 이보다 오래 대기 중인 메시지만 가져온다 — 처리 중인 메시지를 뺏지 않게 처리 시간보다 충분히 길게. */
    static final Duration MIN_IDLE = Duration.ofSeconds(60);

    /** 받은 횟수(첫 전달 포함)가 이 값에 이르면 포기한다. */
    static final long MAX_DELIVERIES = 3;

    /** 한 번에 살펴볼 대기 메시지 수 */
    static final long BATCH_SIZE = 50;

    private final StringRedisTemplate stringRedisTemplate;
    private final AppPushMessageConsumer consumer;
    private final PushMetrics pushMetrics;

    /**
     * 오래 대기 중인 메시지를 {@code consumerName} 으로 가져와 다시 처리한다.
     *
     * @return 다시 처리한 메시지 수
     */
    public int recover(String consumerName) {
        PendingMessages pending =
                stringRedisTemplate
                        .opsForStream()
                        .pending(
                                AppPushStream.STREAM_KEY,
                                AppPushStream.GROUP_NAME,
                                Range.unbounded(),
                                BATCH_SIZE);
        if (pending == null || pending.isEmpty()) {
            return 0;
        }

        List<RecordId> claimable = new ArrayList<>();
        for (PendingMessage message : pending) {
            if (message.getElapsedTimeSinceLastDelivery().compareTo(MIN_IDLE) < 0) {
                continue;
            }
            if (message.getTotalDeliveryCount() >= MAX_DELIVERIES) {
                giveUp(message);
                continue;
            }
            claimable.add(message.getId());
        }
        if (claimable.isEmpty()) {
            return 0;
        }

        List<MapRecord<String, Object, Object>> claimed =
                stringRedisTemplate
                        .opsForStream()
                        .claim(
                                AppPushStream.STREAM_KEY,
                                AppPushStream.GROUP_NAME,
                                consumerName,
                                XClaimOptions.minIdle(MIN_IDLE).ids(claimable));
        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }
        for (MapRecord<String, Object, Object> record : claimed) {
            log.info("푸시 메시지 다시 처리: id={}, consumer={}", record.getId(), consumerName);
            consumer.handle(toStringRecord(record), true);
        }
        return claimed.size();
    }

    private void giveUp(PendingMessage message) {
        log.error(
                "푸시 메시지를 {}번 받아도 처리하지 못해 포기: id={}, consumer={}",
                message.getTotalDeliveryCount(),
                message.getId(),
                message.getConsumerName());
        pushMetrics.consumed(PushMetrics.CONSUMED_EXHAUSTED);
        stringRedisTemplate
                .opsForStream()
                .acknowledge(AppPushStream.STREAM_KEY, AppPushStream.GROUP_NAME, message.getId());
    }

    /** {@code StringRedisTemplate} 의 스트림 값은 문자열이다 — 소비자가 받는 모양으로 바꾼다. */
    private static MapRecord<String, String, String> toStringRecord(
            MapRecord<String, Object, Object> record) {
        Map<String, String> values = new HashMap<>();
        record.getValue().forEach((k, v) -> values.put(String.valueOf(k), String.valueOf(v)));
        return MapRecord.create(record.getStream(), values).withId(record.getId());
    }
}
