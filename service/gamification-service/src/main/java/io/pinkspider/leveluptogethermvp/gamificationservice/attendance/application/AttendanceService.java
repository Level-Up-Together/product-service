package io.pinkspider.leveluptogethermvp.gamificationservice.attendance.application;

import static io.pinkspider.leveluptogethermvp.metaservice.domain.entity.MissionCategory.DEFAULT_CATEGORY_NAME;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.global.event.AttendanceStreakEvent;
import io.pinkspider.global.translation.enums.SupportedLocale;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.event.AchievementCheckRequestedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.attendance.domain.dto.AttendanceCheckInResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.attendance.domain.dto.AttendanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.attendance.domain.dto.MonthlyAttendanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.AttendanceRecord;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.AttendanceRecordRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.UserStatsService;
import io.pinkspider.leveluptogethermvp.metaservice.appsetting.application.AppSettingCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.attendancerewardconfig.application.AttendanceRewardConfigCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.attendancerewardconfig.domain.entity.AttendanceRewardConfig;
import io.pinkspider.leveluptogethermvp.metaservice.attendancerewardconfig.domain.enums.AttendanceRewardType;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.domain.entity.Users;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "gamificationTransactionManager", readOnly = true)
public class AttendanceService {

    private final AttendanceRecordRepository attendanceRecordRepository;
    private final AttendanceRewardConfigCacheService rewardConfigCacheService;
    private final UserExperienceService userExperienceService;
    private final UserStatsService userStatsService;
    private final ApplicationEventPublisher eventPublisher;
    private final UserRepository userRepository;
    private final AttendanceRecordCreator attendanceRecordCreator;
    private final AppSettingCacheService appSettingCacheService;

    private final MessageSource messageSource;

    private static final int DEFAULT_DAILY_EXP = 10;
    private static final Set<Integer> STREAK_MILESTONES = Set.of(7, 14, 30, 60, 90);

    /** 연속 출석 보너스 한 건의 문구 키 — {0} = 그 보너스의 경험치 */
    static final String BONUS_REASON_KEY = "attendance.bonus.streak";

