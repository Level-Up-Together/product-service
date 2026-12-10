package io.pinkspider.leveluptogethermvp.supportservice.application;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * 비로그인 문의 접수의 횟수 제한(Redis, 운영 2대 공유). 로그인 없이 열린 쓰기 경로라 네 겹으로 막는다. 앞 단계를 통과한 요청만 다음 단계에서 센다.
 *
 * <ol>
 *   <li>같은 IP — 1시간·하루. IPv6 는 앞 64비트(/64)가 같으면 같은 IP 로 센다(한 회선이 뒷자리를 마음대로 바꿀 수 있다).
 *   <li>같은 망 — IPv4 /24, IPv6 /48. 한 곳에서 주소만 바꿔 가며 보내는 경우다. 이 단계가 있어 한 망이 혼자서 4번의 전체 상한을 채우지 못한다.
 *   <li>같은 이메일 — 1시간·하루. 키에 원문을 두지 않고 SHA-256 앞 32자리만 쓴다.
 *   <li>비로그인 접수 전체 — 1시간·하루. 여러 망에 흩어진 주소로 쏟아붓는 경우의 차단기다. 넘으면 그 창 동안 비로그인 창구 전체가 닫힌다(로그인 접수는 그대로).
 *       창구가 잠시 닫히는 쪽과 어드민 문의함·DB 가 끝없이 차는 쪽 중 앞쪽을 골랐다 — 그래서 평소 접수량(하루 몇 건)보다 훨씬 크게 잡는다.
 * </ol>
 *
 * <p>시간 창은 고정 창이다(시각을 창 길이로 나눈 번호가 키에 들어간다). IP 를 모르면 IP·망 제한은 건너뛴다.
 *
 * <p>Redis 가 실패하면 무제한으로 열지 않는다 — 이 서버 안에서만 세는 따로 둔 작은 상한({@code fallback-per-hour})으로 받고, 그 안에서도 같은
 * IP 는 1번의 1시간 한도까지만 쓴다(한 사람이 그 몫을 다 쓰지 못하게). 문의 창구는 열어 두되 그 틈에 쏟아붓지 못하게.
 */
@Slf4j
@Component
public class GuestInquiryRateLimiter {

    static final String IP_PREFIX = "support:guest-inquiry:ip:";
    static final String NETWORK_PREFIX = "support:guest-inquiry:net:";
    static final String EMAIL_PREFIX = "support:guest-inquiry:email:";
    static final String TOTAL_PREFIX = "support:guest-inquiry:total";

    private static final long HOUR_MILLIS = Duration.ofHours(1).toMillis();
    private static final long DAY_MILLIS = Duration.ofDays(1).toMillis();

    /** IPv6 리터럴 모양(16진수·콜론·점) — 이 모양일 때만 주소로 풀어 본다(이름 조회가 일어나지 않게). */
    private static final Pattern IPV6_LITERAL = Pattern.compile("^[0-9A-Fa-f:.]{2,45}$");

    private static final Pattern IPV4_LITERAL =
            Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");

    private static final int MAX_RAW_IP_KEY_LENGTH = 64;

    /** 단계별 한도. */
    record Limits(
            int ipPerHour,
            int ipPerDay,
            int networkPerHour,
            int networkPerDay,
            int emailPerHour,
            int emailPerDay,
            int totalPerHour,
            int totalPerDay,
            int fallbackPerHour) {}

    /**
     * 횟수를 셀 IP 단위 — {@code address} 는 IP(IPv6 는 /64), {@code network} 는 망(IPv4 /24·IPv6 /48, 모르면
     * null).
     */
    record IpScope(String address, @Nullable String network) {}

    private final StringRedisTemplate redis;
    private final Limits limits;
    private final LongSupplier clock;

    /** Redis 실패 때만 쓰는 이 서버 안의 횟수 — 시간 창 번호, 그 창에 받은 수, IP 별로 받은 수 */
    private long fallbackWindow = -1;

    private int fallbackCount;

    /** 받은 요청의 IP 만 넣으므로 크기는 {@code fallbackPerHour} 를 넘지 않는다. */
    private final Map<String, Integer> fallbackPerIp = new HashMap<>();

    @Autowired
    public GuestInquiryRateLimiter(
            StringRedisTemplate redis,
            @Value("${app.support.guest-inquiry.ip-per-hour:5}") int ipPerHour,
            @Value("${app.support.guest-inquiry.ip-per-day:20}") int ipPerDay,
            @Value("${app.support.guest-inquiry.network-per-hour:15}") int networkPerHour,
            @Value("${app.support.guest-inquiry.network-per-day:60}") int networkPerDay,
            @Value("${app.support.guest-inquiry.email-per-hour:3}") int emailPerHour,
            @Value("${app.support.guest-inquiry.email-per-day:10}") int emailPerDay,
            @Value("${app.support.guest-inquiry.total-per-hour:300}") int totalPerHour,
            @Value("${app.support.guest-inquiry.total-per-day:1500}") int totalPerDay,
            @Value("${app.support.guest-inquiry.fallback-per-hour:30}") int fallbackPerHour) {
        this(
                redis,
                new Limits(
                        ipPerHour,
                        ipPerDay,
                        networkPerHour,
                        networkPerDay,
                        emailPerHour,
                        emailPerDay,
                        totalPerHour,
                        totalPerDay,
                        fallbackPerHour),
                System::currentTimeMillis);
    }

    GuestInquiryRateLimiter(StringRedisTemplate redis, Limits limits, LongSupplier clock) {
        this.redis = redis;
        this.limits = limits;
        this.clock = clock;
    }

