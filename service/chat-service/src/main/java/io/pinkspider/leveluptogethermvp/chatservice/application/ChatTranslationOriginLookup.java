package io.pinkspider.leveluptogethermvp.chatservice.application;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.origin.TranslationOriginLookup;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildChatMessageRepository;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildDirectMessageRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** LUT-947: 길드 채팅·DM 메시지의 원문이 아직 있는지 — 원문 없는 번역문 정리용. 삭제된 메시지는 원문이 없는 것으로 본다. */
@Component
@RequiredArgsConstructor
public class ChatTranslationOriginLookup implements TranslationOriginLookup {

    private final GuildChatMessageRepository guildChatMessageRepository;
    private final GuildDirectMessageRepository guildDirectMessageRepository;

    @Override
    public Set<ContentType> contentTypes() {
        return Set.of(ContentType.GUILD_CHAT, ContentType.DM);
    }

    @Override
    @Transactional(transactionManager = "chatTransactionManager", readOnly = true)
    public Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return switch (contentType) {
            case GUILD_CHAT -> new HashSet<>(guildChatMessageRepository.findLiveIds(ids));
            case DM -> new HashSet<>(guildDirectMessageRepository.findLiveIds(ids));
            default -> throw new IllegalArgumentException("채팅이 답하지 않는 종류: " + contentType);
        };
    }
}
