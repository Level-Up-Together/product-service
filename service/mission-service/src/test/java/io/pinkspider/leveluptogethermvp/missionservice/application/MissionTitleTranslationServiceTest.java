package io.pinkspider.leveluptogethermvp.missionservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource.ShownMissionTitle;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-946: 프로필·랭킹의 진행 중 미션 이름 번역 */
@ExtendWith(MockitoExtension.class)
class MissionTitleTranslationServiceTest {

    @Mock private MissionRepository missionRepository;
    @Mock private MissionTranslator missionTranslator;
    @InjectMocks private MissionTitleTranslationService service;

    @Test
    @DisplayName("미션을 읽어 캘린더와 같은 제목 번역 규칙(MissionTranslator.translateTitles)에 넘긴다")
    void delegatesToTitleTranslator() {
        Mission mission = mock(Mission.class);
        when(missionRepository.findAllById(List.of(5L, 6L))).thenReturn(List.of(mission));
        TranslationInfo translated = TranslationInfo.translated("Run", null, "ko", "en");
        when(missionTranslator.translateTitles(List.of(mission), "viewer", "en"))
                .thenReturn(Map.of(5L, translated));

        assertThat(service.translateTitles(Arrays.asList(5L, null, 6L, 5L), "viewer", "en"))
                .containsEntry(5L, translated);
    }

    @Test
    @DisplayName("ID 가 없으면 아무것도 읽지 않는다")
    void emptyIds() {
        assertThat(service.translateTitles(null, "viewer", "en")).isEmpty();
        assertThat(service.translateTitles(List.of(), "viewer", "en")).isEmpty();
        assertThat(service.translateTitles(Arrays.asList((Long) null), "viewer", "en")).isEmpty();
        verifyNoInteractions(missionRepository, missionTranslator);
    }

    @Test
    @DisplayName("미션이 없으면 번역하지 않는다")
    void noMissions() {
        when(missionRepository.findAllById(List.of(5L))).thenReturn(List.of());

        assertThat(service.translateTitles(List.of(5L), null, "en")).isEmpty();
        verifyNoInteractions(missionTranslator);
    }

    @Test
    @DisplayName("번역이 실패하면 빈 결과 — 화면은 원문")
    void failure() {
        when(missionRepository.findAllById(List.of(5L))).thenReturn(List.of(mock(Mission.class)));
        when(missionTranslator.translateTitles(any(), any(), any()))
                .thenThrow(new RuntimeException("google down"));

        assertThat(service.translateTitles(List.of(5L), null, "en")).isEmpty();
    }

    // LUT-1006: 화면이 이미 보여 주는 미션 이름(탑의 '미션 중' 카드)의 번역 — 보여 준 제목이 지금 제목과 같은 항목만

    private static Mission titled(long id, String title) {
        Mission mission = mock(Mission.class);
        when(mission.getId()).thenReturn(id);
        when(mission.getTitle()).thenReturn(title);
        return mission;
    }

    @Test
    @DisplayName("LUT-1006: 보여 준 제목이 지금 제목과 같은 항목만 번역한다 — 수행 중에 이름이 바뀐 미션은 번역기에 넘기지도 않고 결과에서 빠진다")
    void shownTitlesOnlyWhenUnchanged() {
        Mission run = titled(5L, "아침 달리기");
        Mission renamed = titled(6L, "저녁 달리기"); // 화면에는 예전 이름 "낮 달리기" 가 보이고 있다
        when(missionRepository.findAllById(List.of(5L, 6L))).thenReturn(List.of(run, renamed));
        TranslationInfo translated = TranslationInfo.translated("Morning run", null, "ko", "en");
        when(missionTranslator.translateRepresentativeTitles(any(), any(), any()))
                .thenReturn(Map.of(5L, translated));
        Map<Long, ShownMissionTitle> shown = new LinkedHashMap<>();
        shown.put(101L, new ShownMissionTitle(5L, "아침 달리기"));
        shown.put(102L, new ShownMissionTitle(6L, "낮 달리기"));
        shown.put(103L, null); // 값이 빈 항목은 건너뛴다

        Map<Long, TranslationInfo> result = service.translateShownTitles(shown, "viewer", "en");

        assertThat(result).containsOnlyKeys(101L);
        assertThat(result.get(101L)).isSameAs(translated);
        ArgumentCaptor<Collection<Mission>> targets = ArgumentCaptor.forClass(Collection.class);
        verify(missionTranslator)
                .translateRepresentativeTitles(targets.capture(), eq("viewer"), eq("en"));
        assertThat(targets.getValue()).containsExactly(run);
    }

