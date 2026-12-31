package io.pinkspider.leveluptogethermvp.missionservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.messaging.producer.AppPushMessageProducer;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserExperience;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserExperienceRepository;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionExecutionService;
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
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 미션 완료 응답의 레벨업 정보({@code leveled_up}·{@code new_level})를 실제 완료 Saga 로 확인한다.
 *
 * <p>판정은 Saga 컨텍스트에 남는 전후 레벨로 한다 — 지급 전 레벨은 미션 경험치 지급 Step 이 읽고, 지급 뒤 레벨은 지급 결과가 준 값이다(일일 마일스톤 보너스
 * Step 이 한 번 더 고친다). Step 마다 트랜잭션이 따로 커밋되고 경험치는 다른 DB(gamification)라, 단위 테스트의 가짜 Step 으로는 "이번 요청의
 * 경험치 전부를 반영한 실제 레벨" 인지 볼 수 없다. 여기서는 웹이 부르는 완료 API 와 같은 서비스 메서드를 그대로 부르고, 응답 값을 저장된 유저 레벨과 대조한다.
 *
 * <p>레벨 기준은 테스트가 정하지 않는다. 레벨 설정은 캐시(공용 Redis)에서 읽히거나 기본 공식으로 떨어지므로, 다음 레벨까지 필요한 경험치를 그때 읽어서 경계 바로
 * 아래에 유저를 둔다. 수행은 진행 중 상태로 직접 만든다 — 시작 API 를 거치면 탑 자동 착석이 따라온다.
 *
 * <p>레벨업은 알림(레벨업·길드 창설 가능)을 만든다. 테스트 프로필은 공용 Redis 를 물고 있어 푸시 적재·실시간 발행은 테스트 동안 가짜로 바꿔 끼운다
 * ({@code @MockitoBean} 을 쓰면 스프링 컨텍스트가 하나 더 생긴다 — {@code NotificationPushBadgeIntegrationTest} 와 같은
 * 방식). 알림은 커밋 뒤 다른 스레드에서 만들어지므로 되돌리기 전에 잠시 기다린다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("미션 완료 응답의 레벨업 정보 통합 테스트")
class MissionCompletionLevelUpIntegrationTest {

    private static final String PREFIX = "lut966-";
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int SIMPLE_EXP = MissionExecutionMode.SIMPLE_EXP;

    private final AppPushMessageProducer appPushMessageProducer =
            mock(AppPushMessageProducer.class);
    private final NotificationRealtimePublisher realtimePublisher =
            mock(NotificationRealtimePublisher.class);

    /** 테스트 동안 바꿔 끼운 빈 필드 — 끝나면 원래 값으로 되돌린다 */
    private final List<Runnable> restores = new ArrayList<>();

    /** 레벨이 오른 유저 — 끝날 때 그 알림이 만들어지기를 기다린다 */
    private final List<String> leveledUpUsers = new ArrayList<>();

    /** 수행 날짜 — 테스트 하나가 자정(한국 시간)을 걸쳐도 만든 수행과 완료 요청의 날짜가 같게 한 번만 정한다 */
    private LocalDate today;

