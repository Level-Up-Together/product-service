package io.pinkspider.leveluptogethermvp.guildservice.domain.dto;

import io.pinkspider.global.translation.dto.TranslationInfo;

/**
 * LUT-915: 길드 이름 번역 한 건.
 *
 * @param name 번역한 원문 — 지금 길드 이름. 받는 쪽이 자기가 보여 주는 이름(미션에 남은 길드 이름 등)과 같은지 확인하는 데 쓴다
 * @param translation 이름 번역({@code title} 만, 내가 마스터인 길드·같은 언어는 {@code is_translated: false})
 */
public record GuildNameTranslation(String name, TranslationInfo translation) {}
