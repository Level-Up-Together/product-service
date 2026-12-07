package io.pinkspider.leveluptogethermvp.missionservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.backfill.SourceLocaleBackfill;
import io.pinkspider.global.translation.dto.SourceTextRow;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
@DisplayName("MissionSourceLocaleBackfillService — 미션 원문 언어 백필 (LUT-894)")
class MissionSourceLocaleBackfillServiceTest {

    private static final Pageable PAGE = PageRequest.of(0, SourceLocaleBackfill.PAGE_SIZE);

    @Mock private MissionRepository missionRepository;

    @InjectMocks private MissionSourceLocaleBackfillService service;

    @Test
    @DisplayName("제목+설명으로 판정해 언어별로 채우고, 판정할 수 없는 미션은 그대로 둔다")
    void fillsByLocale() {
        when(missionRepository.findSourceLocaleBackfillRows(0L, PAGE))
                .thenReturn(
                        List.of(
                                new SourceTextRow(5L, "아침 달리기", "매일 30분"),
                                new SourceTextRow(6L, "朝のランニング", null),
                                new SourceTextRow(7L, "Morning run", "Every day")));
        when(missionRepository.findSourceLocaleBackfillRows(7L, PAGE)).thenReturn(List.of());
        when(missionRepository.fillSourceLocale("ko", List.of(5L))).thenReturn(1);
        when(missionRepository.fillSourceLocale("ja", List.of(6L))).thenReturn(1);

        MissionSourceLocaleBackfillResponse result = service.backfill();

        assertThat(result.missions().read()).isEqualTo(3);
        assertThat(result.missions().filled()).isEqualTo(2);
        assertThat(result.missions().byLocale())
                .containsExactly(Map.entry("ja", 1L), Map.entry("ko", 1L));
    }

    @Test
    @DisplayName("비어 있는 행이 없으면 쓰지 않는다 (다시 돌려도 같다)")
    void nothingToFill() {
        when(missionRepository.findSourceLocaleBackfillRows(0L, PAGE)).thenReturn(List.of());

        MissionSourceLocaleBackfillResponse result = service.backfill();

        assertThat(result.missions().read()).isZero();
        assertThat(result.missions().filled()).isZero();
        verify(missionRepository, never()).fillSourceLocale(anyString(), anyList());
    }
}
