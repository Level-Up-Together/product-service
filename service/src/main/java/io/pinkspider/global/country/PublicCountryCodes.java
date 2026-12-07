package io.pinkspider.global.country;

import io.pinkspider.global.facade.UserQueryFacade;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.Nullable;

/**
 * LUT-905: 닉네임 옆 국기 — 응답에 실을 <b>공개</b> 국가 코드 묶음(유저 ID → ISO alpha-2). 국기 표시를 켠 유저만 값이 있고 숨긴 유저는
 * {@link #of} 가 null 을 돌려준다.
 *
 * <p>채팅·DM·길드 글·미션 댓글처럼 작성자가 여럿인 목록은 응답을 만든 뒤 작성자 ID 를 모아 {@link #load} 로 한 번에 읽는다(쿼리 1번, 큰 표에 스냅샷
 * 컬럼을 두지 않는다 — 설정을 바꾸면 다음 조회부터 바로 반영된다). 국기는 꾸밈 데이터라 조회가 실패해도 목록은 국기 없이 내려간다.
 */
@Slf4j
public final class PublicCountryCodes {

    private static final PublicCountryCodes EMPTY = new PublicCountryCodes(Map.of());

    private final Map<String, String> codes;

    private PublicCountryCodes(Map<String, String> codes) {
        this.codes = codes;
    }

    /** 국기 없음 — 조회할 유저가 없을 때 */
    public static PublicCountryCodes empty() {
        return EMPTY;
    }

    /**
     * 유저 ID 들의 공개 국가를 한 번에 읽는다. null ID 는 건너뛰고, 남는 ID 가 없으면 조회하지 않는다. 조회가 실패하면 warn 로그를 남기고 국기 없이
     * 돌려준다.
     */
    public static PublicCountryCodes load(
            UserQueryFacade userQueryFacade, @Nullable Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return EMPTY;
        }
        Set<String> ids =
                userIds.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
        if (ids.isEmpty()) {
            return EMPTY;
        }
        try {
            Map<String, String> loaded = userQueryFacade.getPublicCountryCodes(ids);
            return loaded == null || loaded.isEmpty() ? EMPTY : new PublicCountryCodes(loaded);
        } catch (RuntimeException e) {
            log.warn("공개 국가 조회 실패 — 국기 없이 응답: count={}, error={}", ids.size(), e.getMessage());
            return EMPTY;
        }
    }

    /** 한 명의 공개 국가 — {@link #load} 와 같은 경로(실패하면 null) */
    @Nullable
    public static String loadOne(UserQueryFacade userQueryFacade, @Nullable String userId) {
        if (userId == null) {
            return null;
        }
        return load(userQueryFacade, Set.of(userId)).of(userId);
    }

    /** 그 유저의 공개 국가 — 숨겼거나 모르는 유저·null 이면 null */
    @Nullable
    public String of(@Nullable String userId) {
        return userId == null ? null : codes.get(userId);
    }
}
