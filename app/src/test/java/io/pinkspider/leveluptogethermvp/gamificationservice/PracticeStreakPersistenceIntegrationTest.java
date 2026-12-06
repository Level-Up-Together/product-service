package io.pinkspider.leveluptogethermvp.gamificationservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.PracticeStreakDto;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-923: 연속 실천(LUT-717)·방어권(LUT-723)이 실제로 DB 에 저장되는지 확인한다.
 *
 * <p>운영에서 {@code user_stats} 의 연속 실천 칸이 한 번도 저장되지 않았다. 파사드 {@code GamificationQueryFacadeService} 는
 * 클래스 전체가 읽기 전용 트랜잭션인데, 실천을 반영·취소·조회하는 세 메서드에 쓰기 트랜잭션 선언이 빠져 안쪽 서비스의 변경이 flush 되지 않았다. 그래서 조회할 때마다
 * 미션 완료 이력으로 다시 셌고(방어권을 모르는 계산), 구독자가 하루를 놓친 뒤 다시 실천하면 연속이 1 로 돌아갔다.
 *
 * <p>트랜잭션 경계가 원인이라 Mockito 단위 테스트로는 잡히지 않는다. 실제 파사드 빈을 부르고, 끝난 뒤 다른 트랜잭션에서 행을 다시 읽는다. 테스트 메서드에
 * {@code @Transactional} 을 붙이지 않는다(붙이면 바깥 트랜잭션이 생겨 같은 문제를 가린다).
 *
 * <p>저장한 날짜(DATE 칸)를 다른 트랜잭션에서 다시 읽으므로 테스트 JVM 이 운영처럼 UTC 여야 한다 — {@code app/build.gradle} 의 test
 * 설정이 {@code user.timezone=UTC} 로 띄운다. JVM 시간대가 {@code hibernate.jdbc.time_zone=UTC} 와 다르면 H2 에서
 * 날짜가 하루 밀려 읽힌다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("연속 실천 저장 통합 테스트 (LUT-923)")
class PracticeStreakPersistenceIntegrationTest {

    private static final String PREFIX = "lut923-";
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Autowired private GamificationQueryFacade gamificationQueryFacade;
    @Autowired private UserStatsRepository userStatsRepository;
    @Autowired private UserSubscriptionRepository userSubscriptionRepository;
    @Autowired private MissionRepository missionRepository;
    @Autowired private MissionParticipantRepository participantRepository;
    @Autowired private DailyMissionInstanceRepository instanceRepository;

    @Autowired
    @Qualifier("gamificationTransactionManager")
    private PlatformTransactionManager gamificationTransactionManager;

