package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.origin.TranslationOriginLookup;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostCommentRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * LUT-947: 길드·길드 글·길드 댓글의 원문이 아직 있는지 — 원문 없는 번역문 정리용. 해체된(비활성) 길드와 삭제된 글·댓글은 원문이 없는 것으로 본다(어드민이 글을
 * 되살리면 다음 조회 때 다시 번역한다).
 */
@Component
@RequiredArgsConstructor
public class GuildTranslationOriginLookup implements TranslationOriginLookup {

    private final GuildRepository guildRepository;
    private final GuildPostRepository guildPostRepository;
    private final GuildPostCommentRepository guildPostCommentRepository;

    @Override
    public Set<ContentType> contentTypes() {
        return Set.of(ContentType.GUILD, ContentType.GUILD_POST, ContentType.GUILD_COMMENT);
    }

    @Override
    @Transactional(transactionManager = "guildTransactionManager", readOnly = true)
    public Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return switch (contentType) {
            case GUILD -> new HashSet<>(guildRepository.findActiveIds(ids));
            case GUILD_POST -> new HashSet<>(guildPostRepository.findLiveIds(ids));
            case GUILD_COMMENT -> new HashSet<>(guildPostCommentRepository.findLiveIds(ids));
            default -> throw new IllegalArgumentException("길드가 답하지 않는 종류: " + contentType);
        };
    }
}
