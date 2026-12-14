package io.pinkspider.leveluptogethermvp.gamificationservice.attendance.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.ExpSourceType;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.event.AchievementCheckRequestedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.attendance.domain.dto.AttendanceCheckInResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.attendance.domain.dto.MonthlyAttendanceResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.AttendanceRecord;
import io.pinkspider.leveluptogethermvp.gamificationservice.experience.application.UserExperienceService;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.AttendanceRecordRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.UserStatsService;
import io.pinkspider.leveluptogethermvp.metaservice.appsetting.application.AppSettingCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.attendancerewardconfig.application.AttendanceRewardConfigCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.attendancerewardconfig.domain.entity.AttendanceRewardConfig;
import io.pinkspider.leveluptogethermvp.metaservice.attendancerewardconfig.domain.enums.AttendanceRewardType;
import io.pinkspider.leveluptogethermvp.userservice.unit.user.infrastructure.UserRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class AttendanceServiceTest {

    @Mock private AttendanceRecordRepository attendanceRecordRepository;

    @Mock private AttendanceRewardConfigCacheService rewardConfigCacheService;

    @Mock private UserExperienceService userExperienceService;

    @Mock private UserStatsService userStatsService;

    @Mock private ApplicationEventPublisher eventPublisher;

    @Mock private UserRepository userRepository;

    @Mock private AttendanceRecordCreator attendanceRecordCreator;

    @Mock private AppSettingCacheService appSettingCacheService;

    @Mock private MessageSource messageSource;

    @InjectMocks private AttendanceService attendanceService;

    private static final String TEST_USER_ID = "test-user-123";
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient()
                .when(userRepository.findById(anyString()))
                .thenReturn(Optional.empty());
        // 보너스 문구 — 실제 번들 문장은 app 모듈 AttendanceBonusMessageTest 가 확인한다. 여기서는 언어와 인자만 드러낸다
        org.mockito.Mockito.lenient()
                .when(
                        messageSource.getMessage(
                                eq(AttendanceService.BONUS_REASON_KEY),
                                any(Object[].class),
                                any(Locale.class)))
                .thenAnswer(
                        inv -> {
                            Object[] args = inv.getArgument(1);
                            Locale locale = inv.getArgument(2);
                            return "bonus[" + locale.toLanguageTag() + "] +" + args[0] + " EXP";
                        });
        // LUT-708: 기본 마일스톤 7·14·30
        org.mockito.Mockito.lenient()
                .when(appSettingCacheService.getStoreReviewMilestoneDays())
                .thenReturn(List.of(7, 14, 30));
    }

    private LocalDate today() {
        return LocalDate.now(KST);
    }

    private AttendanceRecord createTestAttendanceRecord(
            Long id, String userId, LocalDate date, int consecutiveDays) {
        AttendanceRecord record = AttendanceRecord.create(userId, date, consecutiveDays);
        setId(record, id);
        record.setRewardExp(10);
        record.setBonusRewardExp(0);
        return record;
    }

    /**
     * LUT-539: 크리에이터(REQUIRES_NEW) 생성 성공을 흉내낸다 — 생성 뒤 서비스가 (userId, date) 로 재조회하므로 그 스텁을 저장된 행으로 바꿔
     * 둔다. (doReturn 은 mock 메서드를 실제 호출하지 않아 Answer 안에서 재스텁해도 안전)
     */
    private void stubCreate(AttendanceRecord saved) {
        doAnswer(
                        inv -> {
                            doReturn(Optional.of(saved))
                                    .when(attendanceRecordRepository)
                                    .findByUserIdAndAttendanceDate(
                                            saved.getUserId(), saved.getAttendanceDate());
                            return null;
                        })
                .when(attendanceRecordCreator)
                .create(
                        eq(saved.getUserId()),
                        eq(saved.getAttendanceDate()),
                        anyInt(),
                        anyInt(),
                        anyInt());
    }

    @Nested
    @DisplayName("checkIn 테스트")
    class CheckInTest {

        @Test
        @DisplayName("첫 출석 체크를 정상적으로 수행한다")
        void checkIn_firstTime_success() {
            // given
            LocalDate today = today();
            AttendanceRecord savedRecord = createTestAttendanceRecord(1L, TEST_USER_ID, today, 1);

            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.empty());
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(
                            TEST_USER_ID, today.minusDays(1)))
                    .thenReturn(Optional.empty());
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(
                            AttendanceRewardConfig.builder()
                                    .rewardType(AttendanceRewardType.DAILY)
                                    .rewardExp(10)
                                    .build());
            stubCreate(savedRecord);

            // when
            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            // then
            assertThat(result).isNotNull();
            assertThat(result.isAlreadyCheckedIn()).isFalse();
            verify(attendanceRecordCreator)
                    .create(eq(TEST_USER_ID), any(LocalDate.class), anyInt(), anyInt(), anyInt());
            verify(userExperienceService)
                    .addExperience(
                            eq(TEST_USER_ID),
                            anyInt(),
                            eq(ExpSourceType.EVENT),
                            anyLong(),
                            anyString(),
                            eq("기타"));
            // QA-113 / B11: 출석 시 user_stats streak 갱신 + 업적 체크가 트리거되어야 한다
            // (체크는 커밋 후 리스너에서 실행되도록 AchievementCheckRequestedEvent 발행으로 대체)
            verify(userStatsService).recordAttendance(TEST_USER_ID, today);
            verify(eventPublisher)
                    .publishEvent(
                            new AchievementCheckRequestedEvent(
                                    TEST_USER_ID, List.of("USER_STATS")));
        }

        @Test
        @DisplayName("LUT-539: 동시 요청이 먼저 출석 처리해 중복 키가 나도 500 없이 '이미 출석' 응답을 돌려주고 EXP 는 지급하지 않는다")
        void checkIn_duplicateRace_returnsAlreadyCheckedIn() {
            // given — 크리에이터(REQUIRES_NEW)가 중복 예외를 던지고, 상대 요청이 만든 행이 재조회에 잡힌다
            LocalDate today = today();
            AttendanceRecord createdByOther =
                    createTestAttendanceRecord(5L, TEST_USER_ID, today, 1);
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.empty(), Optional.of(createdByOther));
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(
                            TEST_USER_ID, today.minusDays(1)))
                    .thenReturn(Optional.empty());
            doThrow(new DataIntegrityViolationException("duplicate key"))
                    .when(attendanceRecordCreator)
                    .create(eq(TEST_USER_ID), eq(today), anyInt(), anyInt(), anyInt());

            // when
            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            // then
            assertThat(result.isAlreadyCheckedIn()).isTrue();
            verify(userExperienceService, never())
                    .addExperience(
                            anyString(), anyInt(), any(), anyLong(), anyString(), anyString());
            verify(userStatsService, never()).recordAttendance(anyString(), any());
        }

        @Test
        @DisplayName("LUT-539: 생성 후 재조회에 행이 없으면 IllegalStateException")
        void checkIn_missingAfterCreate_throws() {
            LocalDate today = today();
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.empty());
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(
                            TEST_USER_ID, today.minusDays(1)))
                    .thenReturn(Optional.empty());

            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () -> attendanceService.checkIn(TEST_USER_ID, "ko"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("after creation");
        }

        @Test
        @DisplayName("이미 출석한 경우 중복 출석으로 처리한다")
        void checkIn_alreadyCheckedIn() {
            // given
            LocalDate today = today();
            AttendanceRecord existingRecord =
                    createTestAttendanceRecord(1L, TEST_USER_ID, today, 1);

            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.of(existingRecord));

            // when
            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            // then
            assertThat(result).isNotNull();
            assertThat(result.isAlreadyCheckedIn()).isTrue();
            verify(attendanceRecordRepository, never()).save(any());
        }

        @Test
        @DisplayName("연속 출석 시 연속 일수가 증가한다")
        void checkIn_consecutiveDays_incremented() {
            // given
            LocalDate today = today();
            LocalDate yesterday = today.minusDays(1);

            AttendanceRecord yesterdayRecord =
                    createTestAttendanceRecord(1L, TEST_USER_ID, yesterday, 5);
            AttendanceRecord savedRecord = createTestAttendanceRecord(2L, TEST_USER_ID, today, 6);

            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.empty());
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, yesterday))
                    .thenReturn(Optional.of(yesterdayRecord));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(
                            AttendanceRewardConfig.builder()
                                    .rewardType(AttendanceRewardType.DAILY)
                                    .rewardExp(10)
                                    .build());
            stubCreate(savedRecord);

            // when
            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            // then
            assertThat(result).isNotNull();
            assertThat(result.isAlreadyCheckedIn()).isFalse();
        }

        @Test
        @DisplayName("3일 연속 출석 시 보너스 경험치를 지급한다")
        void checkIn_3dayStreak_bonusExp() {
            // given
            LocalDate today = today();
            LocalDate yesterday = today.minusDays(1);

            AttendanceRecord yesterdayRecord =
                    createTestAttendanceRecord(1L, TEST_USER_ID, yesterday, 2);
            AttendanceRecord savedRecord = createTestAttendanceRecord(2L, TEST_USER_ID, today, 3);
            savedRecord.setBonusRewardExp(20);

            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.empty());
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, yesterday))
                    .thenReturn(Optional.of(yesterdayRecord));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(
                            AttendanceRewardConfig.builder()
                                    .rewardType(AttendanceRewardType.DAILY)
                                    .rewardExp(10)
                                    .build());
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_3))
                    .thenReturn(
                            AttendanceRewardConfig.builder()
                                    .rewardType(AttendanceRewardType.CONSECUTIVE_3)
                                    .rewardExp(20)
                                    .build());
            stubCreate(savedRecord);

            // when
            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            // then
            assertThat(result).isNotNull();
            assertThat(result.getBonusReasons()).containsExactly("bonus[ko] +20 EXP");
        }
    }

    @Nested
    @DisplayName("checkIn 보너스·마일스톤 분기 테스트")
    class CheckInBonusBranchTest {

        private AttendanceRewardConfig config(AttendanceRewardType type, int exp) {
            return AttendanceRewardConfig.builder().rewardType(type).rewardExp(exp).build();
        }

        /** 어제 (n-1)일 연속 기록 + 오늘 저장 결과를 스텁한다 (DAILY 설정은 호출자가 결정) */
        private AttendanceRecord stubStreak(int consecutiveDays) {
            LocalDate today = today();
            AttendanceRecord yesterdayRecord =
                    createTestAttendanceRecord(
                            1L, TEST_USER_ID, today.minusDays(1), consecutiveDays - 1);
            AttendanceRecord savedRecord =
                    createTestAttendanceRecord(2L, TEST_USER_ID, today, consecutiveDays);
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.empty());
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(
                            TEST_USER_ID, today.minusDays(1)))
                    .thenReturn(Optional.of(yesterdayRecord));
            stubCreate(savedRecord);
            return savedRecord;
        }

        @Test
        @DisplayName("DAILY 보상 설정이 없으면 기본 경험치(10)를 지급한다")
        void checkIn_noDailyConfig_usesDefaultExp() {
            LocalDate today = today();
            AttendanceRecord savedRecord = createTestAttendanceRecord(1L, TEST_USER_ID, today, 1);
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.empty());
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(
                            TEST_USER_ID, today.minusDays(1)))
                    .thenReturn(Optional.empty());
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(null);
            stubCreate(savedRecord);

            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            assertThat(result.getBaseExp()).isEqualTo(10);
            verify(userExperienceService)
                    .addExperience(
                            eq(TEST_USER_ID),
                            eq(10),
                            eq(ExpSourceType.EVENT),
                            anyLong(),
                            anyString(),
                            eq("기타"));
        }

        @Test
        @DisplayName("지급 경험치 합계가 0이면 경험치를 지급하지 않는다")
        void checkIn_zeroTotalExp_skipsExperience() {
            LocalDate today = today();
            AttendanceRecord savedRecord = createTestAttendanceRecord(1L, TEST_USER_ID, today, 1);
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.empty());
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(
                            TEST_USER_ID, today.minusDays(1)))
                    .thenReturn(Optional.empty());
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(config(AttendanceRewardType.DAILY, 0));
            stubCreate(savedRecord);

            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            assertThat(result.getTotalExp()).isZero();
            verify(userExperienceService, never())
                    .addExperience(
                            anyString(), anyInt(), any(), anyLong(), anyString(), anyString());
            verify(userStatsService).recordAttendance(TEST_USER_ID, today);
        }

        @Test
        @DisplayName("7일 연속 출석 — 7일 보너스를 지급하고 스트릭 마일스톤 이벤트를 발행한다")
        void checkIn_7dayStreak_bonusAndMilestoneEvent() {
            stubStreak(7);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(config(AttendanceRewardType.DAILY, 10));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_3))
                    .thenReturn(null);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_7))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_7, 50));

            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            assertThat(result.getBonusExp()).isEqualTo(50);
            assertThat(result.getBonusReasons()).containsExactly("bonus[ko] +50 EXP");
            verify(eventPublisher)
                    .publishEvent(
                            org.mockito.ArgumentMatchers.argThat(
                                    (Object e) ->
                                            e
                                                            instanceof
                                                            io.pinkspider.global.event
                                                                                    .AttendanceStreakEvent
                                                                            ev
                                                    && ev.userId().equals(TEST_USER_ID)
                                                    && ev.streakDays() == 7));
        }

        @Test
        @DisplayName("14일 연속 출석 — 14일 보너스만 지급한다 (3·7일 설정이 있어도 정확히 그 날만)")
        void checkIn_14dayStreak_bonus14Only() {
            stubStreak(14);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(config(AttendanceRewardType.DAILY, 10));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_3))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_3, 20));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_7))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_7, 50));
            when(rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_14))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_14, 100));

            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            assertThat(result.getBonusExp()).isEqualTo(100);
            assertThat(result.getBonusReasons()).containsExactly("bonus[ko] +100 EXP");
            verify(eventPublisher)
                    .publishEvent(
                            org.mockito.ArgumentMatchers.argThat(
                                    (Object e) ->
                                            e
                                                            instanceof
                                                            io.pinkspider.global.event
                                                                                    .AttendanceStreakEvent
                                                                            ev
                                                    && ev.userId().equals(TEST_USER_ID)
                                                    && ev.streakDays() == 14));
        }

        @Test
        @DisplayName("30일 연속 출석 — 30일 보너스만 지급한다")
        void checkIn_30dayStreak_bonus30Only() {
            stubStreak(30);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(config(AttendanceRewardType.DAILY, 10));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_3))
                    .thenReturn(null);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_7))
                    .thenReturn(null);
            when(rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_14))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_14, 100));
            when(rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_30))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_30, 300));

            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            assertThat(result.getBonusExp()).isEqualTo(300);
            assertThat(result.getBonusReasons()).containsExactly("bonus[ko] +300 EXP");
        }

        @ParameterizedTest(name = "Accept-Language \"{0}\" → 문구 언어 {1}")
        @CsvSource(
                value = {
                    "en|en",
                    "ja|ja",
                    "ar|ar",
                    "zh|zh",
                    "zh-CN|zh",
                    "ko-KR,ko;q=0.9,en;q=0.8|ko",
                    // 기본 5개 언어 밖(번체 중국어 포함)·헤더 없음은 영어
                    "zh-TW|en",
                    "es-MX|en",
                    "NULL|en"
                },
                delimiter = '|',
                nullValues = "NULL")
        @DisplayName("보너스 문구는 요청 언어(Accept-Language)로 만든다")
        void checkIn_bonusReasonFollowsAcceptLanguage(String acceptLanguage, String expected) {
            stubStreak(3);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(config(AttendanceRewardType.DAILY, 10));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_3))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_3, 20));

            AttendanceCheckInResponse result =
                    attendanceService.checkIn(TEST_USER_ID, acceptLanguage);

            assertThat(result.getBonusReasons()).containsExactly("bonus[" + expected + "] +20 EXP");
        }

        @Test
        @DisplayName("보너스 경험치는 문자열 인자로 넘긴다 — 숫자로 넘기면 언어에 따라 1,000·아랍 숫자로 바뀐다")
        void checkIn_bonusReasonPassesExpAsString() {
            stubStreak(30);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(config(AttendanceRewardType.DAILY, 10));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_3))
                    .thenReturn(null);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_7))
                    .thenReturn(null);
            when(rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_14))
                    .thenReturn(null);
            when(rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_30))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_30, 1000));

            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ar");

            assertThat(result.getBonusExp()).isEqualTo(1000);
            verify(messageSource)
                    .getMessage(
                            AttendanceService.BONUS_REASON_KEY,
                            new Object[] {"1000"},
                            Locale.forLanguageTag("ar"));
            assertThat(result.getBonusReasons()).containsExactly("bonus[ar] +1000 EXP");
        }

        @Test
        @DisplayName("보너스 설정의 경험치가 0 이면 보너스 문구를 만들지 않는다")
        void checkIn_zeroBonusExp_noBonusReason() {
            stubStreak(3);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(config(AttendanceRewardType.DAILY, 10));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_3))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_3, 0));

            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            assertThat(result.getBonusExp()).isZero();
            assertThat(result.getBonusReasons()).isEmpty();
            verify(messageSource, never())
                    .getMessage(anyString(), any(Object[].class), any(Locale.class));
        }

        @Test
        @DisplayName("31일 연속 출석 — 모든 보너스 설정이 있어도 정확한 날이 아니라 보너스가 없다")
        void checkIn_31dayStreak_noBonus() {
            stubStreak(31);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(config(AttendanceRewardType.DAILY, 10));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_3))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_3, 20));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.CONSECUTIVE_7))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_7, 50));
            when(rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_14))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_14, 100));
            when(rewardConfigCacheService.getConfigByRewardType(
                            AttendanceRewardType.CONSECUTIVE_30))
                    .thenReturn(config(AttendanceRewardType.CONSECUTIVE_30, 300));

            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            assertThat(result.getBonusExp()).isZero();
            assertThat(result.getBonusReasons()).isEmpty();
            verify(eventPublisher, never())
                    .publishEvent(any(io.pinkspider.global.event.AttendanceStreakEvent.class));
        }

        @Test
        @DisplayName("30일 연속 출석 — 보너스 설정이 하나도 없으면 보너스 없이 마일스톤 이벤트만 발행한다")
        void checkIn_30dayStreak_noConfigs_noBonus() {
            stubStreak(30);
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(config(AttendanceRewardType.DAILY, 10));

            AttendanceCheckInResponse result = attendanceService.checkIn(TEST_USER_ID, "ko");

            assertThat(result.getBonusExp()).isZero();
            assertThat(result.getBonusReasons()).isEmpty();
            verify(eventPublisher)
                    .publishEvent(
                            org.mockito.ArgumentMatchers.argThat(
                                    (Object e) ->
                                            e
                                                            instanceof
                                                            io.pinkspider.global.event
                                                                                    .AttendanceStreakEvent
                                                                            ev
                                                    && ev.userId().equals(TEST_USER_ID)
                                                    && ev.streakDays() == 30));
        }
    }

    @Nested
    @DisplayName("hasCheckedInToday 테스트")
    class HasCheckedInTodayTest {

        @Test
        @DisplayName("오늘 출석했으면 true를 반환한다")
        void hasCheckedInToday_true() {
            // given
            when(attendanceRecordRepository.existsByUserIdAndAttendanceDate(TEST_USER_ID, today()))
                    .thenReturn(true);

            // when
            boolean result = attendanceService.hasCheckedInToday(TEST_USER_ID);

            // then
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("오늘 출석하지 않았으면 false를 반환한다")
        void hasCheckedInToday_false() {
            // given
            when(attendanceRecordRepository.existsByUserIdAndAttendanceDate(TEST_USER_ID, today()))
                    .thenReturn(false);

            // when
            boolean result = attendanceService.hasCheckedInToday(TEST_USER_ID);

            // then
            assertThat(result).isFalse();
        }
    }

    @Nested
    @DisplayName("getMonthlyAttendance 테스트")
    class GetMonthlyAttendanceTest {

        @Test
        @DisplayName("월별 출석 현황을 조회한다")
        void getMonthlyAttendance_success() {
            // given
            String yearMonth = "2024-01";
            List<AttendanceRecord> records =
                    List.of(
                            createTestAttendanceRecord(
                                    1L, TEST_USER_ID, LocalDate.of(2024, 1, 1), 1),
                            createTestAttendanceRecord(
                                    2L, TEST_USER_ID, LocalDate.of(2024, 1, 2), 2),
                            createTestAttendanceRecord(
                                    3L, TEST_USER_ID, LocalDate.of(2024, 1, 3), 3));

            when(attendanceRecordRepository.findByUserIdAndYearMonthOrderByDayOfMonthAsc(
                            TEST_USER_ID, yearMonth))
                    .thenReturn(records);
            when(attendanceRecordRepository.findLatestByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(records.get(2)));
            when(attendanceRecordRepository.findMaxConsecutiveDaysByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(5));

            // when
            MonthlyAttendanceResponse result =
                    attendanceService.getMonthlyAttendance(TEST_USER_ID, yearMonth);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getYearMonth()).isEqualTo(yearMonth);
            assertThat(result.getAttendedDays()).isEqualTo(3);
            assertThat(result.getTotalDays()).isEqualTo(31);
            assertThat(result.getMaxStreak()).isEqualTo(5);
        }

        @Test
        @DisplayName("yearMonth가 null이면 현재 월을 조회한다")
        void getMonthlyAttendance_nullYearMonth_usesCurrentMonth() {
            // given
            LocalDate now = today();
            String currentYearMonth =
                    now.getYear() + "-" + String.format("%02d", now.getMonthValue());

            when(attendanceRecordRepository.findByUserIdAndYearMonthOrderByDayOfMonthAsc(
                            TEST_USER_ID, currentYearMonth))
                    .thenReturn(List.of());
            when(attendanceRecordRepository.findLatestByUserId(TEST_USER_ID))
                    .thenReturn(Optional.empty());
            when(attendanceRecordRepository.findMaxConsecutiveDaysByUserId(TEST_USER_ID))
                    .thenReturn(Optional.empty());

            // when
            MonthlyAttendanceResponse result =
                    attendanceService.getMonthlyAttendance(TEST_USER_ID, null);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getYearMonth()).isEqualTo(currentYearMonth);
        }
    }

    @Nested
    @DisplayName("getCurrentStreak 테스트")
    class GetCurrentStreakTest {

        @Test
        @DisplayName("오늘 출석한 경우 현재 연속 일수를 반환한다")
        void getCurrentStreak_checkedInToday() {
            // given
            LocalDate today = today();
            AttendanceRecord record = createTestAttendanceRecord(1L, TEST_USER_ID, today, 5);

            when(attendanceRecordRepository.findLatestByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(record));

            // when
            int result = attendanceService.getCurrentStreak(TEST_USER_ID);

            // then
            assertThat(result).isEqualTo(5);
        }

        @Test
        @DisplayName("어제 출석한 경우 현재 연속 일수를 반환한다")
        void getCurrentStreak_checkedInYesterday() {
            // given
            LocalDate yesterday = today().minusDays(1);
            AttendanceRecord record = createTestAttendanceRecord(1L, TEST_USER_ID, yesterday, 3);

            when(attendanceRecordRepository.findLatestByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(record));

            // when
            int result = attendanceService.getCurrentStreak(TEST_USER_ID);

            // then
            assertThat(result).isEqualTo(3);
        }

        @Test
        @DisplayName("출석 기록이 없으면 0을 반환한다")
        void getCurrentStreak_noRecord() {
            // given
            when(attendanceRecordRepository.findLatestByUserId(TEST_USER_ID))
                    .thenReturn(Optional.empty());

            // when
            int result = attendanceService.getCurrentStreak(TEST_USER_ID);

            // then
            assertThat(result).isZero();
        }

        @Test
        @DisplayName("2일 이상 출석하지 않으면 0을 반환한다")
        void getCurrentStreak_streakBroken() {
            // given
            LocalDate twoDaysAgo = today().minusDays(2);
            AttendanceRecord record = createTestAttendanceRecord(1L, TEST_USER_ID, twoDaysAgo, 10);

            when(attendanceRecordRepository.findLatestByUserId(TEST_USER_ID))
                    .thenReturn(Optional.of(record));

            // when
            int result = attendanceService.getCurrentStreak(TEST_USER_ID);

            // then
            assertThat(result).isZero();
        }
    }

    @Nested
    @DisplayName("initializeDefaultRewardConfigs 테스트")
    class InitializeDefaultRewardConfigsTest {

        @Test
        @DisplayName("캐시 서비스에 위임한다")
        void initializeDefaultRewardConfigs_delegatesToCacheService() {
            // when
            attendanceService.initializeDefaultRewardConfigs();

            // then
            verify(rewardConfigCacheService).initializeDefaultRewardConfigs();
        }
    }

    @Nested
    @DisplayName("countAttendanceDays 테스트 (QA-221)")
    class CountAttendanceDaysTest {

        @Test
        @DisplayName("가입 후 실제 출석한 총 일수를 반환한다")
        void countAttendanceDays_returnsAttendanceRecordCount() {
            // given
            when(attendanceRecordRepository.countByUserId(TEST_USER_ID)).thenReturn(42L);

            // when
            long result = attendanceService.countAttendanceDays(TEST_USER_ID);

            // then
            assertThat(result).isEqualTo(42L);
        }
    }

    @Nested
    @DisplayName("LUT-708: 스토어 평가 팝업 요청 시점(store_review_due)")
    class StoreReviewDue {

        private AttendanceCheckInResponse checkInWithStreak(int consecutiveDays) {
            LocalDate today = today();
            AttendanceRecord savedRecord =
                    createTestAttendanceRecord(1L, TEST_USER_ID, today, consecutiveDays);
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(Optional.empty());
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(
                            TEST_USER_ID, today.minusDays(1)))
                    .thenReturn(
                            Optional.of(
                                    createTestAttendanceRecord(
                                            2L,
                                            TEST_USER_ID,
                                            today.minusDays(1),
                                            consecutiveDays - 1)));
            when(rewardConfigCacheService.getConfigByRewardType(AttendanceRewardType.DAILY))
                    .thenReturn(
                            AttendanceRewardConfig.builder()
                                    .rewardType(AttendanceRewardType.DAILY)
                                    .rewardExp(10)
                                    .build());
            stubCreate(savedRecord);
            return attendanceService.checkIn(TEST_USER_ID, "ko");
        }

        @Test
        @DisplayName("연속 일수가 설정 마일스톤(기본 7)과 같으면 true")
        void dueOnMilestone() {
            assertThat(checkInWithStreak(7).getStoreReviewDue()).isTrue();
        }

        @Test
        @DisplayName("마일스톤이 아니면 false, 이미 출석한 응답도 false")
        void notDueOtherwise() {
            assertThat(checkInWithStreak(5).getStoreReviewDue()).isFalse();

            LocalDate today = today();
            when(attendanceRecordRepository.findByUserIdAndAttendanceDate(TEST_USER_ID, today))
                    .thenReturn(
                            Optional.of(createTestAttendanceRecord(3L, TEST_USER_ID, today, 7)));
            assertThat(attendanceService.checkIn(TEST_USER_ID, "ko").getStoreReviewDue()).isFalse();
        }

        @Test
        @DisplayName("설정 조회가 실패하면 출석은 그대로 성공하고 false")
        void settingFailureDoesNotBlockCheckIn() {
            when(appSettingCacheService.getStoreReviewMilestoneDays())
                    .thenThrow(new IllegalStateException("redis down"));

            AttendanceCheckInResponse result = checkInWithStreak(14);

            assertThat(result.isAlreadyCheckedIn()).isFalse();
            assertThat(result.getStoreReviewDue()).isFalse();
        }
    }

    @Nested
    @DisplayName("findUserIdsAttendedSince 테스트 (LUT-969)")
    class FindUserIdsAttendedSinceTest {

        private final java.time.LocalDateTime since = java.time.LocalDateTime.of(2026, 9, 14, 1, 0);

        @Test
        @DisplayName("출석 날짜는 하루 앞에서부터 보고(유저 시간대 날짜), 정확한 시각은 그대로 넘긴다")
        void passesDateWithOneDaySlack() {
            // given
            List<String> userIds = List.of("u1", "u2");
            when(attendanceRecordRepository.findUserIdsAttendedSince(
                            userIds, LocalDate.of(2026, 9, 13), since))
                    .thenReturn(List.of("u2"));

            // when
            Set<String> attended = attendanceService.findUserIdsAttendedSince(userIds, since);

            // then
            assertThat(attended).containsExactly("u2");
        }

        @Test
        @DisplayName("유저가 많으면 500명씩 나눠 조회하고 결과를 합친다 — 같은 ID 는 한 번만 넘긴다")
        void chunksLargeInput() {
            // given
            List<String> userIds = new ArrayList<>();
            for (int i = 0; i < 501; i++) {
                userIds.add("user-" + i);
            }
            userIds.add("user-0");
            when(attendanceRecordRepository.findUserIdsAttendedSince(any(), any(), eq(since)))
                    .thenAnswer(
                            inv -> {
                                java.util.Collection<String> chunk = inv.getArgument(0);
                                return chunk.contains("user-0")
                                        ? List.of("user-0")
                                        : List.of("user-500");
                            });

            // when
            Set<String> attended = attendanceService.findUserIdsAttendedSince(userIds, since);

            // then
            assertThat(attended).containsExactlyInAnyOrder("user-0", "user-500");
            org.mockito.ArgumentCaptor<java.util.Collection<String>> chunks =
                    org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
            verify(attendanceRecordRepository, org.mockito.Mockito.times(2))
                    .findUserIdsAttendedSince(chunks.capture(), any(), eq(since));
            assertThat(chunks.getAllValues().get(0)).hasSize(500);
            assertThat(chunks.getAllValues().get(1)).containsExactly("user-500");
        }

        @Test
        @DisplayName("유저가 없거나 기준 시각이 없으면 조회하지 않고 빈 집합")
        void emptyInput() {
            assertThat(attendanceService.findUserIdsAttendedSince(List.of(), since)).isEmpty();
            assertThat(attendanceService.findUserIdsAttendedSince(null, since)).isEmpty();
            assertThat(attendanceService.findUserIdsAttendedSince(List.of("u1"), null)).isEmpty();

            verify(attendanceRecordRepository, never())
                    .findUserIdsAttendedSince(any(), any(), any());
        }
    }
}
