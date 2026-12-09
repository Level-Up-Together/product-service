package io.pinkspider.global.translation.message;

import io.pinkspider.global.translation.ContentLanguageDetector;
import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * LUT-938: 사용자가 쓴 짧은 메시지(받은 친구 요청·선물·길드 초대 메시지 등) 묶음 번역 — 목록 응답의 항목마다 {@code translation} 을 붙일 때
 * 쓴다.
 *
 * <ul>
 *   <li>원문 언어는 요청 때 {@link ContentLanguageDetector#detect} 로 판정한다(채팅과 같은 방식 — 표에 컬럼을 두지 않는다). 같은
 *       언어·글자 2개 미만은 {@link TranslationService#translateContents} 가 "번역 안 됨" 으로 둔다.
 *   <li>대상 언어는 {@link ContentLocaleContextHolder#targetLocale} (기기·브라우저 언어 헤더 우선).
 *   <li>운영 스위치 {@code app.translation.messages.enabled}(채팅 묶음 번역과 같은 값, 기본 true·운영 false) — 메시지 내용이
 *       Google 로 나가므로 개인정보 처리방침(LUT-943)이 게시되기 전에는 운영에서 끈다. 꺼져 있으면 Google 을 부르지 않고 빈 결과.
 *   <li>번역이 실패해도 예외를 내지 않고 빈 결과 — 목록은 원문으로 응답한다.
 * </ul>
 */
@Slf4j
@Component
public class UserMessageTranslator {

    private final TranslationService translationService;
    private final boolean enabled;

    public UserMessageTranslator(
            TranslationService translationService,
            @Value("${app.translation.messages.enabled:true}") boolean enabled) {
        this.translationService = translationService;
        this.enabled = enabled;
    }

    /**
     * @param textsById 캐시 ID → 메시지 (비었거나 공백뿐인 메시지는 번역하지 않는다)
     * @param acceptLanguage 화면 언어 헤더 (기기·브라우저 언어 헤더가 있으면 그것을 쓴다)
     * @return 캐시 ID → 번역 결과 (번역하지 않은 메시지는 없다)
     */
    public Map<Long, TranslationInfo> translate(
            ContentType contentType, Map<Long, String> textsById, String acceptLanguage) {
        if (!enabled || textsById == null || textsById.isEmpty()) {
            return Map.of();
        }
        List<TranslationService.BatchItem> items = new ArrayList<>();
        textsById.forEach(
                (id, text) -> {
                    if (id != null && text != null && !text.isBlank()) {
                        items.add(
                                new TranslationService.BatchItem(
                                        id, null, text, ContentLanguageDetector.detect(text)));
                    }
                });
        if (items.isEmpty()) {
            return Map.of();
        }
        try {
            return translationService.translateContents(
                    contentType, items, ContentLocaleContextHolder.targetLocale(acceptLanguage));
        } catch (Exception e) {
            log.warn(
                    "메시지 번역 실패 — 원문으로 응답: contentType={}, count={}, error={}",
                    contentType,
                    items.size(),
                    e.getMessage());
            return Map.of();
        }
    }
}
