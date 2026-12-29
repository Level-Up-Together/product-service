package io.pinkspider.leveluptogethermvp.bffservice.application;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.SeasonMvpPlayerDto;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.BffSeasonPlayerResponse;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * LUT-1037: 시즌 랭킹 플레이어 목록에 구독자 여부(썸네일 테두리용)를 붙인다 — 홈 MVP({@code season_mvp_players})와 시즌 상세({@code
 * player_rankings})가 같이 쓴다.
 *
 * <p>목록 하나에 구독 조회는 한 번({@link GamificationQueryFacade#getSubscribedUserIds} — 피드·프로필과 같은 판정:
 * 활성·체험·유예 기간). 표시 부가 정보라 조회가 실패해도 목록은 그대로 내려가고 값만 false 다.
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BffSeasonPlayers {

    static List<BffSeasonPlayerResponse> withSubscriberFlags(
            GamificationQueryFacade gamificationQueryFacade, List<SeasonMvpPlayerDto> players) {
        if (players == null || players.isEmpty()) {
            return List.of();
        }
        Set<String> subscribedIds = loadSubscribedIds(gamificationQueryFacade, players);
        return players.stream()
                .map(
                        player ->
                                BffSeasonPlayerResponse.of(
                                        player,
                                        player.userId() != null
                                                && subscribedIds.contains(player.userId())))
                .toList();
    }

    private static Set<String> loadSubscribedIds(
            GamificationQueryFacade gamificationQueryFacade, List<SeasonMvpPlayerDto> players) {
        try {
            List<String> userIds =
                    players.stream()
                            .map(SeasonMvpPlayerDto::userId)
                            .filter(Objects::nonNull)
                            .distinct()
                            .toList();
            if (userIds.isEmpty()) {
                return Collections.emptySet();
            }
            Set<String> subscribedIds = gamificationQueryFacade.getSubscribedUserIds(userIds);
            return subscribedIds != null ? subscribedIds : Collections.emptySet();
        } catch (Exception e) {
            log.warn("시즌 랭킹 구독자 여부 조회 실패 - false 유지: {}", e.getMessage());
            return Collections.emptySet();
        }
    }
}
