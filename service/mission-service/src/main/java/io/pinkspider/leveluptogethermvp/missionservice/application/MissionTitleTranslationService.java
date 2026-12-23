package io.pinkspider.leveluptogethermvp.missionservice.application;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.mission.MissionTitleTranslationSource;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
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

    /**
     * LUT-1006: 화면이 이미 보여 주는 미션 이름(대표 제목)의 번역 — 보여 준 제목이 지금 제목과 같은 항목만. 제목이 바뀐 미션은 번역기에 넘기지도
     * 않는다(Google 을 부르지 않는다). 같은 미션은 한 번만 번역한다.
     */
    @Override
    @Transactional(readOnly = true, transactionManager = "missionTransactionManager")
    public <K> Map<K, TranslationInfo> translateShownTitles(
            Map<K, ShownMissionTitle> shown, String viewerId, String acceptLanguage) {
        if (shown == null || shown.isEmpty()) {
            return Map.of();
        }
        List<Long> ids =
                shown.values().stream()
                        .filter(Objects::nonNull)
                        .map(ShownMissionTitle::missionId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        try {
            Map<Long, Mission> byId = new HashMap<>();
            for (Mission mission : missionRepository.findAllById(ids)) {
                byId.put(mission.getId(), mission);
            }
            // 보여 준 제목이 지금 제목과 같은 항목만 — 키 → 미션 ID
            Map<K, Long> unchanged = new LinkedHashMap<>();
            Map<Long, Mission> targets = new LinkedHashMap<>();
            for (Map.Entry<K, ShownMissionTitle> entry : shown.entrySet()) {
                ShownMissionTitle item = entry.getValue();
                Mission mission = item != null ? byId.get(item.missionId()) : null;
                if (mission != null && Objects.equals(mission.getTitle(), item.title())) {
                    unchanged.put(entry.getKey(), mission.getId());
                    targets.putIfAbsent(mission.getId(), mission);
                }
            }
            if (targets.isEmpty()) {
                return Map.of();
            }
            Map<Long, TranslationInfo> translations =
                    missionTranslator.translateRepresentativeTitles(
                            targets.values(), viewerId, acceptLanguage);
            Map<K, TranslationInfo> result = new LinkedHashMap<>();
            for (Map.Entry<K, Long> entry : unchanged.entrySet()) {
                TranslationInfo translation = translations.get(entry.getValue());
                if (translation != null) {
                    result.put(entry.getKey(), translation);
                }
            }
            return result;
        } catch (Exception e) {
            log.warn("보여 준 미션 이름 번역 실패 — 원문으로: count={}, error={}", ids.size(), e.getMessage());
            return Map.of();
        }
    }
}