    @Test
    @DisplayName("파사드로 반영한 실천은 저장된다 — 이틀 연속이면 2일")
    void recordMissionPractice_isPersisted() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);

        gamificationQueryFacade.recordMissionPractice(userId, noonKstAsUtc(today.minusDays(1)));
        gamificationQueryFacade.recordMissionPractice(userId, noonKstAsUtc(today));

        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getLastPracticeDate()).isEqualTo(today);
        assertThat(stats.getPracticeStreak()).isEqualTo(2);
        assertThat(stats.getMaxPracticeStreak()).isEqualTo(2);
    }

    @Test
    @DisplayName("첫 조회 때 완료 이력으로 다시 센 값은 저장된다")
    void getPracticeStreak_firstView_persistsRebuild() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);
        completeMissionsOn(userId, today.minusDays(2), today.minusDays(1), today);

        PracticeStreakDto dto = gamificationQueryFacade.getPracticeStreak(userId);

        assertThat(dto.currentDays()).isEqualTo(3);
        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getLastPracticeDate()).isEqualTo(today);
        assertThat(stats.getPracticeStreak()).isEqualTo(3);
        assertThat(stats.getMaxPracticeStreak()).isEqualTo(3);
    }

    @Test
    @DisplayName("구독자가 하루를 놓친 이력은 방어권으로 이어서 센다 — 3일 + 방어 1일 + 실천 = 4일, 방어권 1개 사용")
    void getPracticeStreak_subscriberGapInHistory_usesShield() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);
        LocalDate missed = today.minusDays(1);
        completeMissionsOn(
                userId, today.minusDays(4), today.minusDays(3), today.minusDays(2), today);
        subscribe(userId);

        PracticeStreakDto dto = gamificationQueryFacade.getPracticeStreak(userId);

        assertThat(dto.currentDays()).isEqualTo(4);
        assertThat(dto.maxDays()).isEqualTo(4);
        assertThat(dto.lastShieldDate()).isEqualTo(missed);
        int usedThisMonth = YearMonth.from(missed).equals(YearMonth.from(today)) ? 1 : 0;
        assertThat(dto.shieldsRemaining())
                .isEqualTo(UserStats.MONTHLY_PRACTICE_SHIELDS - usedThisMonth);

        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getPracticeStreak()).isEqualTo(4);
        assertThat(stats.getLastPracticeDate()).isEqualTo(today);
        assertThat(stats.getPracticeShieldMonth()).isEqualTo(YearMonth.from(missed).toString());
        assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);
        assertThat(stats.getLastPracticeShieldDate()).isEqualTo(missed);
    }

    @Test
    @DisplayName("구독자가 아니면 놓친 날에서 끊긴다 — 같은 이력이 1일")
    void getPracticeStreak_nonSubscriberGapInHistory_breaks() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);
        completeMissionsOn(
                userId, today.minusDays(4), today.minusDays(3), today.minusDays(2), today);

        PracticeStreakDto dto = gamificationQueryFacade.getPracticeStreak(userId);

        assertThat(dto.currentDays()).isEqualTo(1);
        assertThat(dto.maxDays()).isEqualTo(3);
        assertThat(dto.lastShieldDate()).isNull();
        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getPracticeShieldsUsed()).isZero();
    }

    @Test
    @DisplayName("한 번도 조회하지 않은 기존 유저가 미션을 완료하면 이력부터 채운 뒤 반영한다 — 1 로 덮어쓰지 않는다")
    void recordMissionPractice_withoutPriorView_keepsHistory() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);
        // 완료 Saga 와 같은 순서 — 오늘 완료가 이미 이력에 들어 있다
        completeMissionsOn(
                userId, today.minusDays(3), today.minusDays(2), today.minusDays(1), today);

        gamificationQueryFacade.recordMissionPractice(userId, noonKstAsUtc(today));

        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getLastPracticeDate()).isEqualTo(today);
        assertThat(stats.getPracticeStreak()).isEqualTo(4);
        assertThat(stats.getMaxPracticeStreak()).isEqualTo(4);
    }

    @Test
    @DisplayName("미션 취소로 되돌린 실천도 저장된다 — 그날 다른 완료가 없으면 직전 값으로")
    void undoMissionPractice_isPersisted() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);
        gamificationQueryFacade.recordMissionPractice(userId, noonKstAsUtc(today.minusDays(1)));
        gamificationQueryFacade.recordMissionPractice(userId, noonKstAsUtc(today));

        gamificationQueryFacade.undoMissionPractice(userId, noonKstAsUtc(today));

        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getLastPracticeDate()).isEqualTo(today.minusDays(1));
        assertThat(stats.getPracticeStreak()).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 통계를 바꾸는 트랜잭션이 먼저 읽은 옛 값으로 실천을 덮어쓰지 않는다")
    void otherStatUpdate_doesNotOverwritePractice() {
        String userId = newUserId();
        LocalDate today = LocalDate.now(KST);
        gamificationQueryFacade.recordMissionPractice(userId, noonKstAsUtc(today.minusDays(1)));

        new TransactionTemplate(gamificationTransactionManager)
                .executeWithoutResult(
                        status -> {
                            // 받은 좋아요를 올리는 쪽이 실천 반영 전의 행을 먼저 읽는다
                            UserStats stale =
                                    userStatsRepository.findByUserId(userId).orElseThrow();

                            TransactionTemplate other =
                                    new TransactionTemplate(gamificationTransactionManager);
                            other.setPropagationBehavior(
                                    TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                            other.executeWithoutResult(
                                    inner ->
                                            gamificationQueryFacade.recordMissionPractice(
                                                    userId, noonKstAsUtc(today)));

                            stale.incrementLikesReceived();
                        });

        UserStats stats = userStatsRepository.findByUserId(userId).orElseThrow();
        assertThat(stats.getTotalLikesReceived()).isEqualTo(1);
        assertThat(stats.getLastPracticeDate()).isEqualTo(today);
        assertThat(stats.getPracticeStreak()).isEqualTo(2);
    }

    private static String newUserId() {
        return PREFIX + UUID.randomUUID();
    }

    /** 그 날(한국 시간) 낮 12시의 UTC 시각 */
    private static LocalDateTime noonKstAsUtc(LocalDate day) {
        return day.atTime(12, 0).atZone(KST).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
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
