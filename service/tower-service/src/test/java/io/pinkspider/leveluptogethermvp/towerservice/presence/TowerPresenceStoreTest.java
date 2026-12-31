package io.pinkspider.leveluptogethermvp.towerservice.presence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerInstanceEvent;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class TowerPresenceStoreTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @SuppressWarnings("unchecked")
    private final HashOperations<String, Object, Object> hash = mock(HashOperations.class);

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> value = mock(ValueOperations.class);

    @SuppressWarnings("unchecked")
    private final org.springframework.data.redis.core.SetOperations<String, String> set =
            mock(org.springframework.data.redis.core.SetOperations.class);

    private final ObjectMapper om = new ObjectMapper().registerModule(new JavaTimeModule());
    private TowerPresenceStore store;

    private final TowerPresence presence =
            new TowerPresence(
                    7L,
                    9L,
                    1,
                    "u1",
                    "DIRECT",
                    null,
                    "닉",
                    null,
                    3,
                    List.of(),
                    10,
                    20,
                    "REST",
                    true,
                    false,
                    LocalDateTime.of(2026, 11, 3, 12, 0),
                    null,
                    null);

    @BeforeEach
    void setUp() {
        when(redis.opsForHash()).thenReturn(hash);
        when(redis.opsForValue()).thenReturn(value);
        when(redis.opsForSet()).thenReturn(set);
        store = new TowerPresenceStore(redis, om);
    }

    @Test
    @DisplayName("presence 는 인스턴스 해시에 점유자 ID 필드로 저장·조회·삭제·목록")
    void hashRoundTrip() {
        store.save(presence);
        ArgumentCaptor<Object> json = ArgumentCaptor.forClass(Object.class);
        verify(hash).put(eq("tower:presence:9"), eq("7"), json.capture());
        assertThat(json.getValue().toString())
                .contains("\"occupant_id\":7")
                .contains("\"nickname\":\"닉\"");

        when(hash.get("tower:presence:9", "7")).thenReturn(json.getValue());
        assertThat(store.find(9L, 7L)).contains(presence);
        when(hash.get("tower:presence:9", "8")).thenReturn(null);
        assertThat(store.find(9L, 8L)).isEmpty();

        when(hash.entries("tower:presence:9"))
                .thenReturn(Map.of("7", json.getValue(), "8", "not json"));
        assertThat(store.listByInstance(9L)).containsExactly(presence);

        store.delete(9L, 7L);
        verify(hash).delete("tower:presence:9", "7");
    }

    @Test
    @DisplayName(
            "LUT-749: 미션 정보도 Redis 를 오간다 · 옛 형식(mission 없음)은 null 로, 모르는 필드는 무시(롤링 배포 중 옛·새 서버 공존)")
    void missionRoundTripAndCompatibility() throws Exception {
        TowerPresence onMission =
                presence.withState(
                        TowerPresence.STATE_MISSION,
                        new io.pinkspider.leveluptogethermvp.towerservice.domain.dto
                                .TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L),
                        null);
        store.save(onMission);
        ArgumentCaptor<Object> json = ArgumentCaptor.forClass(Object.class);
        verify(hash).put(eq("tower:presence:9"), eq("7"), json.capture());
        assertThat(json.getValue().toString())
                .contains("\"mission\":{\"title\":\"영어 단어 30개\",\"category_id\":2}");
        when(hash.get("tower:presence:9", "7")).thenReturn(json.getValue());
        assertThat(store.find(9L, 7L)).contains(onMission);

        // 옛 서버가 쓴 JSON — mission 이 없다 (LUT-1006 의 mission_id 도 그때는 없었다)
        String old =
                om.writeValueAsString(presence)
                        .replace(",\"mission\":null", "")
                        .replace(",\"mission_id\":null", "");
        assertThat(old).doesNotContain("mission");
        when(hash.get("tower:presence:9", "7")).thenReturn(old);
        assertThat(store.find(9L, 7L).orElseThrow().mission()).isNull();
        // 새 서버가 쓴 JSON 에 모르는 필드가 더 있어도 읽는다(다음 릴리스 대비)
        when(hash.get("tower:presence:9", "7"))
                .thenReturn(
                        json.getValue()
                                .toString()
                                .replace("{\"occupant_id\"", "{\"future\":1,\"occupant_id\""));
        assertThat(store.find(9L, 7L)).contains(onMission);
    }

    // LUT-1006: 미션 ID 는 서버만 본다 — 다른 사람의 '미션 중' 카드 이름을 읽는 사람 언어로 번역할 때 미션을 찾는 값
    @Test
    @DisplayName(
            "LUT-1006: 미션 ID 도 Redis 를 오간다 · 옛 형식(mission_id 없음)은 null 로 읽는다 · 화면용 뷰·브로드캐스트 JSON 에는"
                    + " 싣지 않는다")
    void missionIdRoundTripAndNotExposed() throws Exception {
        TowerInstanceEvent.MissionInfo info = new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L);
        TowerPresence onMission = presence.withState(TowerPresence.STATE_MISSION, info, 41L);
        store.save(onMission);
        ArgumentCaptor<Object> json = ArgumentCaptor.forClass(Object.class);
        verify(hash).put(eq("tower:presence:9"), eq("7"), json.capture());
        assertThat(json.getValue().toString()).contains("\"mission_id\":41");
        when(hash.get("tower:presence:9", "7")).thenReturn(json.getValue());
        assertThat(store.find(9L, 7L)).contains(onMission);
        assertThat(store.find(9L, 7L).orElseThrow().missionId()).isEqualTo(41L);

        // 배포 전에 쓰인 presence·롤링 배포 중 옛 서버가 다시 쓴 JSON — mission 은 있고 mission_id 가 없다
        String old = json.getValue().toString().replace(",\"mission_id\":41", "");
        assertThat(old).doesNotContain("mission_id").contains("\"mission\":{");
        when(hash.get("tower:presence:9", "7")).thenReturn(old);
        TowerPresence fromOld = store.find(9L, 7L).orElseThrow();
        assertThat(fromOld.mission()).isEqualTo(info);
        assertThat(fromOld.missionId()).isNull();

        // 화면으로 나가는 값에는 미션 ID 가 없다 — 스냅샷·ENTER 의 점유자 뷰, USER_STATE
        LocalDateTime now = LocalDateTime.of(2026, 12, 23, 12, 0);
        assertThat(om.writeValueAsString(onMission.toView()))
                .contains("\"mission\":{\"title\":\"영어 단어 30개\",\"category_id\":2}")
                .doesNotContain("mission_id");
        assertThat(om.writeValueAsString(TowerInstanceEvent.enter(onMission.toView(), now)))
                .doesNotContain("mission_id");
        assertThat(om.writeValueAsString(TowerInstanceEvent.missionState("u1", info, now)))
                .doesNotContain("mission_id");
    }

    @Test
    @DisplayName(
            "LUT-1006: 미션 ID 는 미션 정보와 한 몸 — 휴식·미션 정보 없음(비공개)이면 남지 않고, 이동·연결·아바타·레벨·방 이동에서는"
                    + " 보존된다")
    void missionIdFollowsMissionInfo() {
        TowerInstanceEvent.MissionInfo info = new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L);
        TowerPresence onMission = presence.withState(TowerPresence.STATE_MISSION, info, 41L);
        LocalDateTime now = LocalDateTime.of(2026, 12, 23, 12, 0);

        // 다시 쓰는 길마다 그대로 — 떨어뜨리면 번역이 조용히 사라진다
        assertThat(onMission.withPosition(1, 2, now).missionId()).isEqualTo(41L);
        assertThat(onMission.withConnected(false, now).missionId()).isEqualTo(41L);
        assertThat(onMission.withAvatar("새닉", "p.png", 9, List.of()).missionId()).isEqualTo(41L);
        assertThat(onMission.withAvatar("새닉", "p.png", 9, List.of(), "KR").missionId())
                .isEqualTo(41L);
        assertThat(onMission.withLevel(10).missionId()).isEqualTo(41L);
        assertThat(onMission.withInstance(11L).missionId()).isEqualTo(41L);

        // 휴식으로 바뀌면 미션 정보와 함께 비운다 (ID 를 넘겨도 남지 않는다)
        TowerPresence rest = onMission.withState(TowerPresence.STATE_REST, info, 41L);
        assertThat(rest.mission()).isNull();
        assertThat(rest.missionId()).isNull();
        // 비공개 미션 — 미션 정보가 없으면 ID 도 남기지 않는다
        TowerPresence privateMission = presence.withState(TowerPresence.STATE_MISSION, null, 42L);
        assertThat(privateMission.state()).isEqualTo(TowerPresence.STATE_MISSION);
        assertThat(privateMission.mission()).isNull();
        assertThat(privateMission.missionId()).isNull();
        // 예전 생성자(미션 ID 없는 모양)는 그대로 쓸 수 있다
        assertThat(presence.missionId()).isNull();
    }

    @Test
    @DisplayName(
            "LUT-1006: 새 필드는 맨 바깥 레코드에만 — 모르는 필드를 거부하는 ObjectMapper 도 바깥의 모르는 필드는 읽지만 안쪽(mission)의"
                    + " 모르는 필드는 읽지 못한다")
    void unknownFieldToleratedOnlyAtTopLevel() {
        TowerInstanceEvent.MissionInfo info = new TowerInstanceEvent.MissionInfo("영어 단어 30개", 2L);
        TowerPresence onMission = presence.withState(TowerPresence.STATE_MISSION, info, 41L);
        store.save(onMission);
        ArgumentCaptor<Object> json = ArgumentCaptor.forClass(Object.class);
        verify(hash).put(eq("tower:presence:9"), eq("7"), json.capture());
        String raw = json.getValue().toString();

        // 바깥에 모르는 필드 — 옛 서버가 새 JSON 을 읽는 경우. ignoreUnknown 이라 읽는다
        when(hash.get("tower:presence:9", "7"))
                .thenReturn(raw.replace("{\"occupant_id\"", "{\"next_release\":1,\"occupant_id\""));
        assertThat(store.find(9L, 7L)).contains(onMission);

        // 안쪽(mission)에 모르는 필드 — 이 테스트의 ObjectMapper 는 모르는 필드를 거부한다(읽기 실패 = 없는 것으로)
        String innerUnknown =
                raw.replace("\"mission\":{\"title\"", "\"mission\":{\"mission_id\":41,\"title\"");
        assertThat(innerUnknown).isNotEqualTo(raw);
        when(hash.get("tower:presence:9", "7")).thenReturn(innerUnknown);
        assertThat(store.find(9L, 7L)).isEmpty();

        // 운영의 ObjectMapper(LmObjectMapper)는 모르는 필드를 전역으로 무시해 안쪽도 읽는다 — 그 설정에 기대지 않으려고 바깥에 둔다
        TowerPresenceStore lenient =
                new TowerPresenceStore(redis, new io.pinkspider.global.component.LmObjectMapper());
        assertThat(lenient.find(9L, 7L).orElseThrow().mission()).isEqualTo(info);
    }

    @Test
    @DisplayName(
            "LUT-904: 공개 국가도 Redis 를 오간다 · 옛 형식(country_code 없음)은 null 로 읽는다(롤링 배포 중 옛 서버와 공존)")
    void countryRoundTripAndCompatibility() throws Exception {
        TowerPresence withCountry = presence.withAvatar("닉", null, 3, List.of(), "KR");
        store.save(withCountry);
        ArgumentCaptor<Object> json = ArgumentCaptor.forClass(Object.class);
        verify(hash).put(eq("tower:presence:9"), eq("7"), json.capture());
        assertThat(json.getValue().toString()).contains("\"country_code\":\"KR\"");
        when(hash.get("tower:presence:9", "7")).thenReturn(json.getValue());
        assertThat(store.find(9L, 7L)).contains(withCountry);
        assertThat(store.find(9L, 7L).orElseThrow().toView().countryCode()).isEqualTo("KR");

        // 옛 서버가 쓴 JSON — country_code 가 없다
        String old = om.writeValueAsString(presence).replace(",\"country_code\":null", "");
        assertThat(old).doesNotContain("country_code");
        when(hash.get("tower:presence:9", "7")).thenReturn(old);
        assertThat(store.find(9L, 7L).orElseThrow().countryCode()).isNull();
    }

    @Test
    @DisplayName("세션 묶기·풀기: 점유자의 현재 세션일 때만 점유자 키를 지우고 묶음을 돌려준다 (재접속 뒤 옛 세션 끊김 무시)")
    void sessionBinding() {
        store.bindSession("s1", new TowerSessionBinding(9L, 7L));
        verify(value).set(eq("tower:ws:session:s1"), eq("9:7"), any());
        verify(value).set(eq("tower:ws:occupant:7"), eq("s1"), any());

        when(value.get("tower:ws:session:s1")).thenReturn("9:7");
        when(value.get("tower:ws:occupant:7")).thenReturn("s1");
        assertThat(store.findBinding("s1")).contains(new TowerSessionBinding(9L, 7L));
        assertThat(store.findSessionOfOccupant(7L)).contains("s1");
        assertThat(store.unbindSession("s1")).contains(new TowerSessionBinding(9L, 7L));
        verify(redis).delete("tower:ws:occupant:7");

        when(value.get("tower:ws:session:old")).thenReturn("9:7");
        when(value.get("tower:ws:occupant:7")).thenReturn("s2");
        assertThat(store.unbindSession("old")).isEmpty();

        when(value.get("tower:ws:session:none")).thenReturn(null);
        assertThat(store.unbindSession("none")).isEmpty();
        assertThat(TowerSessionBinding.decode("bad")).isNull();
        assertThat(TowerSessionBinding.decode("a:b")).isNull();
        assertThat(TowerSessionBinding.decode(null)).isNull();

        store.unbindOccupant(7L);
        verify(redis).delete("tower:ws:session:s2");
    }

    @Test
    @DisplayName("Redis 장애는 로그만 — 빈 결과(fail-open)")
    void redisDown() {
        when(hash.get(anyString(), any())).thenThrow(new RuntimeException("down"));
        when(hash.entries(anyString())).thenThrow(new RuntimeException("down"));
        when(value.get(anyString())).thenThrow(new RuntimeException("down"));
        assertThat(store.find(9L, 7L)).isEmpty();
        assertThat(store.listByInstance(9L)).isEmpty();
        assertThat(store.findBinding("s")).isEmpty();
        assertThat(store.findSessionOfOccupant(7L)).isEmpty();
        assertThat(store.unbindSession("s")).isEmpty();
        store.unbindOccupant(7L);
        store.delete(9L, 7L);
        store.bindSession("s", new TowerSessionBinding(9L, 7L));
    }

    @Test
    @DisplayName("LUT-701: 세션을 묶으면 연결 집합에 넣고, 이 세션이 현재 세션일 때만 풀며 빼고, 점유자 정리도 뺀다 · 연결 수·목록")
    void connectedSet() {
        store.bindSession("s1", new TowerSessionBinding(9L, 7L));
        verify(set).add("tower:ws:connected", "7");

        when(value.get("tower:ws:session:s1")).thenReturn("9:7");
        when(value.get("tower:ws:occupant:7")).thenReturn("s1");
        store.unbindSession("s1");
        verify(set).remove("tower:ws:connected", "7");

        store.unbindOccupant(8L);
        verify(set).remove("tower:ws:connected", "8");
        store.removeConnected(9L);
        verify(set).remove("tower:ws:connected", "9");

        when(set.size("tower:ws:connected")).thenReturn(4L);
        assertThat(store.connectedCount()).isEqualTo(4L);
        when(set.members("tower:ws:connected")).thenReturn(java.util.Set.of("1", "x", "2"));
        assertThat(store.connectedOccupantIds()).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    @DisplayName("LUT-701: 연결 집합을 못 읽으면 0·빈 목록(fail-open), 비면 0")
    void connectedSetFailures() {
        when(set.size("tower:ws:connected")).thenReturn(null);
        assertThat(store.connectedCount()).isZero();
        when(set.members("tower:ws:connected")).thenReturn(null);
        assertThat(store.connectedOccupantIds()).isEmpty();
        when(set.size("tower:ws:connected")).thenThrow(new IllegalStateException("redis"));
        assertThat(store.connectedCount()).isZero();
        when(set.members("tower:ws:connected")).thenThrow(new IllegalStateException("redis"));
        assertThat(store.connectedOccupantIds()).isEmpty();
        when(set.remove(any(), any())).thenThrow(new IllegalStateException("redis"));
        store.removeConnected(1L);
    }
}
