package io.pinkspider.leveluptogethermvp.towerservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static io.pinkspider.leveluptogethermvp.towerservice.TowerTestFixtures.occupant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.TranslationService.BatchItem;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionTitleTranslationService;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionTranslator;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerInstanceEvent;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerMissionTranslationResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerOccupant;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerOccupantKind;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerOccupantRepository;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresence;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresenceService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * LUT-1021: 내 '미션 중' 카드의 미션 이름 — <b>내가 직접 쓴 미션은 원문, 남이 만든 미션은 번역 이름, 언어별 제목이 있는 미션은 그 제목</b>
 * (프로필·랭킹·미션 시작 시트와 같은 기준).
 *
 * <p>예전엔 조회가 요청한 사람 자신의 점유자를 통째로 뺐다. 그래서 길드 마스터가 만든 길드 미션이나 어드민이 언어별 제목을 넣은 미션북·추천·시스템 미션을 수행 중이면
 * 같은 미션이 시작 시트에서는 그 언어 이름으로, 내 카드에서는 원문으로 보였다.
 *
 * <p><b>미션북에서 가져온 미션은 만든 사람이 가져온 나로 적힌다</b>({@code creator_id} — 추천 미션도 같다). 그래서 "만든 사람이면 원문"만으로는 이
 * 티켓이 고치려던 미션북 미션이 내 카드에서 그대로 한국어로 남는다 — 그 언어 제목 규칙은 만든 사람을 가리지 않는다(사용자가 직접 쓴 미션에는 언어별 제목이 없다).
 *
 * <p>"누가 만든 미션인가"는 탑이 아니라 미션 서비스가 판정한다. 각 단위 테스트는 한쪽만 보므로, 여기서는 탑의 조회 서비스와 미션 서비스의 실제 번역 규칙({@link
 * MissionTitleTranslationService}·{@link MissionTranslator})을 잇고 저장소·presence·번역 호출만 가짜로 둔다.
 */
@DisplayName("탑 내 '미션 중' 카드의 미션 이름 번역 (LUT-1021)")
class TowerOwnMissionCardTranslationTest {

    private static final Long ROOM = 9L;
    private static final String ME = "me";
    private static final Long MY_OCCUPANT = 1L;
    private static final Long OTHER_OCCUPANT = 7L;

    private final TowerOccupantRepository occupantRepository = mock(TowerOccupantRepository.class);
    private final TowerPresenceService presenceService = mock(TowerPresenceService.class);
    private final MissionRepository missionRepository = mock(MissionRepository.class);
    private final TranslationService translationService = mock(TranslationService.class);

    private TowerMissionTranslationService service;

    @BeforeEach
    void setUp() {
        service =
                new TowerMissionTranslationService(
                        occupantRepository,
                        presenceService,
                        new MissionTitleTranslationService(
                                missionRepository, new MissionTranslator(translationService)));
        TowerOccupant me = occupant(MY_OCCUPANT, ROOM, 1, ME, TowerOccupantKind.DIRECT, true);
        when(occupantRepository.findByUserId(ME)).thenReturn(Optional.of(me));
    }

    private static Mission mission(long id, String creatorId, String title) {
        Mission mission =
                Mission.builder().title(title).creatorId(creatorId).sourceLocale("ko").build();
        setId(mission, id);
        return mission;
    }

    private static TowerPresence onMission(long occupantId, String userId, Mission mission) {
        return new TowerPresence(
                occupantId,
                ROOM,
                1,
                userId,
                "DIRECT",
                null,
                "닉" + occupantId,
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
                new TowerInstanceEvent.MissionInfo(mission.getTitle(), 2L),
                null,
                mission.getId());
    }

    private TranslationInfo translationOf(
            TowerMissionTranslationResponse response, Long occupantId) {
        return response.items().stream()
                .filter(item -> item.occupantId().equals(occupantId))
                .findFirst()
                .orElseThrow()
                .translation();
    }

    @Test
    @DisplayName("① 내가 직접 쓴 미션을 내가 수행 중 — 내 카드는 원문(is_translated: false), 번역 호출에 보내지 않는다")
    @SuppressWarnings("unchecked")
    void myOwnCreatedMissionIsOriginal() {
        Mission mine = mission(40L, ME, "내가 만든 아침 달리기");
        when(presenceService.listRaw(ROOM)).thenReturn(List.of(onMission(MY_OCCUPANT, ME, mine)));
        when(missionRepository.findAllById(List.of(40L))).thenReturn(List.of(mine));

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "1", "en");

