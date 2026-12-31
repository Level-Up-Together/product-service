package io.pinkspider.leveluptogethermvp.bffservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.dto.SeasonMvpPlayerDto;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.BffSeasonPlayerResponse;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-1037: 시즌 랭킹 플레이어 목록에 구독자 여부를 붙이는 공용 헬퍼 — 서비스 테스트가 닿지 않는 가장자리 경우 */
@ExtendWith(MockitoExtension.class)
class BffSeasonPlayersTest {

    @Mock private GamificationQueryFacade gamificationQueryFacade;

    private SeasonMvpPlayerDto player(String userId, int rank) {
        return new SeasonMvpPlayerDto(
                userId, "닉네임", null, 1, null, null, null, null, null, null, 100L, rank, List.of());
    }

    @Test
    @DisplayName("목록이 null 이거나 비었으면 구독 조회 없이 빈 목록을 돌려준다")
    void nullOrEmptyPlayers_returnsEmptyWithoutLookup() {
        assertThat(BffSeasonPlayers.withSubscriberFlags(gamificationQueryFacade, null)).isEmpty();
        assertThat(BffSeasonPlayers.withSubscriberFlags(gamificationQueryFacade, List.of()))
                .isEmpty();

        verify(gamificationQueryFacade, never()).getSubscribedUserIds(any());
    }

    @Test
    @DisplayName("같은 유저가 두 번 들어 있어도 구독 조회는 중복 없는 ID 로 한 번이다")
    void duplicateUsers_singleLookupWithDistinctIds() {
        when(gamificationQueryFacade.getSubscribedUserIds(List.of("user-1", "user-2")))
                .thenReturn(Set.of("user-1"));

        List<BffSeasonPlayerResponse> result =
                BffSeasonPlayers.withSubscriberFlags(
                        gamificationQueryFacade,
                        List.of(player("user-1", 1), player("user-2", 2), player("user-1", 3)));

        assertThat(result)
                .extracting(BffSeasonPlayerResponse::subscriber)
                .containsExactly(true, false, true);
        assertThat(result).extracting(BffSeasonPlayerResponse::rank).containsExactly(1, 2, 3);
        verify(gamificationQueryFacade, times(1)).getSubscribedUserIds(List.of("user-1", "user-2"));
    }

    @Test
    @DisplayName("유저 ID 가 없는 항목만 있으면 구독 조회를 하지 않고 false 다")
    void playersWithoutUserId_noLookup() {
        List<BffSeasonPlayerResponse> result =
                BffSeasonPlayers.withSubscriberFlags(
                        gamificationQueryFacade, List.of(player(null, 1)));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).subscriber()).isFalse();
        verify(gamificationQueryFacade, never()).getSubscribedUserIds(any());
    }

    @Test
    @DisplayName("파사드가 null 을 돌려줘도 목록은 그대로 내려가고 false 다")
    void nullLookupResult_keepsFalse() {
        when(gamificationQueryFacade.getSubscribedUserIds(List.of("user-1"))).thenReturn(null);

        List<BffSeasonPlayerResponse> result =
                BffSeasonPlayers.withSubscriberFlags(
                        gamificationQueryFacade, List.of(player("user-1", 1)));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).userId()).isEqualTo("user-1");
        assertThat(result.get(0).subscriber()).isFalse();
    }
}
