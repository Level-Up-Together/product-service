package io.pinkspider.leveluptogethermvp.supportservice.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * 비로그인 문의 접수의 횟수 제한(Redis, 운영 2대 공유). 로그인 없이 열린 쓰기 경로라 같은 IP·같은 이메일이 1시간·하루에 접수할 수 있는 수를 막는다.
 *
 * <p>시간 창은 고정 창이다(시각을 창 길이로 나눈 번호가 키에 들어간다). 이메일은 키에 원문을 두지 않고 SHA-256 앞 32자리만 쓴다. IP 를 모르면 IP 제한은
 * 건너뛰고, Redis 장애 때는 통과시킨다(탑 방문객 제한과 같은 정책 — 문의 창구가 Redis 때문에 닫히지 않게).
 */
@Slf4j
@Component
public class GuestInquiryRateLimiter {

    static final String IP_PREFIX = "support:guest-inquiry:ip:";
    static final String EMAIL_PREFIX = "support:guest-inquiry:email:";

    private static final long HOUR_MILLIS = Duration.ofHours(1).toMillis();
    private static final long DAY_MILLIS = Duration.ofDays(1).toMillis();

    private final StringRedisTemplate redis;
    private final int ipPerHour;
    private final int ipPerDay;
    private final int emailPerHour;
    private final int emailPerDay;
    private final LongSupplier clock;

    @Autowired
    public GuestInquiryRateLimiter(
            StringRedisTemplate redis,
            @Value("${app.support.guest-inquiry.ip-per-hour:5}") int ipPerHour,
            @Value("${app.support.guest-inquiry.ip-per-day:20}") int ipPerDay,
            @Value("${app.support.guest-inquiry.email-per-hour:3}") int emailPerHour,
            @Value("${app.support.guest-inquiry.email-per-day:10}") int emailPerDay) {
        this(redis, ipPerHour, ipPerDay, emailPerHour, emailPerDay, System::currentTimeMillis);
    }

    GuestInquiryRateLimiter(
            StringRedisTemplate redis,
            int ipPerHour,
            int ipPerDay,
            int emailPerHour,
            int emailPerDay,
            LongSupplier clock) {
        this.redis = redis;
        this.ipPerHour = ipPerHour;
        this.ipPerDay = ipPerDay;
        this.emailPerHour = emailPerHour;
        this.emailPerDay = emailPerDay;
        this.clock = clock;
    }

    /**
     * 이번 접수를 받아도 되는가. 부를 때마다 횟수를 1 올린다(거절된 요청도 센다 — 계속 두드리면 계속 막힌다).
     *
     * @return 통과하면 true
     */
    public boolean allow(@Nullable String ip, String email) {
        long now = clock.getAsLong();
        try {
            if (ip != null && !ip.isBlank()) {
                if (!within(IP_PREFIX + ip + ":h:", now, HOUR_MILLIS, ipPerHour)
                        || !within(IP_PREFIX + ip + ":d:", now, DAY_MILLIS, ipPerDay)) {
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
            return true;
        } catch (RuntimeException e) {
            log.warn("[guest-inquiry] 접수 제한 Redis 오류 — 통과: {}", e.getMessage());
            return true;
        }
    }

    private boolean within(String prefix, long now, long windowMillis, int limit) {
        String key = prefix + (now / windowMillis);
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, Duration.ofMillis(windowMillis * 2));
        }
        return count == null || count <= limit;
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