        TranslationInfo translation = translationOf(response, MY_OCCUPANT);
        assertThat(translation.isTranslated()).isFalse();
        assertThat(translation.getTitle()).isNull();
        assertThat(translation.getSourceLocale()).isEqualTo("ko");
        ArgumentCaptor<List<BatchItem>> sent = ArgumentCaptor.forClass(List.class);
        verify(translationService)
                .translateContents(eq(ContentType.MISSION), sent.capture(), eq("en"));
        assertThat(sent.getValue()).isEmpty();
    }

    @Test
    @DisplayName(
            "② 미션북에서 가져온 미션(만든 사람 = 가져온 나, 어드민이 쓴 그 언어 제목 있음)을 내가 수행 중 — 내 카드는 그 제목, 번역 호출에"
                    + " 보내지 않는다")
    @SuppressWarnings("unchecked")
    void missionBookMissionOnMyCardUsesLocalizedTitle() {
        Mission fromBook = mission(40L, ME, "아침 달리기");
        fromBook.setTitleEn("Morning run");
        when(presenceService.listRaw(ROOM))
                .thenReturn(List.of(onMission(MY_OCCUPANT, ME, fromBook)));
        when(missionRepository.findAllById(List.of(40L))).thenReturn(List.of(fromBook));

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "1", "en");

        TranslationInfo translation = translationOf(response, MY_OCCUPANT);
        assertThat(translation.isTranslated()).isTrue();
        assertThat(translation.getTitle()).isEqualTo("Morning run");
        assertThat(translation.getTargetLocale()).isEqualTo("en");
        ArgumentCaptor<List<BatchItem>> sent = ArgumentCaptor.forClass(List.class);
        verify(translationService)
                .translateContents(eq(ContentType.MISSION), sent.capture(), eq("en"));
        assertThat(sent.getValue()).isEmpty();
    }

    @Test
    @DisplayName("미션북에서 가져온 미션도 읽는 사람 언어의 제목이 없으면(한국어 독자·일본어 제목 없음) 내 카드는 원문 — 내 미션은 번역하지 않는다")
    void missionBookMissionWithoutReaderLanguageTitleStaysOriginal() {
        Mission fromBook = mission(40L, ME, "아침 달리기");
        fromBook.setTitleEn("Morning run");
        when(presenceService.listRaw(ROOM))
                .thenReturn(List.of(onMission(MY_OCCUPANT, ME, fromBook)));
        when(missionRepository.findAllById(List.of(40L))).thenReturn(List.of(fromBook));

        for (String language : List.of("ko", "ja")) {
            TranslationInfo translation =
                    translationOf(service.translate(ROOM, ME, null, "1", language), MY_OCCUPANT);

            assertThat(translation.isTranslated()).isFalse();
            assertThat(translation.getTitle()).isNull();
        }
    }

    @Test
    @DisplayName("② 남이 만든 미션(길드 마스터의 길드 미션)을 내가 수행 중 — 내 카드도 번역 이름")
    void othersMissionOnMyCardIsTranslated() {
        Mission guildMission = mission(41L, "guild-master", "길드 아침 달리기");
        when(presenceService.listRaw(ROOM))
                .thenReturn(List.of(onMission(MY_OCCUPANT, ME, guildMission)));
        when(missionRepository.findAllById(List.of(41L))).thenReturn(List.of(guildMission));
        when(translationService.translateContents(eq(ContentType.MISSION), anyList(), eq("en")))
                .thenReturn(
                        Map.of(
                                41L,
                                TranslationInfo.translated("Guild morning run", null, "ko", "en")));

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "1", "en");

        TranslationInfo translation = translationOf(response, MY_OCCUPANT);
        assertThat(translation.isTranslated()).isTrue();
        assertThat(translation.getTitle()).isEqualTo("Guild morning run");
        assertThat(translation.getTargetLocale()).isEqualTo("en");
    }

    @Test
    @DisplayName("② 어드민이 만들고 그 언어 제목을 채운 미션(시스템 미션)을 내가 수행 중 — 내 카드는 그 제목")
    void adminLocalizedMissionOnMyCardUsesThatTitle() {
        Mission system = mission(42L, "admin", "하루 물 2리터");
        system.setTitleEn("Drink 2 liters of water");
        when(presenceService.listRaw(ROOM)).thenReturn(List.of(onMission(MY_OCCUPANT, ME, system)));
        when(missionRepository.findAllById(List.of(42L))).thenReturn(List.of(system));

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "1", "en");

        TranslationInfo translation = translationOf(response, MY_OCCUPANT);
        assertThat(translation.isTranslated()).isTrue();
        assertThat(translation.getTitle()).isEqualTo("Drink 2 liters of water");
    }

    @Test
    @DisplayName("같은 방의 다른 사람이 내가 직접 쓴 미션을 수행 중이면 그 카드도 나에게는 원문 — 기준은 누구의 카드인가가 아니라 어떤 미션인가")
    void othersCardWithMyCreatedMissionIsOriginalForMe() {
        Mission mine = mission(40L, ME, "내가 만든 길드 미션");
        Mission guildMission = mission(41L, "guild-master", "길드 아침 달리기");
        when(presenceService.listRaw(ROOM))
                .thenReturn(
                        List.of(
                                onMission(MY_OCCUPANT, ME, guildMission),
                                onMission(OTHER_OCCUPANT, "u7", mine)));
        when(missionRepository.findAllById(any())).thenReturn(List.of(guildMission, mine));
        when(translationService.translateContents(eq(ContentType.MISSION), anyList(), eq("en")))
                .thenReturn(
                        Map.of(
                                41L,
                                TranslationInfo.translated("Guild morning run", null, "ko", "en")));

        TowerMissionTranslationResponse response = service.translate(ROOM, ME, null, "1,7", "en");

        assertThat(translationOf(response, MY_OCCUPANT).getTitle()).isEqualTo("Guild morning run");
        assertThat(translationOf(response, OTHER_OCCUPANT).isTranslated()).isFalse();
    }

    @Test
    @DisplayName("내 카드도 수행 중에 이름이 바뀐 미션이면 빠진다 — 번역은 지금 제목으로 만든 다른 글이다")
    void myCardWithRenamedMissionIsDropped() {
        Mission shown = mission(41L, "guild-master", "길드 아침 달리기");
        Mission renamed = mission(41L, "guild-master", "길드 저녁 달리기");
        when(presenceService.listRaw(ROOM)).thenReturn(List.of(onMission(MY_OCCUPANT, ME, shown)));
        when(missionRepository.findAllById(List.of(41L))).thenReturn(List.of(renamed));

        assertThat(service.translate(ROOM, ME, null, "1", "en").items()).isEmpty();
    }

    @Test
    @DisplayName("방문객은 미션을 수행할 수 없다(늘 휴식 중) — 자기 점유자를 요청에 넣어도 빠지고, 다른 사람의 미션은 읽는 사람 없이 번역한다")
    void visitorHasNoOwnMission() {
        TowerOccupant visitor = occupant(30L, ROOM, 1, null, TowerOccupantKind.VISITOR, false);
        when(occupantRepository.findByVisitorKey("k-1")).thenReturn(Optional.of(visitor));
        Mission guildMission = mission(41L, "guild-master", "길드 아침 달리기");
        TowerPresence visitorPresence =
                new TowerPresence(
                        30L,
                        ROOM,
                        1,
                        null,
                        "VISITOR",
                        4821,
                        null,
                        null,
                        null,
                        List.of(),
                        100,
                        200,
                        "REST",
                        true,
                        false,
                        LocalDateTime.of(2026, 12, 23, 12, 0),
                        "tag",
                        null);
        when(presenceService.listRaw(ROOM))
                .thenReturn(
                        List.of(visitorPresence, onMission(OTHER_OCCUPANT, "u7", guildMission)));
        when(missionRepository.findAllById(List.of(41L))).thenReturn(List.of(guildMission));
        when(translationService.translateContents(eq(ContentType.MISSION), anyList(), eq("en")))
                .thenReturn(
                        Map.of(
                                41L,
                                TranslationInfo.translated("Guild morning run", null, "ko", "en")));

        TowerMissionTranslationResponse response =
                service.translate(ROOM, null, "k-1", "30,7", "en");

        assertThat(response.items())
                .extracting(TowerMissionTranslationResponse.Item::occupantId)
                .containsExactly(OTHER_OCCUPANT);
        assertThat(translationOf(response, OTHER_OCCUPANT).getTitle())
                .isEqualTo("Guild morning run");
    }
}
