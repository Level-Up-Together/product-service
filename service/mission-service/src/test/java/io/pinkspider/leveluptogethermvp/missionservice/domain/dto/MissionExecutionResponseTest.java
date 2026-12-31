package io.pinkspider.leveluptogethermvp.missionservice.domain.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MissionExecutionResponse DTO 테스트")
class MissionExecutionResponseTest {

    private final LmObjectMapper objectMapper = new LmObjectMapper();

    private static DailyMissionInstanceResponse.DailyMissionInstanceResponseBuilder
            instanceResponse() {
        return DailyMissionInstanceResponse.builder()
                .id(2L)
                .participantId(3L)
                .missionId(4L)
                .userId("user-860")
                .missionTitle("아침 스트레칭")
                .instanceDate(LocalDate.of(2026, 11, 26))
                .status(ExecutionStatus.COMPLETED)
                .expEarned(100);
    }

    @Test
    @DisplayName("LUT-860: fromDailyInstance 는 고정 미션 응답의 exp_deducted 를 그대로 옮긴다")
    void fromDailyInstance_copiesExpDeducted() {
        DailyMissionInstanceResponse instance = instanceResponse().expDeducted(10).build();

        MissionExecutionResponse response = MissionExecutionResponse.fromDailyInstance(instance);

        assertThat(response.getExpDeducted()).isEqualTo(10);
        // 받은 양은 exp_earned - exp_deducted — exp_earned 는 차감 전 금액 그대로다
        assertThat(response.getExpEarned()).isEqualTo(100);
        assertThat(response.getId()).isEqualTo(2L);
        assertThat(response.getExecutionDate()).isEqualTo(LocalDate.of(2026, 11, 26));
    }

    @Test
    @DisplayName("LUT-860: 차감이 없으면(null) 옮긴 값도 null 이다")
    void fromDailyInstance_withoutExpDeducted() {
        MissionExecutionResponse response =
                MissionExecutionResponse.fromDailyInstance(instanceResponse().build());

        assertThat(response.getExpDeducted()).isNull();
    }

    @Test
    @DisplayName("LUT-860: exp_deducted 는 값이 있을 때만 JSON 에 실린다 (구앱 호환 — 추가 필드)")
    void expDeducted_serializedOnlyWhenPresent() throws Exception {
        JsonNode with =
                objectMapper.readTree(
                        objectMapper.writeValueAsString(
                                MissionExecutionResponse.builder().id(1L).expDeducted(10).build()));
        JsonNode without =
                objectMapper.readTree(
                        objectMapper.writeValueAsString(
                                MissionExecutionResponse.builder().id(1L).build()));

        assertThat(with.get("exp_deducted").asInt()).isEqualTo(10);
        assertThat(without.has("exp_deducted")).isFalse();
    }

    @Test
    @DisplayName("LUT-860: 고정 미션 응답도 exp_deducted 는 값이 있을 때만 JSON 에 실린다")
    void pinnedExpDeducted_serializedOnlyWhenPresent() throws Exception {
        JsonNode with =
                objectMapper.readTree(
                        objectMapper.writeValueAsString(
                                instanceResponse().expDeducted(10).build()));
        JsonNode without =
                objectMapper.readTree(objectMapper.writeValueAsString(instanceResponse().build()));

        assertThat(with.get("exp_deducted").asInt()).isEqualTo(10);
        assertThat(without.has("exp_deducted")).isFalse();
    }

    @Test
    @DisplayName("fromDailyInstance 는 고정 미션 완료 결과의 레벨업 정보를 그대로 옮긴다")
    void fromDailyInstance_copiesLevelUp() {
        MissionExecutionResponse leveled =
                MissionExecutionResponse.fromDailyInstance(
                        instanceResponse().leveledUp(true).newLevel(2).build());
        MissionExecutionResponse notLeveled =
                MissionExecutionResponse.fromDailyInstance(
                        instanceResponse().leveledUp(false).build());
        MissionExecutionResponse notCompletion =
                MissionExecutionResponse.fromDailyInstance(instanceResponse().build());

        assertThat(leveled.getLeveledUp()).isTrue();
        assertThat(leveled.getNewLevel()).isEqualTo(2);
        assertThat(notLeveled.getLeveledUp()).isFalse();
        assertThat(notLeveled.getNewLevel()).isNull();
        // 시작·조회처럼 완료가 아닌 결과에는 값이 없다
        assertThat(notCompletion.getLeveledUp()).isNull();
        assertThat(notCompletion.getNewLevel()).isNull();
    }

