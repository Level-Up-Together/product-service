package io.pinkspider.leveluptogethermvp.supportservice.application;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * 비로그인 문의 접수의 횟수 제한(Redis, 운영 2대 공유). 로그인 없이 열린 쓰기 경로라 세 겹으로 막는다.
 *
 * <ol>
 *   <li>같은 IP — 1시간·하루. IPv6 는 앞 64비트(/64)가 같으면 같은 IP 로 센다(한 회선이 뒷자리를 마음대로 바꿀 수 있다).
 *   <li>같은 이메일 — 1시간·하루. 키에 원문을 두지 않고 SHA-256 앞 32자리만 쓴다.
 *   <li>비로그인 접수 전체 — 1시간·하루. IP 와 이메일을 둘 다 바꿔 가며 보내는 경우의 마지막 상한이다. 앞의 두 제한을 통과한 요청만 센다(한 IP 가 두드려서
 *       전체 상한을 소진시키지 못하게).
 * </ol>
 *
 * <p>시간 창은 고정 창이다(시각을 창 길이로 나눈 번호가 키에 들어간다). IP 를 모르면 IP 제한은 건너뛴다. Redis 가 실패하면 무제한으로 열지 않고 이 서버
 * 안에서만 세는 작은 상한(1시간 전체 상한과 같은 수)으로 받는다 — 문의 창구는 열어 두되 그 틈에 쏟아붓지 못하게.
 */
@Slf4j
@Component
public class GuestInquiryRateLimiter {

    static final String IP_PREFIX = "support:guest-inquiry:ip:";
    static final String EMAIL_PREFIX = "support:guest-inquiry:email:";
    static final String TOTAL_PREFIX = "support:guest-inquiry:total";

    private static final long HOUR_MILLIS = Duration.ofHours(1).toMillis();
    private static final long DAY_MILLIS = Duration.ofDays(1).toMillis();

    /** IPv6 리터럴 모양(16진수·콜론·점) — 이 모양일 때만 주소로 풀어 본다(이름 조회가 일어나지 않게). */
    private static final Pattern IPV6_LITERAL = Pattern.compile("^[0-9A-Fa-f:.]{2,45}$");

    private static final int MAX_RAW_IP_KEY_LENGTH = 64;

    private final StringRedisTemplate redis;
    private final int ipPerHour;
    private final int ipPerDay;
    private final int emailPerHour;
    private final int emailPerDay;
    private final int totalPerHour;
    private final int totalPerDay;
    private final LongSupplier clock;

    /** Redis 실패 때만 쓰는 이 서버 안의 횟수 — 시간 창 번호와 그 창의 횟수 */
    private long fallbackWindow = -1;

    private int fallbackCount;

    @Autowired
    public GuestInquiryRateLimiter(
            StringRedisTemplate redis,
            @Value("${app.support.guest-inquiry.ip-per-hour:5}") int ipPerHour,
            @Value("${app.support.guest-inquiry.ip-per-day:20}") int ipPerDay,
            @Value("${app.support.guest-inquiry.email-per-hour:3}") int emailPerHour,
            @Value("${app.support.guest-inquiry.email-per-day:10}") int emailPerDay,
            @Value("${app.support.guest-inquiry.total-per-hour:60}") int totalPerHour,
            @Value("${app.support.guest-inquiry.total-per-day:300}") int totalPerDay) {
        this(
                redis,
                ipPerHour,
                ipPerDay,
                emailPerHour,
                emailPerDay,
                totalPerHour,
                totalPerDay,
                System::currentTimeMillis);
    }

    GuestInquiryRateLimiter(
            StringRedisTemplate redis,
            int ipPerHour,
            int ipPerDay,
            int emailPerHour,
            int emailPerDay,
            int totalPerHour,
            int totalPerDay,
            LongSupplier clock) {
        this.redis = redis;
        this.ipPerHour = ipPerHour;
        this.ipPerDay = ipPerDay;
        this.emailPerHour = emailPerHour;
        this.emailPerDay = emailPerDay;
        this.totalPerHour = totalPerHour;
        this.totalPerDay = totalPerDay;
        this.clock = clock;
    }

    /**
     * 이번 접수를 받아도 되는가. 부를 때마다 횟수를 1 올린다(거절된 요청도 그 단계까지는 센다 — 계속 두드리면 계속 막힌다).
     *
     * @return 통과하면 true
     */
    public boolean allow(@Nullable String ip, String email) {
        long now = clock.getAsLong();
        try {
            if (ip != null && !ip.isBlank()) {
                String ipKey = IP_PREFIX + ipKey(ip);
                if (!within(ipKey + ":h:", now, HOUR_MILLIS, ipPerHour)
                        || !within(ipKey + ":d:", now, DAY_MILLIS, ipPerDay)) {
                    log.warn("[guest-inquiry] IP 접수 횟수 초과: ip={}", ip);
                    return false;
                }
            }
            String emailKey = EMAIL_PREFIX + hash(email);
            if (!within(emailKey + ":h:", now, HOUR_MILLIS, emailPerHour)
                    || !within(emailKey + ":d:", now, DAY_MILLIS, emailPerDay)) {
                log.warn("[guest-inquiry] 이메일 접수 횟수 초과: ip={}", ip);
                return false;
            }
            if (!within(TOTAL_PREFIX + ":h:", now, HOUR_MILLIS, totalPerHour)
                    || !within(TOTAL_PREFIX + ":d:", now, DAY_MILLIS, totalPerDay)) {
                // 여러 IP·이메일로 나눠 보내는 경우다 — 비로그인 창구 전체가 잠시 닫힌다
                log.warn("[guest-inquiry] 비로그인 접수 전체 상한 초과: ip={}", ip);
                return false;
            }
            return true;
        } catch (RuntimeException e) {
            boolean allowed = allowLocally(now);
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

    /** Redis 없이 이 서버 안에서만 세는 1시간 상한. */
    private synchronized boolean allowLocally(long now) {
        long window = now / HOUR_MILLIS;
        if (window != fallbackWindow) {
            fallbackWindow = window;
            fallbackCount = 0;
        }
        fallbackCount++;
        return fallbackCount <= totalPerHour;
    }

    /**
     * 횟수를 셀 IP 단위. IPv4 는 주소 그대로, IPv6 는 앞 64비트. IPv4 를 IPv6 로 감싼 주소({@code ::ffff:1.2.3.4})는 IPv4
     * 로 푼다. 주소로 풀 수 없는 값은 그대로(길이만 자른다) 쓴다.
     */
    static String ipKey(String ip) {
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
                    return HexFormat.of().formatHex(bytes, 0, 8) + "/64";
                }
                return address.getHostAddress();
            } catch (UnknownHostException | RuntimeException e) {
                // 주소 모양이 아니다 — 아래에서 원문을 쓴다
            }
        }
        return value.length() > MAX_RAW_IP_KEY_LENGTH
                ? value.substring(0, MAX_RAW_IP_KEY_LENGTH)
                : value;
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
