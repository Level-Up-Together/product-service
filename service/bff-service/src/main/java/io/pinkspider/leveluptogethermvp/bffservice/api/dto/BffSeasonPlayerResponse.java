package io.pinkspider.leveluptogethermvp.bffservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.SeasonMvpPlayerDto;
import java.util.List;

/**
 * 시즌 랭킹 플레이어 한 명 — BFF 응답용(홈 MVP 의 {@code season_mvp_players[]}, 시즌 상세의 {@code player_rankings[]}).
 *
 * <p>파사드가 돌려주는 {@link SeasonMvpPlayerDto}(platform kernel)와 <b>같은 필드·같은 JSON 이름</b>에 구독자 여부 {@code
 * is_subscriber}(LUT-1037, 썸네일 테두리용) 하나를 더한 모양이다. kernel 레코드에는 구독자 칸이 없어 BFF 가 응답을 만들 때 {@code
 * GamificationQueryFacade.getSubscribedUserIds} 로 한 번에 채운다 — 그래서 이 값은 시즌 캐시({@code seasonMvpData})에
 * 들어가지 않고 요청마다 지금 값이다.
 *
 * <p>kernel 레코드에 칸이 늘면 여기에도 같은 칸을 더해야 한다({@code SubscriberFlagJsonContractTest} 가 두 JSON 의 키를 견준다 —
 * 빠뜨리면 오류 없이 응답에서 그 값만 사라진다).
 */
@JsonNaming(SnakeCaseStrategy.class)
public record BffSeasonPlayerResponse(
        String userId,
        String nickname,
        String profileImageUrl,
        Integer level,
        String title,
        TitleRarity titleRarity,
        String leftTitle,
        TitleRarity leftTitleRarity,
        String rightTitle,
        TitleRarity rightTitleRarity,
        Long seasonExp,
        Integer rank,
        List<EquippedItemRarityDto> equippedItemRarities,
        String countryCode,
        @JsonProperty("is_subscriber") boolean subscriber) {

    public static BffSeasonPlayerResponse of(SeasonMvpPlayerDto player, boolean subscriber) {
        return new BffSeasonPlayerResponse(
                player.userId(),
                player.nickname(),
                player.profileImageUrl(),
                player.level(),
                player.title(),
                player.titleRarity(),
                player.leftTitle(),
                player.leftTitleRarity(),
                player.rightTitle(),
                player.rightTitleRarity(),
                player.seasonExp(),
                player.rank(),
                player.equippedItemRarities(),
                player.countryCode(),
                subscriber);
    }
}
