package io.pinkspider.leveluptogethermvp.guildservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.global.enums.GuildExpSourceType;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildAdminInternalService;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMemberService;
import io.pinkspider.leveluptogethermvp.guildservice.application.exception.GuildCapacityException;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildAdminResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-962: 길드 추가 정원을 실제 DB(H2)와 실제 빈으로 확인한다 — 어드민이 추가 정원을 정하면 {@code guild.extra_max_members} 와
 * {@code guild.max_members} 가 함께 저장되고, 가입 정원 검사(저장된 {@code max_members} 를 읽는다)가 그만큼 열리며, 그 뒤의 길드
 * 경험치 적립(레벨 재판정)이 추가 정원을 지우지 않는다.
 *
 * <p>Mockito 단위 테스트는 엔티티 객체만 본다. 새 칸이 실제로 저장·재조회되는지, 어드민 서비스·가입·경험치 적립이 같은 행을 차례로 고쳐도 값이 남는지는 여기서
 * 본다. 테스트 트랜잭션은 끝에 되돌린다(가입 이벤트의 커밋 뒤 리스너는 돌지 않는다).
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional(transactionManager = "guildTransactionManager")
@DisplayName("길드 추가 정원 통합 테스트 (LUT-962)")
class GuildExtraMaxMembersFlowIntegrationTest {

    private static final String PREFIX = "lut962-";

    @Autowired private GuildAdminInternalService guildAdminInternalService;
    @Autowired private GuildMemberService guildMemberService;
    @Autowired private GuildQueryFacade guildQueryFacade;
    @Autowired private GuildRepository guildRepository;
    @Autowired private GuildMemberRepository guildMemberRepository;

    @PersistenceContext(unitName = "guild")
    private EntityManager entityManager;

