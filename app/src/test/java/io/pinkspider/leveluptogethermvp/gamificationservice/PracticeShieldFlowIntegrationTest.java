package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.PracticeStreakDto;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.PracticeShieldLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.PracticeShieldLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.PracticeShieldBatchService;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.enums.SubscriptionPlan;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.UserSubscriptionRepository;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionParticipant;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ParticipantStatus;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.DailyMissionInstanceRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionParticipantRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-924: 연속 실천 방어권 배치의 전체 흐름을 실제 DB(H2)로 확인한다.
 *
 * <p>배치는 "구독자 → 놓친 날이 있는 유저(JPQL) → 유저별 방어(트랜잭션) → 방어 기록({@code ON CONFLICT DO NOTHING}) → 알림 대기
 * 처리"로 이어진다. 후보를 고르는 쿼리와 기록을 넣는 쿼리는 Mockito 단위 테스트로 검증되지 않고, 방어한 값이 실제로 저장되는지도 트랜잭션 경계에 달려
 * 있다(LUT-923). 그래서 실제 빈을 부르고 다른 트랜잭션에서 다시 읽는다.
 *
 * <p>배치에 넘기는 시각은 "오늘(한국 시간) 오전 10시"로 고정한다 — 자정 직후 유예(30분)와 알림 시각(9시)이 모두 지난 때다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("연속 실천 방어권 배치 통합 테스트 (LUT-924)")
class PracticeShieldFlowIntegrationTest {

    private static final String PREFIX = "lut924-";
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Autowired private PracticeShieldBatchService batchService;
    @Autowired private GamificationQueryFacade gamificationQueryFacade;
    @Autowired private UserStatsRepository userStatsRepository;
    @Autowired private PracticeShieldLogRepository practiceShieldLogRepository;
    @Autowired private UserSubscriptionRepository userSubscriptionRepository;
    @Autowired private MissionRepository missionRepository;
    @Autowired private MissionParticipantRepository participantRepository;
    @Autowired private DailyMissionInstanceRepository instanceRepository;

    @Autowired
    @Qualifier("gamificationTransactionManager")
    private PlatformTransactionManager gamificationTransactionManager;

