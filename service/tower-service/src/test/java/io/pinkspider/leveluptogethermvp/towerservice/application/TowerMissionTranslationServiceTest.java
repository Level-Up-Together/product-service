package io.pinkspider.leveluptogethermvp.towerservice.application;

import static io.pinkspider.leveluptogethermvp.towerservice.TowerTestFixtures.occupant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource.ShownMissionTitle;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerEntryException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerInstanceEvent;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerMissionTranslationResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerOccupant;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerOccupantKind;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerOccupantRepository;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresence;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresenceService;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

/**
 * LUT-1006: 탑 '미션 중' 카드의 미션 이름 번역 조회 — 미션 이름은 방 전체에 한 번 브로드캐스트되는 값이라 받는 쪽이 자기 언어의 이름을 따로 조회한다. 예전엔
 * 조회할 길이 없어 다른 언어 화면에도 원문 이름이 보였다.
 */
@DisplayName("TowerMissionTranslationService 테스트 (LUT-1006)")
class TowerMissionTranslationServiceTest {

    private static final Long ROOM = 9L;
    private static final String ME = "me";
    private static final Long MY_OCCUPANT = 1L;

    private final TowerOccupantRepository occupantRepository = mock(TowerOccupantRepository.class);
    private final TowerPresenceService presenceService = mock(TowerPresenceService.class);
    private final MissionTitleTranslationSource translationSource =
            mock(MissionTitleTranslationSource.class);

    private TowerMissionTranslationService service;

    @BeforeEach
    void setUp() {
        service =
                new TowerMissionTranslationService(
                        occupantRepository, presenceService, translationSource);
        TowerOccupant me = occupant(MY_OCCUPANT, ROOM, 1, ME, TowerOccupantKind.DIRECT, true);
        when(occupantRepository.findByUserId(ME)).thenReturn(Optional.of(me));
    }

    /** 미션 중 presence — {@code title} 이 null 이면 비공개 미션(이름 없이 '미션 중'만) */
    private static TowerPresence presence(
            long occupantId, String userId, String state, String title, Long missionId) {
        return new TowerPresence(
                occupantId,
                ROOM,
                1,
                userId,
                userId != null ? "DIRECT" : "VISITOR",
                null,
                "닉" + occupantId,
                null,
                3,
                List.of(),
                100,
                200,
                state,
                true,
                false,
                LocalDateTime.of(2026, 12, 23, 12, 0),
                null,
                title != null ? new TowerInstanceEvent.MissionInfo(title, 2L) : null,
                null,
                missionId);
    }

    private static TowerPresence onMission(long occupantId, String title, Long missionId) {
        return presence(occupantId, "u" + occupantId, "MISSION", title, missionId);
    }

    private static TranslationInfo translated(String title) {
        return TranslationInfo.builder()
                .title(title)
                .sourceLocale("ko")
                .targetLocale("en")
                .isTranslated(true)
                .build();
    }

    @SuppressWarnings("unchecked")
    private Map<Long, ShownMissionTitle> shownPassedToSource(String viewerId, String language) {
        ArgumentCaptor<Map<Long, ShownMissionTitle>> shown = ArgumentCaptor.forClass(Map.class);
        verify(translationSource)
                .translateShownTitles(
                        shown.capture(),
                        viewerId == null ? isNull() : eq(viewerId),
                        language == null ? isNull() : eq(language));
        return shown.getValue();
    }

    @Test
    @DisplayName("요청한 점유자 중 공개 미션 중인 사람의 이름을 읽는 사람·요청 언어로 번역해 요청한 순서로 돌려준다")
    void translatesRequestedOccupantsInOrder() {
        when(presenceService.listRaw(ROOM))
                .thenReturn(
                        List.of(
                                onMission(7L, "영어 단어 30개", 41L),
                                onMission(12L, "아침 달리기", 42L),
                                onMission(MY_OCCUPANT, "내 미션", 40L)));
        Map<Long, TranslationInfo> translations = new LinkedHashMap<>();
        translations.put(7L, translated("30 English words"));
        translations.put(12L, translated("Morning run"));
        when(translationSource.<Long>translateShownTitles(any(), eq(ME), eq("en")))
                .thenReturn(translations);

        TowerMissionTranslationResponse response =
                service.translate(ROOM, ME, null, "12, 7,12", "en");

        assertThat(response.items())
                .extracting(TowerMissionTranslationResponse.Item::occupantId)
                .containsExactly(12L, 7L); // 요청한 순서, 같은 ID 는 한 번
        assertThat(response.items().get(0).translation().getTitle()).isEqualTo("Morning run");
        assertThat(response.items().get(1).translation().getTitle()).isEqualTo("30 English words");
        // 미션 서비스에는 presence 의 미션 ID 와 화면에 보이는 제목을 넘긴다 — 제목이 바뀌었는지는 그쪽이 견준다.
        // 요청에 없는 점유자(여기서는 미션 중인 나)는 넘기지 않는다 — 내 ID 를 보내지 않는 구 웹에는 달라지는 것이 없다
        Map<Long, ShownMissionTitle> shown = shownPassedToSource(ME, "en");
        assertThat(shown)
                .containsExactly(
                        Map.entry(12L, new ShownMissionTitle(42L, "아침 달리기")),
                        Map.entry(7L, new ShownMissionTitle(41L, "영어 단어 30개")));
    }

