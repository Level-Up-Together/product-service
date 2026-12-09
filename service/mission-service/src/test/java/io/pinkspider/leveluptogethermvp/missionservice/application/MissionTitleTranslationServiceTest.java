package io.pinkspider.leveluptogethermvp.missionservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
}