    /** 공개·바로 가입 길드를 만들고 마스터를 포함해 {@code members} 명을 채운다 */
    private Guild guildWithMembers(String name, int members) {
        Guild guild =
                guildRepository.save(
                        Guild.builder()
                                .name(PREFIX + name)
                                .visibility(GuildVisibility.PUBLIC)
                                .joinType(GuildJoinType.OPEN)
                                .masterId(PREFIX + name + "-master")
                                .categoryId(1L)
                                .build());
        LocalDateTime joinedAt = LocalDateTime.of(2026, 12, 1, 10, 0);
        guildMemberRepository.save(
                GuildMember.builder()
                        .guild(guild)
                        .userId(guild.getMasterId())
                        .role(GuildMemberRole.MASTER)
                        .joinedAt(joinedAt)
                        .build());
        for (int i = 1; i < members; i++) {
            guildMemberRepository.save(
                    GuildMember.builder()
                            .guild(guild)
                            .userId(PREFIX + name + "-member-" + i)
                            .joinedAt(joinedAt.plusMinutes(i))
                            .build());
        }
        flushAndClear();
        return guild;
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private Guild reload(Long guildId) {
        flushAndClear();
        return guildRepository.findById(guildId).orElseThrow();
    }

    private void join(Guild guild, String suffix) {
        guildMemberService.requestJoin(guild.getId(), PREFIX + suffix, null);
    }

    /** 정원이 차서 가입이 막힌다 — 400 040104 (예전엔 한국어 문구를 박은 {@code IllegalStateException} 이었다) */
    private static void assertGuildFull(ThrowingCallable join) {
        assertThatThrownBy(join)
                .isInstanceOfSatisfying(
                        GuildCapacityException.class,
                        e -> {
                            assertThat(e.getCode()).isEqualTo(GuildCapacityException.GUILD_FULL);
                            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                        });
    }

    @Test
    @DisplayName("새 길드는 추가 정원 0 으로 저장된다 — 정원은 레벨 정원 그대로")
    void newGuildHasNoExtra() {
        Guild guild = guildWithMembers("plain", 1);

        Guild saved = reload(guild.getId());

        assertThat(saved.getExtraMaxMembers()).isZero();
        assertThat(saved.getMaxMembers()).isEqualTo(10);
    }

    @Test
    @DisplayName("추가 정원을 정하면 정원이 그만큼 늘어 가입이 되고, 늘어난 정원이 차면 다시 막힌다")
    void extraMaxMembersOpensJoin() {
        Guild guild = guildWithMembers("crew", 10); // 레벨 1 정원 10 — 가득 참
        Long guildId = guild.getId();
        assertGuildFull(() -> join(guild, "crew-joiner-0"));

        GuildAdminResponse response = guildAdminInternalService.updateExtraMaxMembers(guildId, 2);

        assertThat(response.maxMembers()).isEqualTo(12);
        assertThat(response.extraMaxMembers()).isEqualTo(2);
        assertThat(response.levelMaxMembers()).isEqualTo(10);
        assertThat(response.currentMemberCount()).isEqualTo(10);
        Guild saved = reload(guildId);
        assertThat(saved.getExtraMaxMembers()).isEqualTo(2);
        assertThat(saved.getMaxMembers()).isEqualTo(12);

        join(guild, "crew-joiner-1");
        join(guild, "crew-joiner-2");
        flushAndClear();
        assertThat(guildMemberRepository.countActiveMembers(guildId)).isEqualTo(12);
        assertGuildFull(() -> join(guild, "crew-joiner-3"));
        assertThat(guildMemberRepository.countActiveMembers(guildId)).isEqualTo(12);
    }

    @Test
    @DisplayName("정원이 지금 길드원 수보다 작아지는 값은 거절하고 저장된 값을 바꾸지 않는다 — 길드원 수와 같아지는 값까지는 받는다")
    void rejectsBelowMemberCount() {
        Guild guild = guildWithMembers("shrink", 10);
        Long guildId = guild.getId();
        guildAdminInternalService.updateExtraMaxMembers(guildId, 5);
        join(guild, "shrink-joiner-1");
        join(guild, "shrink-joiner-2"); // 길드원 12, 정원 15
        flushAndClear();

        assertThatThrownBy(() -> guildAdminInternalService.updateExtraMaxMembers(guildId, 1))
                .isInstanceOfSatisfying(
                        GuildCapacityException.class,
                        e -> {
                            assertThat(e.getCode())
                                    .isEqualTo(GuildCapacityException.BELOW_MEMBER_COUNT);
                            assertThat(e.getMessageArgs()).containsExactly("12", "11", "2");
                        });
        Guild unchanged = reload(guildId);
        assertThat(unchanged.getExtraMaxMembers()).isEqualTo(5);
        assertThat(unchanged.getMaxMembers()).isEqualTo(15);

        guildAdminInternalService.updateExtraMaxMembers(guildId, 2); // 정원 12 = 길드원 12

        Guild shrunk = reload(guildId);
        assertThat(shrunk.getExtraMaxMembers()).isEqualTo(2);
        assertThat(shrunk.getMaxMembers()).isEqualTo(12);
    }

    @Test
    @DisplayName("길드 경험치 적립(레벨 재판정)이 추가 정원을 지우지 않는다 — 정원은 지금 레벨 정원 + 추가 정원으로 남는다")
    void experienceAccrualKeepsExtra() {
        Guild guild = guildWithMembers("exp", 3);
        Long guildId = guild.getId();
        guildAdminInternalService.updateExtraMaxMembers(guildId, 40);
        flushAndClear();

        // 미션 완료 Saga 가 부르는 것과 같은 파사드 경로. 적립할 때마다 레벨을 다시 판정하고 정원을 다시 계산한다
        guildQueryFacade.addGuildExperience(
                guildId,
                10,
                GuildExpSourceType.ADMIN_GRANT,
                null,
                guild.getMasterId(),
                PREFIX + "exp");

        Guild saved = reload(guildId);
        assertThat(saved.getTotalExp()).isEqualTo(10);
        assertThat(saved.getExtraMaxMembers()).isEqualTo(40);
        // 레벨 설정은 테스트 밖(캐시)에서 올 수 있어 레벨을 고정하지 않는다 — 어느 레벨이든 정원 = 그 레벨 정원 + 추가 정원
        assertThat(saved.getMaxMembers())
                .isEqualTo(Guild.maxMembersFor(saved.getCurrentLevel(), 40));
        assertThat(saved.getMaxMembers()).isGreaterThanOrEqualTo(50);
    }
}
