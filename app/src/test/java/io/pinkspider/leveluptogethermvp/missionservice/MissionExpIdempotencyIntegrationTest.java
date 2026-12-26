package io.pinkspider.leveluptogethermvp.missionservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.global.enums.GuildExpSourceType;
import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.dto.UserExperienceDto;
import io.pinkspider.global.messaging.producer.AppPushMessageProducer;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.ExperienceHistory;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.ExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildExperienceHistory;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMemberRole;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionExecutionCancelService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionExecutionService;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionExecutionCancelResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionExecutionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionExecutionMode;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus;
import io.pinkspider.leveluptogethermvp.missionservice.domain.policy.MissionExpPolicy;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.DailyMissionInstanceRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionExecutionRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionParticipantRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import io.pinkspider.leveluptogethermvp.missionservice.saga.MissionGrantKeys;
import io.pinkspider.leveluptogethermvp.missionservice.saga.steps.UpdateParticipantProgressStep;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.notificationservice.realtime.NotificationRealtimePublisher;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 미션 완료가 주는 지급(유저 경험치 · 체크 일일 마일스톤 보너스 · 길드 경험치)의 멱등 키를 실제 DB 로 확인한다.
 *
 * <p>확인하는 것은 세 가지다. ① 같은 키로 두 번 지급해도 이력 행은 하나이고 경험치는 한 번만 오른다. ② 지급을 되돌리면(완료 Saga 보상 · 완료한 수행 취소)
 * 키가 "사용 끝"으로 바뀌어, 같은 수행을 다시 완료할 때 다시 지급된다. ③ 지급은 커밋됐는데 그 뒤의 처리가 끊긴 경우, 다시 완료해도 경험치가 두 번 오르지 않는다.
 *
 * <p>지급은 gamification · guild DB 에, 수행은 mission DB 에 따로 커밋된다. 유니크 인덱스와 "키를 바꾸는 UPDATE" 는 쿼리 안에 있어
 * 가짜 저장소로는 검증되지 않는다. 그래서 테스트에 트랜잭션을 걸지 않고, 호출이 끝난 뒤 저장된 값을 다시 읽는다.
 *
 * <p>운영의 유니크 인덱스는 NULL 을 뺀 부분 인덱스(Flyway)이고 여기(H2)는 엔티티 선언으로 만든 일반 유니크 인덱스다. 두 DB 모두 NULL 은 여러 행에
 * 있어도 된다. 부분 인덱스 SQL 자체는 로컬 PostgreSQL 리허설로 확인한다.
 *
 * <p>경험치는 레벨이 오르지 않는 범위(30 이하)로만 준다. 그래도 알림이 만들어지면 공용 Redis 로 나가지 않게, 푸시 적재 · 실시간 발행은 테스트 동안 가짜로 바꿔
 * 끼운다({@code MissionCompletionLevelUpIntegrationTest} 와 같은 방식).
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("미션 완료 지급의 멱등 키 통합 테스트")
class MissionExpIdempotencyIntegrationTest {

    private static final String PREFIX = "lut1025-";
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int SIMPLE_EXP = MissionExecutionMode.SIMPLE_EXP;
    private static final int MILESTONE_EXP = MissionExpPolicy.MILESTONE_BONUS_EXP;

    /** 지급이 커밋된 뒤 처리가 끊긴 것을 흉내 낸다 — Saga 는 Exception 만 잡으므로 보상 없이 그대로 빠져나간다 */
    private static final class SimulatedCrash extends Error {
        SimulatedCrash() {
            super("simulated crash after grant");
        }
    }

    /** 테스트 동안 바꿔 끼운 빈 필드 — 끝나면 원래 값으로 되돌린다 */
    private final List<Runnable> restores = new ArrayList<>();

    private LocalDate today;

