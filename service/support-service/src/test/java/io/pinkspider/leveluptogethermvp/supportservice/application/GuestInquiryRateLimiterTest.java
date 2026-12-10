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

    /** 전체 상한은 걸리지 않게 크게 둔 제한기 — IP·이메일 한도만 본다 */
    private GuestInquiryRateLimiter limiter(
            int ipPerHour, int ipPerDay, int emailPerHour, int emailPerDay) {
        return limiter(ipPerHour, ipPerDay, emailPerHour, emailPerDay, 10_000, 10_000);
    }

    private GuestInquiryRateLimiter limiter(
            int ipPerHour,
            int ipPerDay,
            int emailPerHour,
            int emailPerDay,
            int totalPerHour,
            int totalPerDay) {
        return new GuestInquiryRateLimiter(
                redis,
                ipPerHour,
                ipPerDay,
                emailPerHour,
                emailPerDay,
                totalPerHour,
                totalPerDay,
                () -> now);
    }

    @Test
    @DisplayName("한도 안이면 통과하고, 키마다 처음 셀 때만 만료(창 길이의 2배)를 건다")
    void allowsWithinLimit() {
        GuestInquiryRateLimiter limiter = limiter(5, 20, 3, 10);

        assertThat(limiter.allow(IP, EMAIL)).isTrue();
        assertThat(limiter.allow(IP, EMAIL)).isTrue();

        // IP 시간·IP 하루·이메일 시간·이메일 하루·전체 시간·전체 하루 = 키 6개
        assertThat(counters).hasSize(6);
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

        assertThat(counters.keySet()).noneMatch(k -> k.startsWith("support:guest-inquiry:ip:"));
    }

    @Test
    @DisplayName("IP 한도에서 막힌 요청은 이메일 횟수를 올리지 않는다")
    void ipBlockedDoesNotCountEmail() {
        GuestInquiryRateLimiter limiter = limiter(0, 100, 100, 100);

        assertThat(limiter.allow(IP, EMAIL)).isFalse();

        assertThat(counters.keySet())
                .noneMatch(
                        k ->
                                k.startsWith("support:guest-inquiry:email:")
                                        || k.startsWith("support:guest-inquiry:total"));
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
    @DisplayName("IPv6 는 앞 64비트가 같으면 같은 IP 로 센다 — 뒷자리를 바꿔도 한도에 걸린다")
    void ipv6SharesPrefix() {
        GuestInquiryRateLimiter limiter = limiter(2, 100, 100, 100);

        assertThat(limiter.allow("2001:db8:1234:5678::1", "a@example.com")).isTrue();
        assertThat(limiter.allow("2001:db8:1234:5678:aaaa:bbbb:cccc:dddd", "b@example.com"))
                .isTrue();
        assertThat(limiter.allow("2001:db8:1234:5678:ffff::9", "c@example.com")).isFalse();
        // 다른 /64 는 따로 센다
        assertThat(limiter.allow("2001:db8:1234:5679::1", "c@example.com")).isTrue();
    }

    @Test
    @DisplayName("ipKey — IPv4 는 그대로, IPv6 는 /64, IPv4 를 감싼 IPv6 는 IPv4 로, 못 푸는 값은 원문(길이 제한)")
    void ipKey() {
        assertThat(GuestInquiryRateLimiter.ipKey(" 203.0.113.7 ")).isEqualTo("203.0.113.7");
        assertThat(GuestInquiryRateLimiter.ipKey("2001:db8:1234:5678::1"))
                .isEqualTo("20010db812345678/64");
        assertThat(GuestInquiryRateLimiter.ipKey("2001:DB8:1234:5678:AAAA:BBBB:CCCC:DDDD"))
                .isEqualTo("20010db812345678/64");
        assertThat(GuestInquiryRateLimiter.ipKey("fe80::1%en0")).isEqualTo("fe80000000000000/64");
        assertThat(GuestInquiryRateLimiter.ipKey("::1")).isEqualTo("0000000000000000/64");
        assertThat(GuestInquiryRateLimiter.ipKey("::ffff:203.0.113.7")).isEqualTo("203.0.113.7");
        // 주소로 풀 수 없는 값 — 예외 없이 원문을 쓴다
        assertThat(GuestInquiryRateLimiter.ipKey("1.2.3.4:8080")).isEqualTo("1.2.3.4:8080");
        assertThat(GuestInquiryRateLimiter.ipKey("not:an:ip")).isEqualTo("not:an:ip");
        assertThat(GuestInquiryRateLimiter.ipKey("x".repeat(200))).hasSize(64);
    }

    @Test
    @DisplayName("IP 와 이메일을 매번 바꿔도 비로그인 접수 전체의 1시간 상한에 걸린다")
    void totalPerHour() {
        GuestInquiryRateLimiter limiter = limiter(100, 100, 100, 100, 3, 100);

        for (int i = 0; i < 3; i++) {
            assertThat(limiter.allow("198.51.100." + i, "user" + i + "@example.com")).isTrue();
        }
        assertThat(limiter.allow("198.51.100.99", "another@example.com")).isFalse();

        now += HOUR;
        assertThat(limiter.allow("198.51.100.99", "another@example.com")).isTrue();
    }

    @Test
    @DisplayName("비로그인 접수 전체의 하루 상한에 걸리면 시간 창이 바뀌어도 막는다")
    void totalPerDay() {
        now = (now / DAY) * DAY;
        GuestInquiryRateLimiter limiter = limiter(100, 100, 100, 100, 100, 2);

        assertThat(limiter.allow("198.51.100.1", "a@example.com")).isTrue();
        now += HOUR;
        assertThat(limiter.allow("198.51.100.2", "b@example.com")).isTrue();
        now += HOUR;
        assertThat(limiter.allow("198.51.100.3", "c@example.com")).isFalse();

        now += DAY;
        assertThat(limiter.allow("198.51.100.3", "c@example.com")).isTrue();
    }

    @Test
    @DisplayName("한 IP 가 한도를 넘겨 두드려도 전체 상한을 소진시키지 못한다")
    void blockedIpDoesNotBurnTotal() {
        GuestInquiryRateLimiter limiter = limiter(1, 100, 100, 100, 3, 100);

        assertThat(limiter.allow(IP, "a@example.com")).isTrue();
        for (int i = 0; i < 50; i++) {
            assertThat(limiter.allow(IP, "spam" + i + "@example.com")).isFalse();
        }

        // 전체 횟수는 통과한 1건뿐 — 다른 사람은 계속 접수한다
        assertThat(limiter.allow("198.51.100.1", "b@example.com")).isTrue();
        assertThat(limiter.allow("198.51.100.2", "c@example.com")).isTrue();
    }

    @Test
    @DisplayName("Redis 가 실패하면 무제한으로 열지 않고 이 서버 안의 1시간 상한으로 받는다")
    void redisFailure_usesLocalLimit() {
        when(valueOps.increment(anyString())).thenThrow(new IllegalStateException("redis down"));
        GuestInquiryRateLimiter limiter = limiter(5, 20, 3, 10, 2, 100);

        assertThat(limiter.allow("198.51.100.1", "a@example.com")).isTrue();
        assertThat(limiter.allow("198.51.100.2", "b@example.com")).isTrue();
        assertThat(limiter.allow("198.51.100.3", "c@example.com")).isFalse();

        now += HOUR;
        assertThat(limiter.allow("198.51.100.3", "c@example.com")).isTrue();
        verify(redis, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("Redis 가 횟수를 주지 않아도(null) 서버 안 상한으로 판단한다")
    void nullCount_usesLocalLimit() {
        when(valueOps.increment(anyString())).thenReturn(null);
        GuestInquiryRateLimiter limiter = limiter(5, 20, 3, 10, 1, 100);

        assertThat(limiter.allow(IP, EMAIL)).isTrue();
        assertThat(limiter.allow(IP, EMAIL)).isFalse();
        verify(redis, never()).expire(anyString(), any(Duration.class));
    }
}
