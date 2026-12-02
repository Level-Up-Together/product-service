package io.pinkspider.leveluptogethermvp.guildservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-877: 나의 미션의 길드별 묶음 순서로 쓰는 JPQL({@code
 * GuildMemberRepository.findActiveGuildIdsByUserIdOrderByJoined}) 검증 — 가입한 순서, 활성 멤버·활성 길드만.
 *
 * <p>조건·정렬이 JPQL 안에 있어 Mockito 단위 테스트로는 검증되지 않는다. 실제 SQL 실행 결과를 H2 로 확인한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "guildTransactionManager")
class GuildJoinedOrderQueryIntegrationTest {

    private static final String PREFIX = "lut877-";
    private static final String USER = PREFIX + "user";

    @Autowired private GuildRepository guildRepository;
    @Autowired private GuildMemberRepository guildMemberRepository;

    private Guild saveGuild(String name) {
        return guildRepository.save(
                Guild.builder()
                        .name(PREFIX + name)
                        .visibility(GuildVisibility.PUBLIC)
                        .masterId(PREFIX + "master-" + name)
                        .categoryId(1L)
                        .build());
    }

    private GuildMember join(Guild guild, String userId, LocalDateTime joinedAt) {
        return guildMemberRepository.save(
                GuildMember.builder().guild(guild).userId(userId).joinedAt(joinedAt).build());
    }

    @Test
    @DisplayName("가입한 순서대로(먼저 가입한 길드가 앞) 길드 ID 를 준다 — 길드를 만든 순서와 무관하다")
    void ordersByJoinedAt() {
        Guild first = saveGuild("first-created");
        Guild second = saveGuild("second-created");
        Guild third = saveGuild("third-created");
        LocalDateTime base = LocalDateTime.of(2026, 12, 1, 10, 0);
        join(first, USER, base.plusDays(2));
        join(second, USER, base);
        join(third, USER, base.plusDays(1));
        join(first, PREFIX + "someone-else", base.minusDays(5));

        assertThat(guildMemberRepository.findActiveGuildIdsByUserIdOrderByJoined(USER))
                .containsExactly(second.getId(), third.getId(), first.getId());
    }

    @Test
    @DisplayName("탈퇴한 길드와 해체된 길드는 빠진다")
    void excludesLeftAndDissolved() {
        Guild active = saveGuild("active");
        Guild left = saveGuild("left");
        Guild dissolved = saveGuild("dissolved");
        LocalDateTime base = LocalDateTime.of(2026, 12, 1, 10, 0);
        join(active, USER, base.plusHours(3));
        join(left, USER, base).leave();
        join(dissolved, USER, base.plusHours(1));
        dissolved.deactivate();
        guildRepository.flush();
        guildMemberRepository.flush();

        assertThat(guildMemberRepository.findActiveGuildIdsByUserIdOrderByJoined(USER))
                .containsExactly(active.getId());
    }
}
