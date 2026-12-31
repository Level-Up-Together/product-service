package io.pinkspider.leveluptogethermvp.guildservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.enums.GuildExpSourceType;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildAdminInternalService;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-962: 어드민의 추가 정원 저장과 길드 경험치 적립이 <b>같은 길드 행을 서로 다른 트랜잭션에서</b> 고칠 때, 한쪽이 다른 쪽의 값을 옛 값으로 지우지 않는지
 * 본다.
 *
 * <p>길드 행에는 버전 칸이 없다. 엔티티가 모든 칸을 다시 쓰면(Hibernate 기본) 먼저 읽고 나중에 커밋한 쪽이 그사이 커밋된 다른 칸을 옛 값으로 덮는다 — 길드
 * 미션 완료(경험치 적립)는 잦고 어드민 저장은 드물어, 어드민이 정한 추가 정원이 오류 없이 사라질 수 있다. {@code Guild} 는 그래서
 * {@code @DynamicUpdate}(바뀐 칸만 UPDATE)다. Mockito 로는 보이지 않아 실제 트랜잭션 두 개를 엇갈려 확인한다(바깥 트랜잭션이 길드를 읽은 뒤,
 * 안쪽 새 트랜잭션이 먼저 커밋한다).
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("길드 추가 정원 — 엇갈린 트랜잭션 통합 테스트 (LUT-962)")
class GuildExtraMaxMembersConcurrentWriteIntegrationTest {

    private static final String PREFIX = "lut962-tx-";

    @Autowired private GuildAdminInternalService guildAdminInternalService;
    @Autowired private GuildQueryFacade guildQueryFacade;
    @Autowired private GuildRepository guildRepository;
    @Autowired private GuildExperienceHistoryRepository historyRepository;

    @Autowired
    @Qualifier("guildTransactionManager")
    private PlatformTransactionManager guildTransactionManager;

    private TransactionTemplate outer;
    private TransactionTemplate inner;
    private final List<Long> guildIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        outer = new TransactionTemplate(guildTransactionManager);
        inner = new TransactionTemplate(guildTransactionManager);
        inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @AfterEach
    void cleanUp() {
        outer.executeWithoutResult(
                status -> {
                    for (Long guildId : guildIds) {
                        historyRepository.deleteAll(
                                historyRepository
                                        .findByGuildIdOrderByCreatedAtDesc(
                                                guildId, Pageable.unpaged())
                                        .getContent());
                        guildRepository.deleteById(guildId);
                    }
                });
    }

    private Guild saveGuild(String name) {
        Guild guild =
                guildRepository.save(
                        Guild.builder()
                                .name(PREFIX + name)
                                .visibility(GuildVisibility.PUBLIC)
                                .masterId(PREFIX + name + "-master")
                                .categoryId(1L)
                                .build());
        guildIds.add(guild.getId());
        return guild;
    }

    private void addExperience(Guild guild) {
        guildQueryFacade.addGuildExperience(
                guild.getId(),
                10,
                GuildExpSourceType.ADMIN_GRANT,
                null,
                guild.getMasterId(),
                PREFIX + "exp");
    }

    @Test
    @DisplayName("경험치 적립이 길드를 읽은 뒤 어드민이 추가 정원을 저장해도, 적립이 커밋하며 추가 정원·정원을 옛 값으로 되돌리지 않는다")
    void experienceAccrualDoesNotRevertExtraMaxMembers() {
        Guild guild = saveGuild("exp-after-admin");
        Long guildId = guild.getId();

        outer.executeWithoutResult(
                status -> {
                    // 적립 트랜잭션이 길드를 먼저 읽는다 (추가 정원 0, 정원 10)
                    guildRepository.findById(guildId).orElseThrow();
                    // 그사이 어드민이 추가 정원 40 을 저장하고 커밋한다
                    inner.executeWithoutResult(
                            s -> guildAdminInternalService.updateExtraMaxMembers(guildId, 40));
                    // 적립은 먼저 읽어 둔 옛 길드에 경험치를 더하고 레벨·정원을 다시 계산한 뒤 커밋한다
                    addExperience(guild);
                });

        Guild saved = guildRepository.findById(guildId).orElseThrow();
        assertThat(saved.getTotalExp()).isEqualTo(10);
        assertThat(saved.getExtraMaxMembers()).isEqualTo(40);
        assertThat(saved.getMaxMembers())
                .isEqualTo(Guild.maxMembersFor(saved.getCurrentLevel(), 40));
    }

    @Test
    @DisplayName("어드민 저장이 길드를 읽은 뒤 경험치가 적립돼도, 어드민 저장이 커밋하며 그 경험치를 옛 값으로 되돌리지 않는다")
    void adminSaveDoesNotRevertExperience() {
        Guild guild = saveGuild("admin-after-exp");
        Long guildId = guild.getId();

        outer.executeWithoutResult(
                status -> {
                    // 어드민 저장 트랜잭션이 길드를 먼저 읽는다 (경험치 0)
                    guildRepository.findById(guildId).orElseThrow();
                    // 그사이 길드 경험치가 적립되고 커밋된다
                    inner.executeWithoutResult(s -> addExperience(guild));
                    // 어드민 저장은 먼저 읽어 둔 옛 길드에 추가 정원을 넣고 커밋한다
                    guildAdminInternalService.updateExtraMaxMembers(guildId, 40);
                });

        Guild saved = guildRepository.findById(guildId).orElseThrow();
        assertThat(saved.getTotalExp()).isEqualTo(10);
        assertThat(saved.getCurrentExp()).isEqualTo(10);
        assertThat(saved.getExtraMaxMembers()).isEqualTo(40);
        assertThat(saved.getMaxMembers())
                .isEqualTo(Guild.maxMembersFor(saved.getCurrentLevel(), 40));
    }
}
