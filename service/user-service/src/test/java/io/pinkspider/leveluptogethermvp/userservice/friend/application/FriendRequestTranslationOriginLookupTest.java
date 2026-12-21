package io.pinkspider.leveluptogethermvp.userservice.friend.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.userservice.friend.infrastructure.FriendshipRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-938: 친구 요청 메시지의 원문 확인 (원문 없는 번역문 정리용) */
@ExtendWith(MockitoExtension.class)
class FriendRequestTranslationOriginLookupTest {

    @Mock private FriendshipRepository friendshipRepository;

    @InjectMocks private FriendRequestTranslationOriginLookup lookup;

    @Test
    @DisplayName("관계 행이 남아 있는 요청만 원문이 있다")
    void liveIds() {
        when(friendshipRepository.findExistingIds(List.of(1L, 2L))).thenReturn(List.of(2L));

        assertThat(lookup.contentTypes()).containsExactly(ContentType.FRIEND_REQUEST);
        assertThat(lookup.findLiveIds(ContentType.FRIEND_REQUEST, List.of(1L, 2L)))
                .containsExactly(2L);
    }

    @Test
    @DisplayName("빈 목록이면 저장소를 부르지 않고, 다른 종류는 거절한다")
    void emptyAndOtherType() {
        assertThat(lookup.findLiveIds(ContentType.FRIEND_REQUEST, List.of())).isEmpty();
        assertThat(lookup.findLiveIds(ContentType.FRIEND_REQUEST, null)).isEmpty();
        verifyNoInteractions(friendshipRepository);
        assertThatThrownBy(() -> lookup.findLiveIds(ContentType.FEED, List.of(1L)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
