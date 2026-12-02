package io.pinkspider.leveluptogethermvp.chatservice.application.translation;

import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.global.translation.message.MessageTranslationRequester;
import io.pinkspider.global.translation.message.MessageTranslationSource;
import io.pinkspider.global.translation.message.MessageTranslationType;
import io.pinkspider.global.translation.message.TranslatableMessage;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildDirectConversation;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildDirectConversationRepository;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildDirectMessageRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * LUT-894: DM 번역 원문 — {@code scope_id} = 대화방 ID. 로그인한 대화 당사자이면서 그 대화의 길드 활성 멤버일 때만(DM 조회와 같은 권한).
 * 없는 대화방도 403 이다(대화방이 있는지 알려 주지 않는다). 웹은 "번역 보기" 를 누른 메시지만 보낸다 — 서버는 구분하지 않는다.
 */
@Component
@RequiredArgsConstructor
public class DirectMessageTranslationSource implements MessageTranslationSource {

    private final GuildDirectConversationRepository conversationRepository;
    private final GuildDirectMessageRepository messageRepository;
    private final GuildQueryFacade guildQueryFacade;

    @Override
    public MessageTranslationType type() {
        return MessageTranslationType.DM;
    }

    @Override
    public List<TranslatableMessage> load(
            Long conversationId, List<String> ids, MessageTranslationRequester requester) {
        if (!requester.isLoggedIn()) {
            throw MessageTranslationException.loginRequired();
        }
        String userId = requester.userId();
        GuildDirectConversation conversation =
                conversationRepository
                        .findById(conversationId)
                        .orElseThrow(MessageTranslationException::forbidden);
        if (!conversation.isParticipant(userId)
                || !guildQueryFacade.isActiveMember(conversation.getGuildId(), userId)) {
            throw MessageTranslationException.forbidden();
        }
        List<Long> messageIds = MessageTranslationSource.numericIds(ids);
        if (messageIds.isEmpty()) {
            return List.of();
        }
        return messageRepository.findTranslatableMessages(conversationId, messageIds).stream()
                .map(
                        m ->
                                new TranslatableMessage(
                                        String.valueOf(m.getId()), m.getId(), m.getContent()))
                .toList();
    }
}