    @Autowired private MissionExecutionService executionService;
    @Autowired private UserExperienceService userExperienceService;
    @Autowired private UserExperienceRepository userExperienceRepository;
    @Autowired private MissionRepository missionRepository;
    @Autowired private MissionParticipantRepository participantRepository;
    @Autowired private MissionExecutionRepository executionRepository;
    @Autowired private DailyMissionInstanceRepository instanceRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(KST);
        Object notificationTarget = AopTestUtils.getTargetObject(notificationService);
        swapField(notificationTarget, "appPushMessageProducer", appPushMessageProducer);
        swapField(notificationTarget, "realtimePublisher", realtimePublisher);
    }

    @AfterEach
    void restoreBeans() throws InterruptedException {
        try {
            for (String userId : leveledUpUsers) {
                awaitNotifications(userId);
            }
        } finally {
            restores.forEach(Runnable::run);
            restores.clear();
            leveledUpUsers.clear();
        }
    }

    @Test
    @DisplayName("체크 미션 완료로 다음 레벨에 닿으면 leveled_up=true, new_level=저장된 새 레벨")
    void regularMission_levelsUp() {
        String userId = newUserId();
        int required = requiredExpForNextLevel(userId);
        setExperience(userId, required - SIMPLE_EXP, 0);
        Mission mission = startedRegularMission(userId, today());

        MissionExecutionResponse response = complete(mission, userId);

        assertThat(response.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(response.getExpEarned()).isEqualTo(SIMPLE_EXP);
        assertThat(response.getLeveledUp()).isTrue();
        assertThat(response.getNewLevel()).isGreaterThanOrEqualTo(2).isEqualTo(storedLevel(userId));
        leveledUpUsers.add(userId);
    }

    @Test
    @DisplayName("다음 레벨에 닿지 않으면 leveled_up=false 이고 new_level 은 없다")
    void regularMission_notEnoughExp_notLeveledUp() {
        String userId = newUserId();
        int required = requiredExpForNextLevel(userId);
        assertThat(required).isGreaterThan(SIMPLE_EXP);
        Mission mission = startedRegularMission(userId, today());

        MissionExecutionResponse response = complete(mission, userId);

        assertThat(response.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(response.getExpEarned()).isEqualTo(SIMPLE_EXP);
        assertThat(response.getLeveledUp()).isFalse();
        assertThat(response.getNewLevel()).isNull();
        assertThat(storedLevel(userId)).isEqualTo(1);
    }

    @Test
    @DisplayName("미션 경험치로는 모자라도 일일 마일스톤 보너스(3개째 +20)로 닿으면 leveled_up=true")
    void milestoneBonus_levelsUp() {
        String userId = newUserId();
        int required = requiredExpForNextLevel(userId);
        int bonus = MissionExpPolicy.MILESTONE_BONUS_EXP;
        // 미션 경험치만 받으면 5 가 모자라고, 보너스까지 받으면 넘는다
        setExperience(userId, required - SIMPLE_EXP - 5, 0);
        assertThat(bonus).isGreaterThan(5);
        completedRegularMission(userId, today);
        completedRegularMission(userId, today);
        Mission third = startedRegularMission(userId, today);

        MissionExecutionResponse response = complete(third, userId);

        assertThat(response.getMilestoneCount()).isEqualTo(3);
        assertThat(response.getMilestoneBonusExp()).isEqualTo(bonus);
        assertThat(response.getLeveledUp()).isTrue();
        assertThat(response.getNewLevel()).isGreaterThanOrEqualTo(2).isEqualTo(storedLevel(userId));
        leveledUpUsers.add(userId);
    }

    @Test
    @DisplayName("누적 마이너스 경험치를 갚느라 실제로 오른 양이 모자라면 레벨업이 아니다 — 받을 금액이 아니라 실제 레벨로 판정한다")
    void expDebt_actualGainTooSmall_notLeveledUp() {
        String userId = newUserId();
        int required = requiredExpForNextLevel(userId);
        // 10 을 그대로 받으면 닿지만 8 을 갚아 2 만 오른다
        setExperience(userId, required - SIMPLE_EXP, 8);
        Mission mission = startedRegularMission(userId, today());

        MissionExecutionResponse response = complete(mission, userId);

        assertThat(response.getExpEarned()).isEqualTo(SIMPLE_EXP);
        assertThat(response.getExpDeducted()).isEqualTo(8);
        assertThat(response.getLeveledUp()).isFalse();
        assertThat(response.getNewLevel()).isNull();
        assertThat(storedLevel(userId)).isEqualTo(1);
    }

    @Test
    @DisplayName("누적 마이너스 경험치를 갚고도 다음 레벨에 닿으면 leveled_up=true")
    void expDebt_stillReaches_leveledUp() {
        String userId = newUserId();
        int required = requiredExpForNextLevel(userId);
        // 3 을 갚고 7 이 올라 딱 닿는다
        setExperience(userId, required - SIMPLE_EXP + 3, 3);
        Mission mission = startedRegularMission(userId, today());

        MissionExecutionResponse response = complete(mission, userId);

        assertThat(response.getExpDeducted()).isEqualTo(3);
        assertThat(response.getLeveledUp()).isTrue();
        assertThat(response.getNewLevel()).isGreaterThanOrEqualTo(2).isEqualTo(storedLevel(userId));
        leveledUpUsers.add(userId);
    }

    @Test
    @DisplayName("고정 미션(일일 인스턴스) 완료도 같은 필드를 싣는다 — 오르면 true, 바로 다음 완료는 false")
    void pinnedMission_levelsUpThenNot() {
        String userId = newUserId();
        int required = requiredExpForNextLevel(userId);
        setExperience(userId, required - SIMPLE_EXP, 0);
        Mission mission = pinnedMission(userId);
        MissionParticipant participant = participate(mission, userId);
        startInstance(participant, today, 1);

        MissionExecutionResponse first = complete(mission, userId);

        assertThat(first.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(first.getLeveledUp()).isTrue();
        int levelAfterFirst = storedLevel(userId);
        assertThat(first.getNewLevel()).isGreaterThanOrEqualTo(2).isEqualTo(levelAfterFirst);
        leveledUpUsers.add(userId);

        // 같은 날 다음 회차 — 방금 오른 레벨에서 10 으로는 다시 오르지 않는다
        int remaining = requiredExpForNextLevel(userId) - storedCurrentExp(userId);
        assertThat(remaining).isGreaterThan(SIMPLE_EXP);
        startInstance(participant, today, 99);

        MissionExecutionResponse second = complete(mission, userId);

        assertThat(second.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(second.getLeveledUp()).isFalse();
        assertThat(second.getNewLevel()).isNull();
        assertThat(storedLevel(userId)).isEqualTo(levelAfterFirst);
    }

    // ---------- 완료 호출 ----------

    /** 웹의 완료 API({@code PATCH /missions/{id}/executions/{date}/complete})가 부르는 서비스 메서드 그대로 */
    private MissionExecutionResponse complete(Mission mission, String userId) {
        return executionService.completeExecution(
                mission.getId(), userId, today(), null, null, false);
    }

    // ---------- 경험치 ----------

    /** 지금 레벨에서 다음 레벨까지 필요한 경험치 — 레벨업 판정이 쓰는 값과 같은 설정에서 읽는다 (행이 없으면 레벨 1 로 만든다) */
    private int requiredExpForNextLevel(String userId) {
        Integer required =
                userExperienceService.getUserExperience(userId).getNextLevelRequiredExp();
        assertThat(required).as("다음 레벨 기준 경험치").isNotNull().isGreaterThan(30);
        return required;
    }

    private void setExperience(String userId, int currentExp, int expDebt) {
        UserExperience experience = userExperienceRepository.findByUserId(userId).orElseThrow();
        experience.setCurrentExp(currentExp);
        experience.setTotalExp(currentExp);
        experience.setExpDebt(expDebt);
        userExperienceRepository.save(experience);
    }

    private int storedLevel(String userId) {
        return userExperienceRepository.findByUserId(userId).orElseThrow().getCurrentLevel();
    }

    private int storedCurrentExp(String userId) {
        return userExperienceRepository.findByUserId(userId).orElseThrow().getCurrentExp();
    }

    // ---------- 미션 ----------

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

    private Mission pinnedMission(String userId) {
        return mission(userId, true);
    }

    private MissionParticipant participate(Mission mission, String userId) {
        return participantRepository.save(
                MissionParticipant.builder()
                        .mission(mission)
                        .userId(userId)
                        .status(ParticipantStatus.IN_PROGRESS)
                        .build());
    }

    /** 수행을 시작해 둔(진행 중) 체크 미션 */
    private Mission startedRegularMission(String userId, LocalDate date) {
        Mission mission = mission(userId, false);
        executionRepository.save(
                MissionExecution.builder()
                        .participant(participate(mission, userId))
                        .executionDate(date)
                        .status(ExecutionStatus.IN_PROGRESS)
                        .startedAt(LocalDateTime.now().minusMinutes(1))
                        .build());
        return mission;
    }

    /** 그날 이미 완료한 체크 미션 — 일일 마일스톤 누계에 들어간다 */
    private void completedRegularMission(String userId, LocalDate date) {
        Mission mission = mission(userId, false);
        LocalDateTime now = LocalDateTime.now();
        executionRepository.save(
                MissionExecution.builder()
                        .participant(participate(mission, userId))
                        .executionDate(date)
                        .status(ExecutionStatus.COMPLETED)
                        .startedAt(now.minusMinutes(2))
                        .completedAt(now.minusMinutes(1))
                        .expEarned(SIMPLE_EXP)
                        .build());
    }

    /** 고정 미션의 진행 중 인스턴스 */
    private void startInstance(MissionParticipant participant, LocalDate date, int sequence) {
        DailyMissionInstance instance =
                DailyMissionInstance.createFrom(participant, date, sequence);
        instance.setStatus(ExecutionStatus.IN_PROGRESS);
        instance.setStartedAt(LocalDateTime.now().minusMinutes(1));
        instanceRepository.save(instance);
    }

    // ---------- 공통 ----------

    private static String newUserId() {
        return PREFIX + UUID.randomUUID();
    }

    private LocalDate today() {
        return today;
    }

    private void swapField(Object target, String field, Object fake) {
        Object original = ReflectionTestUtils.getField(target, field);
        ReflectionTestUtils.setField(target, field, fake);
        restores.add(() -> ReflectionTestUtils.setField(target, field, original));
    }

    /**
     * 레벨업 알림이 만들어질 때까지 기다린다(최대 5초) — 가짜 푸시 적재를 되돌린 뒤에 알림이 만들어지면 공용 Redis 로 나간다. 알림 수가 잠시 그대로면 끝난
     * 것으로 본다. 끝내 안 만들어져도 테스트는 실패시키지 않는다(검증 대상이 아니다).
     */
    private void awaitNotifications(String userId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000;
        long last = -1;
        int stable = 0;
        while (System.currentTimeMillis() < deadline && stable < 3) {
            long count =
                    notificationRepository
                            .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 10))
                            .getTotalElements();
            stable = count > 0 && count == last ? stable + 1 : 0;
            last = count;
            Thread.sleep(100);
        }
    }
}
