package io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class UserStatsTest {

    private static final LocalDate BASE = LocalDate.of(2026, 8, 21);

    private UserStats statsWithStreak(int streak, LocalDate lastActivityDate) {
        UserStats stats =
                UserStats.builder()
                        .userId("user-1")
                        .currentStreak(streak)
                        .maxStreak(streak)
                        .lastActivityDate(lastActivityDate)
                        .build();
        return stats;
    }

    @Nested
    @DisplayName("updateStreak 테스트")
    class UpdateStreakTest {

        @Test
        @DisplayName("첫 활동이면 streak 1로 시작한다")
        void firstActivity() {
            UserStats stats = statsWithStreak(0, null);

            stats.updateStreak(BASE);

            assertThat(stats.getCurrentStreak()).isEqualTo(1);
            assertThat(stats.getMaxStreak()).isEqualTo(1);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE);
        }

        @Test
        @DisplayName("다음 날 활동이면 streak이 증가한다")
        void consecutiveDay() {
            UserStats stats = statsWithStreak(5, BASE.minusDays(1));

            stats.updateStreak(BASE);

            assertThat(stats.getCurrentStreak()).isEqualTo(6);
            assertThat(stats.getMaxStreak()).isEqualTo(6);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE);
        }

        @Test
        @DisplayName("같은 날 중복 호출은 아무것도 바꾸지 않는다")
        void sameDayNoop() {
            UserStats stats = statsWithStreak(5, BASE);

            stats.updateStreak(BASE);

            assertThat(stats.getCurrentStreak()).isEqualTo(5);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE);
        }

        @Test
        @DisplayName("하루 이상 공백이면 streak이 1로 리셋된다")
        void gapResets() {
            UserStats stats = statsWithStreak(5, BASE.minusDays(3));

            stats.updateStreak(BASE);

            assertThat(stats.getCurrentStreak()).isEqualTo(1);
            assertThat(stats.getMaxStreak()).isEqualTo(5);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE);
        }

        // LUT-405: 출석(유저 타임존)과 미션 완료(서버 UTC)의 시계 차이로 과거 날짜가
        // 유입되면, 기존에는 streak 리셋 + lastActivityDate 역행으로 연속 출석 업적이
        // 동결됐다 (KST 00~09시 미션 완료 = UTC 어제 날짜).
        @Test
        @DisplayName("LUT-405: 과거 날짜 유입은 무시한다 — 리셋도 lastActivityDate 역행도 없다")
        void pastDateIgnored() {
            UserStats stats = statsWithStreak(46, BASE);

            stats.updateStreak(BASE.minusDays(1));

            assertThat(stats.getCurrentStreak()).isEqualTo(46);
            assertThat(stats.getMaxStreak()).isEqualTo(46);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE);
        }

        @Test
        @DisplayName("LUT-405 재연 시나리오: 자정 출석 후 새벽 미션의 UTC 어제 날짜에도 streak이 유지된다")
        void midnightCheckInThenEarlyMorningMission() {
            // 어제까지 45일 연속
            UserStats stats = statsWithStreak(45, BASE.minusDays(1));

            // 00:00 KST 출석 → 오늘 날짜
            stats.updateStreak(BASE);
            assertThat(stats.getCurrentStreak()).isEqualTo(46);

            // 02:47 KST 미션 완료 → 서버 UTC 기준 어제 날짜 유입 (기존엔 여기서 1로 리셋)
            stats.updateStreak(BASE.minusDays(1));

            assertThat(stats.getCurrentStreak()).isEqualTo(46);
            assertThat(stats.getMaxStreak()).isEqualTo(46);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE);

            // 다음 날 출석도 정상 연속
            stats.updateStreak(BASE.plusDays(1));
            assertThat(stats.getCurrentStreak()).isEqualTo(47);
        }
    }

    @Nested
    @DisplayName(
            "LUT-717 연속 실천 (recordPractice / rebuildPracticeStreak / currentPracticeStreakAsOf)")
    class PracticeStreakTest {

        private final java.time.LocalDate d1 = java.time.LocalDate.of(2026, 11, 1);

        private UserStats fresh() {
            return UserStats.builder().userId("user-717").build();
        }

        @Test
        @DisplayName("첫 실천이면 1, 다음 날이면 +1, 최장도 함께 오른다")
        void recordPractice_firstAndNextDay() {
            UserStats stats = fresh();
            stats.recordPractice(d1);
            stats.recordPractice(d1.plusDays(1));
            assertThat(stats.getPracticeStreak()).isEqualTo(2);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(2);
            assertThat(stats.getLastPracticeDate()).isEqualTo(d1.plusDays(1));
        }

        @Test
        @DisplayName("같은 날 두 번째 완료와 과거 날짜(지연 도착)는 무시한다")
        void recordPractice_ignoresSameDayAndPast() {
            UserStats stats = fresh();
            stats.recordPractice(d1);
            stats.recordPractice(d1.plusDays(1));
            stats.recordPractice(d1.plusDays(1));
            stats.recordPractice(d1.minusDays(3));
            assertThat(stats.getPracticeStreak()).isEqualTo(2);
            assertThat(stats.getLastPracticeDate()).isEqualTo(d1.plusDays(1));
        }

        @Test
        @DisplayName("하루 건너뛰면 1 부터 다시 세고 최장은 유지한다 — 활동 스트릭·랭킹 포인트는 건드리지 않는다")
        void recordPractice_gapResets() {
            UserStats stats = fresh();
            stats.recordPractice(d1);
            stats.recordPractice(d1.plusDays(1));
            stats.recordPractice(d1.plusDays(1));
            stats.recordPractice(d1.plusDays(3));
            assertThat(stats.getPracticeStreak()).isEqualTo(1);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(2);
            assertThat(stats.getCurrentStreak()).isZero();
            assertThat(stats.getLastActivityDate()).isNull();
        }

        @Test
        @DisplayName("이력 집합으로 재계산하면 마지막 연속이 현재, 가장 긴 연속이 최장이 된다")
        void rebuildPracticeStreak_fromHistory() {
            UserStats stats = fresh();
            stats.rebuildPracticeStreak(
                    java.util.List.of(
                            d1.plusDays(5), d1, d1.plusDays(2), d1.plusDays(1), d1.plusDays(6)));
            assertThat(stats.getPracticeStreak()).isEqualTo(2);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(3);
            assertThat(stats.getLastPracticeDate()).isEqualTo(d1.plusDays(6));
        }

        @Test
        @DisplayName("빈 이력으로 재계산하면 아무것도 바꾸지 않는다(다음 조회 때 재시도)")
        void rebuildPracticeStreak_emptyKeepsNull() {
            UserStats stats = fresh();
            stats.rebuildPracticeStreak(java.util.List.of());
            assertThat(stats.getLastPracticeDate()).isNull();
            assertThat(stats.getPracticeStreak()).isZero();
        }

        @Test
        @DisplayName("현재값은 마지막 실천일이 오늘·어제일 때만 유지되고 그 전이면 0 이다")
        void currentPracticeStreakAsOf() {
            UserStats stats = fresh();
            stats.rebuildPracticeStreak(java.util.List.of(d1, d1.plusDays(1), d1.plusDays(2)));
            java.time.LocalDate last = d1.plusDays(2);
            assertThat(stats.currentPracticeStreakAsOf(last)).isEqualTo(3);
            assertThat(stats.currentPracticeStreakAsOf(last.plusDays(1))).isEqualTo(3);
            assertThat(stats.currentPracticeStreakAsOf(last.plusDays(2))).isZero();
            assertThat(fresh().currentPracticeStreakAsOf(last)).isZero();
        }
    }

    @Nested
    @DisplayName("LUT-924 방어권을 놓친 날이 끝난 뒤 바로 쓴다 (shieldMissedDays)")
    class EagerShieldTest {
        private final LocalDate d1 = LocalDate.of(2026, 11, 1);

        /** 11/1·2·3 을 실천했다 (마지막 실천 11/3, 연속 3일) */
        private UserStats practiced3Days() {
            UserStats stats = UserStats.builder().userId("u").build();
            stats.recordPractice(d1, day -> true);
            stats.recordPractice(d1.plusDays(1), day -> true);
            stats.recordPractice(d1.plusDays(2), day -> true);
            return stats;
        }

        @Test
        @DisplayName("연속이 이어진 마지막 날 — 실천 이력이 없으면 null, 방어된 날이 뒤에 있으면 그 날")
        void coveredThrough() {
            assertThat(UserStats.builder().userId("u").build().practiceCoveredThrough()).isNull();
            UserStats stats = practiced3Days();
            assertThat(stats.practiceCoveredThrough()).isEqualTo(d1.plusDays(2));
            stats.shieldMissedDays(d1.plusDays(4), day -> true);
            assertThat(stats.practiceCoveredThrough()).isEqualTo(d1.plusDays(3));
        }

        @Test
        @DisplayName("어제(11/4)를 놓쳤으면 방어권 1개로 덮는다 — 연속 일수·마지막 실천일은 그대로, 다시 불러도 한 번만")
        void shieldsYesterday_once() {
            UserStats stats = practiced3Days();
            LocalDate today = d1.plusDays(4); // 11/5

            assertThat(stats.shieldMissedDays(today, day -> true)).containsExactly(d1.plusDays(3));
            assertThat(stats.getPracticeStreak()).isEqualTo(3);
            assertThat(stats.getLastPracticeDate()).isEqualTo(d1.plusDays(2));
            assertThat(stats.getPracticeShieldMonth()).isEqualTo("2026-11");
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);
            assertThat(stats.getLastPracticeShieldDate()).isEqualTo(d1.plusDays(3));

            assertThat(stats.shieldMissedDays(today, day -> true)).isEmpty();
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);
        }

        @Test
        @DisplayName("이틀째도 덮고(2개), 사흘째는 덮지 않는다 — 연속이 끊겨 조회 값이 0 이 된다")
        void secondDayShielded_thirdDayBreaks() {
            UserStats stats = practiced3Days();
            stats.shieldMissedDays(d1.plusDays(4), day -> true); // 11/4 방어
            assertThat(stats.shieldMissedDays(d1.plusDays(5), day -> true))
                    .containsExactly(d1.plusDays(4)); // 11/5 방어
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(2);
            assertThat(stats.practiceViewAsOf(d1.plusDays(5), day -> true, true).currentDays())
                    .isEqualTo(3);

            assertThat(stats.shieldMissedDays(d1.plusDays(6), day -> true)).isEmpty(); // 11/6 은 3일째
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(2);
            assertThat(stats.getLastPracticeShieldDate()).isEqualTo(d1.plusDays(4));
            assertThat(stats.practiceViewAsOf(d1.plusDays(6), day -> true, true).currentDays())
                    .isZero();
        }

        @Test
        @DisplayName("구독자가 아니었거나 그 달 방어권을 다 썼으면 덮지 않는다 — 값이 바뀌지 않는다")
        void notShieldable_noChange() {
            UserStats free = practiced3Days();
            assertThat(free.shieldMissedDays(d1.plusDays(4), day -> false)).isEmpty();
            assertThat(free.getPracticeShieldsUsed()).isZero();
            assertThat(free.getLastPracticeShieldDate()).isNull();

            UserStats usedUp = practiced3Days();
            org.springframework.test.util.ReflectionTestUtils.setField(
                    usedUp, "practiceShieldMonth", "2026-11");
            org.springframework.test.util.ReflectionTestUtils.setField(
                    usedUp, "practiceShieldsUsed", 2);
            assertThat(usedUp.shieldMissedDays(d1.plusDays(4), day -> true)).isEmpty();
            assertThat(usedUp.getPracticeShieldsUsed()).isEqualTo(2);

            // 어제 실천했으면 놓친 날이 없다
            assertThat(practiced3Days().shieldMissedDays(d1.plusDays(3), day -> true)).isEmpty();
            // 실천 이력이 없으면 지킬 연속이 없다
            assertThat(UserStats.builder().userId("u").build().shieldMissedDays(d1, day -> true))
                    .isEmpty();
        }

        @Test
        @DisplayName("달이 바뀌면 다시 2개 — 11/30 방어(11월 2개째) 뒤 12/1 도 12월 방어권으로 덮는다")
        void newMonthNewShields() {
            UserStats stats = UserStats.builder().userId("u").build();
            stats.recordPractice(LocalDate.of(2026, 11, 29), day -> true);
            org.springframework.test.util.ReflectionTestUtils.setField(
                    stats, "practiceShieldMonth", "2026-11");
            org.springframework.test.util.ReflectionTestUtils.setField(
                    stats, "practiceShieldsUsed", 1);

            assertThat(stats.shieldMissedDays(LocalDate.of(2026, 12, 1), day -> true))
                    .containsExactly(LocalDate.of(2026, 11, 30));
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(2);
            assertThat(stats.shieldMissedDays(LocalDate.of(2026, 12, 2), day -> true))
                    .containsExactly(LocalDate.of(2026, 12, 1));
            assertThat(stats.getPracticeShieldMonth()).isEqualTo("2026-12");
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);
        }

        @Test
        @DisplayName("방어된 다음 날 실천하면 그대로 +1 — 방어권을 한 번 더 쓰지 않는다")
        void practiceAfterShield_continues() {
            UserStats stats = practiced3Days();
            stats.shieldMissedDays(d1.plusDays(4), day -> true); // 11/4 방어

            assertThat(stats.recordPractice(d1.plusDays(4), day -> true)).isEmpty(); // 11/5 실천
            assertThat(stats.getPracticeStreak()).isEqualTo(4);
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);
            assertThat(stats.getLastPracticeDate()).isEqualTo(d1.plusDays(4));
        }

        @Test
        @DisplayName("배치가 하루를 놓쳤으면 실천 때 남은 날만 덮는다 — 11/4 는 이미 방어, 11/5 만 새로")
        void practiceCoversOnlyRemainingDays() {
            UserStats stats = practiced3Days();
            stats.shieldMissedDays(d1.plusDays(4), day -> true); // 11/4 방어

            assertThat(stats.recordPractice(d1.plusDays(5), day -> true))
                    .containsExactly(d1.plusDays(4)); // 11/6 실천 — 11/5 를 덮는다
            assertThat(stats.getPracticeStreak()).isEqualTo(4);
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(2);
        }

        @Test
        @DisplayName("이틀을 방어한 뒤 하루를 더 놓치고 실천하면 1 부터 — 연속 최대 2일은 이미 방어된 날도 센다")
        void threeMissedDaysAcrossBatchAndPractice() {
            UserStats stats = practiced3Days();
            stats.shieldMissedDays(d1.plusDays(4), day -> true); // 11/4
            stats.shieldMissedDays(d1.plusDays(5), day -> true); // 11/5

            assertThat(stats.recordPractice(d1.plusDays(6), day -> true)).isEmpty(); // 11/7 실천
            assertThat(stats.getPracticeStreak()).isEqualTo(1);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(3);
        }

        @Test
        @DisplayName("이미 방어된 날에 늦게 도착한 완료는 무시한다 — 그날은 방어된 날로 남는다")
        void latePracticeOnShieldedDay_ignored() {
            UserStats stats = practiced3Days();
            stats.shieldMissedDays(d1.plusDays(4), day -> true); // 11/4 방어

            assertThat(stats.recordPractice(d1.plusDays(3), day -> true)).isEmpty();
            assertThat(stats.getPracticeStreak()).isEqualTo(3);
            assertThat(stats.getLastPracticeDate()).isEqualTo(d1.plusDays(2));
            assertThat(stats.getLastPracticeShieldDate()).isEqualTo(d1.plusDays(3));
        }

        @Test
        @DisplayName("방어한 뒤의 조회는 같은 날을 두 번 세지 않는다 — 현재 3일, 남은 방어권 1개, 마지막 방어일 어제")
        void viewAfterShield_noDoubleCount() {
            UserStats stats = practiced3Days();
            LocalDate today = d1.plusDays(4);
            stats.shieldMissedDays(today, day -> true);

            assertThat(stats.practiceViewAsOf(today, day -> true, true))
                    .isEqualTo(new UserStats.PracticeView(3, 1, d1.plusDays(3)));
        }

        @Test
        @DisplayName("실천이 한꺼번에 덮은 날과 이력 재계산이 덮은 날을 돌려준다(방어 기록용)")
        void returnsShieldedDays() {
            UserStats lazy = practiced3Days();
            assertThat(lazy.recordPractice(d1.plusDays(5), day -> true))
                    .containsExactly(d1.plusDays(3), d1.plusDays(4));
            assertThat(lazy.recordPractice(d1.plusDays(6), day -> true)).isEmpty();
            assertThat(lazy.recordPractice(null, day -> true)).isEmpty();

            UserStats rebuilt = UserStats.builder().userId("u").build();
            assertThat(
                            rebuilt.rebuildPracticeStreak(
                                    java.util.List.of(
                                            d1, d1.plusDays(2), d1.plusDays(3), d1.plusDays(5)),
                                    day -> true))
                    .containsExactly(d1.plusDays(1), d1.plusDays(4));
            assertThat(rebuilt.rebuildPracticeStreak(java.util.List.of(), day -> true)).isEmpty();
        }

        @Test
        @DisplayName("그날 실천을 취소하면 그 실천이 덮은 방어도 되돌아간다 — 배치가 먼저 덮은 날은 남는다")
        void undoKeepsBatchShield() {
            UserStats stats = practiced3Days();
            stats.shieldMissedDays(d1.plusDays(4), day -> true); // 배치: 11/4 방어
            stats.recordPractice(d1.plusDays(5), day -> true); // 11/6 실천 — 11/5 를 덮는다

            assertThat(stats.undoPractice(d1.plusDays(5))).isTrue();
            assertThat(stats.getPracticeStreak()).isEqualTo(3);
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);
            assertThat(stats.practiceCoveredThrough()).isEqualTo(d1.plusDays(3));
        }
    }

    @Nested
    @DisplayName("LUT-723 구독자 연속 실천 방어권")
    class PracticeShieldTest {
        private final LocalDate d1 = LocalDate.of(2026, 11, 1);

        private UserStats practiced3Days() {
            UserStats stats = UserStats.builder().userId("u").build();
            stats.recordPractice(d1, day -> true);
            stats.recordPractice(d1.plusDays(1), day -> true);
            stats.recordPractice(d1.plusDays(2), day -> true);
            return stats;
        }

        @Test
        @DisplayName("구독자: 3일 연속 → 2일 미수행 → 다음날 실천 = 4일 (방어된 날은 더하지 않는다), 방어권 2개 사용")
        void twoMissedDaysShielded() {
            UserStats stats = practiced3Days();
            stats.recordPractice(d1.plusDays(5), day -> true);
            assertThat(stats.getPracticeStreak()).isEqualTo(4);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(4);
            assertThat(stats.getPracticeShieldMonth()).isEqualTo("2026-11");
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(2);
            assertThat(stats.getLastPracticeShieldDate()).isEqualTo(d1.plusDays(4));
        }

        @Test
        @DisplayName("구독자: 3일 미수행이면 끊긴다(1일) · 비구독자: 1일만 놓쳐도 1일 · 놓친 날 구독이 없었으면 방어 안 됨")
        void notShielded() {
            UserStats threeMissed = practiced3Days();
            threeMissed.recordPractice(d1.plusDays(6), day -> true);
            assertThat(threeMissed.getPracticeStreak()).isEqualTo(1);
            assertThat(threeMissed.getPracticeShieldsUsed()).isZero();

            UserStats free = practiced3Days();
            free.recordPractice(d1.plusDays(4), day -> false);
            assertThat(free.getPracticeStreak()).isEqualTo(1);

            UserStats lapsed = practiced3Days();
            LocalDate secondMissed = d1.plusDays(4);
            lapsed.recordPractice(d1.plusDays(5), day -> !day.equals(secondMissed));
            assertThat(lapsed.getPracticeStreak()).isEqualTo(1);
        }

        @Test
        @DisplayName("같은 달 방어권 2개를 다 쓰면 그달엔 더 방어 안 됨 · 다음 달 1일 다시 2개(이월 없음)")
        void monthlyLimitAndReset() {
            UserStats stats = practiced3Days();
            stats.recordPractice(d1.plusDays(4), day -> true); // 11/5 실천 — 11/4 방어 (1개)
            stats.recordPractice(d1.plusDays(6), day -> true); // 11/7 실천 — 11/6 방어 (2개)
            assertThat(stats.getPracticeStreak()).isEqualTo(5);
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(2);
            stats.recordPractice(d1.plusDays(8), day -> true); // 11/9 실천 — 11/8 은 남은 방어권 없음
            assertThat(stats.getPracticeStreak()).isEqualTo(1);

            // 11/29·30 실천 → 12/1 놓침 → 12/2 실천: 12월 방어권으로
            UserStats crossMonth = UserStats.builder().userId("u").build();
            crossMonth.recordPractice(LocalDate.of(2026, 11, 28), day -> true);
            crossMonth.recordPractice(LocalDate.of(2026, 11, 29), day -> true);
            crossMonth.recordPractice(LocalDate.of(2026, 11, 30), day -> true);
            org.springframework.test.util.ReflectionTestUtils.setField(
                    crossMonth, "practiceShieldMonth", "2026-11");
            org.springframework.test.util.ReflectionTestUtils.setField(
                    crossMonth, "practiceShieldsUsed", 2);
            crossMonth.recordPractice(LocalDate.of(2026, 12, 2), day -> true);
            assertThat(crossMonth.getPracticeStreak()).isEqualTo(4);
            assertThat(crossMonth.getPracticeShieldMonth()).isEqualTo("2026-12");
            assertThat(crossMonth.getPracticeShieldsUsed()).isEqualTo(1);
        }

        @Test
        @DisplayName("LUT-923: 이력으로 다시 셀 때도 놓친 날을 방어권으로 잇는다 — 3일 + 방어 1일 + 실천 = 4일 · 비구독자는 1일")
        void rebuild_usesShieldsForGapsInHistory() {
            java.util.List<LocalDate> history =
                    java.util.List.of(d1, d1.plusDays(1), d1.plusDays(2), d1.plusDays(4));

            UserStats subscriber = UserStats.builder().userId("u").build();
            subscriber.rebuildPracticeStreak(history, day -> true);
            assertThat(subscriber.getPracticeStreak()).isEqualTo(4);
            assertThat(subscriber.getMaxPracticeStreak()).isEqualTo(4);
            assertThat(subscriber.getLastPracticeDate()).isEqualTo(d1.plusDays(4));
            assertThat(subscriber.getPracticeShieldMonth()).isEqualTo("2026-11");
            assertThat(subscriber.getPracticeShieldsUsed()).isEqualTo(1);
            assertThat(subscriber.getLastPracticeShieldDate()).isEqualTo(d1.plusDays(3));

            UserStats free = UserStats.builder().userId("u").build();
            free.rebuildPracticeStreak(history);
            assertThat(free.getPracticeStreak()).isEqualTo(1);
            assertThat(free.getMaxPracticeStreak()).isEqualTo(3);
            assertThat(free.getPracticeShieldsUsed()).isZero();
            assertThat(free.getLastPracticeShieldDate()).isNull();
        }

        @Test
        @DisplayName("LUT-923: 24일 연속 → 구독 시작 → 하루 놓침 → 다음 날 실천 = 25일, 그 달 방어권 1개 사용 (운영에서 끊겼던 모양)")
        void rebuild_trialSubscriberMissedOneDay() {
            LocalDate first = LocalDate.of(2026, 11, 11);
            java.util.List<LocalDate> history = new java.util.ArrayList<>();
            for (int i = 0; i < 24; i++) {
                history.add(first.plusDays(i)); // 11/11 ~ 12/04
            }
            history.add(LocalDate.of(2026, 12, 6)); // 12/05 를 놓쳤다
            LocalDate subscribedFrom = LocalDate.of(2026, 12, 1);

            UserStats stats = UserStats.builder().userId("u").build();
            stats.rebuildPracticeStreak(history, day -> !day.isBefore(subscribedFrom));

            assertThat(stats.getPracticeStreak()).isEqualTo(25);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(25);
            assertThat(stats.getLastPracticeDate()).isEqualTo(LocalDate.of(2026, 12, 6));
            assertThat(stats.getPracticeShieldMonth()).isEqualTo("2026-12");
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);
            assertThat(stats.getLastPracticeShieldDate()).isEqualTo(LocalDate.of(2026, 12, 5));
            // 12/06 의 실천을 취소하면 그 직전(24일, 방어권 사용 전)으로 돌아간다
            assertThat(stats.undoPractice(LocalDate.of(2026, 12, 6))).isTrue();
            assertThat(stats.getPracticeStreak()).isEqualTo(24);
            assertThat(stats.getPracticeShieldsUsed()).isZero();
        }

        @Test
        @DisplayName("LUT-923: 다시 셀 때도 한 달 2개·연속 2일 한도를 지킨다 · 구독 전에 놓친 날은 잇지 않는다")
        void rebuild_keepsShieldLimits() {
            // 11/1, (11/2 방어), 11/3, (11/4 방어), 11/5, (11/6 — 그달 방어권 없음), 11/7
            UserStats monthly = UserStats.builder().userId("u").build();
            monthly.rebuildPracticeStreak(
                    java.util.List.of(d1, d1.plusDays(2), d1.plusDays(4), d1.plusDays(6)),
                    day -> true);
            assertThat(monthly.getPracticeStreak()).isEqualTo(1);
            assertThat(monthly.getMaxPracticeStreak()).isEqualTo(3);
            assertThat(monthly.getPracticeShieldsUsed()).isEqualTo(2);

            // 3일 연속으로 놓치면 방어권이 있어도 끊긴다
            UserStats threeMissed = UserStats.builder().userId("u").build();
            threeMissed.rebuildPracticeStreak(java.util.List.of(d1, d1.plusDays(4)), day -> true);
            assertThat(threeMissed.getPracticeStreak()).isEqualTo(1);
            assertThat(threeMissed.getPracticeShieldsUsed()).isZero();

            // 놓친 날(11/2)이 구독 시작(11/3) 전이면 잇지 않는다
            UserStats beforeSubscription = UserStats.builder().userId("u").build();
            LocalDate subscribedFrom = d1.plusDays(2);
            beforeSubscription.rebuildPracticeStreak(
                    java.util.List.of(d1, d1.plusDays(2)), day -> !day.isBefore(subscribedFrom));
            assertThat(beforeSubscription.getPracticeStreak()).isEqualTo(1);
            assertThat(beforeSubscription.getPracticeShieldsUsed()).isZero();
        }

        @Test
        @DisplayName("LUT-923: 다시 세면 저장돼 있던 현재값·방어권 사용은 이력 기준으로 바뀌고 최장은 줄지 않는다")
        void rebuild_replacesStoredValues() {
            UserStats stats = practiced3Days();
            stats.recordPractice(d1.plusDays(4), day -> true); // 방어권 1개 사용, 4일
            org.springframework.test.util.ReflectionTestUtils.setField(
                    stats, "maxPracticeStreak", 9);

            stats.rebuildPracticeStreak(java.util.List.of(d1.plusDays(10), d1.plusDays(11)));

            assertThat(stats.getPracticeStreak()).isEqualTo(2);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(9);
            assertThat(stats.getLastPracticeDate()).isEqualTo(d1.plusDays(11));
            assertThat(stats.getPracticeShieldMonth()).isNull();
            assertThat(stats.getPracticeShieldsUsed()).isZero();
            assertThat(stats.getLastPracticeShieldDate()).isNull();
        }

        @Test
        @DisplayName("오늘 기준 보기: 놓친 날(어제까지)을 방어할 수 있으면 현재값 유지 + 남은 방어권(저장은 안 함) · 구독이 끝났으면 남은 0")
        void viewAsOf() {
            UserStats stats = practiced3Days(); // 마지막 11/3
            LocalDate today = d1.plusDays(4); // 11/5 — 11/4 를 놓쳤다
            UserStats.PracticeView view = stats.practiceViewAsOf(today, day -> true, true);
            assertThat(view.currentDays()).isEqualTo(3);
            assertThat(view.shieldsRemaining()).isEqualTo(1);
            assertThat(view.lastShieldDate()).isEqualTo(d1.plusDays(3));
            assertThat(stats.getPracticeShieldsUsed()).isZero(); // 보기만

            assertThat(stats.practiceViewAsOf(d1.plusDays(6), day -> true, true).currentDays())
                    .isZero(); // 11/4·5·6 → 3일
            assertThat(stats.practiceViewAsOf(today, day -> false, false))
                    .isEqualTo(new UserStats.PracticeView(0, 0, null));
            assertThat(stats.practiceViewAsOf(d1.plusDays(3), day -> true, true))
                    .isEqualTo(new UserStats.PracticeView(3, 2, null)); // 어제 실천 — 방어 없음
            assertThat(
                            UserStats.builder()
                                    .userId("u")
                                    .build()
                                    .practiceViewAsOf(today, day -> true, true))
                    .isEqualTo(new UserStats.PracticeView(0, 2, null));
            // 지난 달에 다 썼어도 이번 달은 2개
            org.springframework.test.util.ReflectionTestUtils.setField(
                    stats, "practiceShieldMonth", "2026-10");
            org.springframework.test.util.ReflectionTestUtils.setField(
                    stats, "practiceShieldsUsed", 2);
            assertThat(stats.practiceViewAsOf(d1.plusDays(3), day -> true, true).shieldsRemaining())
                    .isEqualTo(2);
            assertThat(stats.planShields(null, day -> true)).isEmpty();
            assertThat(UserStats.builder().userId("u").build().planShields(today, day -> true))
                    .isEmpty();
        }
    }

    @Nested
    @DisplayName("LUT-860 활동 스트릭 되돌리기 (updateStreak 직전 상태 · undoStreak)")
    class UndoStreakTest {

        @Test
        @DisplayName("값을 바꾸는 호출은 직전 상태(날짜|현재|최장|마지막 활동일)를 남긴다")
        void updateStreak_storesStateBeforeChange() {
            UserStats stats = statsWithStreak(5, BASE.minusDays(1));

            stats.updateStreak(BASE);

            assertThat(stats.getStreakUndoState()).isEqualTo("2026-08-21|5|5|2026-08-20");
        }

        @Test
        @DisplayName("첫 활동이면 마지막 활동일 칸은 비어 있다")
        void updateStreak_firstActivity_storesEmptyLastDate() {
            UserStats stats = statsWithStreak(0, null);

            stats.updateStreak(BASE);

            assertThat(stats.getStreakUndoState()).isEqualTo("2026-08-21|0|0|");
        }

        @Test
        @DisplayName("연속이 끊겨 1 로 돌아가는 호출도 끊기기 전 값을 남긴다")
        void updateStreak_gap_storesStateBeforeReset() {
            UserStats stats = statsWithStreak(7, BASE.minusDays(4));

            stats.updateStreak(BASE);

            assertThat(stats.getCurrentStreak()).isEqualTo(1);
            assertThat(stats.getStreakUndoState()).isEqualTo("2026-08-21|7|7|2026-08-17");
        }

        @Test
        @DisplayName("같은 날 두 번째 호출은 직전 상태를 덮어쓰지 않는다 — 그날 첫 활동 직전 값이 남는다")
        void updateStreak_sameDaySecondCall_keepsFirstState() {
            UserStats stats = statsWithStreak(5, BASE.minusDays(1));
            stats.updateStreak(BASE);
            String afterFirst = stats.getStreakUndoState();

            stats.updateStreak(BASE);

            assertThat(stats.getStreakUndoState()).isEqualTo(afterFirst);
            assertThat(stats.getCurrentStreak()).isEqualTo(6);
        }

        @Test
        @DisplayName("과거 날짜 유입(무시되는 호출)도 직전 상태를 덮어쓰지 않는다")
        void updateStreak_pastDate_keepsState() {
            UserStats stats = statsWithStreak(5, BASE.minusDays(1));
            stats.updateStreak(BASE);
            String afterFirst = stats.getStreakUndoState();

            stats.updateStreak(BASE.minusDays(1));

            assertThat(stats.getStreakUndoState()).isEqualTo(afterFirst);
        }

        @Test
        @DisplayName("그날의 첫 활동이 바꾼 값을 직전 값으로 되돌리고 랭킹 포인트도 다시 계산한다")
        void undoStreak_restoresPreviousValues() {
            UserStats stats = statsWithStreak(5, BASE.minusDays(1));
            stats.updateStreak(BASE);
            assertThat(stats.getCurrentStreak()).isEqualTo(6);
            assertThat(stats.getMaxStreak()).isEqualTo(6);
            assertThat(stats.getRankingPoints()).isEqualTo(30L);

            boolean undone = stats.undoStreak(BASE);

            assertThat(undone).isTrue();
            assertThat(stats.getCurrentStreak()).isEqualTo(5);
            assertThat(stats.getMaxStreak()).isEqualTo(5);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE.minusDays(1));
            assertThat(stats.getStreakUndoState()).isNull();
            assertThat(stats.getRankingPoints()).isEqualTo(25L);
        }

        @Test
        @DisplayName("첫 활동을 되돌리면 0·0·마지막 활동일 없음으로 돌아간다")
        void undoStreak_firstActivity() {
            UserStats stats = statsWithStreak(0, null);
            stats.updateStreak(BASE);

            boolean undone = stats.undoStreak(BASE);

            assertThat(undone).isTrue();
            assertThat(stats.getCurrentStreak()).isZero();
            assertThat(stats.getMaxStreak()).isZero();
            assertThat(stats.getLastActivityDate()).isNull();
        }

        @Test
        @DisplayName("연속이 끊긴 날의 활동을 되돌리면 끊기기 전 연속·마지막 활동일이 돌아온다")
        void undoStreak_afterGapReset() {
            UserStats stats = statsWithStreak(3, BASE.minusDays(4));
            stats.setMaxStreak(10);
            stats.updateStreak(BASE);
            assertThat(stats.getCurrentStreak()).isEqualTo(1);

            boolean undone = stats.undoStreak(BASE);

            assertThat(undone).isTrue();
            assertThat(stats.getCurrentStreak()).isEqualTo(3);
            assertThat(stats.getMaxStreak()).isEqualTo(10);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE.minusDays(4));
        }

        @Test
        @DisplayName("되돌린 뒤 같은 날 다시 활동하면 처음과 같은 값이 된다")
        void undoStreak_thenRedo() {
            UserStats stats = statsWithStreak(5, BASE.minusDays(1));
            stats.updateStreak(BASE);
            stats.undoStreak(BASE);

            stats.updateStreak(BASE);

            assertThat(stats.getCurrentStreak()).isEqualTo(6);
            assertThat(stats.getMaxStreak()).isEqualTo(6);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE);
            assertThat(stats.getStreakUndoState()).isEqualTo("2026-08-21|5|5|2026-08-20");
        }

        @Test
        @DisplayName("다른 날짜로는 되돌리지 않는다 (false, 값 그대로)")
        void undoStreak_otherDate_false() {
            UserStats stats = statsWithStreak(5, BASE.minusDays(1));
            stats.updateStreak(BASE);

            assertThat(stats.undoStreak(BASE.minusDays(1))).isFalse();
            assertThat(stats.undoStreak(BASE.plusDays(1))).isFalse();
            assertThat(stats.undoStreak(null)).isFalse();

            assertThat(stats.getCurrentStreak()).isEqualTo(6);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE);
            assertThat(stats.getStreakUndoState()).isNotNull();
        }

        @Test
        @DisplayName("직전 상태가 없으면(배포 전 활동) 되돌리지 않는다")
        void undoStreak_noState_false() {
            UserStats stats = statsWithStreak(5, BASE);

            assertThat(stats.undoStreak(BASE)).isFalse();
            assertThat(stats.getCurrentStreak()).isEqualTo(5);
        }

        @Test
        @DisplayName("직전 상태의 날짜는 맞아도 마지막 활동일이 그날이 아니면 되돌리지 않는다")
        void undoStreak_lastActivityDateMismatch_false() {
            UserStats stats = statsWithStreak(6, BASE.plusDays(1));
            stats.setStreakUndoState("2026-08-21|5|5|2026-08-20");

            assertThat(stats.undoStreak(BASE)).isFalse();
            assertThat(stats.getCurrentStreak()).isEqualTo(6);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE.plusDays(1));
        }

        @Test
        @DisplayName("칸 수가 다른(형식이 다른) 직전 상태는 무시한다")
        void undoStreak_malformedState_false() {
            UserStats stats = statsWithStreak(6, BASE);
            stats.setStreakUndoState("2026-08-21|5|5");
            assertThat(stats.undoStreak(BASE)).isFalse();

            // 연속 실천용(7칸) 값이 들어 있어도 쓰지 않는다
            stats.setStreakUndoState("2026-08-21|5|5|2026-08-20|||");
            assertThat(stats.undoStreak(BASE)).isFalse();
            assertThat(stats.getCurrentStreak()).isEqualTo(6);
        }

        @Test
        @DisplayName("활동 스트릭을 되돌려도 연속 실천 값은 건드리지 않는다")
        void undoStreak_doesNotTouchPractice() {
            UserStats stats = statsWithStreak(5, BASE.minusDays(1));
            stats.recordPractice(BASE);
            stats.updateStreak(BASE);

            stats.undoStreak(BASE);

            assertThat(stats.getPracticeStreak()).isEqualTo(1);
            assertThat(stats.getLastPracticeDate()).isEqualTo(BASE);
            assertThat(stats.getPracticeUndoState()).isNotNull();
        }
    }

    @Nested
    @DisplayName("LUT-860 연속 실천 되돌리기 (recordPractice 직전 상태 · undoPractice)")
    class UndoPracticeTest {

        private UserStats statsWithPractice(int streak, int max, LocalDate last) {
            return UserStats.builder()
                    .userId("user-1")
                    .practiceStreak(streak)
                    .maxPracticeStreak(max)
                    .lastPracticeDate(last)
                    .build();
        }

        @Test
        @DisplayName("값을 바꾸는 호출은 직전 상태(날짜|연속|최장|마지막 실천일|방어권 달|방어권 사용|마지막 방어일)를 남긴다")
        void recordPractice_storesStateBeforeChange() {
            UserStats stats = statsWithPractice(4, 9, BASE.minusDays(1));

            stats.recordPractice(BASE);

            assertThat(stats.getPracticeUndoState()).isEqualTo("2026-08-21|4|9|2026-08-20||0|");
        }

        @Test
        @DisplayName("첫 실천이면 날짜 칸들이 비어 있다")
        void recordPractice_first_storesEmptyDates() {
            UserStats stats = statsWithPractice(0, 0, null);

            stats.recordPractice(BASE);

            assertThat(stats.getPracticeUndoState()).isEqualTo("2026-08-21|0|0|||0|");
        }

        @Test
        @DisplayName("같은 날 두 번째 완료·과거 날짜·null 은 직전 상태를 덮어쓰지 않는다")
        void recordPractice_ignoredCalls_keepState() {
            UserStats stats = statsWithPractice(4, 9, BASE.minusDays(1));
            stats.recordPractice(BASE);
            String afterFirst = stats.getPracticeUndoState();

            stats.recordPractice(BASE);
            stats.recordPractice(BASE.minusDays(2));
            stats.recordPractice(null);

            assertThat(stats.getPracticeUndoState()).isEqualTo(afterFirst);
            assertThat(stats.getPracticeStreak()).isEqualTo(5);
        }

        @Test
        @DisplayName("null 날짜만 들어온 적이 있으면 직전 상태는 없다")
        void recordPractice_nullDate_noState() {
            UserStats stats = statsWithPractice(4, 9, BASE.minusDays(1));

            stats.recordPractice(null);

            assertThat(stats.getPracticeUndoState()).isNull();
        }

        @Test
        @DisplayName("그날의 첫 실천이 바꾼 연속·최장·마지막 실천일을 직전 값으로 되돌린다")
        void undoPractice_restoresPreviousValues() {
            UserStats stats = statsWithPractice(9, 9, BASE.minusDays(1));
            stats.recordPractice(BASE);
            assertThat(stats.getPracticeStreak()).isEqualTo(10);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(10);

            boolean undone = stats.undoPractice(BASE);

            assertThat(undone).isTrue();
            assertThat(stats.getPracticeStreak()).isEqualTo(9);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(9);
            assertThat(stats.getLastPracticeDate()).isEqualTo(BASE.minusDays(1));
            assertThat(stats.getPracticeUndoState()).isNull();
        }

        @Test
        @DisplayName("첫 실천을 되돌리면 0·0·마지막 실천일 없음으로 돌아간다")
        void undoPractice_firstPractice() {
            UserStats stats = statsWithPractice(0, 0, null);
            stats.recordPractice(BASE);

            boolean undone = stats.undoPractice(BASE);

            assertThat(undone).isTrue();
            assertThat(stats.getPracticeStreak()).isZero();
            assertThat(stats.getMaxPracticeStreak()).isZero();
            assertThat(stats.getLastPracticeDate()).isNull();
            assertThat(stats.getPracticeShieldMonth()).isNull();
            assertThat(stats.getPracticeShieldsUsed()).isZero();
            assertThat(stats.getLastPracticeShieldDate()).isNull();
        }

        @Test
        @DisplayName("방어권을 써서 이은 실천을 되돌리면 방어권 사용분(달·사용 수·마지막 방어일)도 돌아온다")
        void undoPractice_restoresShieldUsage() {
            // 3일 연속 뒤 이틀을 놓치고(8/19·8/20) 8/21 에 실천 — 구독자라 방어권 2개로 잇는다
            UserStats stats = statsWithPractice(3, 3, BASE.minusDays(3));
            stats.recordPractice(BASE, day -> true);
            assertThat(stats.getPracticeStreak()).isEqualTo(4);
            assertThat(stats.getPracticeShieldMonth()).isEqualTo("2026-08");
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(2);
            assertThat(stats.getLastPracticeShieldDate()).isEqualTo(BASE.minusDays(1));

            boolean undone = stats.undoPractice(BASE);

            assertThat(undone).isTrue();
            assertThat(stats.getPracticeStreak()).isEqualTo(3);
            assertThat(stats.getMaxPracticeStreak()).isEqualTo(3);
            assertThat(stats.getLastPracticeDate()).isEqualTo(BASE.minusDays(3));
            assertThat(stats.getPracticeShieldMonth()).isNull();
            assertThat(stats.getPracticeShieldsUsed()).isZero();
            assertThat(stats.getLastPracticeShieldDate()).isNull();
        }

        @Test
        @DisplayName("이미 그달에 쓴 방어권이 있었으면 그 값으로 정확히 돌아간다 — 되돌린 뒤 다시 실천하면 같은 결과다")
        void undoPractice_restoresEarlierShieldUsage() {
            // 8/10 에 방어권 1개를 이미 썼고, 8/20 하루를 놓친 뒤 8/21 실천(방어권 1개 더)
            UserStats stats = statsWithPractice(6, 6, BASE.minusDays(2));
            stats.setPracticeShieldMonth("2026-08");
            stats.setPracticeShieldsUsed(1);
            stats.setLastPracticeShieldDate(LocalDate.of(2026, 8, 10));
            stats.recordPractice(BASE, day -> true);
            assertThat(stats.getPracticeStreak()).isEqualTo(7);
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(2);
            assertThat(stats.getLastPracticeShieldDate()).isEqualTo(BASE.minusDays(1));

            boolean undone = stats.undoPractice(BASE);

            assertThat(undone).isTrue();
            assertThat(stats.getPracticeStreak()).isEqualTo(6);
            assertThat(stats.getLastPracticeDate()).isEqualTo(BASE.minusDays(2));
            assertThat(stats.getPracticeShieldMonth()).isEqualTo("2026-08");
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(1);
            assertThat(stats.getLastPracticeShieldDate()).isEqualTo(LocalDate.of(2026, 8, 10));

            // 방어권이 돌아왔으므로 같은 날 다시 실천하면 또 이어진다
            stats.recordPractice(BASE, day -> true);
            assertThat(stats.getPracticeStreak()).isEqualTo(7);
            assertThat(stats.getPracticeShieldsUsed()).isEqualTo(2);
        }

        @Test
        @DisplayName("방어권 사용 수가 null 이던 행은 0 으로 되돌린다")
        void undoPractice_nullShieldsUsed_restoredAsZero() {
            UserStats stats = statsWithPractice(4, 9, BASE.minusDays(1));
            stats.setPracticeShieldsUsed(null);
            stats.recordPractice(BASE);
            assertThat(stats.getPracticeUndoState()).isEqualTo("2026-08-21|4|9|2026-08-20|||");

            boolean undone = stats.undoPractice(BASE);

            assertThat(undone).isTrue();
            assertThat(stats.getPracticeShieldsUsed()).isZero();
        }

        @Test
        @DisplayName("다른 날짜로는 되돌리지 않는다 (false, 값 그대로)")
        void undoPractice_otherDate_false() {
            UserStats stats = statsWithPractice(4, 9, BASE.minusDays(1));
            stats.recordPractice(BASE);

            assertThat(stats.undoPractice(BASE.minusDays(1))).isFalse();
            assertThat(stats.undoPractice(BASE.plusDays(1))).isFalse();
            assertThat(stats.undoPractice(null)).isFalse();

            assertThat(stats.getPracticeStreak()).isEqualTo(5);
            assertThat(stats.getLastPracticeDate()).isEqualTo(BASE);
            assertThat(stats.getPracticeUndoState()).isNotNull();
        }

        @Test
        @DisplayName("직전 상태가 없으면(배포 전 실천) 되돌리지 않는다")
        void undoPractice_noState_false() {
            UserStats stats = statsWithPractice(5, 9, BASE);

            assertThat(stats.undoPractice(BASE)).isFalse();
            assertThat(stats.getPracticeStreak()).isEqualTo(5);
        }

        @Test
        @DisplayName("직전 상태의 날짜는 맞아도 마지막 실천일이 그날이 아니면 되돌리지 않는다")
        void undoPractice_lastPracticeDateMismatch_false() {
            UserStats stats = statsWithPractice(6, 9, BASE.plusDays(1));
            stats.setPracticeUndoState("2026-08-21|4|9|2026-08-20||0|");

            assertThat(stats.undoPractice(BASE)).isFalse();
            assertThat(stats.getPracticeStreak()).isEqualTo(6);
            assertThat(stats.getLastPracticeDate()).isEqualTo(BASE.plusDays(1));
        }

        @Test
        @DisplayName("칸 수가 다른(형식이 다른) 직전 상태는 무시한다")
        void undoPractice_malformedState_false() {
            UserStats stats = statsWithPractice(5, 9, BASE);
            stats.setPracticeUndoState("2026-08-21|4|9|2026-08-20");

            assertThat(stats.undoPractice(BASE)).isFalse();
            assertThat(stats.getPracticeStreak()).isEqualTo(5);
        }

        @Test
        @DisplayName("연속 실천을 되돌려도 활동 스트릭·랭킹 포인트는 건드리지 않는다")
        void undoPractice_doesNotTouchActivityStreak() {
            UserStats stats = statsWithPractice(4, 9, BASE.minusDays(1));
            stats.updateStreak(BASE);
            long rankingPoints = stats.getRankingPoints();
            stats.recordPractice(BASE);

            stats.undoPractice(BASE);

            assertThat(stats.getCurrentStreak()).isEqualTo(1);
            assertThat(stats.getLastActivityDate()).isEqualTo(BASE);
            assertThat(stats.getRankingPoints()).isEqualTo(rankingPoints);
            assertThat(stats.getStreakUndoState()).isNotNull();
        }
    }
}
