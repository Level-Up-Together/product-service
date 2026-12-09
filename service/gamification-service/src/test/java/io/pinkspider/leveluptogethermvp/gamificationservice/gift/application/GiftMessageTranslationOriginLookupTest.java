package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.infrastructure.ShopGiftRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-939: 선물 메시지의 원문 확인 (원문 없는 번역문 정리용) */
@ExtendWith(MockitoExtension.class)
class GiftMessageTranslationOriginLookupTest {

    @Mock private ShopGiftRepository giftRepository;

    @InjectMocks private GiftMessageTranslationOriginLookup lookup;

    @Test
    @DisplayName("선물 행이 있으면 원문이 있다")
    void liveIds() {
        when(giftRepository.findExistingIds(List.of(1L, 2L))).thenReturn(List.of(1L));

        assertThat(lookup.contentTypes()).containsExactly(ContentType.GIFT_MESSAGE);
        assertThat(lookup.findLiveIds(ContentType.GIFT_MESSAGE, List.of(1L, 2L)))
                .containsExactly(1L);
    }

    @Test
    @DisplayName("빈 목록이면 저장소를 부르지 않고, 다른 종류는 거절한다")
    void emptyAndOtherType() {
        assertThat(lookup.findLiveIds(ContentType.GIFT_MESSAGE, List.of())).isEmpty();
        assertThat(lookup.findLiveIds(ContentType.GIFT_MESSAGE, null)).isEmpty();
        verifyNoInteractions(giftRepository);
        assertThatThrownBy(() -> lookup.findLiveIds(ContentType.FEED, List.of(1L)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
