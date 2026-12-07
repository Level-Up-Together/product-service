package io.pinkspider.leveluptogethermvp.chatservice.application.translation;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.global.translation.message.MessageTranslationRequester;
import io.pinkspider.global.translation.message.MessageTranslationType;
import io.pinkspider.global.translation.message.TranslatableMessage;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildDirectConversation;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildDirectMessage;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildDirectConversationRepository;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildDirectMessageRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("DirectMessageTranslationSource — DM 번역 원문·권한 (LUT-894)")
class DirectMessageTranslationSourceTest {

    private static final Long GUILD_ID = 10L;
    private static final Long CONVERSATION_ID = 77L;
    private static final String ME = "user-a";
    private static final String OTHER = "user-b";

    @Mock private GuildDirectConversationRepository conversationRepository;
    @Mock private GuildDirectMessageRepository messageRepository;
    @Mock private GuildQueryFacade guildQueryFacade;

    @InjectMocks private DirectMessageTranslationSource source;

    private static GuildDirectConversation conversation() {
        GuildDirectConversation conversation = GuildDirectConversation.create(GUILD_ID, ME, OTHER);
        setId(conversation, CONVERSATION_ID);
        return conversation;
    }

    private static MessageTranslationRequester me() {
        return new MessageTranslationRequester(ME, null);
    }

    @Test
    @DisplayName("종류는 DM")
    void type() {
        assertThat(source.type()).isEqualTo(MessageTranslationType.DM);
    }

    @Test
    @DisplayName("대화 당사자이면서 길드원이면 그 대화방의 메시지를 돌려준다")
    void loadsParticipantMessages() {
        GuildDirectConversation conversation = conversation();
        GuildDirectMessage message =
                GuildDirectMessage.createTextMessage(conversation, OTHER, "상대", "おはよう");
        setId(message, 500L);
        when(conversationRepository.findById(CONVERSATION_ID))
                .thenReturn(Optional.of(conversation));
        when(guildQueryFacade.isActiveMember(GUILD_ID, ME)).thenReturn(true);
        when(messageRepository.findTranslatableMessages(CONVERSATION_ID, List.of(500L)))
                .thenReturn(List.of(message));

        List<TranslatableMessage> result = source.load(CONVERSATION_ID, List.of("500", "x"), me());

        assertThat(result).containsExactly(new TranslatableMessage("500", 500L, "おはよう"));
    }

    @Test
    @DisplayName("숫자 ID 가 없으면 메시지를 조회하지 않는다")
    void noNumericIds() {
        when(conversationRepository.findById(CONVERSATION_ID))
                .thenReturn(Optional.of(conversation()));
        when(guildQueryFacade.isActiveMember(GUILD_ID, ME)).thenReturn(true);

        assertThat(source.load(CONVERSATION_ID, List.of("x"), me())).isEmpty();
        verify(messageRepository, never()).findTranslatableMessages(anyLong(), anyList());
    }

    @Test
    @DisplayName("비로그인은 401")
    void loginRequired() {
        assertThatThrownBy(
                        () ->
                                source.load(
                                        CONVERSATION_ID,
                                        List.of("1"),
                                        new MessageTranslationRequester(" ", null)))
                .isInstanceOf(MessageTranslationException.class)
                .extracting("code")
                .isEqualTo(MessageTranslationException.CODE_LOGIN_REQUIRED);
    }

    @Test
    @DisplayName("없는 대화방도 403 — 대화방이 있는지 알려 주지 않는다")
    void missingConversationForbidden() {
        when(conversationRepository.findById(CONVERSATION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> source.load(CONVERSATION_ID, List.of("1"), me()))
                .isInstanceOf(MessageTranslationException.class)
                .extracting("code")
                .isEqualTo(MessageTranslationException.CODE_FORBIDDEN);
    }

    @Test
    @DisplayName("다른 사람들의 대화방은 403 (당사자 아님)")
    void notParticipantForbidden() {
        when(conversationRepository.findById(CONVERSATION_ID))
                .thenReturn(Optional.of(conversation()));

        assertThatThrownBy(
                        () ->
                                source.load(
                                        CONVERSATION_ID,
                                        List.of("1"),
                                        new MessageTranslationRequester("stranger", null)))
                .isInstanceOf(MessageTranslationException.class)
                .extracting("code")
                .isEqualTo(MessageTranslationException.CODE_FORBIDDEN);
        verify(messageRepository, never()).findTranslatableMessages(anyLong(), anyList());
    }

    @Test
    @DisplayName("당사자라도 그 길드를 떠났으면 403 (DM 조회와 같은 권한)")
    void leftGuildForbidden() {
        when(conversationRepository.findById(CONVERSATION_ID))
                .thenReturn(Optional.of(conversation()));
        when(guildQueryFacade.isActiveMember(GUILD_ID, ME)).thenReturn(false);

        assertThatThrownBy(() -> source.load(CONVERSATION_ID, List.of("1"), me()))
                .isInstanceOf(MessageTranslationException.class)
                .extracting("code")
                .isEqualTo(MessageTranslationException.CODE_FORBIDDEN);
    }
}
