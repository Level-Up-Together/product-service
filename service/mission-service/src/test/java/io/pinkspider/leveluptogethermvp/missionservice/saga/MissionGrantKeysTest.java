package io.pinkspider.leveluptogethermvp.missionservice.saga;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.global.idempotency.IdempotencyKeys;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class MissionGrantKeysTest {

    private static final String USER_ID = "3f2b8a1c-5d4e-4f6a-9b7c-0d1e2f3a4b5c";
    private static final LocalDate DATE = LocalDate.of(2026, 12, 27);

    private static MissionExecution execution(Long id, LocalDate date) {
        MissionExecution execution =
                MissionExecution.builder()
                        .executionDate(date)
                        .status(ExecutionStatus.COMPLETED)
                        .build();
        setId(execution, id);
        return execution;
    }

    private static DailyMissionInstance instance(Long id, LocalDate date) {
        DailyMissionInstance instance =
                DailyMissionInstance.builder()
                        .instanceDate(date)
                        .status(ExecutionStatus.COMPLETED)
                        .build();
        setId(instance, id);
        return instance;
    }

    @Nested
    @DisplayName("값으로 만드는 키")
    class ByValueTest {

        @Test
        @DisplayName("미션 경험치: 일반은 E, 고정은 P — 두 표의 ID 가 겹쳐도 키는 다르다")
        void missionExp() {
            assertThat(MissionGrantKeys.missionExp(false, 30L)).isEqualTo("MISSION_COMPLETE:E30");
            assertThat(MissionGrantKeys.missionExp(true, 30L)).isEqualTo("MISSION_COMPLETE:P30");
        }

        @Test
        @DisplayName("길드 경험치: 미션 경험치와 다른 머리말을 쓴다")
        void guildExp() {
            assertThat(MissionGrantKeys.guildExp(false, 30L)).isEqualTo("GUILD_MISSION:E30");
            assertThat(MissionGrantKeys.guildExp(true, 30L)).isEqualTo("GUILD_MISSION:P30");
        }

        @Test
        @DisplayName("마일스톤 보너스: 유저 · 날짜 · 마일스톤마다 다르다")
        void milestoneBonus() {
            assertThat(MissionGrantKeys.milestoneBonus(USER_ID, DATE, 3))
                    .isEqualTo("MILESTONE:" + USER_ID + ":2026-12-27:3");
            assertThat(MissionGrantKeys.milestoneBonus(USER_ID, DATE, 5))
                    .isNotEqualTo(MissionGrantKeys.milestoneBonus(USER_ID, DATE, 3));
            assertThat(MissionGrantKeys.milestoneBonus(USER_ID, DATE.plusDays(1), 3))
                    .isNotEqualTo(MissionGrantKeys.milestoneBonus(USER_ID, DATE, 3));
        }

        @Test
        @DisplayName("UUID 유저 ID 로 만든 가장 긴 키도 길이 상한 안이다")
        void keysAreValid() {
            assertThat(IdempotencyKeys.isValid(MissionGrantKeys.milestoneBonus(USER_ID, DATE, 5)))
                    .isTrue();
            assertThat(IdempotencyKeys.isValid(MissionGrantKeys.missionExp(true, Long.MAX_VALUE)))
                    .isTrue();
            assertThat(IdempotencyKeys.isValid(MissionGrantKeys.guildExp(false, Long.MAX_VALUE)))
                    .isTrue();
        }

        @Test
        @DisplayName("ID 가 없으면 키를 만들지 않는다 — 'null' 이 든 키가 여러 지급에 겹치지 않게")
        void missingRecordId_throws() {
            assertThatThrownBy(() -> MissionGrantKeys.missionExp(false, null))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> MissionGrantKeys.guildExp(true, null))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("유저나 날짜가 없으면 마일스톤 키를 만들지 않는다")
        void missingUserOrDate_throws() {
            assertThatThrownBy(() -> MissionGrantKeys.milestoneBonus(null, DATE, 3))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> MissionGrantKeys.milestoneBonus(USER_ID, null, 3))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("Saga 컨텍스트로 만드는 키")
    class ByContextTest {

        @Test
        @DisplayName("일반 미션: 컨텍스트의 수행 ID 와 수행 날짜를 쓴다")
        void regular() {
            MissionCompletionContext context = new MissionCompletionContext(30L, USER_ID, null);
            context.setExecution(execution(30L, DATE));
            context.markDailyMilestone(3);

            assertThat(MissionGrantKeys.missionExp(context)).isEqualTo("MISSION_COMPLETE:E30");
            assertThat(MissionGrantKeys.guildExp(context)).isEqualTo("GUILD_MISSION:E30");
            assertThat(MissionGrantKeys.milestoneBonus(context))
                    .isEqualTo("MILESTONE:" + USER_ID + ":2026-12-27:3");
        }

        @Test
        @DisplayName("고정 미션: 컨텍스트의 인스턴스 ID 와 인스턴스 날짜를 쓴다")
        void pinned() {
            MissionCompletionContext context =
                    MissionCompletionContext.forPinned(40L, USER_ID, null, false);
            context.setInstanceDate(DATE);
            context.markDailyMilestone(5);

            assertThat(MissionGrantKeys.missionExp(context)).isEqualTo("MISSION_COMPLETE:P40");
            assertThat(MissionGrantKeys.guildExp(context)).isEqualTo("GUILD_MISSION:P40");
            assertThat(MissionGrantKeys.milestoneBonus(context))
                    .isEqualTo("MILESTONE:" + USER_ID + ":2026-12-27:5");
        }

        @Test
        @DisplayName("컨텍스트에 ID · 날짜가 비어 있으면 읽어 둔 수행 · 인스턴스에서 가져온다")
        void fallsBackToLoadedRecord() {
            MissionCompletionContext regular = new MissionCompletionContext(USER_ID);
            regular.setExecution(execution(31L, DATE));
            regular.markDailyMilestone(3);

            MissionCompletionContext pinned = new MissionCompletionContext(USER_ID);
            pinned.setPinned(true);
            pinned.setInstance(instance(41L, DATE));
            pinned.markDailyMilestone(3);

            assertThat(MissionGrantKeys.missionExp(regular)).isEqualTo("MISSION_COMPLETE:E31");
            assertThat(MissionGrantKeys.missionExp(pinned)).isEqualTo("MISSION_COMPLETE:P41");
            assertThat(MissionGrantKeys.milestoneBonus(pinned))
                    .isEqualTo("MILESTONE:" + USER_ID + ":2026-12-27:3");
        }

        @Test
        @DisplayName("수행도 인스턴스도 없으면 키를 만들지 않는다")
        void nothingLoaded_throws() {
            MissionCompletionContext regular = new MissionCompletionContext(USER_ID);
            MissionCompletionContext pinned = new MissionCompletionContext(USER_ID);
            pinned.setPinned(true);

            assertThatThrownBy(() -> MissionGrantKeys.missionExp(regular))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> MissionGrantKeys.missionExp(pinned))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> MissionGrantKeys.milestoneBonus(regular))
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> MissionGrantKeys.milestoneBonus(pinned))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
