package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.translation.backfill.SourceLocaleBackfill;
import io.pinkspider.global.translation.dto.SourceLocaleBackfillTally;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostCommentRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * LUT-892: 기존 길드 글·길드 댓글의 원문 언어 채우기. <b>운영자가 배포 뒤 한 번 실행한다</b>(서버 기동 때 자동 실행 없음, {@code POST
 * /api/internal/guilds/source-locale/backfill}). 순서·멱등성은 {@link SourceLocaleBackfill} — 여러 번 돌려도
 * 결과가 같다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GuildSourceLocaleBackfillService {

    private final GuildPostRepository guildPostRepository;
    private final GuildPostCommentRepository guildPostCommentRepository;

    public GuildSourceLocaleBackfillResponse backfill() {
        SourceLocaleBackfillTally posts =
                SourceLocaleBackfill.run(
                        guildPostRepository::findSourceLocaleBackfillRows,
                        guildPostRepository::fillSourceLocale);
        SourceLocaleBackfillTally comments =
                SourceLocaleBackfill.run(
                        guildPostCommentRepository::findSourceLocaleBackfillRows,
                        guildPostCommentRepository::fillSourceLocale);
        log.info(
                "길드 게시판 원문 언어 백필 완료(LUT-892): posts read={} filled={} {}, comments read={}"
                        + " filled={} {}",
                posts.read(),
                posts.filled(),
                posts.byLocale(),
                comments.read(),
                comments.filled(),
                comments.byLocale());
        return new GuildSourceLocaleBackfillResponse(posts, comments);
    }
}