    @Test
    @DisplayName("LUT-1006: 같은 미션을 이름 바꾸기 전후에 시작한 두 항목 — 지금 제목을 보여 주는 쪽만 번역을 받고, 같은 미션은 한 번만 번역한다")
    void sameMissionShownWithDifferentTitles() {
        Mission mission = titled(5L, "아침 달리기");
        when(missionRepository.findAllById(List.of(5L))).thenReturn(List.of(mission));
        TranslationInfo translated = TranslationInfo.translated("Morning run", null, "ko", "en");
        when(missionTranslator.translateRepresentativeTitles(any(), any(), any()))
                .thenReturn(Map.of(5L, translated));
        Map<String, ShownMissionTitle> shown = new LinkedHashMap<>();
        shown.put("before-rename", new ShownMissionTitle(5L, "새벽 달리기"));
        shown.put("after-rename", new ShownMissionTitle(5L, "아침 달리기"));
        shown.put("after-rename-2", new ShownMissionTitle(5L, "아침 달리기"));

        Map<String, TranslationInfo> result = service.translateShownTitles(shown, null, "en");

        assertThat(result).containsOnlyKeys("after-rename", "after-rename-2");
        ArgumentCaptor<Collection<Mission>> targets = ArgumentCaptor.forClass(Collection.class);
        verify(missionTranslator).translateRepresentativeTitles(targets.capture(), any(), any());
        assertThat(targets.getValue()).containsExactly(mission);
    }

    @Test
    @DisplayName("LUT-1006: 보여 준 항목이 없거나, 미션이 없거나, 제목이 모두 바뀌었으면 번역기를 부르지 않는다")
    void shownTitlesNothingToTranslate() {
        assertThat(service.translateShownTitles(null, "viewer", "en")).isEmpty();
        assertThat(service.translateShownTitles(Map.of(), "viewer", "en")).isEmpty();
        Map<Long, ShownMissionTitle> withoutMissionId = new LinkedHashMap<>();
        withoutMissionId.put(1L, new ShownMissionTitle(null, "아침 달리기"));
        withoutMissionId.put(2L, null);
        assertThat(service.translateShownTitles(withoutMissionId, "viewer", "en")).isEmpty();
        verifyNoInteractions(missionRepository, missionTranslator);

        // 지워진(없는) 미션
        when(missionRepository.findAllById(List.of(5L))).thenReturn(List.of());
        assertThat(
                        service.translateShownTitles(
                                Map.of(1L, new ShownMissionTitle(5L, "아침 달리기")), "viewer", "en"))
                .isEmpty();
        // 제목이 바뀐 미션
        Mission renamed = titled(6L, "저녁 달리기");
        when(missionRepository.findAllById(List.of(6L))).thenReturn(List.of(renamed));
        assertThat(
                        service.translateShownTitles(
                                Map.of(1L, new ShownMissionTitle(6L, "낮 달리기")), "viewer", "en"))
                .isEmpty();
        verifyNoInteractions(missionTranslator);
    }

    @Test
    @DisplayName("LUT-1006: 번역기가 결과를 주지 않은 미션의 항목은 빠지고, 번역이 실패하면 빈 결과 — 화면은 원문")
    void shownTitlesMissingResultAndFailure() {
        Mission run = titled(5L, "아침 달리기");
        when(missionRepository.findAllById(List.of(5L))).thenReturn(List.of(run));
        Map<Long, ShownMissionTitle> shown = Map.of(101L, new ShownMissionTitle(5L, "아침 달리기"));
        when(missionTranslator.translateRepresentativeTitles(any(), any(), any()))
                .thenReturn(Map.of());
        assertThat(service.translateShownTitles(shown, null, "en")).isEmpty();

        when(missionTranslator.translateRepresentativeTitles(any(), any(), any()))
                .thenThrow(new RuntimeException("google down"));
        assertThat(service.translateShownTitles(shown, null, "en")).isEmpty();
    }
}
