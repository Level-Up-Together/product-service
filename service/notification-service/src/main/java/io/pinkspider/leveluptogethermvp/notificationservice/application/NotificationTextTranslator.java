package io.pinkspider.leveluptogethermvp.notificationservice.application;

import io.pinkspider.global.translation.ContentLanguageDetector;
import io.pinkspider.global.translation.ContentLocaleResolver;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.TranslationService.BatchItem;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * LUT-941: 알림 문장에 끼워 넣는 사용자 글(DM 미리보기·게시글 제목·미션 이름·길드 이름·선물 메시지)을 받는 사람의 언어로 번역한다.
 *
 * <ul>
 *   <li>대상 언어 = 받는 사람 {@code preferred_locale}(기본 5개 언어, 중국어는 {@code zh-CN}). 발송은 요청이 없어 기기·브라우저 언어
 *       헤더를 모른다.
 *   <li>캐시는 화면 번역과 같은 행을 쓴다 — 제목처럼 쓰는 글은 {@code title} 행(길드 이름·미션 이름·게시글 제목), 메시지는 {@code content}
 *       행(DM·선물 메시지). 같은 언어·글자 2개 미만은 {@link TranslationService#translateContents} 가 건너뛴다.
 *   <li>사람이 쓴 메시지(DM·선물 메시지)는 채팅 번역 스위치 {@code app.translation.messages.enabled}(운영 false)를 따른다 —
 *       개인정보 처리방침(LUT-943) 게시 전에는 원문으로 보낸다. 제목처럼 쓰는 글은 v1.2.0 부터 화면에서도 번역하므로 스위치와 상관없다.
 *   <li>번역이 실패하거나 {@code app.translation.notification.timeout-ms}(기본 2초)를 넘기면 원문으로 — 알림을 막지 않는다.
 * </ul>
 *
 * 알림 서비스의 트랜잭션 밖(리스너)에서 부른다 — 트랜잭션 안에서 Google 을 기다리면 DB 연결을 오래 잡는다.
 */
@Slf4j
@Component
public class NotificationTextTranslator {

    private final TranslationService translationService;
    private final boolean messagesEnabled;
    private final long timeoutMs;
    private final ExecutorService executor =
            Executors.newFixedThreadPool(
                    2,
                    runnable -> {
                        Thread thread = new Thread(runnable, "notification-translation");
                        thread.setDaemon(true);
                        return thread;
                    });

    public NotificationTextTranslator(
            TranslationService translationService,
            @Value("${app.translation.messages.enabled:true}") boolean messagesEnabled,
            @Value("${app.translation.notification.timeout-ms:2000}") long timeoutMs) {
        this.translationService = translationService;
        this.messagesEnabled = messagesEnabled;
        this.timeoutMs = timeoutMs;
    }

    /** 제목처럼 쓰는 글 — 길드 이름({@code GUILD})·게시글 제목({@code GUILD_POST})·미션 이름({@code MISSION}) */
    public String translateTitle(
            ContentType contentType, Long contentId, String text, Locale locale) {
        return translate(contentType, contentId, text, locale, true);
    }

    /** 사람이 쓴 메시지 — DM 본문({@code DM})·선물 메시지({@code GIFT_MESSAGE}). 채팅 번역 스위치가 꺼져 있으면 원문 */
    public String translateMessage(
            ContentType contentType, Long contentId, String text, Locale locale) {
        if (!messagesEnabled) {
            return text;
        }
        return translate(contentType, contentId, text, locale, false);
    }

    private String translate(
            ContentType contentType, Long contentId, String text, Locale locale, boolean asTitle) {
        if (text == null || text.isBlank() || contentId == null || locale == null) {
            return text;
        }
        String target = ContentLocaleResolver.translationTarget(locale.getLanguage());
        String source = ContentLanguageDetector.detect(text);
        BatchItem item =
                asTitle
                        ? new BatchItem(contentId, text, "", source)
                        : new BatchItem(contentId, null, text, source);
        Future<Map<Long, TranslationInfo>> future =
                executor.submit(
                        () ->
                                translationService.translateContents(
                                        contentType, List.of(item), target));
        try {
            TranslationInfo info = future.get(timeoutMs, TimeUnit.MILLISECONDS).get(contentId);
            if (info == null || !info.isTranslated()) {
                return text;
            }
            String translated = asTitle ? info.getTitle() : info.getContent();
            return translated == null || translated.isBlank() ? text : translated;
        } catch (TimeoutException e) {
            future.cancel(true);
            log.warn(
                    "알림 글 번역 시간 초과 — 원문으로 발송: contentType={}, contentId={}, timeoutMs={}",
                    contentType,
                    contentId,
                    timeoutMs);
            return text;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return text;
        } catch (Exception e) {
            log.warn(
                    "알림 글 번역 실패 — 원문으로 발송: contentType={}, contentId={}, error={}",
                    contentType,
                    contentId,
                    e.getMessage());
            return text;
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
