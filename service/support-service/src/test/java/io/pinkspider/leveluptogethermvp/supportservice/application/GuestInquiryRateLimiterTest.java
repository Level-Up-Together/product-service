package io.pinkspider.leveluptogethermvp.supportservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
@DisplayName("GuestInquiryRateLimiter — 비로그인 문의 접수 횟수 제한")
class GuestInquiryRateLimiterTest {

    private static final String IP = "203.0.113.7";
    private static final String EMAIL = "guest@example.com";
    private static final long HOUR = Duration.ofHours(1).toMillis();
    private static final long DAY = Duration.ofDays(1).toMillis();

    @Mock private StringRedisTemplate redis;
    @Mock private ValueOperations<String, String> valueOps;

    /** 가짜 Redis — 키별 횟수 */
    private final Map<String, Long> counters = new HashMap<>();

    private long now = 1_800_000_000_000L;

    @BeforeEach
    void setUp() {
        lenient().when(redis.opsForValue()).thenReturn(valueOps);
        lenient()
                .when(valueOps.increment(anyString()))
                .thenAnswer(inv -> counters.merge(inv.getArgument(0), 1L, Long::sum));
    }

    private GuestInquiryRateLimiter limiter(
            int ipPerHour, int ipPerDay, int emailPerHour, int emailPerDay) {
        return new GuestInquiryRateLimiter(
                redis, ipPerHour, ipPerDay, emailPerHour, emailPerDay, () -> now);
    }

    @Test
    @DisplayName("한도 안이면 통과하고, 키마다 처음 셀 때만 만료(창 길이의 2배)를 건다")
    void allowsWithinLimit() {
        GuestInquiryRateLimiter limiter = limiter(5, 20, 3, 10);

        assertThat(limiter.allow(IP, EMAIL)).isTrue();
        assertThat(limiter.allow(IP, EMAIL)).isTrue();

        // IP 시간·IP 하루·이메일 시간·이메일 하루 = 키 4개
        assertThat(counters).hasSize(4);
        assertThat(counters.values()).containsOnly(2L);
        verify(redis)
                .expire(
                        startsWith("support:guest-inquiry:ip:" + IP + ":h:"),
                        eq(Duration.ofHours(2)));
        verify(redis)
                .expire(
                        startsWith("support:guest-inquiry:ip:" + IP + ":d:"),
                        eq(Duration.ofDays(2)));
        verify(redis)
                .expire(
                        argThat(
                                k ->
                                        k.startsWith("support:guest-inquiry:email:")
                                                && k.contains(":h:")),
                        eq(Duration.ofHours(2)));
        verify(redis)
                .expire(
                        argThat(
                                k ->
                                        k.startsWith("support:guest-inquiry:email:")
                                                && k.contains(":d:")),
                        eq(Duration.ofDays(2)));
    }

    @Test
    @DisplayName("같은 IP 가 1시간 한도를 넘으면 막고, 다음 시간 창에서 다시 받는다")
    void ipPerHour() {
        GuestInquiryRateLimiter limiter = limiter(2, 100, 100, 100);

        assertThat(limiter.allow(IP, "a@example.com")).isTrue();
        assertThat(limiter.allow(IP, "b@example.com")).isTrue();
        assertThat(limiter.allow(IP, "c@example.com")).isFalse();
        // 다른 IP 는 따로 센다
        assertThat(limiter.allow("198.51.100.9", "c@example.com")).isTrue();

        now += HOUR;
        assertThat(limiter.allow(IP, "c@example.com")).isTrue();
    }

