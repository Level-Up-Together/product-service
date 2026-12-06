package io.pinkspider.leveluptogethermvp.gamificationservice.stats.application;

import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.MissionQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.PracticeStreakDto;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.AttendanceRecordRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.PracticeShieldLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.domain.dto.UserStatsResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.UserSubscriptionRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
public class UserStatsService {

    /** LUT-717: 가입일을 모를 때 재계산 조회 범위 상한(일) */
    private static final int PRACTICE_REBUILD_MAX_DAYS = 400;

    private final UserStatsRepository userStatsRepository;
    private final UserStatsCreator userStatsCreator;
    private final UserQueryFacade userQueryFacade;
    private final GuildQueryFacade guildQueryFacade;
    private final MissionQueryFacade missionQueryFacade;
    private final UserSubscriptionRepository userSubscriptionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final PracticeShieldLogRepository practiceShieldLogRepository;

    // LUT-405: userQueryFacadeService → userProfileCacheService → gamificationQueryFacadeService
    // → userStatsService 로 이어지는 user↔gamification 생성 사이클을 @Lazy 로 끊는다.
    // LUT-418: guildQueryFacade 도 같은 이유로 @Lazy (guild↔gamification 생성 사이클 예방).
    // LUT-717: missionQueryFacade 도 @Lazy (mission→gamification 파사드 의존이 이미 있어 역방향 사이클 예방).
    public UserStatsService(
            UserStatsRepository userStatsRepository,
            UserStatsCreator userStatsCreator,
            @Lazy UserQueryFacade userQueryFacade,
            @Lazy GuildQueryFacade guildQueryFacade,
            @Lazy MissionQueryFacade missionQueryFacade,
            UserSubscriptionRepository userSubscriptionRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            PracticeShieldLogRepository practiceShieldLogRepository) {
        this.userStatsRepository = userStatsRepository;
        this.userSubscriptionRepository = userSubscriptionRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.practiceShieldLogRepository = practiceShieldLogRepository;
        this.userStatsCreator = userStatsCreator;
        this.userQueryFacade = userQueryFacade;
        this.guildQueryFacade = guildQueryFacade;
        this.missionQueryFacade = missionQueryFacade;
    }