    @Autowired private GamificationQueryFacade gamificationQueryFacade;
    @Autowired private GuildQueryFacade guildQueryFacade;
    @Autowired private MissionExecutionService executionService;
    @Autowired private MissionExecutionCancelService cancelService;
    @Autowired private UpdateParticipantProgressStep updateParticipantProgressStep;
    @Autowired private UserExperienceService userExperienceService;
    @Autowired private UserExperienceRepository userExperienceRepository;
    @Autowired private ExperienceHistoryRepository experienceHistoryRepository;
    @Autowired private GuildRepository guildRepository;
    @Autowired private GuildMemberRepository guildMemberRepository;
    @Autowired private GuildExperienceHistoryRepository guildExperienceHistoryRepository;
    @Autowired private MissionRepository missionRepository;
    @Autowired private MissionParticipantRepository participantRepository;
    @Autowired private MissionExecutionRepository executionRepository;
    @Autowired private DailyMissionInstanceRepository instanceRepository;
    @Autowired private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(KST);
        Object notificationTarget = AopTestUtils.getTargetObject(notificationService);
        swapField(notificationTarget, "appPushMessageProducer", mock(AppPushMessageProducer.class));
        swapField(
                notificationTarget, "realtimePublisher", mock(NotificationRealtimePublisher.class));
    }

    @AfterEach
    void restoreBeans() {
        restores.forEach(Runnable::run);
        restores.clear();
    }

    @Nested
    @DisplayName("유저 경험치 — 같은 키는 한 번만")
    class UserExperienceTest {

        @Test
        @DisplayName("같은 키로 두 번 지급해도 이력 행은 하나이고 경험치는 한 번만 오른다")
        void sameKeyTwice_grantsOnce() {
            String userId = newUserId();
            String key = newKey();

            UserExperienceDto first = grant(userId, 30, key);
            UserExperienceDto second = grant(userId, 30, key);

            assertThat(totalExp(userId)).isEqualTo(30);
            assertThat(rowsWithKey(userId, key)).hasSize(1);
            // 두 번째 호출은 그때 결과를 돌려준다
            assertThat(second.currentLevel()).isEqualTo(first.currentLevel());
            assertThat(second.expDeducted()).isEqualTo(first.expDeducted());
        }

        @Test
        @DisplayName("갚은 누적 마이너스 경험치를 이력에 남기고, 같은 키의 재호출에도 그 값을 돌려준다")
        void recordsExpDeducted() {
            String userId = newUserId();
            String key = newKey();
            setDebt(userId, 20);

            UserExperienceDto first = grant(userId, 30, key);
            UserExperienceDto second = grant(userId, 30, key);

            assertThat(first.expDeducted()).isEqualTo(20);
            assertThat(second.expDeducted()).isEqualTo(20);
            assertThat(totalExp(userId)).isEqualTo(10);
            assertThat(rowsWithKey(userId, key).get(0).getExpDeducted()).isEqualTo(20);
        }

        @Test
        @DisplayName("되돌리면 키가 사용 끝으로 바뀐다 — 두 번 되돌려도 한 번만 빠지고, 같은 키로 다시 지급된다")
        void revert_releasesKey() {
            String userId = newUserId();
            String key = newKey();
            setDebt(userId, 20);
            grant(userId, 30, key);
            Long grantedRowId = rowsWithKey(userId, key).get(0).getId();

            boolean reverted =
                    gamificationQueryFacade.revertExperienceGrant(userId, key, "환수", null);
            boolean again = gamificationQueryFacade.revertExperienceGrant(userId, key, "환수", null);

            assertThat(reverted).isTrue();
            assertThat(again).isFalse();
            // 30 을 주면서 갚았던 마이너스 20 을 다시 마이너스로 돌려놓고, 실제로 오른 10 만 뺀다
            assertThat(totalExp(userId)).isZero();
            assertThat(expDebt(userId)).isEqualTo(20);
            assertThat(rowsWithKey(userId, key)).isEmpty();
            assertThat(experienceHistoryRepository.findById(grantedRowId).orElseThrow())
                    .extracting(ExperienceHistory::getIdempotencyKey)
                    .isEqualTo(key + ":R" + grantedRowId);

            grant(userId, 30, key);

            assertThat(totalExp(userId)).isEqualTo(10);
            assertThat(rowsWithKey(userId, key)).hasSize(1);
        }

        @Test
        @DisplayName("이력 표가 같은 키의 두 번째 행을 받지 않는다 — 키 없는 행(NULL)은 여러 개 있어도 된다")
        void uniqueIndex_rejectsDuplicateKey() {
            String userId = newUserId();
            String key = newKey();
            experienceHistoryRepository.saveAndFlush(historyRow(userId, key));
            experienceHistoryRepository.saveAndFlush(historyRow(userId, null));
            experienceHistoryRepository.saveAndFlush(historyRow(userId, null));

            assertThatThrownBy(
                            () -> experienceHistoryRepository.saveAndFlush(historyRow(userId, key)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Nested
    @DisplayName("길드 경험치 — 같은 키는 한 번만")
    class GuildExperienceTest {

        @Test
        @DisplayName("같은 키로 두 번 지급해도 길드 경험치와 활동 포인트는 한 번만 쌓인다")
        void sameKeyTwice_grantsOnce() {
            Guild guild = guild();
            String key = newKey();

            grantGuild(guild, 30, key);
            Integer pointAfterFirst = reload(guild).getTotalPoint();
            grantGuild(guild, 30, key);

            assertThat(reload(guild).getTotalExp()).isEqualTo(30);
            assertThat(reload(guild).getTotalPoint()).isEqualTo(pointAfterFirst);
            assertThat(guildRowsWithKey(guild, key)).hasSize(1);
        }

        @Test
        @DisplayName("되돌리면 키가 사용 끝으로 바뀐다 — 두 번 되돌려도 한 번만 빠지고, 같은 키로 다시 지급된다")
        void revert_releasesKey() {
            Guild guild = guild();
            String key = newKey();
            grantGuild(guild, 30, key);

            boolean reverted =
                    guildQueryFacade.revertGuildExperienceGrant(guild.getId(), key, "환수");
            boolean again = guildQueryFacade.revertGuildExperienceGrant(guild.getId(), key, "환수");

            assertThat(reverted).isTrue();
            assertThat(again).isFalse();
            assertThat(reload(guild).getTotalExp()).isZero();
            assertThat(guildRowsWithKey(guild, key)).isEmpty();

            grantGuild(guild, 30, key);

            assertThat(reload(guild).getTotalExp()).isEqualTo(30);
            assertThat(guildRowsWithKey(guild, key)).hasSize(1);
        }

        @Test
        @DisplayName("취소하면 키가 사용 끝으로 바뀐다 — 같은 키로 다시 지급된다")
        void cancel_releasesKey() {
            Guild guild = guild();
            String key = newKey();
            grantGuild(guild, 30, key);

            guildQueryFacade.cancelGuildMissionExperience(
                    guild.getId(),
                    30,
                    10L,
                    guild.getMasterId(),
                    PREFIX + "cancel",
                    LocalDateTime.now(),
                    key);

            assertThat(reload(guild).getTotalExp()).isZero();
            assertThat(guildRowsWithKey(guild, key)).isEmpty();

            grantGuild(guild, 30, key);

            assertThat(reload(guild).getTotalExp()).isEqualTo(30);
        }
    }

    @Nested
    @DisplayName("완료 → 취소 → 다시 완료")
    class CompleteCancelCompleteTest {

        @Test
        @DisplayName("취소한 수행을 다시 완료하면 경험치와 마일스톤 보너스가 다시 지급된다")
        void recompletedAfterCancel_grantsAgain() {
            String userId = newUserId();
            ensureExperience(userId);
            // 오늘 체크 미션 2개를 이미 끝냈다 — 다음 완료가 3개째(마일스톤)다
            completedRegularMission(userId);
            completedRegularMission(userId);
            Mission mission = startedRegularMission(userId);
            Long executionId = executionOf(mission, userId).getId();
            String missionKey = MissionGrantKeys.missionExp(false, executionId);
            String milestoneKey = MissionGrantKeys.milestoneBonus(userId, today, 3);

            // 완료 — 미션 경험치 10 + 3개 달성 보너스 20
            MissionExecutionResponse completed = complete(mission, userId);

            assertThat(completed.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
            assertThat(totalExp(userId)).isEqualTo(SIMPLE_EXP + MILESTONE_EXP);
            assertThat(rowsWithKey(userId, missionKey)).hasSize(1);
            assertThat(rowsWithKey(userId, milestoneKey)).hasSize(1);

            // 취소 — 둘 다 되돌리고 키를 사용 끝으로 바꾼다
            MissionExecutionCancelResponse cancelled =
                    cancelService.cancel(mission.getId(), userId, today, null, KST.getId());

            assertThat(cancelled.expCancelled()).isEqualTo(SIMPLE_EXP);
            assertThat(cancelled.milestoneExpCancelled()).isEqualTo(MILESTONE_EXP);
            assertThat(totalExp(userId)).isZero();
            assertThat(rowsWithKey(userId, missionKey)).isEmpty();
            assertThat(rowsWithKey(userId, milestoneKey)).isEmpty();

            // 같은 수행을 다시 시작해 다시 완료 — 같은 키로 다시 지급된다
            restart(mission, userId);
            complete(mission, userId);

            assertThat(executionOf(mission, userId).getId()).isEqualTo(executionId);
            assertThat(totalExp(userId)).isEqualTo(SIMPLE_EXP + MILESTONE_EXP);
            assertThat(rowsWithKey(userId, missionKey)).hasSize(1);
            assertThat(rowsWithKey(userId, milestoneKey)).hasSize(1);
        }
    }

    @Nested
    @DisplayName("지급은 커밋됐는데 그 뒤의 처리가 끊긴 경우")
    class InterruptedAfterGrantTest {

        @Test
        @DisplayName("일반 미션: 수행은 진행 중으로 남는다 — 다시 완료해도 경험치는 한 번만 오른다")
        void regular_recompletedAfterInterruption_grantsOnce() {
            String userId = newUserId();
            ensureExperience(userId);
            Mission mission = startedRegularMission(userId);
            Long executionId = executionOf(mission, userId).getId();
            String missionKey = MissionGrantKeys.missionExp(false, executionId);

            Runnable undoCrash = crashAfterGrant();
            assertThatThrownBy(() -> complete(mission, userId)).isInstanceOf(SimulatedCrash.class);

            // 경험치는 지급 단계에서 커밋됐다. 일반 미션의 수행 완료는 바깥 트랜잭션과 함께 롤백돼 진행 중으로 남는다
            assertThat(totalExp(userId)).isEqualTo(SIMPLE_EXP);
            assertThat(executionOf(mission, userId).getStatus())
                    .isEqualTo(ExecutionStatus.IN_PROGRESS);

            undoCrash.run();
            MissionExecutionResponse completed = complete(mission, userId);

            assertThat(completed.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
            assertThat(executionOf(mission, userId).getStatus())
                    .isEqualTo(ExecutionStatus.COMPLETED);
            assertThat(totalExp(userId)).isEqualTo(SIMPLE_EXP);
            assertThat(rowsWithKey(userId, missionKey)).hasSize(1);
        }

        @Test
        @DisplayName("고정 미션: 인스턴스는 완료로 남는다(단계마다 커밋) — 경험치는 한 번만 올라 있다")
        void pinned_instanceStaysCompleted() {
            String userId = newUserId();
            ensureExperience(userId);
            Mission mission = mission(userId, true);
            DailyMissionInstance instance = startInstance(participate(mission, userId));
            String missionKey = MissionGrantKeys.missionExp(true, instance.getId());

            crashAfterGrant();
            assertThatThrownBy(() -> complete(mission, userId)).isInstanceOf(SimulatedCrash.class);

            assertThat(totalExp(userId)).isEqualTo(SIMPLE_EXP);
            assertThat(instanceRepository.findById(instance.getId()).orElseThrow().getStatus())
                    .isEqualTo(ExecutionStatus.COMPLETED);
            assertThat(rowsWithKey(userId, missionKey)).hasSize(1);
        }
    }

    // ---------- 지급 · 완료 호출 ----------

    private UserExperienceDto grant(String userId, int exp, String key) {
        return gamificationQueryFacade.addExperienceOnce(
                userId,
                exp,
                ExpSourceType.MISSION_EXECUTION,
                10L,
                PREFIX + "grant",
                null,
                null,
                key);
    }

    private void grantGuild(Guild guild, int exp, String key) {
        guildQueryFacade.addGuildExperienceOnce(
                guild.getId(),
                exp,
                GuildExpSourceType.GUILD_MISSION_EXECUTION,
                10L,
                guild.getMasterId(),
                PREFIX + "grant",
                key);
    }

    /** 웹의 완료 API({@code PATCH /missions/{id}/executions/{date}/complete})가 부르는 서비스 메서드 그대로 */
    private MissionExecutionResponse complete(Mission mission, String userId) {
        return executionService.completeExecution(
                mission.getId(), userId, today, null, null, false);
    }

    /**
     * 경험치 지급 다음 단계(참여 진행도)에서 처리가 끊기게 한다 — 지급은 이미 커밋된 뒤다.
     *
     * @return 끊김을 걷어 내는 동작(두 번 불러도 된다). 테스트가 먼저 실패해도 끝날 때 걷힌다
     */
    private Runnable crashAfterGrant() {
        Object step = AopTestUtils.getTargetObject(updateParticipantProgressStep);
        Object original = ReflectionTestUtils.getField(step, "participantRepository");
        MissionParticipantRepository crashing = mock(MissionParticipantRepository.class);
        when(crashing.save(any())).thenThrow(new SimulatedCrash());
        ReflectionTestUtils.setField(step, "participantRepository", crashing);
        Runnable undo = () -> ReflectionTestUtils.setField(step, "participantRepository", original);
        restores.add(undo);
        return undo;
    }

    // ---------- 저장된 값 읽기 ----------

    private void ensureExperience(String userId) {
        userExperienceService.getUserExperience(userId);
    }

    private void setDebt(String userId, int expDebt) {
        ensureExperience(userId);
        var experience = userExperienceRepository.findByUserId(userId).orElseThrow();
        experience.setExpDebt(expDebt);
        userExperienceRepository.save(experience);
    }

    private int totalExp(String userId) {
        return userExperienceRepository.findByUserId(userId).orElseThrow().getTotalExp();
    }

    private int expDebt(String userId) {
        Integer debt = userExperienceRepository.findByUserId(userId).orElseThrow().getExpDebt();
        return debt == null ? 0 : debt;
    }

    /** 그 키를 지금 쥐고 있는 지급 행 — 되돌린 행은 키가 사용 끝 값으로 바뀌어 빠진다 */
    private List<ExperienceHistory> rowsWithKey(String userId, String key) {
        return experienceHistoryRepository
                .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 50))
                .getContent()
                .stream()
                .filter(row -> key.equals(row.getIdempotencyKey()))
                .toList();
    }

    private List<GuildExperienceHistory> guildRowsWithKey(Guild guild, String key) {
        return guildExperienceHistoryRepository
                .findByGuildIdOrderByCreatedAtDesc(guild.getId(), PageRequest.of(0, 50))
                .getContent()
                .stream()
                .filter(row -> key.equals(row.getIdempotencyKey()))
                .toList();
    }

    private ExperienceHistory historyRow(String userId, String key) {
        return ExperienceHistory.builder()
                .userId(userId)
                .sourceType(ExpSourceType.MISSION_EXECUTION)
                .expAmount(1)
                .idempotencyKey(key)
                .build();
    }

    private Guild reload(Guild guild) {
        return guildRepository.findById(guild.getId()).orElseThrow();
    }

    private MissionExecution executionOf(Mission mission, String userId) {
        MissionParticipant participant =
                participantRepository
                        .findByMissionIdAndUserId(mission.getId(), userId)
                        .orElseThrow();
        return executionRepository
                .findByParticipantIdAndExecutionDate(participant.getId(), today)
                .orElseThrow();
    }

    // ---------- 길드 · 미션 ----------

    private Guild guild() {
        String masterId = newUserId();
        Guild guild =
                guildRepository.save(
                        Guild.builder()
                                .name(PREFIX + UUID.randomUUID().toString().substring(0, 8))
                                .visibility(GuildVisibility.PUBLIC)
                                .joinType(GuildJoinType.OPEN)
                                .masterId(masterId)
                                .categoryId(1L)
                                .build());
        guildMemberRepository.save(
                GuildMember.builder()
                        .guild(guild)
                        .userId(masterId)
                        .role(GuildMemberRole.MASTER)
                        .joinedAt(LocalDateTime.now())
                        .build());
        return guild;
    }

    private Mission mission(String userId, boolean pinned) {
        return missionRepository.save(
                Mission.builder()
                        .title(PREFIX + "mission")
                        .status(MissionStatus.IN_PROGRESS)
                        .visibility(MissionVisibility.PRIVATE)
                        .type(MissionType.PERSONAL)
                        .creatorId(userId)
                        .isPinned(pinned)
                        .isDeleted(false)
                        .executionMode(MissionExecutionMode.SIMPLE)
                        .build());
    }

    private MissionParticipant participate(Mission mission, String userId) {
        return participantRepository.save(
                MissionParticipant.builder()
                        .mission(mission)
                        .userId(userId)
                        .status(ParticipantStatus.IN_PROGRESS)
                        .build());
    }

    /** 수행을 시작해 둔(진행 중) 체크 미션 — 시작 API 를 거치면 탑 자동 착석이 따라와서 직접 만든다 */
    private Mission startedRegularMission(String userId) {
        Mission mission = mission(userId, false);
        executionRepository.save(
                MissionExecution.builder()
                        .participant(participate(mission, userId))
                        .executionDate(today)
                        .status(ExecutionStatus.IN_PROGRESS)
                        .startedAt(LocalDateTime.now().minusMinutes(1))
                        .build());
        return mission;
    }

    /** 오늘 이미 완료한 체크 미션 — 일일 마일스톤 누계에 들어간다(경험치 이력은 만들지 않는다) */
    private void completedRegularMission(String userId) {
        Mission mission = mission(userId, false);
        LocalDateTime now = LocalDateTime.now();
        executionRepository.save(
                MissionExecution.builder()
                        .participant(participate(mission, userId))
                        .executionDate(today)
                        .status(ExecutionStatus.COMPLETED)
                        .startedAt(now.minusMinutes(2))
                        .completedAt(now.minusMinutes(1))
                        .expEarned(SIMPLE_EXP)
                        .build());
    }

    /** 취소로 대기 상태가 된 수행을 다시 진행 중으로 — 시작 API 대신 직접 바꾼다 */
    private void restart(Mission mission, String userId) {
        MissionExecution execution = executionOf(mission, userId);
        assertThat(execution.getStatus()).isEqualTo(ExecutionStatus.PENDING);
        execution.setStatus(ExecutionStatus.IN_PROGRESS);
        execution.setStartedAt(LocalDateTime.now().minusMinutes(1));
        executionRepository.save(execution);
    }

    private DailyMissionInstance startInstance(MissionParticipant participant) {
        DailyMissionInstance instance = DailyMissionInstance.createFrom(participant, today, 1);
        instance.setStatus(ExecutionStatus.IN_PROGRESS);
        instance.setStartedAt(LocalDateTime.now().minusMinutes(1));
        return instanceRepository.save(instance);
    }

    // ---------- 공통 ----------

    private static String newUserId() {
        return PREFIX + UUID.randomUUID();
    }

    private static String newKey() {
        return PREFIX + "key:" + UUID.randomUUID();
    }

    private void swapField(Object target, String field, Object fake) {
        Object original = ReflectionTestUtils.getField(target, field);
        ReflectionTestUtils.setField(target, field, fake);
        restores.add(() -> ReflectionTestUtils.setField(target, field, original));
    }
}
