package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * LUT-894: 길드 응답의 번역({@code translation}) — 제목 = 길드 이름, 본문 = 길드 소개. 규칙은 피드·길드 글과 같다({@link
 * TranslationService}: 원문 언어가 읽는 사람 언어와 같으면 건너뛰기·글자 2개 기준·캐시 3단계).
 *
 * <p>내가 마스터인 길드는 번역하지 않는다(내가 쓴 글 = 원문, {@code is_translated: false}). 이름은 고유명사일 수 있지만 "새벽 러닝 크루" 처럼
 * 뜻이 있는 이름이 대부분이라 함께 번역한다 — 화면이 번역된 이름을 쓸지는 웹이 정한다.
 */
@Component
@RequiredArgsConstructor
public class GuildTranslator {

    private final TranslationService translationService;

    /**
     * 길드 목록을 한 번에 번역해 응답에 싣는다 (Google 호출은 캐시 미스만 모아 목록당 1회).
     *
     * @param guilds 응답을 만든 길드 (응답과 ID 로 짝짓는다)
     * @param responses 번역을 실을 응답
     * @param viewerId 읽는 사람 (비로그인 null)
     * @param acceptLanguage Accept-Language 헤더 (없으면 기본 언어 영어 — 피드와 같다). LUT-895: 기기·브라우저 언어({@code
     *     X-Content-Language})가 있으면 그 언어로 번역한다({@link ContentLocaleContextHolder#targetLocale})
     */
    public void apply(
            Collection<Guild> guilds,
            Collection<GuildResponse> responses,
            String viewerId,
            String acceptLanguage) {
        if (guilds.isEmpty() || responses.isEmpty()) {
            return;
        }
        Map<Long, TranslationInfo> translations = translate(guilds, viewerId, acceptLanguage);
        for (GuildResponse response : responses) {
            TranslationInfo translation = translations.get(response.getId());
            if (translation != null) {
                response.setTranslation(translation);
            }
        }
    }

    /** 길드 ID → 번역 (내가 마스터인 길드는 원문) */
    public Map<Long, TranslationInfo> translate(
            Collection<Guild> guilds, String viewerId, String acceptLanguage) {
        return translate(guilds, viewerId, acceptLanguage, false);
    }

    /**
     * LUT-915: 길드 ID → <b>이름만</b> 번역 — 나의 미션의 길드 묶음 머리처럼 길드 이름만 보여 주는 곳. 소개는 Google 에 보내지 않고, 번역
     * 캐시는 {@link #translate} 가 쓰는 제목 행을 함께 쓴다(같은 길드·같은 필드·같은 원문 해시). 결과의 {@code content} 는 없다. 내가
     * 마스터인 길드는 원문.
     */
    public Map<Long, TranslationInfo> translateNames(
            Collection<Guild> guilds, String viewerId, String acceptLanguage) {
        return translate(guilds, viewerId, acceptLanguage, true);
    }

    private Map<Long, TranslationInfo> translate(
            Collection<Guild> guilds, String viewerId, String acceptLanguage, boolean nameOnly) {
        String targetLocale = ContentLocaleContextHolder.targetLocale(acceptLanguage);
        List<TranslationService.BatchItem> items = new ArrayList<>();
        Map<Long, TranslationInfo> mine = new HashMap<>();
        for (Guild guild : guilds) {
            if (viewerId != null && viewerId.equals(guild.getMasterId())) {
                mine.put(guild.getId(), TranslationInfo.notTranslated(guild.getSourceLocale()));
            } else {
                items.add(
                        new TranslationService.BatchItem(
                                guild.getId(),
                                guild.getName(),
                                nameOnly ? null : guild.getDescription(),
                                guild.getSourceLocale()));
            }
        }
        Map<Long, TranslationInfo> result =
                new HashMap<>(
                        translationService.translateContents(
                                ContentType.GUILD, items, targetLocale));
        for (TranslationService.BatchItem item : items) {
            result.putIfAbsent(
                    item.contentId(), TranslationInfo.notTranslated(item.sourceLocale()));
        }
        result.putAll(mine);
        return result;
    }
}
