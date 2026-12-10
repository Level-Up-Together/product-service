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

    private static final int OFF = 10_000;

    /** 망·전체 상한은 걸리지 않게 크게 둔 제한기 — IP·이메일 한도만 본다 */
    private GuestInquiryRateLimiter limiter(
            int ipPerHour, int ipPerDay, int emailPerHour, int emailPerDay) {
        return limiter(
                new GuestInquiryRateLimiter.Limits(
                        ipPerHour, ipPerDay, OFF, OFF, emailPerHour, emailPerDay, OFF, OFF, OFF));
    }

    /** 전체 상한만 보는 제한기 */
    private GuestInquiryRateLimiter totalLimiter(int totalPerHour, int totalPerDay) {
        return limiter(
                new GuestInquiryRateLimiter.Limits(
                        OFF, OFF, OFF, OFF, OFF, OFF, totalPerHour, totalPerDay, OFF));
    }

    /** 망 한도만 보는 제한기 */
    private GuestInquiryRateLimiter networkLimiter(int networkPerHour, int networkPerDay) {
        return limiter(
                new GuestInquiryRateLimiter.Limits(
                        OFF, OFF, networkPerHour, networkPerDay, OFF, OFF, OFF, OFF, OFF));
    }

    private GuestInquiryRateLimiter limiter(GuestInquiryRateLimiter.Limits limits) {
        return new GuestInquiryRateLimiter(redis, limits, () -> now);
    }

    @Test
    @DisplayName("한도 안이면 통과하고, 키마다 처음 셀 때만 만료(창 길이의 2배)를 건다")
    void allowsWithinLimit() {
        GuestInquiryRateLimiter limiter = limiter(5, 20, 3, 10);

        assertThat(limiter.allow(IP, EMAIL)).isTrue();
        assertThat(limiter.allow(IP, EMAIL)).isTrue();

        // IP·망·이메일·전체 × 시간·하루 = 키 8개
        assertThat(counters).hasSize(8);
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

        assertThat(counters.keySet())
                .noneMatch(
                        k ->
                                k.startsWith("support:guest-inquiry:ip:")
                                        || k.startsWith("support:guest-inquiry:net:"));
    }

    @Test
    @DisplayName("IP 한도에서 막힌 요청은 이메일 횟수를 올리지 않는다")
    void ipBlockedDoesNotCountEmail() {
        GuestInquiryRateLimiter limiter = limiter(0, 100, 100, 100);

        assertThat(limiter.allow(IP, EMAIL)).isFalse();

        assertThat(counters.keySet())
                .noneMatch(
                        k ->
                                k.startsWith("support:guest-inquiry:net:")
                                        || k.startsWith("support:guest-inquiry:email:")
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
    @DisplayName(
            "ipScope — IPv4 는 주소 + /24, IPv6 는 /64 + /48, IPv4 를 감싼 IPv6 는 IPv4 로, 못 푸는 값은 원문·망 없음")
    void ipScope() {
        assertThat(GuestInquiryRateLimiter.ipScope(" 203.0.113.7 "))
                .isEqualTo(new GuestInquiryRateLimiter.IpScope("203.0.113.7", "203.0.113.0/24"));
        assertThat(GuestInquiryRateLimiter.ipScope("2001:db8:1234:5678::1"))
                .isEqualTo(
                        new GuestInquiryRateLimiter.IpScope(
                                "20010db812345678/64", "20010db81234/48"));
        assertThat(GuestInquiryRateLimiter.ipScope("2001:DB8:1234:5678:AAAA:BBBB:CCCC:DDDD"))
                .isEqualTo(
                        new GuestInquiryRateLimiter.IpScope(
                                "20010db812345678/64", "20010db81234/48"));
        assertThat(GuestInquiryRateLimiter.ipScope("fe80::1%en0").address())
                .isEqualTo("fe80000000000000/64");
        assertThat(GuestInquiryRateLimiter.ipScope("::1").address())
                .isEqualTo("0000000000000000/64");
        assertThat(GuestInquiryRateLimiter.ipScope("::ffff:203.0.113.7"))
                .isEqualTo(new GuestInquiryRateLimiter.IpScope("203.0.113.7", "203.0.113.0/24"));
        // 주소로 풀 수 없는 값 — 예외 없이 원문을 쓰고 망은 없다
        assertThat(GuestInquiryRateLimiter.ipScope("1.2.3.4:8080"))
                .isEqualTo(new GuestInquiryRateLimiter.IpScope("1.2.3.4:8080", null));
        assertThat(GuestInquiryRateLimiter.ipScope("not:an:ip"))
                .isEqualTo(new GuestInquiryRateLimiter.IpScope("not:an:ip", null));
        assertThat(GuestInquiryRateLimiter.ipScope("x".repeat(200)).address()).hasSize(64);
        assertThat(GuestInquiryRateLimiter.ipScope("x".repeat(200)).network()).isNull();
    }

    @Test
    @DisplayName("같은 /24 안에서 IPv4 주소를 바꿔 가며 보내도 망 한도에 걸린다 — 다른 /24 는 따로")
    void networkPerHour_ipv4() {
        GuestInquiryRateLimiter limiter = networkLimiter(3, OFF);

        for (int i = 1; i <= 3; i++) {
            assertThat(limiter.allow("198.51.100." + i, "user" + i + "@example.com")).isTrue();
        }
        assertThat(limiter.allow("198.51.100.200", "x@example.com")).isFalse();
        assertThat(limiter.allow("198.51.101.1", "x@example.com")).isTrue();

        now += HOUR;
        assertThat(limiter.allow("198.51.100.200", "y@example.com")).isTrue();
    }

    @Test
    @DisplayName("같은 /48 안에서 IPv6 /64 를 바꿔 가며 보내도 망 한도에 걸린다")
    void networkPerHour_ipv6() {
        GuestInquiryRateLimiter limiter = networkLimiter(2, OFF);

        assertThat(limiter.allow("2001:db8:1234:1::1", "a@example.com")).isTrue();
        assertThat(limiter.allow("2001:db8:1234:2::1", "b@example.com")).isTrue();
        assertThat(limiter.allow("2001:db8:1234:3::1", "c@example.com")).isFalse();
        // 다른 /48
        assertThat(limiter.allow("2001:db8:1235:1::1", "c@example.com")).isTrue();
    }

    @Test
    @DisplayName("같은 망의 하루 한도에 걸리면 시간 창이 바뀌어도 막는다")
    void networkPerDay() {
        now = (now / DAY) * DAY;
        GuestInquiryRateLimiter limiter = networkLimiter(OFF, 2);

        assertThat(limiter.allow("198.51.100.1", "a@example.com")).isTrue();
        now += HOUR;
        assertThat(limiter.allow("198.51.100.2", "b@example.com")).isTrue();
        now += HOUR;
        assertThat(limiter.allow("198.51.100.3", "c@example.com")).isFalse();
    }

    @Test
    @DisplayName("한 망이 한도를 넘겨 두드려도 전체 상한을 소진시키지 못한다")
    void blockedNetworkDoesNotBurnTotal() {
        GuestInquiryRateLimiter limiter =
                limiter(
                        new GuestInquiryRateLimiter.Limits(
                                OFF, OFF, 2, OFF, OFF, OFF, 4, OFF, OFF));

        // 한 /24 가 주소·이메일을 바꿔 가며 200번 — 통과는 2건뿐
        int accepted = 0;
        for (int i = 1; i <= 200; i++) {
            if (limiter.allow("198.51.100." + i, "spam" + i + "@example.com")) {
                accepted++;
            }
        }
        assertThat(accepted).isEqualTo(2);

        // 전체 상한(4)에는 2건만 들어갔다 — 다른 망의 사람은 접수한다
        assertThat(limiter.allow("203.0.113.1", "a@example.com")).isTrue();
        assertThat(limiter.allow("192.0.2.1", "b@example.com")).isTrue();
    }

    @Test
    @DisplayName("망·IP·이메일을 매번 바꿔도 비로그인 접수 전체의 1시간 상한에 걸린다")
    void totalPerHour() {
        GuestInquiryRateLimiter limiter = totalLimiter(3, OFF);

        for (int i = 0; i < 3; i++) {
            assertThat(limiter.allow("198.51." + i + ".7", "user" + i + "@example.com")).isTrue();
        }
        assertThat(limiter.allow("203.0.113.99", "another@example.com")).isFalse();

        now += HOUR;
        assertThat(limiter.allow("203.0.113.99", "another@example.com")).isTrue();
    }

    @Test
    @DisplayName("비로그인 접수 전체의 하루 상한에 걸리면 시간 창이 바뀌어도 막는다")
    void totalPerDay() {
        now = (now / DAY) * DAY;
        GuestInquiryRateLimiter limiter = totalLimiter(OFF, 2);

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
        GuestInquiryRateLimiter limiter =
                limiter(
                        new GuestInquiryRateLimiter.Limits(
                                1, OFF, OFF, OFF, OFF, OFF, 3, OFF, OFF));

        assertThat(limiter.allow(IP, "a@example.com")).isTrue();
        for (int i = 0; i < 50; i++) {
            assertThat(limiter.allow(IP, "spam" + i + "@example.com")).isFalse();
        }

        // 전체 횟수는 통과한 1건뿐 — 다른 사람은 계속 접수한다
        assertThat(limiter.allow("198.51.100.1", "b@example.com")).isTrue();
        assertThat(limiter.allow("198.51.100.2", "c@example.com")).isTrue();
    }

    /** Redis 실패 때의 서버 안 상한만 보는 제한기 — IP 한도는 {@code ipPerHour} */
    private GuestInquiryRateLimiter fallbackLimiter(int ipPerHour, int fallbackPerHour) {
        return limiter(
                new GuestInquiryRateLimiter.Limits(
                        ipPerHour, OFF, OFF, OFF, OFF, OFF, OFF, OFF, fallbackPerHour));
    }

    @Test
    @DisplayName("Redis 가 실패하면 무제한으로 열지 않고 이 서버 안의 따로 둔 1시간 상한으로 받는다")
    void redisFailure_usesLocalLimit() {
        when(valueOps.increment(anyString())).thenThrow(new IllegalStateException("redis down"));
        // 전체 상한(OFF)이 아니라 따로 둔 상한 2 가 쓰인다
        GuestInquiryRateLimiter limiter = fallbackLimiter(OFF, 2);

        assertThat(limiter.allow("198.51.100.1", "a@example.com")).isTrue();
        assertThat(limiter.allow("198.51.100.2", "b@example.com")).isTrue();
        assertThat(limiter.allow("198.51.100.3", "c@example.com")).isFalse();

        now += HOUR;
        assertThat(limiter.allow("198.51.100.3", "c@example.com")).isTrue();
        verify(redis, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("Redis 실패 중에도 한 IP 가 서버 안 상한을 혼자 다 쓰지 못한다 — IPv6 는 /64 단위")
    void redisFailure_perIpLimit() {
        when(valueOps.increment(anyString())).thenThrow(new IllegalStateException("redis down"));
        GuestInquiryRateLimiter limiter = fallbackLimiter(2, 5);

        assertThat(limiter.allow(IP, "a@example.com")).isTrue();
        assertThat(limiter.allow(IP, "b@example.com")).isTrue();
        for (int i = 0; i < 20; i++) {
            assertThat(limiter.allow(IP, "spam" + i + "@example.com")).isFalse();
        }
        // 막힌 요청은 서버 안 상한을 쓰지 않았다 — 남은 3건은 다른 IP 가 쓴다
        assertThat(limiter.allow("2001:db8:1:1::1", "c@example.com")).isTrue();
        assertThat(limiter.allow("2001:db8:1:1::2", "d@example.com")).isTrue();
        assertThat(limiter.allow("2001:db8:1:1::3", "e@example.com")).isFalse();
        assertThat(limiter.allow("198.51.100.9", "e@example.com")).isTrue();
        // 상한 5건이 찼다
        assertThat(limiter.allow("198.51.100.10", "f@example.com")).isFalse();

        // 다음 시간 창에서 IP 별 횟수도 처음부터
        now += HOUR;
        assertThat(limiter.allow(IP, "g@example.com")).isTrue();
    }

    @Test
    @DisplayName("Redis 실패 중 IP 를 모르는 요청은 서버 안 상한만 본다")
    void redisFailure_unknownIp() {
        when(valueOps.increment(anyString())).thenThrow(new IllegalStateException("redis down"));
        GuestInquiryRateLimiter limiter = fallbackLimiter(1, 2);

        assertThat(limiter.allow(null, "a@example.com")).isTrue();
        assertThat(limiter.allow(null, "b@example.com")).isTrue();
        assertThat(limiter.allow(null, "c@example.com")).isFalse();
    }

    @Test
    @DisplayName("Redis 가 횟수를 주지 않아도(null) 서버 안 상한으로 판단한다")
    void nullCount_usesLocalLimit() {
        when(valueOps.increment(anyString())).thenReturn(null);
        GuestInquiryRateLimiter limiter = fallbackLimiter(OFF, 1);

        assertThat(limiter.allow(IP, EMAIL)).isTrue();
        assertThat(limiter.allow("198.51.100.1", EMAIL)).isFalse();
        verify(redis, never()).expire(anyString(), any(Duration.class));
    }
}
