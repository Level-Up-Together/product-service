package io.pinkspider.leveluptogethermvp.chatservice.application.translation;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.global.translation.message.MessageTranslationRequester;
import io.pinkspider.global.translation.message.MessageTranslationType;
import io.pinkspider.global.translation.message.TranslatableMessage;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildChatMessage;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildChatMessageRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("GuildChatTranslationSource — 길드 채팅 번역 원문·권한 (LUT-894)")
class GuildChatTranslationSourceTest {

    private static final Long GUILD_ID = 10L;
    private static final String USER_ID = "user-1";

    @Mock private GuildChatMessageRepository chatMessageRepository;
    @Mock private GuildQueryFacade guildQueryFacade;
    @Mock private UserQueryFacade userQueryFacade;

    @InjectMocks private GuildChatTranslationSource source;

    private static GuildChatMessage message(long id, String content) {
        GuildChatMessage message =
                GuildChatMessage.createTextMessage(GUILD_ID, "sender", "보낸이", content);
        setId(message, id);
        return message;
    }

    @Test
    @DisplayName("종류는 GUILD_CHAT")
    void type() {
        assertThat(source.type()).isEqualTo(MessageTranslationType.GUILD_CHAT);
    }

    @Test
    @DisplayName("길드원이면 그 길드의 사람 메시지만 숫자 ID 로 찾고, 차단한 유저를 뺀다")
    void loadsMemberMessages() {
        when(guildQueryFacade.isActiveMember(GUILD_ID, USER_ID)).thenReturn(true);
        when(userQueryFacade.getBlockedUserIds(USER_ID)).thenReturn(List.of("blocked"));
        when(chatMessageRepository.findTranslatableMessages(
                        GUILD_ID,
                        List.of(456L, 457L),
                        GuildChatTranslationSource.USER_MESSAGE_TYPES,
                        List.of("blocked")))
                .thenReturn(List.of(message(456L, "こんにちは")));

        List<TranslatableMessage> result =
                source.load(
                        GUILD_ID,
                        List.of("456", "abc", " 457 "),
                        new MessageTranslationRequester(USER_ID, null));

        assertThat(result).containsExactly(new TranslatableMessage("456", 456L, "こんにちは"));
    }

    @Test
    @DisplayName("차단 목록이 비었거나 조회에 실패하면 센티널로 걸러 낸다 (NOT IN 빈 목록 오동작 방지)")
    void blockedSentinel() {
        when(guildQueryFacade.isActiveMember(GUILD_ID, USER_ID)).thenReturn(true);
        when(userQueryFacade.getBlockedUserIds(USER_ID))
                .thenReturn(List.of())
                .thenThrow(new IllegalStateException("down"));
        when(chatMessageRepository.findTranslatableMessages(
                        eq(GUILD_ID), anyList(), anyList(), eq(List.of("__none__"))))
                .thenReturn(List.of());

        MessageTranslationRequester requester = new MessageTranslationRequester(USER_ID, null);
        assertThat(source.load(GUILD_ID, List.of("1"), requester)).isEmpty();
        assertThat(source.load(GUILD_ID, List.of("1"), requester)).isEmpty();
    }

    @Test
    @DisplayName("blocked 가 null 이어도 센티널")
    void blockedNull() {
        when(guildQueryFacade.isActiveMember(GUILD_ID, USER_ID)).thenReturn(true);
        when(userQueryFacade.getBlockedUserIds(USER_ID)).thenReturn(null);
        when(chatMessageRepository.findTranslatableMessages(
                        eq(GUILD_ID), anyList(), anyList(), eq(List.of("__none__"))))
                .thenReturn(List.of());

        assertThat(
                        source.load(
                                GUILD_ID,
                                List.of("1"),
                                new MessageTranslationRequester(USER_ID, null)))
                .isEmpty();
    }

    @Test
    @DisplayName("숫자 ID 가 하나도 없으면 조회하지 않고 빈 목록")
    void noNumericIds() {
        when(guildQueryFacade.isActiveMember(GUILD_ID, USER_ID)).thenReturn(true);

        assertThat(
                        source.load(
                                GUILD_ID,
                                List.of("uuid-like"),
                                new MessageTranslationRequester(USER_ID, null)))
                .isEmpty();
        verify(chatMessageRepository, never())
                .findTranslatableMessages(anyLong(), anyList(), anyList(), anyList());
    }

    @Test
    @DisplayName("비로그인은 401 000202 — 방문객 키가 있어도 길드 채팅은 로그인 필요")
    void loginRequired() {
        assertThatThrownBy(
                        () ->
                                source.load(
                                        GUILD_ID,
                                        List.of("1"),
                                        new MessageTranslationRequester(null, "visitor-key")))
                .isInstanceOf(MessageTranslationException.class)
                .extracting("code")
                .isEqualTo(MessageTranslationException.CODE_LOGIN_REQUIRED);
        verify(guildQueryFacade, never()).isActiveMember(any(), anyString());
    }

    @Test
    @DisplayName("길드원이 아니면 403 000203 — 메시지를 읽지 않는다")
    void notMemberForbidden() {
        when(guildQueryFacade.isActiveMember(GUILD_ID, USER_ID)).thenReturn(false);

        assertThatThrownBy(
                        () ->
                                source.load(
                                        GUILD_ID,
                                        List.of("1"),
                                        new MessageTranslationRequester(USER_ID, null)))
                .isInstanceOf(MessageTranslationException.class)
                .extracting("code")
                .isEqualTo(MessageTranslationException.CODE_FORBIDDEN);
        verify(chatMessageRepository, never())
                .findTranslatableMessages(anyLong(), anyList(), anyList(), anyList());
    }
}