    // LUT-1021: 요청한 사람 자신의 점유자 — 예전엔 "내 미션은 원문"이라며 늘 뺐다. 내가 수행하는 미션이 내가 쓴 미션은 아니라서
    // (길드 마스터가 만든 길드 미션, 어드민이 언어별 제목을 넣은 미션북·시스템 미션), 같은 미션이 시작 시트에서는 그 언어 이름으로,
    // 내 카드에서는 원문으로 보였다. 어떤 미션이 원문인지는 미션 서비스가 정한다 — 여기서는 준 대로 싣는지만 본다

    @Test
    @DisplayName("LUT-1021: 내 점유자도 요청에 넣으면 미션 서비스에 넘기고 결과에 싣는다 — 남이 만든 미션을 수행 중이면 내 카드도 번역 이름")
    void includesMyOwnOccupantWhenRequested() {
        when(presenceService.listRaw(ROOM))
                .thenReturn(
                        List.of(
                                onMission(MY_OCCUPANT, "길드 아침 달리기", 40L),
                                onMission(7L, "영어 단어 30개", 41L)));
        Map<Long, TranslationInfo> translations = new LinkedHashMap<>();
        translations.put(MY_OCCUPANT, translated("Guild morning run"));
        translations.put(7L, translated("30 English words"));
        when(translationSource.<Long>translateShownTitles(any(), eq(ME), eq("en")))
                .thenReturn(translations);

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "1,7", "en");