    @Test
    @DisplayName("같은 IP 가 하루 한도를 넘으면 시간 창이 바뀌어도 막는다")
    void ipPerDay() {
        // 하루 창의 처음에서 시작한다(시간 창을 넘겨도 같은 날이게)
        now = (now / DAY) * DAY;
        GuestInquiryRateLimiter limiter = limiter(100, 2, 100, 100);

        assertThat(limiter.allow(IP, "a@example.com")).isTrue();
        now += HOUR;
        assertThat(limiter.allow(IP, "b@example.com")).isTrue();
        now += HOUR;
        assertThat(limiter.allow(IP, "c@example.com")).isFalse();

        now += DAY;
        assertThat(limiter.allow(IP, "c@example.com")).isTrue();
    }

    @Test
    @DisplayName("같은 이메일은 IP 를 바꿔도 1시간 한도에 걸린다 — 대소문자·공백만 다른 주소도 같은 주소")
    void emailPerHour() {
        GuestInquiryRateLimiter limiter = limiter(100, 100, 2, 100);

        assertThat(limiter.allow("198.51.100.1", "guest@example.com")).isTrue();
        assertThat(limiter.allow("198.51.100.2", "Guest@Example.com")).isTrue();
        assertThat(limiter.allow("198.51.100.3", "  guest@example.com ")).isFalse();
        // 다른 이메일은 따로 센다
        assertThat(limiter.allow("198.51.100.3", "other@example.com")).isTrue();
    }

    @Test
    @DisplayName("같은 이메일이 하루 한도를 넘으면 막는다")
    void emailPerDay() {
        now = (now / DAY) * DAY;
        GuestInquiryRateLimiter limiter = limiter(100, 100, 100, 1);

        assertThat(limiter.allow(IP, EMAIL)).isTrue();
        now += HOUR;
        assertThat(limiter.allow(IP, EMAIL)).isFalse();
    }

    @Test
    @DisplayName("IP 를 모르면 이메일 한도만 본다")
    void unknownIp() {
        GuestInquiryRateLimiter limiter = limiter(1, 1, 2, 100);

        assertThat(limiter.allow(null, EMAIL)).isTrue();
        assertThat(limiter.allow(" ", EMAIL)).isTrue();
        assertThat(limiter.allow(null, EMAIL)).isFalse();

        assertThat(counters.keySet()).allMatch(k -> k.startsWith("support:guest-inquiry:email:"));
    }

    @Test
    @DisplayName("IP 한도에서 막힌 요청은 이메일 횟수를 올리지 않는다")
    void ipBlockedDoesNotCountEmail() {
        GuestInquiryRateLimiter limiter = limiter(0, 100, 100, 100);

        assertThat(limiter.allow(IP, EMAIL)).isFalse();

        assertThat(counters.keySet()).noneMatch(k -> k.startsWith("support:guest-inquiry:email:"));
    }

    @Test
    @DisplayName("Redis 키에 이메일 원문을 두지 않는다")
    void emailIsHashedInKey() {
        limiter(5, 20, 3, 10).allow(IP, EMAIL);

        assertThat(counters.keySet()).noneMatch(k -> k.contains("example") || k.contains("@"));
        assertThat(GuestInquiryRateLimiter.hash(EMAIL)).hasSize(32).matches("[0-9a-f]+");
        assertThat(GuestInquiryRateLimiter.hash(" GUEST@example.COM "))
                .isEqualTo(GuestInquiryRateLimiter.hash(EMAIL));
        assertThat(GuestInquiryRateLimiter.hash(null)).hasSize(32);
    }

    @Test
    @DisplayName("Redis 가 실패하면 통과시킨다")
    void failOpen() {
        when(valueOps.increment(anyString())).thenThrow(new IllegalStateException("redis down"));

        assertThat(limiter(5, 20, 3, 10).allow(IP, EMAIL)).isTrue();
        verify(redis, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("Redis 가 횟수를 주지 않으면(null) 막지 않는다")
    void nullCount() {
        when(valueOps.increment(anyString())).thenReturn(null);

        assertThat(limiter(1, 1, 1, 1).allow(IP, EMAIL)).isTrue();
        verify(redis, never()).expire(anyString(), any(Duration.class));
    }
}
