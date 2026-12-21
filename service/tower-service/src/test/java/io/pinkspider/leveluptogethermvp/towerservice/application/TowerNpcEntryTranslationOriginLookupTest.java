package io.pinkspider.leveluptogethermvp.towerservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerNpcEntryRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-940: 탑 NPC 공개 글의 원문 확인 (원문 없는 번역문 정리용) */
@ExtendWith(MockitoExtension.class)
class TowerNpcEntryTranslationOriginLookupTest {

    @Mock private TowerNpcEntryRepository entryRepository;

    @InjectMocks private TowerNpcEntryTranslationOriginLookup lookup;

    @Test
    @DisplayName("글 행이 있으면 원문이 있다")
    void liveIds() {
        when(entryRepository.findExistingIds(List.of(1L, 2L))).thenReturn(List.of(2L));

        assertThat(lookup.contentTypes()).containsExactly(ContentType.TOWER_NPC_ENTRY);
        assertThat(lookup.findLiveIds(ContentType.TOWER_NPC_ENTRY, List.of(1L, 2L)))
                .containsExactly(2L);
    }

    @Test
    @DisplayName("빈 목록이면 저장소를 부르지 않고, 다른 종류는 거절한다")
    void emptyAndOtherType() {
        assertThat(lookup.findLiveIds(ContentType.TOWER_NPC_ENTRY, List.of())).isEmpty();
        assertThat(lookup.findLiveIds(ContentType.TOWER_NPC_ENTRY, null)).isEmpty();
        verifyNoInteractions(entryRepository);
        assertThatThrownBy(() -> lookup.findLiveIds(ContentType.FEED, List.of(1L)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
