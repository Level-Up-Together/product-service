package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.statsservice.activity.config.UserActivityProperties;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

@DisplayName("AvatarStatsExcludedUsers — 아바타 통계에서 뺄 유저(KPI 와 같은 목록)")
class AvatarStatsExcludedUsersTest {

    @Test
    @DisplayName("빈 목록이면 쿼리에 아무와도 맞지 않는 값 하나를 넘긴다 — NOT IN () 문법 오류를 피한다")
    void emptyListUsesSentinel() {
        AvatarStatsExcludedUsers excluded = new AvatarStatsExcludedUsers();

        assertThat(excluded.sqlValues()).containsExactly(AvatarStatsExcludedUsers.NONE_SENTINEL);
        assertThat(excluded.size()).isZero();
        assertThat(excluded.contains("user-1")).isFalse();
        assertThat(excluded.contains(null)).isFalse();
    }

    @Test
    @DisplayName("목록이 있으면 그 유저들을 그대로 넘긴다")
    void listIsPassedAsIs() {
        AvatarStatsExcludedUsers excluded = new AvatarStatsExcludedUsers();
        excluded.setExcludedUserIds(Set.of("team-1", "qa-1"));

        assertThat(excluded.sqlValues()).containsExactlyInAnyOrder("team-1", "qa-1");
        assertThat(excluded.size()).isEqualTo(2);
        assertThat(excluded.contains("qa-1")).isTrue();
        assertThat(excluded.contains("user-1")).isFalse();
        assertThat(excluded.contains(null)).isFalse();
    }

    @Test
    @DisplayName(
            "KPI 와 같은 설정 키(app.stats.activity.excluded-user-ids)를 읽는다 — 그 키의 다른 값(enabled)은 무시한다")
    void bindsTheSameKeyAsKpi() {
        Map<String, String> config =
                Map.of(
                        "app.stats.activity.enabled", "false",
                        "app.stats.activity.excluded-user-ids", "team-1,qa-1");
        Binder binder = new Binder(new MapConfigurationPropertySource(config));
        String prefix =
                AvatarStatsExcludedUsers.class
                        .getAnnotation(ConfigurationProperties.class)
                        .prefix();

        AvatarStatsExcludedUsers avatar = binder.bind(prefix, AvatarStatsExcludedUsers.class).get();
        UserActivityProperties kpi =
                binder.bind(
                                UserActivityProperties.class
                                        .getAnnotation(ConfigurationProperties.class)
                                        .prefix(),
                                UserActivityProperties.class)
                        .get();

        assertThat(prefix).isEqualTo("app.stats.activity");
        assertThat(avatar.getExcludedUserIds()).containsExactlyInAnyOrder("team-1", "qa-1");
        // 같은 설정에서 KPI 가 읽는 목록과 같다
        assertThat(avatar.getExcludedUserIds()).isEqualTo(kpi.getExcludedUserIds());
    }
}
