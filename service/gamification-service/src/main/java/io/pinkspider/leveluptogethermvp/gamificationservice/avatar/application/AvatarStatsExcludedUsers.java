package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 아바타 통계에서 뺄 유저 — <b>KPI 와 같은 목록</b>이다(팀원·운영자·QA 계정). 설정 {@code
 * app.stats.activity.excluded-user-ids}(config-repository, 환경별)를 KPI(statsservice 의 {@code
 * UserActivityProperties})와 같은 키로 읽는다 — 다른 서비스의 빈을 주입하지 않으려고 같은 키를 읽는 작은 설정 클래스를 따로 뒀다. 목록을 바꾸면 재기동
 * 뒤부터 반영된다(통계는 요청 때 집계하므로 다시 계산할 것은 없다).
 *
 * <p>쿼리에는 {@code NOT IN (:excluded)} 로 넘긴다. 빈 목록은 {@code NOT IN ()} 이 돼 문법 오류가 나므로, 비어 있으면 어떤 유저 ID
 * 와도 맞지 않는 값 하나를 넘긴다(KPI 의 {@code ExcludedUsers.sqlValues} 와 같은 방식).
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.stats.activity")
public class AvatarStatsExcludedUsers {

    static final String NONE_SENTINEL = "__none__";

    /** 통계에서 뺄 유저 ID */
    private Set<String> excludedUserIds = new HashSet<>();

    public boolean contains(String userId) {
        return userId != null && excludedUserIds.contains(userId);
    }

    /** 뺄 유저 수 */
    public int size() {
        return excludedUserIds.size();
    }

    /** {@code NOT IN (:excluded)} 에 그대로 넘길 값 — 비면 아무와도 맞지 않는 값 하나 */
    public Collection<String> sqlValues() {
        return excludedUserIds.isEmpty() ? List.of(NONE_SENTINEL) : excludedUserIds;
    }
}