    @Test
    @DisplayName("구독자가 어제를 놓치면 배치가 방어권으로 덮고, 기록하고, 아침에 알림 대기를 끝낸다 — 그 뒤 실천은 그대로 이어진다")
    void subscriberMissedYesterday_shieldedLoggedNotified() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);
        LocalDate missed = today.minusDays(1);
        completeMissionsOn(userId, today.minusDays(4), today.minusDays(3), today.minusDays(2));
        subscribe(userId);
        // 첫 조회 — 이력으로 연속 3일이 저장된다
        assertThat(gamificationQueryFacade.getPracticeStreak(userId).currentDays()).isEqualTo(3);

        batchService.run(morningOf(today));

        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getPracticeStreak()).isEqualTo(3);
        assertThat(stats.getLastPracticeDate()).isEqualTo(today.minusDays(2));
        assertThat(stats.getLastPracticeShieldDate()).isEqualTo(missed);
        assertThat(stats.getPracticeShieldMonth()).isEqualTo(YearMonth.from(missed).toString());
        assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);

        // 방어 기록 — 캘린더가 읽는 값. 아침 9시가 지났으므로 알림 대기도 끝났다
        assertThat(gamificationQueryFacade.findPracticeShieldDates(userId, missed, today))
                .containsExactly(missed);
        PracticeShieldLog shieldLog = shieldLogOf(userId, missed);
        assertThat(shieldLog.getNotifiedAt()).isNotNull();

        // 조회는 같은 날을 두 번 세지 않는다
        PracticeStreakDto view = gamificationQueryFacade.getPracticeStreak(userId);
        assertThat(view.currentDays()).isEqualTo(3);
        assertThat(view.lastShieldDate()).isEqualTo(missed);
        int usedThisMonth = YearMonth.from(missed).equals(YearMonth.from(today)) ? 1 : 0;
        assertThat(view.shieldsRemaining())
                .isEqualTo(UserStats.MONTHLY_PRACTICE_SHIELDS - usedThisMonth);

        // 다시 돌려도 그대로다
        batchService.run(morningOf(today));
        assertThat(userStatsRepository.findByUserId(userId).orElseThrow().getPracticeShieldsUsed())
                .isEqualTo(1);

        // 오늘 실천하면 방어권을 더 쓰지 않고 4일이 된다
        gamificationQueryFacade.recordMissionPractice(userId, noonKstAsUtc(today));
        UserStats after = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(after.getPracticeStreak()).isEqualTo(4);
        assertThat(after.getPracticeShieldsUsed()).isEqualTo(1);
    }

    @Test
    @DisplayName("구독자가 아니면 배치가 아무것도 하지 않는다 — 연속은 끊긴다")
    void nonSubscriber_notShielded() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);
        completeMissionsOn(userId, today.minusDays(3), today.minusDays(2));
        gamificationQueryFacade.getPracticeStreak(userId);

        batchService.run(morningOf(today));

        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getPracticeShieldsUsed()).isZero();
        assertThat(stats.getLastPracticeShieldDate()).isNull();
        assertThat(
                        gamificationQueryFacade.findPracticeShieldDates(
                                userId, today.minusDays(7), today))
                .isEmpty();
        assertThat(gamificationQueryFacade.getPracticeStreak(userId).currentDays()).isZero();
    }

    @Test
    @DisplayName("배치보다 실천이 먼저 오면 완료 반영이 덮고 같은 기록을 남긴다 — 알림은 대기로 들어간다")
    void practiceBeforeBatch_logsShield() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);
        LocalDate missed = today.minusDays(1);
        completeMissionsOn(userId, today.minusDays(3), today.minusDays(2));
        subscribe(userId);
        gamificationQueryFacade.getPracticeStreak(userId);

        gamificationQueryFacade.recordMissionPractice(userId, noonKstAsUtc(today));

        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getPracticeStreak()).isEqualTo(3);
        assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);
        assertThat(shieldLogOf(userId, missed).getNotifiedAt()).isNull();

        // 그 실천을 취소하면 방어도 기록도 되돌아간다(오늘 다른 완료가 없다)
        gamificationQueryFacade.undoMissionPractice(userId, noonKstAsUtc(today));
        UserStats undone = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(undone.getPracticeStreak()).isEqualTo(2);
        assertThat(undone.getPracticeShieldsUsed()).isZero();
        assertThat(gamificationQueryFacade.findPracticeShieldDates(userId, missed, today))
                .isEmpty();
    }

    @Test
    @DisplayName("방어 후보 쿼리 — 연속이 이어진 마지막 날(실천일, 뒤에 방어일이 있으면 방어일)이 기간 안인 유저만")
    void candidateQuery() {
        LocalDate base = LocalDate.of(2031, 5, 20);
        String inByPractice = saveStats(base.minusDays(2), null);
        String inByShield = saveStats(base.minusDays(6), base.minusDays(3));
        String tooOld = saveStats(base.minusDays(5), null);
        String tooNew = saveStats(base, null);
        String oldShieldIgnored = saveStats(base, base.minusDays(2));
        String noHistory = saveStats(null, null);
        String notAsked = saveStats(base.minusDays(2), null);

        List<String> candidates =
                userStatsRepository.findPracticeShieldCandidateUserIds(
                        List.of(
                                inByPractice,
                                inByShield,
                                tooOld,
                                tooNew,
                                oldShieldIgnored,
                                noHistory),
                        base.minusDays(4),
                        base.minusDays(1));

        assertThat(candidates).containsExactlyInAnyOrder(inByPractice, inByShield);
        assertThat(candidates).doesNotContain(notAsked);
    }

    @Test
    @DisplayName("방어 기록은 유저·날짜당 한 행 — 같은 날을 다시 넣으면 아무것도 하지 않는다")
    void shieldLogInsertIsIdempotent() {
        String userId = newUserId();
        LocalDate day = LocalDate.of(2031, 5, 10);
        TransactionTemplate tx = new TransactionTemplate(gamificationTransactionManager);

        Integer first = tx.execute(s -> practiceShieldLogRepository.insertIfAbsent(userId, day));
        Integer again = tx.execute(s -> practiceShieldLogRepository.insertIfAbsent(userId, day));
        tx.execute(s -> practiceShieldLogRepository.insertIfAbsent(userId, day.plusDays(1)));

        assertThat(first).isEqualTo(1);
        assertThat(again).isZero();
        assertThat(
                        practiceShieldLogRepository.findShieldDates(
                                userId, day.minusDays(1), day.plusDays(5)))
                .containsExactly(day, day.plusDays(1));
        assertThat(practiceShieldLogRepository.findShieldDates(userId, day, day))
                .containsExactly(day);

        Integer deleted =
                tx.execute(
                        s ->
                                practiceShieldLogRepository.deleteByUserIdAndShieldDateAfter(
                                        userId, day));
        assertThat(deleted).isEqualTo(1);
        assertThat(
                        practiceShieldLogRepository.findShieldDates(
                                userId, day.minusDays(1), day.plusDays(5)))
                .containsExactly(day);
    }

    private static String newUserId() {
        return PREFIX + UUID.randomUUID();
    }

    /** 그 날(한국 시간) 오전 10시 */
    private static Instant morningOf(LocalDate day) {
        return day.atTime(10, 0).atZone(KST).toInstant();
    }

    /** 그 날(한국 시간) 낮 12시의 UTC 시각 */
    private static LocalDateTime noonKstAsUtc(LocalDate day) {
        return day.atTime(12, 0).atZone(KST).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private PracticeShieldLog shieldLogOf(String userId, LocalDate day) {
        return practiceShieldLogRepository.findAll().stream()
                .filter(l -> l.getUserId().equals(userId) && l.getShieldDate().equals(day))
                .findFirst()
                .orElseThrow();
    }

    private String saveStats(LocalDate lastPracticeDate, LocalDate lastShieldDate) {
        String userId = newUserId();
        userStatsRepository.save(
                UserStats.builder()
                        .userId(userId)
                        .practiceStreak(lastPracticeDate == null ? 0 : 1)
                        .maxPracticeStreak(lastPracticeDate == null ? 0 : 1)
                        .lastPracticeDate(lastPracticeDate)
                        .lastPracticeShieldDate(lastShieldDate)
                        .build());
        return userId;
    }

    /** 그 유저가 그 날들(한국 시간)에 고정 미션을 한 번씩 완료한 이력을 만든다 */
    private void completeMissionsOn(String userId, LocalDate... days) {
        Mission mission =
                missionRepository.save(
                        Mission.builder()
                                .title(PREFIX + "mission")
                                .status(MissionStatus.IN_PROGRESS)
                                .visibility(MissionVisibility.PRIVATE)
                                .type(MissionType.PERSONAL)
                                .creatorId(userId)
                                .isPinned(true)
                                .isDeleted(false)
                                .build());
        MissionParticipant participant =
                participantRepository.save(
                        MissionParticipant.builder()
                                .mission(mission)
                                .userId(userId)
                                .status(ParticipantStatus.IN_PROGRESS)
                                .build());
        for (LocalDate day : days) {
            DailyMissionInstance instance = DailyMissionInstance.createFrom(participant, day, 1);
            instance.setStatus(ExecutionStatus.COMPLETED);
            instance.setCompletedAt(noonKstAsUtc(day));
            instanceRepository.save(instance);
        }
    }

    /** 열흘 전에 시작해 열흘 뒤에 끝나는 구독 */
    private void subscribe(String userId) {
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        userSubscriptionRepository.save(
                UserSubscription.builder()
                        .userId(userId)
                        .platform("android")
                        .productId("membership")
                        .basePlanId("1y")
                        .plan(SubscriptionPlan.ANNUAL)
                        .startedAt(nowUtc.minusDays(10))
                        .expiresAt(nowUtc.plusDays(10))
                        .autoRenew(true)
                        .trialUsed(true)
                        .purchaseToken(PREFIX + UUID.randomUUID())
                        .build());
    }
}