        assertThat(response.items())
                .extracting(TowerMissionTranslationResponse.Item::occupantId)
                .containsExactly(MY_OCCUPANT, 7L);
        assertThat(response.items().get(0).translation().isTranslated()).isTrue();
        assertThat(response.items().get(0).translation().getTitle()).isEqualTo("Guild morning run");
        // 읽는 사람(나)을 그대로 넘긴다 — "내가 쓴 미션인가"는 미션 서비스가 이 값으로 판정한다
        assertThat(shownPassedToSource(ME, "en"))
                .containsExactly(
                        Map.entry(MY_OCCUPANT, new ShownMissionTitle(40L, "길드 아침 달리기")),
                        Map.entry(7L, new ShownMissionTitle(41L, "영어 단어 30개")));
    }

    @Test
    @DisplayName(
            "LUT-1021: 내가 직접 쓴 미션을 내가 수행 중이면 내 카드는 원문 — 미션 서비스가 준 is_translated: false 를 그대로 싣는다")
    void myOwnCreatedMissionStaysOriginal() {
        when(presenceService.listRaw(ROOM))
                .thenReturn(List.of(onMission(MY_OCCUPANT, "내가 만든 미션", 40L)));
        when(translationSource.<Long>translateShownTitles(any(), eq(ME), eq("en")))
                .thenReturn(Map.of(MY_OCCUPANT, TranslationInfo.notTranslated("ko")));

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "1", "en");

        assertThat(response.items()).hasSize(1);
        assertThat(response.items().get(0).occupantId()).isEqualTo(MY_OCCUPANT);
        assertThat(response.items().get(0).translation().isTranslated()).isFalse();
        assertThat(response.items().get(0).translation().getTitle()).isNull();
        assertThat(response.items().get(0).translation().getSourceLocale()).isEqualTo("ko");
    }

    @Test
    @DisplayName("LUT-1021: 내 점유자도 남과 같은 기준으로 빠진다 — 휴식 중·비공개 미션(이름 없음)·미션 ID 를 모르는 presence")
    void myOwnOccupantSkippedLikeOthers() {
        for (TowerPresence mine :
                List.of(
                        presence(MY_OCCUPANT, ME, "REST", null, null),
                        presence(MY_OCCUPANT, ME, "MISSION", null, null),
                        presence(MY_OCCUPANT, ME, "MISSION", "옛 서버가 쓴 내 미션", null))) {
            when(presenceService.listRaw(ROOM)).thenReturn(List.of(mine));

            assertThat(service.translate(ROOM, ME, null, "1", "en").items()).isEmpty();
        }
        verifyNoInteractions(translationSource);
    }

    @Test
    @DisplayName("번역할 것이 없는 점유자는 그 항목만 뺀다 — 휴식 중·비공개 미션·그 방에 없는 ID·미션 ID 가 없는 옛 presence")
    void skipsOccupantsWithoutTranslatableMission() {
        when(presenceService.listRaw(ROOM))
                .thenReturn(
                        List.of(
                                presence(MY_OCCUPANT, ME, "REST", null, null), // 나 — 휴식 중
                                presence(2L, "u2", "REST", null, null), // 휴식 중
                                presence(3L, "u3", "MISSION", null, null), // 비공개 미션(이름 없음)
                                onMission(4L, "옛 서버가 쓴 미션", null), // 미션 ID 없는 옛 presence
                                presence(5L, null, "REST", null, null), // 방문객
                                onMission(7L, "영어 단어 30개", 41L)));
        when(translationSource.<Long>translateShownTitles(any(), eq(ME), eq("en")))
                .thenReturn(Map.of(7L, translated("30 English words")));

        TowerMissionTranslationResponse response =
                service.translate(ROOM, ME, null, "1,2,3,4,5,6,7", "en"); // 6 은 그 방에 없다

        assertThat(response.items())
                .extracting(TowerMissionTranslationResponse.Item::occupantId)
                .containsExactly(7L);
        assertThat(shownPassedToSource(ME, "en"))
                .containsOnlyKeys(7L)
                .containsEntry(7L, new ShownMissionTitle(41L, "영어 단어 30개"));
    }

    @Test
    @DisplayName("깨진 presence(점유자 ID 없음·미션 정보에 제목 없음)는 오류 없이 건너뛴다")
    void skipsBrokenPresence() {
        TowerPresence withoutOccupantId =
                new TowerPresence(
                        null,
                        ROOM,
                        1,
                        "ghost",
                        "DIRECT",
                        null,
                        "닉",
                        null,
                        3,
                        List.of(),
                        100,
                        200,
                        "MISSION",
                        true,
                        false,
                        LocalDateTime.of(2026, 12, 23, 12, 0),
                        null,
                        new TowerInstanceEvent.MissionInfo("유령 미션", 2L),
                        null,
                        40L);
        TowerPresence withoutTitle =
                new TowerPresence(
                        8L,
                        ROOM,
                        1,
                        "u8",
                        "DIRECT",
                        null,
                        "닉8",
                        null,
                        3,
                        List.of(),
                        100,
                        200,
                        "MISSION",
                        true,
                        false,
                        LocalDateTime.of(2026, 12, 23, 12, 0),
                        null,
                        new TowerInstanceEvent.MissionInfo(null, 2L),
                        null,
                        42L);
        when(presenceService.listRaw(ROOM))
                .thenReturn(
                        List.of(withoutOccupantId, withoutTitle, onMission(7L, "영어 단어 30개", 41L)));
        when(translationSource.<Long>translateShownTitles(any(), eq(ME), eq("en")))
                .thenReturn(Map.of(7L, translated("30 English words")));

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "7,8", "en");

        assertThat(response.items())
                .extracting(TowerMissionTranslationResponse.Item::occupantId)
                .containsExactly(7L);
        assertThat(shownPassedToSource(ME, "en")).containsOnlyKeys(7L);
    }

    @Test
    @DisplayName("미션 서비스가 돌려주지 않은 점유자는 빠진다 — 수행 중에 이름이 바뀐 미션·없는 미션")
    void dropsOccupantsTheSourceDidNotReturn() {
        when(presenceService.listRaw(ROOM))
                .thenReturn(
                        List.of(onMission(7L, "영어 단어 30개", 41L), onMission(8L, "바뀌기 전 이름", 42L)));
        // 42 번 미션은 지금 제목이 달라 미션 서비스가 번역을 주지 않는다
        when(translationSource.<Long>translateShownTitles(any(), eq(ME), eq("ja")))
                .thenReturn(Map.of(7L, translated("英単語30個")));

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "7,8", "ja");

        assertThat(response.items())
                .extracting(TowerMissionTranslationResponse.Item::occupantId)
                .containsExactly(7L);
    }

    @Test
    @DisplayName("원문 그대로인 항목(is_translated: false — 읽는 사람이 만든 미션·같은 언어)도 미션 서비스가 준 대로 싣는다")
    void keepsNotTranslatedItems() {
        when(presenceService.listRaw(ROOM)).thenReturn(List.of(onMission(7L, "Morning run", 41L)));
        when(translationSource.<Long>translateShownTitles(any(), eq(ME), eq("en")))
                .thenReturn(Map.of(7L, TranslationInfo.notTranslated("en")));

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "7", "en");

        assertThat(response.items()).hasSize(1);
        assertThat(response.items().get(0).translation().isTranslated()).isFalse();
        assertThat(response.items().get(0).translation().getTitle()).isNull();
    }

    @Test
    @DisplayName("같은 미션을 하는 두 점유자는 각자의 제목으로 넘긴다 — 이름을 바꾸기 전후에 시작했을 수 있다")
    void sameMissionForTwoOccupants() {
        when(presenceService.listRaw(ROOM))
                .thenReturn(List.of(onMission(7L, "새벽 달리기", 41L), onMission(8L, "아침 달리기", 41L)));
        when(translationSource.<Long>translateShownTitles(any(), eq(ME), eq("en")))
                .thenReturn(Map.of(8L, translated("Morning run")));

        service.translate(ROOM, ME, null, "7,8", "en");

        assertThat(shownPassedToSource(ME, "en"))
                .containsEntry(7L, new ShownMissionTitle(41L, "새벽 달리기"))
                .containsEntry(8L, new ShownMissionTitle(41L, "아침 달리기"));
    }

    @Test
    @DisplayName(
            "방문객은 visitor_key 로 그 방 점유자인지 확인하고, 읽는 사람 없이(null) 번역한다 — 방문객 자신은 미션을 할 수 없어(늘 휴식 중)"
                    + " 요청에 넣어도 빠진다")
    void visitorAllowedWithVisitorKey() {
        TowerOccupant visitor = occupant(30L, ROOM, 1, null, TowerOccupantKind.VISITOR, false);
        when(occupantRepository.findByVisitorKey("k-1")).thenReturn(Optional.of(visitor));
        when(presenceService.listRaw(ROOM))
                .thenReturn(
                        List.of(
                                onMission(7L, "영어 단어 30개", 41L),
                                presence(30L, null, "REST", null, null)));
        when(translationSource.<Long>translateShownTitles(any(), isNull(), eq("es")))
                .thenReturn(Map.of(7L, translated("30 palabras en inglés")));

        TowerMissionTranslationResponse response =
                service.translate(ROOM, null, "k-1", "7,30", "es");

        assertThat(response.items())
                .extracting(TowerMissionTranslationResponse.Item::occupantId)
                .containsExactly(7L);
        assertThat(shownPassedToSource(null, "es")).containsOnlyKeys(7L);
    }

    @Test
    @DisplayName("Accept-Language 가 없어도 조회한다 — 언어는 미션 서비스가 정한다(null 그대로 넘긴다)")
    void passesNullAcceptLanguage() {
        when(presenceService.listRaw(ROOM)).thenReturn(List.of(onMission(7L, "영어 단어 30개", 41L)));
        when(translationSource.<Long>translateShownTitles(any(), eq(ME), isNull()))
                .thenReturn(Map.of(7L, translated("30 English words")));

        assertThat(service.translate(ROOM, ME, null, "7", null).items()).hasSize(1);
    }

    @Test
    @DisplayName("그 방의 점유자가 아니면 403 150205 — 탑에 없음·다른 방·방문객 키 없음·모르는 방문객 키")
    void rejectsNonOccupants() {
        when(occupantRepository.findByUserId("stranger")).thenReturn(Optional.empty());
        TowerOccupant elsewhere = occupant(50L, 77L, 1, "other", TowerOccupantKind.DIRECT, false);
        when(occupantRepository.findByUserId("other")).thenReturn(Optional.of(elsewhere));
        when(occupantRepository.findByVisitorKey("unknown")).thenReturn(Optional.empty());

        for (Runnable call :
                List.<Runnable>of(
                        () -> service.translate(ROOM, "stranger", null, "7", "en"),
                        () -> service.translate(ROOM, "other", null, "7", "en"),
                        () -> service.translate(ROOM, null, null, "7", "en"),
                        () -> service.translate(ROOM, null, " ", "7", "en"),
                        () -> service.translate(ROOM, null, "unknown", "7", "en"))) {
            assertThatThrownBy(call::run)
                    .isInstanceOfSatisfying(
                            TowerEntryException.class,
                            e -> {
                                assertThat(e.getCode()).isEqualTo("150205");
                                assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                            });
        }
        verifyNoInteractions(presenceService, translationSource);
    }

    @ParameterizedTest(name = "occupant_ids=[{0}]")
    @NullAndEmptySource
    @ValueSource(
            strings = {
                " ",
                ",",
                "7,",
                ",7",
                "7,,8",
                "a",
                "7,b",
                "7.5",
                "-7",
                "+7",
                "7;8",
                "0x10",
                "1234567890123456789", // 19자리 — Long 범위 근처는 받지 않는다
                "٧" // 아라비아 숫자(0~9)가 아닌 숫자 글자
            })
    @DisplayName("occupant_ids 가 비었거나 숫자 목록이 아니면 400 150211 — 권한 확인·조회보다 먼저 거른다")
    void rejectsMalformedOccupantIds(String occupantIds) {
        assertThatThrownBy(() -> service.translate(ROOM, ME, null, occupantIds, "en"))
                .isInstanceOfSatisfying(
                        TowerEntryException.class,
                        e -> {
                            assertThat(e.getCode()).isEqualTo("150211");
                            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                            assertThat(e.getMessageArgs()).containsExactly("50");
                            assertThat(e.getDetail()).isEqualTo(Map.of("max_occupant_ids", 50));
                        });
        verifyNoInteractions(occupantRepository, presenceService, translationSource);
    }

    @Test
    @DisplayName("점유자 ID 는 50개까지 — 51개면 400 150211, 50개는 받는다")
    void occupantIdLimit() {
        String fifty =
                LongStream.rangeClosed(100, 149)
                        .mapToObj(Long::toString)
                        .collect(Collectors.joining(","));
        when(presenceService.listRaw(ROOM)).thenReturn(List.of());

        assertThat(TowerMissionTranslationService.MAX_OCCUPANT_IDS).isEqualTo(50);
        assertThat(service.translate(ROOM, ME, null, fifty, "en").items()).isEmpty();
        assertThatThrownBy(() -> service.translate(ROOM, ME, null, fifty + ",150", "en"))
                .isInstanceOfSatisfying(
                        TowerEntryException.class,
                        e -> assertThat(e.getCode()).isEqualTo("150211"));
    }

    @Test
    @DisplayName("번역할 점유자가 없으면 미션 서비스를 부르지 않고 빈 목록")
    void noTargetsSkipsTranslationSource() {
        when(presenceService.listRaw(ROOM))
                .thenReturn(
                        List.of(
                                onMission(MY_OCCUPANT, "내 미션", 40L),
                                presence(2L, "u2", "REST", null, null)));

        // 미션 중인 내 점유자(1)는 요청하지 않았다 — 요청한 2(휴식 중)·99(그 방에 없음)는 번역할 것이 없다
        assertThat(service.translate(ROOM, ME, null, "2,99", "en").items()).isEmpty();

        verifyNoInteractions(translationSource);
    }

    @Test
    @DisplayName("번역이 실패하면(예외) 오류 없이 빈 목록 — 화면은 원문으로 그린다 · 결과가 없어도(null) 빈 목록")
    void translationFailureReturnsEmpty() {
        when(presenceService.listRaw(ROOM)).thenReturn(List.of(onMission(7L, "영어 단어 30개", 41L)));
        when(translationSource.<Long>translateShownTitles(any(), any(), any()))
                .thenThrow(new RuntimeException("google down"));

        assertThat(service.translate(ROOM, ME, null, "7", "en").items()).isEmpty();

        // 예외를 던지게 해 둔 mock 은 when(...) 안에서 다시 부르면 그 예외가 난다 — doReturn 으로 바꾼다
        doReturn(null).when(translationSource).translateShownTitles(any(), any(), any());
        assertThat(service.translate(ROOM, ME, null, "7", "en").items()).isEmpty();
    }
}
