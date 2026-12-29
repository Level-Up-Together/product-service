package io.pinkspider.leveluptogethermvp.bffservice.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.facade.dto.SeasonDto;
import io.pinkspider.global.facade.dto.SeasonMvpGuildDto;
import io.pinkspider.global.facade.dto.SeasonMyRankingDto;
import io.pinkspider.global.facade.dto.SeasonRankRewardDto;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import java.util.List;

/**
 * 시즌 상세 BFF 응답. LUT-1037: {@code player_rankings[]} 는 파사드 DTO(SeasonMvpPlayerDto)와 같은 모양에 구독자 여부
 * {@code is_subscriber} 를 더한 {@link BffSeasonPlayerResponse}.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record SeasonDetailResponse(
        SeasonDto season,
        List<SeasonRankRewardDto> rankRewards,
        List<BffSeasonPlayerResponse> playerRankings,
        List<SeasonMvpGuildDto> guildRankings,
        SeasonMyRankingDto myRanking,
        List<MissionCategoryResponse> categories) {
    public static SeasonDetailResponse of(
            SeasonDto season,
            List<SeasonRankRewardDto> rankRewards,
            List<BffSeasonPlayerResponse> playerRankings,
            List<SeasonMvpGuildDto> guildRankings,
            SeasonMyRankingDto myRanking,
            List<MissionCategoryResponse> categories) {
        return new SeasonDetailResponse(
                season, rankRewards, playerRankings, guildRankings, myRanking, categories);
    }
}
