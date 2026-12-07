package io.pinkspider.leveluptogethermvp.missionservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.pinkspider.global.translation.dto.SourceLocaleBackfillTally;

/**
 * LUT-894: 미션 원문 언어 백필 결과.
 *
 * @param missions 미션 (대표 컬럼 제목+설명으로 판정)
 */
public record MissionSourceLocaleBackfillResponse(
        @JsonProperty("missions") SourceLocaleBackfillTally missions) {}
