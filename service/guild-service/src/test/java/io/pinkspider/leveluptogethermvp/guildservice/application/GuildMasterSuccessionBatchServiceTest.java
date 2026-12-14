package io.pinkspider.leveluptogethermvp.guildservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessionBatchService.Result;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildMasterSuccessionService.Outcome;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionStatus;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMasterSuccessionRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("길드 마스터 자동 승계 배치 (LUT-969)")
class GuildMasterSuccessionBatchServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 1, 0);
    private static final LocalDateTime SINCE = NOW.minusMonths(3);

    @Mock private GuildRepository guildRepository;
    @Mock private GuildMasterSuccessionRepository successionRepository;
    @Mock private GuildMasterSuccessionService successionService;
    @Mock private GamificationQueryFacade gamificationQueryFacadeService;

    private GuildMasterSuccessionBatchService batchService;

    @BeforeEach
    void setUp() {
        batchService =
                new GuildMasterSuccessionBatchService(
                        guildRepository,
                        successionRepository,
                        successionService,
                        gamificationQueryFacadeService,
                        new GuildMasterSuccessionProperties());
    }

    private void noticedIds(Long... ids) {
        when(successionRepository.findIdsByStatus(GuildMasterSuccessionStatus.NOTICED))
                .thenReturn(List.of(ids));
    }

    private void guildMasters(Object[]... rows) {
        List<Object[]> list = new ArrayList<>(List.of(rows));
        when(guildRepository.findActiveGuildMasters()).thenReturn(list);
    }

    private static Object[] row(Long guildId, String masterId) {
        return new Object[] {guildId, masterId};
    }

    @Test
    @DisplayName("예고해 둔 길드를 한 건씩 처리해 결과를 센다 — 한 건이 실패해도 나머지를 계속한다")
    void processesNoticedRows() {
        noticedIds(1L, 2L, 3L, 4L, 5L, 6L);
        when(successionService.processNoticed(1L, NOW)).thenReturn(Outcome.TRANSFERRED);
        when(successionService.processNoticed(2L, NOW)).thenReturn(Outcome.CANCELED);
        when(successionService.processNoticed(3L, NOW)).thenThrow(new IllegalStateException("x"));
        when(successionService.processNoticed(4L, NOW)).thenReturn(Outcome.WAITING);
        when(successionService.processNoticed(5L, NOW)).thenReturn(Outcome.NO_CANDIDATE);
        when(successionService.processNoticed(6L, NOW)).thenReturn(Outcome.SKIPPED);
        guildMasters();

        Result result = batchService.run(NOW);

        assertThat(result).isEqualTo(new Result(0, 1, 1, 2));
        verify(gamificationQueryFacadeService, never())
                .findUserIdsAttendedSince(anyCollection(), any());
    }

    @Test
    @DisplayName("최근 3개월 동안 출석하지 않은 마스터의 길드에만 예고한다 — 이미 예고한 길드는 건너뛴다")
    void noticesInactiveMastersOnly() {
        noticedIds();
        guildMasters(
                row(10L, "active-master"),
                row(11L, "idle-master"),
                row(12L, "idle-noticed"),
                row(13L, "idle-master"), // 같은 사람이 두 길드의 마스터
                row(14L, "idle-no-candidate"),
                row(15L, "idle-error"));
        when(gamificationQueryFacadeService.findUserIdsAttendedSince(
                        Set.of(
                                "active-master",
                                "idle-master",
                                "idle-noticed",
                                "idle-no-candidate",
                                "idle-error"),
                        SINCE))
                .thenReturn(Set.of("active-master"));
        when(successionRepository.findGuildIdsByStatus(GuildMasterSuccessionStatus.NOTICED))
                .thenReturn(List.of(12L));
        when(successionService.notice(11L, "idle-master", NOW)).thenReturn(true);
        when(successionService.notice(13L, "idle-master", NOW)).thenReturn(true);
        when(successionService.notice(14L, "idle-no-candidate", NOW)).thenReturn(false);
        when(successionService.notice(15L, "idle-error", NOW))
                .thenThrow(new IllegalStateException("x"));

        Result result = batchService.run(NOW);

        assertThat(result).isEqualTo(new Result(2, 0, 0, 0));
        verify(successionService, never()).notice(10L, "active-master", NOW);
        verify(successionService, never()).notice(12L, "idle-noticed", NOW);
    }

    @Test
    @DisplayName("마스터가 5명 이상인데 출석한 마스터가 한 명도 없다고 나오면 조회 이상으로 보고 예고하지 않는다")
    void guardsAgainstBrokenAttendanceLookup() {
        noticedIds();
        guildMasters(row(1L, "m1"), row(2L, "m2"), row(3L, "m3"), row(4L, "m4"), row(5L, "m5"));
        when(gamificationQueryFacadeService.findUserIdsAttendedSince(anyCollection(), any()))
                .thenReturn(Set.of());

        Result result = batchService.run(NOW);

        assertThat(result.noticed()).isZero();
        verify(successionService, never()).notice(anyLong(), anyString(), any());
        verify(successionRepository, never()).findGuildIdsByStatus(any());
    }

    @Test
    @DisplayName("마스터가 5명보다 적으면 모두 출석하지 않았어도 예고한다 (길드가 몇 개뿐인 환경)")
    void smallEnvironmentIsNotGuarded() {
        noticedIds();
        guildMasters(row(1L, "m1"), row(2L, "m2"), row(3L, "m3"), row(4L, "m4"));
        when(gamificationQueryFacadeService.findUserIdsAttendedSince(anyCollection(), any()))
                .thenReturn(Set.of());
        when(successionRepository.findGuildIdsByStatus(GuildMasterSuccessionStatus.NOTICED))
                .thenReturn(List.of());
        when(successionService.notice(anyLong(), anyString(), any())).thenReturn(true);

        assertThat(batchService.run(NOW).noticed()).isEqualTo(4);
    }

    @Test
    @DisplayName("활성 길드가 없으면 출석을 조회하지 않는다 — 마스터 ID 가 빈 행은 건너뛴다")
    void noGuilds() {
        noticedIds();
        guildMasters(row(1L, null), row(null, "m"));

        assertThat(batchService.run(NOW)).isEqualTo(new Result(0, 0, 0, 0));

        verify(gamificationQueryFacadeService, never())
                .findUserIdsAttendedSince(anyCollection(), any());
    }
}