    /**
     * 이번 접수를 받아도 되는가. 부를 때마다 횟수를 1 올린다(거절된 요청도 그 단계까지는 센다 — 계속 두드리면 계속 막힌다).
     *
     * @return 통과하면 true
     */
    public boolean allow(@Nullable String ip, String email) {
        long now = clock.getAsLong();
        IpScope scope = ip == null || ip.isBlank() ? null : ipScope(ip);
        try {
            if (scope != null) {
                String ipKey = IP_PREFIX + scope.address();
                if (!within(ipKey + ":h:", now, HOUR_MILLIS, limits.ipPerHour())
                        || !within(ipKey + ":d:", now, DAY_MILLIS, limits.ipPerDay())) {
                    log.warn("[guest-inquiry] IP 접수 횟수 초과: ip={}", ip);
                    return false;
                }
                if (scope.network() != null) {
                    String networkKey = NETWORK_PREFIX + scope.network();
                    if (!within(networkKey + ":h:", now, HOUR_MILLIS, limits.networkPerHour())
                            || !within(
                                    networkKey + ":d:", now, DAY_MILLIS, limits.networkPerDay())) {
                        log.warn(
                                "[guest-inquiry] 같은 망 접수 횟수 초과: ip={}, network={}",
                                ip,
                                scope.network());
                        return false;
                    }
                }
            }
            String emailKey = EMAIL_PREFIX + hash(email);
            if (!within(emailKey + ":h:", now, HOUR_MILLIS, limits.emailPerHour())
                    || !within(emailKey + ":d:", now, DAY_MILLIS, limits.emailPerDay())) {
                log.warn("[guest-inquiry] 이메일 접수 횟수 초과: ip={}", ip);
                return false;
            }
            if (!within(TOTAL_PREFIX + ":h:", now, HOUR_MILLIS, limits.totalPerHour())
                    || !within(TOTAL_PREFIX + ":d:", now, DAY_MILLIS, limits.totalPerDay())) {
                // 여러 망에 흩어진 주소로 쏟아붓는 경우다 — 비로그인 창구 전체가 이 창 동안 닫힌다
                log.error("[guest-inquiry] 비로그인 접수 전체 상한 초과 — 창구 닫힘: ip={}", ip);
                return false;
            }
            return true;
        } catch (RuntimeException e) {
            boolean allowed = allowLocally(now, scope == null ? null : scope.address());
            log.warn(
                    "[guest-inquiry] 접수 제한 Redis 오류 — 서버 안 상한으로 판단: allowed={}, {}",
                    allowed,
                    e.getMessage());
            return allowed;
        }
    }

    private boolean within(String prefix, long now, long windowMillis, int limit) {
        String key = prefix + (now / windowMillis);
        Long count = redis.opsForValue().increment(key);
        if (count == null) {
            // 횟수를 받지 못했다 — 센 것으로 볼 수 없으니 Redis 실패와 같게 다룬다
            throw new IllegalStateException("no counter value");
        }
        if (count == 1L) {
            redis.expire(key, Duration.ofMillis(windowMillis * 2));
        }
        return count <= limit;
    }

    /**
     * Redis 없이 이 서버 안에서만 세는 1시간 상한. 받은 요청만 센다 — 상한을 넘은 뒤의 요청과 IP 한도에 걸린 요청은 세지도, IP 표에 넣지도 않는다(주소를
     * 바꿔 가며 두드려도 표가 커지지 않는다).
     */
    private synchronized boolean allowLocally(long now, @Nullable String ipAddress) {
        long window = now / HOUR_MILLIS;
        if (window != fallbackWindow) {
            fallbackWindow = window;
            fallbackCount = 0;
            fallbackPerIp.clear();
        }
        if (fallbackCount >= limits.fallbackPerHour()) {
            return false;
        }
        if (ipAddress != null) {
            int used = fallbackPerIp.getOrDefault(ipAddress, 0);
            if (used >= limits.ipPerHour()) {
                return false;
            }
            fallbackPerIp.put(ipAddress, used + 1);
        }
        fallbackCount++;
        return true;
    }

    /**
     * 횟수를 셀 IP 단위. IPv4 는 주소 그대로 + /24 망, IPv6 는 앞 64비트 + /48 망. IPv4 를 IPv6 로 감싼 주소({@code
     * ::ffff:1.2.3.4})는 IPv4 로 푼다. 주소로 풀 수 없는 값은 원문(길이만 자른다)을 IP 로 쓰고 망은 없다.
     */
    static IpScope ipScope(String ip) {
        String value = ip.trim();
        int zone = value.indexOf('%');
        if (zone >= 0) {
            value = value.substring(0, zone);
        }
        if (value.indexOf(':') >= 0 && IPV6_LITERAL.matcher(value).matches()) {
            try {
                InetAddress address = InetAddress.getByName(value);
                byte[] bytes = address.getAddress();
                if (bytes.length == 16) {
                    HexFormat hex = HexFormat.of();
                    return new IpScope(
                            hex.formatHex(bytes, 0, 8) + "/64", hex.formatHex(bytes, 0, 6) + "/48");
                }
                value = address.getHostAddress();
            } catch (UnknownHostException | RuntimeException e) {
                // 주소 모양이 아니다 — 아래에서 원문을 쓴다
            }
        }
        Matcher ipv4 = IPV4_LITERAL.matcher(value);
        if (ipv4.matches()) {
            return new IpScope(
                    value, ipv4.group(1) + "." + ipv4.group(2) + "." + ipv4.group(3) + ".0/24");
        }
        return new IpScope(
                value.length() > MAX_RAW_IP_KEY_LENGTH
                        ? value.substring(0, MAX_RAW_IP_KEY_LENGTH)
                        : value,
                null);
    }

    /** 대소문자·앞뒤 공백만 다른 주소는 같은 주소로 센다. */
    static String hash(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(normalized.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
