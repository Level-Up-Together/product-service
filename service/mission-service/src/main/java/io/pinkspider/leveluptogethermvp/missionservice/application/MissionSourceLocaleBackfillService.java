package io.pinkspider.leveluptogethermvp.missionservice.application;

import io.pinkspider.global.translation.backfill.SourceLocaleBackfill;
import io.pinkspider.global.translation.dto.SourceLocaleBackfillTally;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * LUT-894: 기존 미션의 원문 언어 채우기. <b>운영자가 배포 뒤 한 번 실행한다</b>(서버 기동 때 자동 실행 없음, {@code POST
 * /api/internal/missions/source-locale/backfill}). 순서·멱등성은 {@link SourceLocaleBackfill} — 여러 번 돌려도
 * 결과가 같다(피드·길드와 같은 방식, LUT-892).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MissionSourceLocaleBackfillService {

    private final MissionRepository missionRepository;

    public MissionSourceLocaleBackfillResponse backfill() {
        SourceLocaleBackfillTally missions =
                SourceLocaleBackfill.run(
                        missionRepository::findSourceLocaleBackfillRows,
                        missionRepository::fillSourceLocale);
        log.info(
                "미션 원문 언어 백필 완료(LUT-894): read={} filled={} {}",
                missions.read(),
                missions.filled(),
                missions.byLocale());
        return new MissionSourceLocaleBackfillResponse(missions);
    }
}