    /**
     * @param acceptLanguage 요청의 Accept-Language — 응답 {@code bonus_reasons} 문구의 언어(ko·en·ja·ar·zh,
     *     없거나 그 밖이면 영어)
     */
    @Transactional(transactionManager = "gamificationTransactionManager")
    public AttendanceCheckInResponse checkIn(String userId, String acceptLanguage) {
        LocalDate today = LocalDate.now(resolveUserZone(userId));

        // 이미 출석했는지 확인
        Optional<AttendanceRecord> existingRecord =
                attendanceRecordRepository.findByUserIdAndAttendanceDate(userId, today);

        if (existingRecord.isPresent()) {
            return AttendanceCheckInResponse.alreadyCheckedIn(
                    AttendanceResponse.from(existingRecord.get()));
        }

        // 연속 출석 일수 계산
        int consecutiveDays = calculateConsecutiveDays(userId, today);

        // 기본 보상 경험치
        int baseExp = getBaseRewardExp();

        // 보너스 경험치 계산
        List<String> bonusReasons = new ArrayList<>();
        int bonusExp =
                calculateBonusExp(consecutiveDays, bonusReasons, responseLocale(acceptLanguage));

        // 출석 기록 생성 — LUT-539: insert 는 REQUIRES_NEW 전용 빈에서. 같은 트랜잭션에서 saveAndFlush + catch 하면
        // 제약 위반이 세션을 오염시켜(rollback-only) "이미 출석" 응답을 만들어도 커밋 시 500 이 났다.
        try {
            attendanceRecordCreator.create(userId, today, consecutiveDays, baseExp, bonusExp);
        } catch (DataIntegrityViolationException e) {
            // 레이스 컨디션: 다른 요청이 먼저 출석 처리한 경우 — 내부 트랜잭션만 롤백됐으므로 여기서 재조회해 응답한다
            log.debug("출석 체크 중복 감지, 기존 레코드 조회: userId={}, date={}", userId, today);
            return attendanceRecordRepository
                    .findByUserIdAndAttendanceDate(userId, today)
                    .map(
                            existing ->
                                    AttendanceCheckInResponse.alreadyCheckedIn(
                                            AttendanceResponse.from(existing)))
                    .orElseThrow(
                            () ->
                                    new IllegalStateException(
                                            "AttendanceRecord not found after duplicate key error:"
                                                    + " userId="
                                                    + userId
                                                    + ", date="
                                                    + today));
        }

        // 생성 후 재조회 — 내부 트랜잭션이 만든 행을 이 컨텍스트의 managed 엔티티로 얻는다 (반환값 의존 금지)
        AttendanceRecord savedRecord =
                attendanceRecordRepository
                        .findByUserIdAndAttendanceDate(userId, today)
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "AttendanceRecord not found after creation: userId="
                                                        + userId
                                                        + ", date="
                                                        + today));

        // 경험치 지급
        int totalExp = baseExp + bonusExp;
        if (totalExp > 0) {
            userExperienceService.addExperience(
                    userId,
                    totalExp,
                    ExpSourceType.EVENT,
                    savedRecord.getId(),
                    "출석 체크 보상" + (consecutiveDays > 1 ? " (" + consecutiveDays + "일 연속)" : ""),
                    DEFAULT_CATEGORY_NAME);
        }

        // QA-113 / B11: user_stats streak 갱신 + USER_STATS 기반 업적 체크.
        // 체크는 AFTER_COMMIT 리스너에서 수행 — 인라인 체크(REQUIRES_NEW)는 방금 갱신된 streak 을 읽지 못한다.
        userStatsService.recordAttendance(userId, today);
        eventPublisher.publishEvent(
                new AchievementCheckRequestedEvent(userId, List.of("USER_STATS")));

        // 연속 출석 마일스톤 달성 시 피드 프로젝션 이벤트 발행
        if (STREAK_MILESTONES.contains(consecutiveDays)) {
            eventPublisher.publishEvent(new AttendanceStreakEvent(userId, consecutiveDays));
        }

        log.info(
                "출석 체크 완료: userId={}, consecutiveDays={}, totalExp={}",
                userId,
                consecutiveDays,
                totalExp);

        return AttendanceCheckInResponse.success(
                AttendanceResponse.from(savedRecord),
                baseExp,
                bonusExp,
                bonusReasons,
                isStoreReviewDue(savedRecord.getConsecutiveDays()));
    }

    /**
     * LUT-708: 이번 연속 일수가 어드민 설정 마일스톤(meta app_setting, 기본 7·14·30)에 있으면 웹이 OS 평가 팝업을 요청한다. 설정 조회가
     * 실패해도 출석 체크는 막지 않는다(false).
     */
    boolean isStoreReviewDue(Integer consecutiveDays) {
        if (consecutiveDays == null || consecutiveDays <= 0) {
            return false;
        }
        try {
            return appSettingCacheService.getStoreReviewMilestoneDays().contains(consecutiveDays);
        } catch (RuntimeException e) {
            log.warn("스토어 평가 마일스톤 설정 조회 실패 — 요청 안 함: {}", e.getMessage());
            return false;
        }
    }

    public boolean hasCheckedInToday(String userId) {
        return attendanceRecordRepository.existsByUserIdAndAttendanceDate(
                userId, LocalDate.now(resolveUserZone(userId)));
    }

    /** QA-221: 가입 후 실제 출석한 총 일수 — 프로필 "함께한 일수" 표기용 */
    public long countAttendanceDays(String userId) {
        return attendanceRecordRepository.countByUserId(userId);
    }

    /** 한 번에 IN 절로 넘기는 유저 수 */
    private static final int ATTENDED_SINCE_CHUNK = 500;

    /**
     * LUT-969: 그 시각(UTC) 이후 출석한 적이 있는 유저 ID — 길드 마스터 자동 승계 판정용.
     *
     * <p>출석 날짜는 유저 시간대의 날짜라 UTC 날짜보다 하루 이를 수 있다. 그래서 날짜 조건은 하루 앞에서 시작하고, 정확한 시각은 출석 행이 만들어진 시각으로
     * 거른다.
     */
    public Set<String> findUserIdsAttendedSince(Collection<String> userIds, LocalDateTime since) {
        if (userIds == null || userIds.isEmpty() || since == null) {
            return Set.of();
        }
        List<String> ids = userIds.stream().distinct().toList();
        LocalDate fromDate = since.toLocalDate().minusDays(1);
        Set<String> attended = new HashSet<>();
        for (int i = 0; i < ids.size(); i += ATTENDED_SINCE_CHUNK) {
            List<String> chunk = ids.subList(i, Math.min(i + ATTENDED_SINCE_CHUNK, ids.size()));
            attended.addAll(
                    attendanceRecordRepository.findUserIdsAttendedSince(chunk, fromDate, since));
        }
        return attended;
    }

    public MonthlyAttendanceResponse getMonthlyAttendance(String userId, String yearMonth) {
        LocalDate userToday = LocalDate.now(resolveUserZone(userId));
        String targetYearMonth =
                yearMonth != null
                        ? yearMonth
                        : userToday.getYear()
                                + "-"
                                + String.format("%02d", userToday.getMonthValue());

        List<AttendanceRecord> records =
                attendanceRecordRepository.findByUserIdAndYearMonthOrderByDayOfMonthAsc(
                        userId, targetYearMonth);

        Set<Integer> attendedDays =
                records.stream().map(AttendanceRecord::getDayOfMonth).collect(Collectors.toSet());

        int totalExpEarned = records.stream().mapToInt(AttendanceRecord::getTotalRewardExp).sum();

        // 해당 월의 총 일수
        String[] parts = targetYearMonth.split("-");
        YearMonth ym = YearMonth.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        int totalDays = ym.lengthOfMonth();

        // 현재 연속 출석 일수
        int currentStreak = getCurrentStreak(userId);

        // 최대 연속 출석 일수
        int maxStreak = attendanceRecordRepository.findMaxConsecutiveDaysByUserId(userId).orElse(0);

        return MonthlyAttendanceResponse.builder()
                .yearMonth(targetYearMonth)
                .totalDays(totalDays)
                .attendedDays(records.size())
                .currentStreak(currentStreak)
                .maxStreak(maxStreak)
                .attendedDayList(attendedDays)
                .totalExpEarned(totalExpEarned)
                .records(records.stream().map(AttendanceResponse::from).toList())
                .build();
    }

    public int getCurrentStreak(String userId) {
        Optional<AttendanceRecord> latestRecord =
                attendanceRecordRepository.findLatestByUserId(userId);

        if (latestRecord.isEmpty()) {
            return 0;
        }

        AttendanceRecord record = latestRecord.get();
        LocalDate today = LocalDate.now(resolveUserZone(userId));

        // 어제나 오늘 출석했으면 연속 출석 유지
        if (record.getAttendanceDate().equals(today)
                || record.getAttendanceDate().equals(today.minusDays(1))) {
            return record.getConsecutiveDays();
        }

        return 0;
    }

    private int calculateConsecutiveDays(String userId, LocalDate today) {
        Optional<AttendanceRecord> yesterdayRecord =
                attendanceRecordRepository.findByUserIdAndAttendanceDate(
                        userId, today.minusDays(1));

        if (yesterdayRecord.isPresent()) {
            return yesterdayRecord.get().getConsecutiveDays() + 1;
        }

        return 1;
    }

    private int getBaseRewardExp() {
        AttendanceRewardConfig config =
                rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY);
        return config != null ? config.getRewardExp() : DEFAULT_DAILY_EXP;
    }

    private int calculateBonusExp(int consecutiveDays, List<String> bonusReasons, Locale locale) {
        int totalBonus = 0;

        // 연속 출석 보너스 체크
        if (consecutiveDays >= 3) {
            AttendanceRewardConfig bonus3 =
                    rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_3);
            if (bonus3 != null && consecutiveDays == 3) {
                totalBonus += bonus3.getRewardExp();
                addBonusReason(bonusReasons, bonus3.getRewardExp(), locale);
            }
        }

        if (consecutiveDays >= 7) {
            AttendanceRewardConfig bonus7 =
                    rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_7);
            if (bonus7 != null && consecutiveDays == 7) {
                totalBonus += bonus7.getRewardExp();
                addBonusReason(bonusReasons, bonus7.getRewardExp(), locale);
            }
        }

        if (consecutiveDays >= 14) {
            AttendanceRewardConfig bonus14 =
                    rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_14);
            if (bonus14 != null && consecutiveDays == 14) {
                totalBonus += bonus14.getRewardExp();
                addBonusReason(bonusReasons, bonus14.getRewardExp(), locale);
            }
        }

        if (consecutiveDays >= 30) {
            AttendanceRewardConfig bonus30 =
                    rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_30);
            if (bonus30 != null && consecutiveDays == 30) {
                totalBonus += bonus30.getRewardExp();
                addBonusReason(bonusReasons, bonus30.getRewardExp(), locale);
            }
        }

        return totalBonus;
    }

    /**
     * 보너스 한 건의 문구 — "연속 출석 보너스 +N EXP". 연속 일수는 화면이 따로 보여 주므로 넣지 않는다. 경험치는 문자열로 넘긴다: 숫자로 넘기면
     * MessageFormat 이 언어에 따라 자릿수 구분 기호·아랍 숫자로 바꾼다(앱의 다른 숫자 표기는 서양 숫자). 보너스가 0 이하면 줄을 만들지 않는다("+0
     * EXP").
     */
    private void addBonusReason(List<String> bonusReasons, int bonusExp, Locale locale) {
        if (bonusExp <= 0) {
            return;
        }
        bonusReasons.add(
                messageSource.getMessage(
                        BONUS_REASON_KEY, new Object[] {String.valueOf(bonusExp)}, locale));
    }

    /** 응답 문구의 언어 — 다른 API 와 같은 규칙(기본 5개 언어, 헤더가 없거나 그 밖이면 영어) */
    private static Locale responseLocale(String acceptLanguage) {
        return Locale.forLanguageTag(SupportedLocale.extractLanguageCode(acceptLanguage));
    }

    public void initializeDefaultRewardConfigs() {
        rewardConfigCacheService.initializeDefaultRewardConfigs();
    }

    private ZoneId resolveUserZone(String userId) {
        try {
            String timezone =
                    userRepository
                            .findById(userId)
                            .map(Users::getPreferredTimezone)
                            .orElse("Asia/Seoul");
            return ZoneId.of(timezone);
        } catch (Exception e) {
            return ZoneId.of("Asia/Seoul");
        }
    }
}