    @Test
    @DisplayName("leveled_up·new_level 은 채웠을 때만 JSON 에 실린다 — 완료가 아닌 응답은 예전과 같은 모양 (구앱 호환)")
    void levelUp_serializedOnlyWhenPresent() throws Exception {
        JsonNode leveled =
                objectMapper.readTree(
                        objectMapper.writeValueAsString(
                                MissionExecutionResponse.builder()
                                        .id(1L)
                                        .leveledUp(true)
                                        .newLevel(2)
                                        .build()));
        JsonNode notLeveled =
                objectMapper.readTree(
                        objectMapper.writeValueAsString(
                                MissionExecutionResponse.builder()
                                        .id(1L)
                                        .leveledUp(false)
                                        .build()));
        JsonNode notCompletion =
                objectMapper.readTree(
                        objectMapper.writeValueAsString(
                                MissionExecutionResponse.builder().id(1L).build()));

        assertThat(leveled.get("leveled_up").isBoolean()).isTrue();
        assertThat(leveled.get("leveled_up").asBoolean()).isTrue();
        assertThat(leveled.get("new_level").asInt()).isEqualTo(2);
        // 레벨업이 아닌 완료: leveled_up 은 false 로 싣고 new_level 은 없다
        assertThat(notLeveled.get("leveled_up").isBoolean()).isTrue();
        assertThat(notLeveled.get("leveled_up").asBoolean()).isFalse();
        assertThat(notLeveled.has("new_level")).isFalse();
        assertThat(notCompletion.has("leveled_up")).isFalse();
        assertThat(notCompletion.has("new_level")).isFalse();
    }

    @Test
    @DisplayName("fromDailyInstance 는 고정 미션 완료 결과의 탑 자리를 그대로 옮긴다")
    void fromDailyInstance_copiesTowerSeat() {
        TowerSeatResponse seat = new TowerSeatResponse(3, true, 2);

        MissionExecutionResponse seated =
                MissionExecutionResponse.fromDailyInstance(
                        instanceResponse().towerSeat(seat).build());
        MissionExecutionResponse notSeated =
                MissionExecutionResponse.fromDailyInstance(instanceResponse().build());

        assertThat(seated.getTowerSeat()).isEqualTo(seat);
        // 탑에 앉지 않았던 수행에는 값이 없다
        assertThat(notSeated.getTowerSeat()).isNull();
    }

    @Test
    @DisplayName("고정 미션 완료 응답의 tower_seat 은 일반 미션과 같은 모양이고, 탑에 앉지 않았으면 JSON 에 없다")
    void pinnedTowerSeat_serializedOnlyWhenPresent() throws Exception {
        JsonNode seated =
                objectMapper.readTree(
                        objectMapper.writeValueAsString(
                                MissionExecutionResponse.fromDailyInstance(
                                        instanceResponse()
                                                .towerSeat(new TowerSeatResponse(3, true, 2))
                                                .build())));
        JsonNode notSeated =
                objectMapper.readTree(
                        objectMapper.writeValueAsString(
                                MissionExecutionResponse.fromDailyInstance(
                                        instanceResponse().build())));

        assertThat(seated.get("tower_seat").get("floor_number").asInt()).isEqualTo(3);
        assertThat(seated.get("tower_seat").get("auto_seated").asBoolean()).isTrue();
        assertThat(seated.get("tower_seat").get("cheer_count").asInt()).isEqualTo(2);
        assertThat(notSeated.has("tower_seat")).isFalse();
    }

