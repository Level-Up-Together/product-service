package io.pinkspider.global.messaging.producer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.global.api.ApiStatus;
import io.pinkspider.global.exception.MessagingSendFailException;
import io.pinkspider.global.messaging.PushMetrics;
import io.pinkspider.global.messaging.dto.AppPushMessageDto;
import java.time.Duration;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisStreamCommands.XAddOptions;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StringRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class AppPushMessageProducer {

    private static final String STREAM_KEY = "stream:app-push";

    /**
     * LUT-930: 스트림에 남겨 둘 기간. 소비자 그룹이 읽어도 스트림 기록은 지워지지 않으므로, 넣을 때마다 이보다 오래된 기록을 함께 잘라 낸다(XADD MINID
     * ~). 개수(MAXLEN)가 아니라 시간으로 자르는 이유: 개수 상한은 가장 큰 묶음(전체 대상 어드민 푸시 = 활성 유저 수)보다 커야 해서 유저가 늘 때마다 다시
     * 정해야 하고, 24시간 지난 푸시는 보내도 의미가 없다. MINID 는 Redis 6.2 부터 (운영 6.2.20). admin-service {@code
     * InquiryReplyPushPublisher} 도 같은 규칙이다.
     */
    static final Duration RETENTION = Duration.ofHours(24);

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final PushMetrics pushMetrics;

    /** 푸시 알림 메시지를 Redis Stream에 발행 */
    public void sendMessage(AppPushMessageDto appPushMessageDto) {
        try {
            String payload = objectMapper.writeValueAsString(appPushMessageDto);
            StringRecord record =
                    StringRecord.of(Map.of("payload", payload)).withStreamKey(STREAM_KEY);

            RecordId recordId =
                    stringRedisTemplate
                            .opsForStream()
                            .add(record, trimOptions(System.currentTimeMillis()));
            pushMetrics.published(true);
            log.info(
                    "Redis Stream 메시지 발행: stream={}, id={}, message={}",
                    STREAM_KEY,
                    recordId,
                    appPushMessageDto);
        } catch (JsonProcessingException e) {
            log.error("메시지 직렬화 실패: {}", appPushMessageDto, e);
            pushMetrics.published(false);
            throw new MessagingSendFailException(
                    ApiStatus.MESSAGING_SEND_FAIL.getResultCode(),
                    ApiStatus.MESSAGING_SEND_FAIL.getResultMessage());
        } catch (Exception e) {
            log.error("Redis Stream 메시지 발행 실패: {}", appPushMessageDto, e);
            pushMetrics.published(false);
            throw new MessagingSendFailException(
                    ApiStatus.MESSAGING_SEND_FAIL.getResultCode(),
                    ApiStatus.MESSAGING_SEND_FAIL.getResultMessage());
        }
    }

    /**
     * {@code nowMillis} 기준 {@link #RETENTION} 보다 오래된 기록을 자르는 XADD 옵션. 근사(~) 자르기라 Redis 가 내부 노드
     * 단위(기본 100개)로만 지운다 — 기준보다 조금 오래된 기록이 잠시 남을 수 있다.
     */
    static XAddOptions trimOptions(long nowMillis) {
        return XAddOptions.none()
                .minId(RecordId.of(nowMillis - RETENTION.toMillis(), 0L))
                .approximateTrimming(true);
    }

    /** 단일 사용자에게 푸시 알림 전송 */
    public void sendToUser(String userId, String title, String body) {
        sendMessage(AppPushMessageDto.forUser(userId, title, body));
    }

    /** 토픽 기반 푸시 알림 전송 (길드 등) */
    public void sendToTopic(String topic, String title, String body) {
        sendMessage(AppPushMessageDto.forTopic(topic, title, body));
    }
}
