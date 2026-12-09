package io.pinkspider.leveluptogethermvp.missionservice.application;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** LUT-946: 프로필·랭킹의 진행 중 미션 이름 번역 — {@link MissionTranslator#translateTitles} 와 같은 규칙 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MissionTitleTranslationService implements MissionTitleTranslationSource {

    private final MissionRepository missionRepository;
    private final MissionTranslator missionTranslator;

    @Override
    @Transactional(readOnly = true, transactionManager = "missionTransactionManager")
    public Map<Long, TranslationInfo> translateTitles(
            Collection<Long> missionIds, String viewerId, String acceptLanguage) {
        if (missionIds == null || missionIds.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = missionIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        try {
            List<Mission> missions = missionRepository.findAllById(ids);
            if (missions.isEmpty()) {
                return Map.of();
            }
            return missionTranslator.translateTitles(missions, viewerId, acceptLanguage);
        } catch (Exception e) {
            log.warn("진행 중 미션 이름 번역 실패 — 원문으로: count={}, error={}", ids.size(), e.getMessage());
            return Map.of();
        }
    }
}
