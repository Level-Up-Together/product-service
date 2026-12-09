package io.pinkspider.leveluptogethermvp.chatservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildChatMessageRepository;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildDirectMessageRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-947: 원문 없는 번역문 정리가 묻는 원문 확인 */
@ExtendWith(MockitoExtension.class)
class ChatTranslationOriginLookupTest {

    @Mock private GuildChatMessageRepository guildChatMessageRepository;
    @Mock private GuildDirectMessageRepository guildDirectMessageRepository;

    @InjectMocks private ChatTranslationOriginLookup lookup;

    @Test
    @DisplayName("답하는 종류")
    void contentTypes() {
        assertThat(lookup.contentTypes())
                .containsExactlyInAnyOrder(ContentType.GUILD_CHAT, ContentType.DM);
    }

    @Test
    @DisplayName("GUILD_CHAT: 저장소가 돌려준 ID 만 원문이 있다")
    void live_guild_chat() {
        when(guildChatMessageRepository.findLiveIds(List.of(1L, 2L))).thenReturn(List.of(2L));

        assertThat(lookup.findLiveIds(ContentType.GUILD_CHAT, List.of(1L, 2L))).containsExactly(2L);
    }

    @Test
    @DisplayName("DM: 저장소가 돌려준 ID 만 원문이 있다")
    void live_dm() {
        when(guildDirectMessageRepository.findLiveIds(List.of(1L, 2L))).thenReturn(List.of(2L));

        assertThat(lookup.findLiveIds(ContentType.DM, List.of(1L, 2L))).containsExactly(2L);
    }

    @Test
    @DisplayName("빈 목록이면 저장소를 부르지 않는다")
    void emptyIds() {
        assertThat(lookup.findLiveIds(ContentType.GUILD_CHAT, List.of())).isEmpty();
        assertThat(lookup.findLiveIds(ContentType.GUILD_CHAT, null)).isEmpty();
        verifyNoInteractions(guildChatMessageRepository, guildDirectMessageRepository);
    }

    @Test
    @DisplayName("답하지 않는 종류는 거절한다")
    void rejectsOtherType() {
        assertThatThrownBy(() -> lookup.findLiveIds(ContentType.MISSION, List.of(1L)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