    /**
     * user_stats 행 확보 (레이스 안전).
     *
     * <p>LUT-538: 신규 가입 직후 `/api/v1/mypage`(프리페치 2건)와 BFF home 이 동시에 첫 행을 만들려다
     * uk_user_stats_user_id 가 충돌해 500 이 났다. 생성은 {@link UserStatsCreator}(REQUIRES_NEW)에 맡겨 제약 위반이 이
     * 트랜잭션의 영속성 컨텍스트를 오염시키지 않게 하고, 생성 후에는 **반드시 재조회**해 managed 엔티티를 반환한다 — 내부 트랜잭션이 반환한 인스턴스는
     * detached 라 호출자의 변경 (setXxx)이 flush 되지 않는다.
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public UserStats getOrCreateUserStats(String userId) {
        Optional<UserStats> existing = userStatsRepository.findByUserId(userId);
        if (existing.isPresent()) {
            return existing.get();
        }

        try {
            userStatsCreator.create(userId);
        } catch (DataIntegrityViolationException e) {
            // 다른 요청이 먼저 생성 — 아래 재조회가 그 행을 집는다
            log.debug("UserStats 중복 감지, 기존 레코드 조회: userId={}", userId);
        }

        return userStatsRepository
                .findByUserId(userId)
                .orElseThrow(
                        () ->
                                new IllegalStateException(
                                        "UserStats not found after creation: userId=" + userId));
    }

    public UserStatsResponse getUserStats(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        return UserStatsResponse.from(stats);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void recordMissionCompletion(String userId, boolean isGuildMission) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.incrementMissionCompletion();
        if (isGuildMission) {
            stats.incrementGuildMissionCompletion();
        }
        // LUT-405: 출석(recordAttendance)과 같은 유저 타임존 날짜를 쓴다.
        // 서버 UTC 날짜(LocalDate.now())를 쓰면 KST 00~09시 미션 완료가 어제 날짜로
        // 들어가 streak 을 리셋시키고 max_streak(연속 출석 업적)이 동결된다.
        stats.updateStreak(LocalDate.now(resolveUserZone(userId)));
        log.debug(
                "미션 완료 기록: userId={}, totalCompletions={}",
                userId,
                stats.getTotalMissionCompletions());
    }

    /**
     * 출석 체크 시 호출. user_stats의 currentStreak/maxStreak/lastActivityDate를 갱신한다. QA-113 / B11: 기존에는
     * attendance_record만 갱신되어 USER_STATS 기반 streak 업적이 트리거되지 않던 문제 해결.
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void recordAttendance(String userId, LocalDate attendanceDate) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.updateStreak(attendanceDate);
        log.debug(
                "출석 streak 갱신: userId={}, currentStreak={}, maxStreak={}",
                userId,
                stats.getCurrentStreak(),
                stats.getMaxStreak());
    }

    /**
     * LUT-717: 미션 완료 1건을 연속 실천에 반영한다. 완료 시각(UTC)을 유저 preferred_timezone 로컬 날짜로 바꿔 센다 — 로컬 23:50 에
     * 시작해 00:20 에 끝난 미션은 다음 날 실천이다. saga 경로와 saga 를 거치지 않는 자동 종료 경로가 모두 부른다.
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void recordMissionPractice(String userId, LocalDateTime completedAtUtc) {
        ZoneId zone = resolveUserZone(userId);
        LocalDateTime at =
                completedAtUtc != null ? completedAtUtc : LocalDateTime.now(ZoneOffset.UTC);
        LocalDate practiceDate = at.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDate();
        UserStats stats = getOrCreateUserStats(userId);
        // LUT-723: 건너뛴 날은 그날 구독 중이었으면 방어권으로 잇는다
        Predicate<LocalDate> entitledOn = entitledOn(findSubscription(userId), zone);
        // LUT-923: 마지막 실천일이 없는 기존 유저는 완료 이력부터 채운다 — 조회보다 완료가 먼저 오면(자동 종료 스케줄러 등) 이력을 건너뛰고 1 로
        // 저장돼 그 뒤로는 다시 세지 않는다. 이력을 못 읽었으면 저장하지 않고 비워 둔다(다음 조회·완료 때 이번 완료까지 넣어 다시 센다).
        List<LocalDate> shielded = new ArrayList<>();
        if (stats.getLastPracticeDate() == null) {
            Optional<List<LocalDate>> rebuilt =
                    rebuildPracticeStreakFromHistory(userId, stats, zone, entitledOn);
            if (rebuilt.isEmpty()) {
                return;
            }
            shielded.addAll(rebuilt.get());
        }
        // LUT-924: 놓친 날은 보통 방어권 배치가 먼저 덮는다. 배치보다 실천이 먼저 오면 여기서 덮고 같은 기록을 남긴다
        shielded.addAll(stats.recordPractice(practiceDate, entitledOn));
        saveShieldLogs(userId, shielded);
        log.debug(
                "연속 실천 반영: userId={}, practiceDate={}, current={}, max={}",
                userId,
                practiceDate,
                stats.getPracticeStreak(),
                stats.getMaxPracticeStreak());
    }

    /**
     * LUT-717: 현재·최장 연속 실천 일수. 마지막 실천일이 없으면(배포 전 가입 유저) 미션 완료 이력으로 한 번 재계산해 저장한다. 현재값은 마지막 실천일이 유저
     * 로컬 오늘·어제일 때만 유지된다 (오늘 아직 안 했으면 어제까지 값, 그 전이면 0).
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public PracticeStreakDto getPracticeStreak(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        ZoneId zone = resolveUserZone(userId);
        Optional<UserSubscription> subscription = findSubscription(userId);
        Predicate<LocalDate> entitledOn = entitledOn(subscription, zone);
        if (stats.getLastPracticeDate() == null) {
            rebuildPracticeStreakFromHistory(userId, stats, zone, entitledOn)
                    .ifPresent(shielded -> saveShieldLogs(userId, shielded));
        }
        LocalDate today = LocalDate.now(zone);
        // LUT-723: 놓친 날(어제까지)을 방어권으로 이을 수 있으면 현재값 유지 + 이번 달 남은 방어권(구독 중일 때만)
        boolean entitledNow =
                subscription
                        .map(s -> s.isEntitled(LocalDateTime.now(ZoneOffset.UTC)))
                        .orElse(false);
        UserStats.PracticeView view = stats.practiceViewAsOf(today, entitledOn, entitledNow);
        return new PracticeStreakDto(
                view.currentDays(),
                stats.getMaxPracticeStreak() == null ? 0 : stats.getMaxPracticeStreak(),
                stats.getLastPracticeDate(),
                view.shieldsRemaining(),
                view.lastShieldDate());
    }

    /** LUT-723: 구독 행 — 조회 실패는 구독 없음으로(연속 실천 조회·반영을 막지 않는다) */
    private Optional<UserSubscription> findSubscription(String userId) {
        try {
            return userSubscriptionRepository.findByUserId(userId);
        } catch (Exception e) {
            log.warn("연속 실천 방어권 — 구독 조회 실패: userId={}, error={}", userId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * LUT-723: 그 날(유저 로컬)이 끝날 때 구독 중이었는가 — 방어권은 놓친 날이 끝날 때 쓴다. 그 날이 끝나기 전에 시작했고, 끝나는 순간까지 권한(활성·유예,
     * 무료 체험 포함)이 있었으면 참.
     */
    static Predicate<LocalDate> entitledOn(Optional<UserSubscription> subscription, ZoneId zone) {
        if (subscription.isEmpty()) {
            return day -> false;
        }
        UserSubscription s = subscription.get();
        return day -> {
            LocalDateTime dayEndUtc =
                    day.plusDays(1)
                            .atStartOfDay(zone)
                            .withZoneSameInstant(ZoneOffset.UTC)
                            .toLocalDateTime()
                            .minusSeconds(1);
            return (s.getStartedAt() == null || !s.getStartedAt().isAfter(dayEndUtc))
                    && s.isEntitled(dayEndUtc);
        };
    }

    /**
     * 가입일부터의 미션 완료 로컬 날짜 집합으로 연속 실천을 다시 센다. 이력 사이의 놓친 날은 그날 구독 중이었으면 방어권으로 잇는다(LUT-923 — 하루씩 반영할 때와
     * 같은 규칙). 실패해도 부른 쪽을 막지 않는다.
     *
     * @return 이력을 읽었으면 이력 사이에서 방어권으로 덮은 날(이력이 비어 아무것도 바꾸지 않았으면 빈 목록), 읽지 못했으면 empty
     */
    private Optional<List<LocalDate>> rebuildPracticeStreakFromHistory(
            String userId, UserStats stats, ZoneId zone, Predicate<LocalDate> entitledOn) {
        try {
            LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
            LocalDateTime createdAt = userQueryFacade.getCreatedAts(List.of(userId)).get(userId);
            LocalDateTime start =
                    createdAt != null
                            ? createdAt.minusDays(1)
                            : nowUtc.minusDays(PRACTICE_REBUILD_MAX_DAYS);
            Set<LocalDate> dates =
                    missionQueryFacade
                            .findMissionCompletedLocalDates(
                                    List.of(userId), start, nowUtc.plusDays(1), zone.getId())
                            .getOrDefault(userId, Set.of());
            List<LocalDate> shielded = stats.rebuildPracticeStreak(dates, entitledOn);
            log.info(
                    "연속 실천 재계산(LUT-717): userId={}, practiceDays={}, current={}, max={}, last={},"
                            + " shieldMonth={}, shieldsUsed={}",
                    userId,
                    dates.size(),
                    stats.getPracticeStreak(),
                    stats.getMaxPracticeStreak(),
                    stats.getLastPracticeDate(),
                    stats.getPracticeShieldMonth(),
                    stats.getPracticeShieldsUsed());
            return Optional.of(shielded);
        } catch (Exception e) {
            log.warn("연속 실천 재계산 실패 — 다음에 다시 시도: userId={}, error={}", userId, e.getMessage());
            return Optional.empty();
        }
    }

    /** LUT-924: 방어권으로 덮은 날을 기록한다 — 캘린더 표시와 알림(다음 날 아침, 방어권 배치)의 근거. 이미 있는 날은 그대로 둔다 */
    private void saveShieldLogs(String userId, List<LocalDate> shieldedDays) {
        for (LocalDate day : shieldedDays) {
            practiceShieldLogRepository.insertIfAbsent(userId, day);
        }
    }

    /**
     * LUT-924: 하루가 끝난 유저의 놓친 날을 방어권으로 덮고 기록한다(방어권 배치가 유저마다 부른다). 유저 로컬 자정에서 {@code
     * dayEndGraceMinutes} 가 지나기 전에는 아직 전날로 본다 — 자정 직후에 반영되는 완료(자정 자동 완료·자동 종료)가 먼저 들어오게 한다. 실천 이력이
     * 없는 유저(마지막 실천일 없음)는 건너뛴다(첫 조회·첫 완료 때 이력으로 채운다).
     *
     * @return 이번에 새로 덮은 날(없으면 빈 목록)
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public List<LocalDate> shieldMissedPracticeDays(
            String userId, Instant now, int dayEndGraceMinutes) {
        Optional<UserStats> found = userStatsRepository.findByUserId(userId);
        if (found.isEmpty() || found.get().getLastPracticeDate() == null) {
            return List.of();
        }
        UserStats stats = found.get();
        ZoneId zone = resolveUserZone(userId);
        LocalDate today = now.atZone(zone).minusMinutes(dayEndGraceMinutes).toLocalDate();
        List<LocalDate> shielded =
                stats.shieldMissedDays(today, entitledOn(findSubscription(userId), zone));
        saveShieldLogs(userId, shielded);
        if (!shielded.isEmpty()) {
            log.info(
                    "연속 실천 방어권 사용(LUT-924): userId={}, days={}, month={}, used={}",
                    userId,
                    shielded,
                    stats.getPracticeShieldMonth(),
                    stats.getPracticeShieldsUsed());
        }
        return shielded;
    }

    /** LUT-924: 그 기간(양끝 포함, 유저 로컬 날짜)에 방어권이 쓰인 날 — 오름차순 */
    public List<LocalDate> findPracticeShieldDates(String userId, LocalDate from, LocalDate to) {
        return practiceShieldLogRepository.findShieldDates(userId, from, to);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void undoMissionCompletion(String userId, boolean isGuildMission) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.decrementMissionCompletion();
        if (isGuildMission) {
            stats.decrementGuildMissionCompletion();
        }
        log.debug(
                "미션 완료 보상 처리: userId={}, totalCompletions={}",
                userId,
                stats.getTotalMissionCompletions());
    }

    /**
     * LUT-860: 취소한 수행의 완료 시각(UTC)을 유저 로컬 날짜로 바꿔, 그날의 연속 실천·활동 스트릭 반영을 되돌린다. 그날 다른 미션 완료가 남아 있으면
     * 아무것도 하지 않고, 그날 출석했으면 활동 스트릭은 그대로 둔다(출석도 활동이다). 수행 상태를 되돌린 뒤에 불러야 남은 완료를 바르게 센다.
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void undoMissionPractice(String userId, LocalDateTime completedAtUtc) {
        if (completedAtUtc == null) {
            return;
        }
        ZoneId zone = resolveUserZone(userId);
        LocalDate date =
                completedAtUtc.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDate();
        Set<LocalDate> remaining =
                missionQueryFacade
                        .findMissionCompletedLocalDates(
                                List.of(userId),
                                completedAtUtc.minusDays(2),
                                completedAtUtc.plusDays(2),
                                zone.getId())
                        .getOrDefault(userId, Set.of());
        if (remaining.contains(date)) {
            return;
        }
        UserStats stats = getOrCreateUserStats(userId);
        boolean practiceUndone = stats.undoPractice(date);
        if (practiceUndone) {
            // LUT-924: 그 실천이 덮었던 방어일은 되돌려졌다 — 기록도 지운다(다시 덮이면 새로 남는다)
            LocalDate covered = stats.practiceCoveredThrough();
            practiceShieldLogRepository.deleteByUserIdAndShieldDateAfter(
                    userId, covered != null ? covered : LocalDate.of(1970, 1, 1));
        }
        boolean streakUndone =
                !attendanceRecordRepository.existsByUserIdAndAttendanceDate(userId, date)
                        && stats.undoStreak(date);
        log.info(
                "미션 취소로 스트릭 되돌림: userId={}, date={}, practice={}, activity={}",
                userId,
                date,
                practiceUndone,
                streakUndone);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void recordMissionFullCompletion(String userId, int durationDays) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.incrementMissionFullCompletion(durationDays);
        log.debug(
                "미션 전체 완료 기록: userId={}, totalFullCompletions={}, durationDays={}, maxDuration={}",
                userId,
                stats.getTotalMissionFullCompletions(),
                durationDays,
                stats.getMaxCompletedMissionDuration());
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void undoMissionFullCompletion(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.decrementMissionFullCompletion();
        log.debug(
                "미션 전체 완료 보상 처리: userId={}, totalFullCompletions={}",
                userId,
                stats.getTotalMissionFullCompletions());
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void recordAchievementCompleted(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.incrementAchievementCompleted();
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void recordTitleAcquired(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.incrementTitleAcquired();
    }

    public int getCurrentStreak(String userId) {
        return userStatsRepository.findByUserId(userId).map(UserStats::getCurrentStreak).orElse(0);
    }

    public int getMaxStreak(String userId) {
        return userStatsRepository.findByUserId(userId).map(UserStats::getMaxStreak).orElse(0);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void incrementLikesReceived(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.incrementLikesReceived();
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void decrementLikesReceived(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.decrementLikesReceived();
    }

    /**
     * LUT-418: 길드 가입 카운터를 "가입해 본 distinct 길드 수"로 동기화한다.
     *
     * <p>이벤트마다 +1 하던 기존 방식은 같은 길드 탈퇴→재가입 반복으로 무한 누적됐다. guild_member는 탈퇴/추방/해체/회원탈퇴 모두 소프트 삭제(행
     * 보존)이고 재가입은 기존 행 재활성화라, 전 status 행 수를 그대로 덮어쓰면 재가입·중복 이벤트에 멱등이다. 탈퇴해도 이력 행은 남으므로 카운트가 줄지 않는다
     * (달성 업적 회수 방지).
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void syncGuildJoinCount(String userId) {
        long distinctGuilds = guildQueryFacade.countDistinctJoinedGuilds(userId);
        UserStats stats = getOrCreateUserStats(userId);
        stats.setGuildJoinCount((int) distinctGuilds);
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void incrementFriendCount(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.incrementFriendCount();
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void decrementFriendCount(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.decrementFriendCount();
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void incrementCommentsReceived(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.incrementCommentsReceived();
    }

    @Transactional(transactionManager = "gamificationTransactionManager")
    public void decrementCommentsReceived(String userId) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.decrementCommentsReceived();
    }

    /** 기존 사용자의 좋아요/친구 카운터 초기화 (일회성 마이그레이션용) */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public void syncCountersForUser(String userId, long likesReceived, int friendCount) {
        UserStats stats = getOrCreateUserStats(userId);
        stats.setTotalLikesReceived(likesReceived);
        stats.setFriendCount(friendCount);
    }

    /** LUT-405: streak 날짜 계산은 유저 preferred_timezone 기준 (실패 시 Asia/Seoul 폴백) */
    ZoneId resolveUserZone(String userId) {
        try {
            String timezone = userQueryFacade.getPreferredTimezone(userId);
            return ZoneId.of(timezone != null ? timezone : "Asia/Seoul");
        } catch (Exception e) {
            return ZoneId.of("Asia/Seoul");
        }
    }

    /** 랭킹 퍼센타일 계산 (상위 X%) */
    public Double calculateRankingPercentile(long rankingPoints) {
        long totalUsers = userStatsRepository.countTotalUsers();
        if (totalUsers == 0) {
            return 100.0;
        }
        long rank = userStatsRepository.calculateRank(rankingPoints);
        return Math.round((double) rank / totalUsers * 1000) / 10.0;
    }
}
