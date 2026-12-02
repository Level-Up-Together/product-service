package io.pinkspider.leveluptogethermvp.chatservice.application.translation;

import io.pinkspider.global.facade.GuildQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.global.translation.message.MessageTranslationRequester;
import io.pinkspider.global.translation.message.MessageTranslationSource;
import io.pinkspider.global.translation.message.MessageTranslationType;
import io.pinkspider.global.translation.message.TranslatableMessage;
import io.pinkspider.leveluptogethermvp.chatservice.domain.enums.ChatMessageType;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildChatMessageRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * LUT-894: 길드 채팅 번역 원문 — {@code scope_id} = 길드 ID. 로그인한 그 길드 활성 멤버만(채팅 조회와 같은 권한), 사람이 쓴 메시지만(시스템
 * 메시지·삭제 메시지·차단한 유저의 메시지 제외).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GuildChatTranslationSource implements MessageTranslationSource {

    static final List<ChatMessageType> USER_MESSAGE_TYPES =
            List.of(ChatMessageType.TEXT, ChatMessageType.IMAGE);

    private final GuildChatMessageRepository chatMessageRepository;
    private final GuildQueryFacade guildQueryFacade;
    private final UserQueryFacade userQueryFacade;

    @Override
    public MessageTranslationType type() {
        return MessageTranslationType.GUILD_CHAT;
    }

    @Override
    public List<TranslatableMessage> load(
            Long guildId, List<String> ids, MessageTranslationRequester requester) {
        if (!requester.isLoggedIn()) {
            throw MessageTranslationException.loginRequired();
        }
        if (!guildQueryFacade.isActiveMember(guildId, requester.userId())) {
            throw MessageTranslationException.forbidden();
        }
        List<Long> messageIds = MessageTranslationSource.numericIds(ids);
        if (messageIds.isEmpty()) {
            return List.of();
        }
        return chatMessageRepository
                .findTranslatableMessages(
                        guildId,
                        messageIds,
                        USER_MESSAGE_TYPES,
                        excludedSenderIds(requester.userId()))
                .stream()
                .map(
                        m ->
                                new TranslatableMessage(
                                        String.valueOf(m.getId()), m.getId(), m.getContent()))
                .toList();
    }

    /** 차단한 유저 (목록 조회와 같다 — 빈 목록은 NOT IN 이 오동작해 센티널, 조회 실패는 차단 없음) */
    private List<String> excludedSenderIds(String userId) {
        try {
            List<String> blocked = userQueryFacade.getBlockedUserIds(userId);
            return blocked == null || blocked.isEmpty() ? List.of("__none__") : blocked;
        } catch (RuntimeException e) {
            log.warn("[translation] 차단 목록 조회 실패 — 필터 없이 진행: userId={}", userId);
            return List.of("__none__");
        }
    }
}
