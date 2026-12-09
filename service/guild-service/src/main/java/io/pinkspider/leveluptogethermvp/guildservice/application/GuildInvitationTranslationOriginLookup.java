package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.origin.TranslationOriginLookup;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildInvitationRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** LUT-944: 길드 초대 메시지의 원문이 아직 있는지 — 원문 없는 번역문 정리(LUT-947)용. 초대 행이 지워지면 다음 정리 때 번역문도 지워진다. */
@Component
@RequiredArgsConstructor
public class GuildInvitationTranslationOriginLookup implements TranslationOriginLookup {

    private final GuildInvitationRepository invitationRepository;

    @Override
    public Set<ContentType> contentTypes() {
        return Set.of(ContentType.GUILD_INVITATION);
    }

    @Override
    @Transactional(transactionManager = "guildTransactionManager", readOnly = true)
    public Set<Long> findLiveIds(ContentType contentType, Collection<Long> ids) {
        if (contentType != ContentType.GUILD_INVITATION) {
            throw new IllegalArgumentException("길드 초대가 답하지 않는 종류: " + contentType);
        }
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(invitationRepository.findExistingIds(ids));
    }
}
