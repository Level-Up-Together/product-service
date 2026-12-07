package io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.pinkspider.global.translation.dto.SourceLocaleBackfillTally;

/**
 * LUT-892: 길드 원문 언어 백필 결과.
 *
 * @param posts 길드 글 (제목+본문으로 판정)
 * @param comments 길드 댓글
 * @param guilds 길드 (이름+소개로 판정, LUT-894 — 추가 필드)
 */
public record GuildSourceLocaleBackfillResponse(
        @JsonProperty("posts") SourceLocaleBackfillTally posts,
        @JsonProperty("comments") SourceLocaleBackfillTally comments,
        @JsonProperty("guilds") SourceLocaleBackfillTally guilds) {}
