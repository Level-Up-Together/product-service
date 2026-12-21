package io.pinkspider.leveluptogethermvp.notificationservice.messaging.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.messaging.PushMetrics;
import io.pinkspider.leveluptogethermvp.notificationservice.messaging.AppPushStream;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.RedisStreamCommands.XClaimOptions;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

@ExtendWith(MockitoExtension.class)
@DisplayName("PushStreamRecovery — 남은 푸시 메시지 다시 처리 (LUT-932)")
class PushStreamRecoveryTest {

    private static final String KEY = AppPushStream.STREAM_KEY;
    private static final String GROUP = AppPushStream.GROUP_NAME;
    private static final String ME = "consumer-me";

    @Mock private StringRedisTemplate stringRedisTemplate;
    @Mock private StreamOperations<String, Object, Object> stream;
    @Mock private AppPushMessageConsumer consumer;
    @Mock private PushMetrics pushMetrics;

    private PushStreamRecovery recovery;

    @BeforeEach
    @SuppressWarnings({"unchecked", "rawtypes"})
    void setUp() {
        when(stringRedisTemplate.opsForStream()).thenReturn((StreamOperations) stream);
        recovery = new PushStreamRecovery(stringRedisTemplate, consumer, pushMetrics);
    }

    private static PendingMessage pending(String id, Duration idle, long deliveries) {
        return new PendingMessage(
                RecordId.of(id), Consumer.from(GROUP, "consumer-old"), idle, deliveries);
    }

    private void givenPending(PendingMessage... messages) {
        when(stream.pending(eq(KEY), eq(GROUP), any(Range.class), anyLong()))
                .thenReturn(new PendingMessages(GROUP, List.of(messages)));
    }

    @Test
    @DisplayName("대기 메시지가 없으면 아무것도 하지 않는다")
    void nothingPending() {
        givenPending();

        assertThat(recovery.recover(ME)).isZero();

        verify(stream, never())
                .claim(anyString(), anyString(), anyString(), any(XClaimOptions.class));
    }

    @Test
    @DisplayName("대기 목록 조회가 null 이면 0")
    void nullPending() {
        when(stream.pending(eq(KEY), eq(GROUP), any(Range.class), anyLong())).thenReturn(null);

        assertThat(recovery.recover(ME)).isZero();
    }

    @Test
    @DisplayName("60초가 안 된 메시지는 처리 중일 수 있어 건드리지 않는다")
    void recentPending_isLeftAlone() {
        givenPending(pending("1-0", Duration.ofSeconds(59), 1));

        assertThat(recovery.recover(ME)).isZero();

        verify(stream, never())
                .claim(anyString(), anyString(), anyString(), any(XClaimOptions.class));
        verify(stream, never()).acknowledge(anyString(), anyString(), any(RecordId[].class));
    }

    @Test
    @DisplayName("오래 대기한 메시지를 이 소비자로 가져와 다시 처리(redelivery)한다")
    @SuppressWarnings("unchecked")
    void idlePending_isClaimedAndRedelivered() {
        givenPending(
                pending("1-0", Duration.ofSeconds(61), 1),
                pending("2-0", Duration.ofMinutes(5), 2));
        MapRecord<String, Object, Object> claimed =
                MapRecord.create(KEY, Map.<Object, Object>of("payload", "{}"))
                        .withId(RecordId.of("1-0"));
        when(stream.claim(eq(KEY), eq(GROUP), eq(ME), any(XClaimOptions.class)))
                .thenReturn(List.of(claimed));

        assertThat(recovery.recover(ME)).isEqualTo(1);

        ArgumentCaptor<XClaimOptions> options = ArgumentCaptor.forClass(XClaimOptions.class);
        verify(stream).claim(eq(KEY), eq(GROUP), eq(ME), options.capture());
        assertThat(options.getValue().getIds())
                .containsExactly(RecordId.of("1-0"), RecordId.of("2-0"));
        assertThat(options.getValue().getMinIdleTime()).isEqualTo(PushStreamRecovery.MIN_IDLE);

        ArgumentCaptor<MapRecord<String, String, String>> handled =
                ArgumentCaptor.forClass(MapRecord.class);
        verify(consumer).handle(handled.capture(), eq(true));
        assertThat(handled.getValue().getId()).isEqualTo(RecordId.of("1-0"));
        assertThat(handled.getValue().getValue()).containsEntry("payload", "{}");
    }

    @Test
    @DisplayName("3번 받은 메시지는 포기하고 확인(XACK)한다 — 가져오지 않는다")
    void exhausted_isAcknowledgedWithoutClaim() {
        givenPending(pending("9-0", Duration.ofMinutes(2), PushStreamRecovery.MAX_DELIVERIES));

        assertThat(recovery.recover(ME)).isZero();

        verify(pushMetrics).consumed(PushMetrics.CONSUMED_EXHAUSTED);
        verify(stream).acknowledge(KEY, GROUP, RecordId.of("9-0"));
        verify(stream, never())
                .claim(anyString(), anyString(), anyString(), any(XClaimOptions.class));
        verify(consumer, never()).handle(any(), eq(true));
    }

    @Test
    @DisplayName("다른 서버가 먼저 가져가 결과가 비면 처리하지 않는다")
    void claimedByOtherServer_returnsZero() {
        givenPending(pending("1-0", Duration.ofMinutes(2), 1));
        when(stream.claim(eq(KEY), eq(GROUP), eq(ME), any(XClaimOptions.class)))
                .thenReturn(List.of());

        assertThat(recovery.recover(ME)).isZero();

        verify(consumer, never()).handle(any(), eq(true));
    }

    @Test
    @DisplayName("가져오기 결과가 null 이면 0")
    void claimReturnsNull() {
        givenPending(pending("1-0", Duration.ofMinutes(2), 1));
        when(stream.claim(eq(KEY), eq(GROUP), eq(ME), any(XClaimOptions.class))).thenReturn(null);

        assertThat(recovery.recover(ME)).isZero();
    }
}
