package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionStatus;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMasterSuccessionRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * LUT-969: 길드 마스터 자동 승계 배치 — 하루 한 번.
 *
 * <ol>
 *   <li>예고해 둔 길드를 본다: 마스터가 출석했거나 마스터가 바뀌었으면 거두고, 기한이 지났으면 넘긴다.
 *   <li>마스터가 오래 출석하지 않은 길드를 새로 찾아 예고한다.
 * </ol>
 *
 * <p>길드 한 곳씩 따로 커밋한다({@link GuildMasterSuccessionService} 의 메서드마다 트랜잭션) — 한 길드의 오류가 다른 길드를 막지 않는다.
 * 여러 번 돌려도 결과는 같다(예고는 길드마다 한 번, 넘긴 기록은 다시 처리하지 않는다).
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class GuildMasterSuccessionBatchService {

    /**
     * 마스터가 이 수 이상인데 출석한 마스터가 한 명도 없다고 나오면 출석 조회가 잘못된 것으로 보고 새 예고를 하지 않는다 — 조회 이상 하나로 모든 길드 마스터에게
     * 예고가 나가는 것을 막는다.
     */
    static final int ALL_INACTIVE_GUARD_MIN_MASTERS = 5;

    private final GuildRepository guildRepository;
    private final GuildMasterSuccessionRepository successionRepository;
    private final GuildMasterSuccessionService successionService;
    private final GamificationQueryFacade gamificationQueryFacadeService;
    private final GuildMasterSuccessionProperties properties;

    /**
     * @param noticed 새로 예고한 길드 수
     * @param transferred 마스터를 넘긴 길드 수
     * @param canceled 예고를 거둔 길드 수
     * @param waiting 예고한 채 기다리는 길드 수(기한 전이거나 넘겨받을 길드원이 없음)
     */
    public record Result(int noticed, int transferred, int canceled, int waiting) {}

    public Result run(LocalDateTime now) {
        int transferred = 0;
        int canceled = 0;
        int waiting = 0;

        // 1) 예고해 둔 길드
        for (Long successionId :
                successionRepository.findIdsByStatus(GuildMasterSuccessionStatus.NOTICED)) {
            try {
                switch (successionService.processNoticed(successionId, now)) {
                    case TRANSFERRED -> transferred++;
                    case CANCELED -> canceled++;
                    case WAITING, NO_CANDIDATE -> waiting++;
                    case SKIPPED -> {
                        // 이미 끝난 기록
                    }
                }
            } catch (Exception e) {
                log.error("길드 마스터 승계 처리 실패: successionId={}", successionId, e);
            }
        }

        // 2) 새로 예고할 길드
        int noticed = noticeInactiveMasters(now);
        return new Result(noticed, transferred, canceled, waiting);
    }

    private int noticeInactiveMasters(LocalDateTime now) {
        Map<Long, String> masterByGuild = new LinkedHashMap<>();
        for (Object[] row : guildRepository.findActiveGuildMasters()) {
            if (row[0] != null && row[1] != null) {
                masterByGuild.put((Long) row[0], (String) row[1]);
            }
        }
        if (masterByGuild.isEmpty()) {
            return 0;
        }

        Set<String> masterIds = new HashSet<>(masterByGuild.values());
        LocalDateTime since = now.minusMonths(properties.getInactiveMonths());
        Set<String> attended =
                gamificationQueryFacadeService.findUserIdsAttendedSince(masterIds, since);
        if (attended.isEmpty() && masterIds.size() >= ALL_INACTIVE_GUARD_MIN_MASTERS) {
            log.error(
                    "길드 마스터 승계 — 마스터 {}명 중 출석한 사람이 한 명도 없다고 나왔다. 출석 조회 이상으로 보고 새 예고를 하지 않는다",
                    masterIds.size());
            return 0;
        }

        Set<Long> alreadyNoticed =
                new HashSet<>(
                        successionRepository.findGuildIdsByStatus(
                                GuildMasterSuccessionStatus.NOTICED));
        int noticed = 0;
        for (Map.Entry<Long, String> entry : masterByGuild.entrySet()) {
            Long guildId = entry.getKey();
            String masterId = entry.getValue();
            if (attended.contains(masterId) || alreadyNoticed.contains(guildId)) {
                continue;
            }
            try {
                if (successionService.notice(guildId, masterId, now)) {
                    noticed++;
                }
            } catch (Exception e) {
                log.error("길드 마스터 승계 예고 실패: guildId={}", guildId, e);
            }
        }
        return noticed;
    }
}