    /**
     * 고정 미션 완료 결과는 {@link DailyMissionInstanceResponse} 로 만들어진 뒤 {@code fromDailyInstance} 가 한 번 더
     * 옮긴다. 두 응답에 필드를 넣고 이 변환에는 넣지 않으면 오류 없이 값만 사라진다 — 탑 자리(tower_seat)가 그렇게 빠져 고정 미션 완료 화면에 탑 안내가
     * 나오지 않았다(LUT-998). 두 응답에 같은 이름·같은 타입으로 있는 필드를 모두 채운 뒤, 변환 결과에 다 들어 있는지 본다.
     */
    @Test
    @DisplayName("fromDailyInstance 는 두 응답에 같은 이름으로 있는 필드를 모두 옮긴다")
    void fromDailyInstance_copiesEverySharedField() throws Exception {
        DailyMissionInstanceResponse instance = new DailyMissionInstanceResponse();
        Map<String, Object> expected = new LinkedHashMap<>();
        for (Field source : DailyMissionInstanceResponse.class.getDeclaredFields()) {
            Field target = sharedField(source);
            if (target == null) {
                continue;
            }
            Object value = sampleValue(source.getType());
            source.setAccessible(true);
            source.set(instance, value);
            expected.put(source.getName(), value);
        }

        MissionExecutionResponse response = MissionExecutionResponse.fromDailyInstance(instance);

        // 검사할 필드가 비어 있는 채로 통과하지 않게, 대표 필드가 검사 대상에 들었는지 먼저 본다
        assertThat(expected).containsKeys("id", "status", "expDeducted", "leveledUp", "towerSeat");
        SoftAssertions.assertSoftly(
                softly -> {
                    for (Map.Entry<String, Object> entry : expected.entrySet()) {
                        softly.assertThat(readField(response, entry.getKey()))
                                .as("fromDailyInstance 가 옮기지 않은 필드: %s", entry.getKey())
                                .isEqualTo(entry.getValue());
                    }
                });
    }

    /** 고정 미션 응답의 필드와 이름·타입이 같은 {@link MissionExecutionResponse} 필드. 없으면 null. */
    private static Field sharedField(Field source) {
        if (Modifier.isStatic(source.getModifiers()) || source.isSynthetic()) {
            return null;
        }
        try {
            Field target = MissionExecutionResponse.class.getDeclaredField(source.getName());
            return target.getType().equals(source.getType()) ? target : null;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static Object readField(MissionExecutionResponse response, String name) {
        try {
            Field field = MissionExecutionResponse.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(response);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 타입마다 null 이 아닌 값 하나. 새 타입의 필드가 두 응답에 생기면 여기에 값을 더한다. */
    private static Object sampleValue(Class<?> type) {
        if (type == Long.class) {
            return 7L;
        }
        if (type == Integer.class) {
            return 7;
        }
        if (type == String.class) {
            return "값";
        }
        if (type == Boolean.class) {
            return Boolean.TRUE;
        }
        if (type == LocalDate.class) {
            return LocalDate.of(2026, 12, 19);
        }
        if (type == LocalDateTime.class) {
            return LocalDateTime.of(2026, 12, 19, 12, 0);
        }
        if (type == List.class) {
            return List.of("값");
        }
        if (type == TowerSeatResponse.class) {
            return new TowerSeatResponse(3, true, 2);
        }
        if (type.isEnum()) {
            return type.getEnumConstants()[0];
        }
        throw new IllegalStateException("표본 값을 정하지 않은 타입: " + type.getName());
    }

    @Test
    @DisplayName("LUT-860: 취소 응답은 snake_case 필드 5개로 직렬화된다")
    void cancelResponse_snakeCase() throws Exception {
        JsonNode json =
                objectMapper.readTree(
                        objectMapper.writeValueAsString(
                                new MissionExecutionCancelResponse(
                                        4L, LocalDate.of(2026, 11, 26), 10, 20, 5)));

        assertThat(json.get("mission_id").asLong()).isEqualTo(4L);
        assertThat(json.get("execution_date").asText()).isEqualTo("2026-11-26");
        assertThat(json.get("exp_cancelled").asInt()).isEqualTo(10);
        assertThat(json.get("milestone_exp_cancelled").asInt()).isEqualTo(20);
        assertThat(json.get("exp_debt").asInt()).isEqualTo(5);
        assertThat(json.size()).isEqualTo(5);
    }
}
