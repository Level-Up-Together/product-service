package io.pinkspider.leveluptogethermvp.bffservice.application;

import io.pinkspider.global.translation.ContentLanguageDetector;
import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.global.translation.message.MessageTranslationRequester;
import io.pinkspider.global.translation.message.MessageTranslationSource;
import io.pinkspider.global.translation.message.MessageTranslationType;
import io.pinkspider.global.translation.message.TranslatableMessage;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MessageTranslationRequest;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MessageTranslationResponse;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * LUT-894: 채팅 묶음 번역 — 길드 채팅·DM·탑 채팅 메시지를 읽는 사람 언어(Accept-Language)로 번역해 돌려준다.
 *
 * <p>실시간 전송(WebSocket·Redis 릴레이)은 원문 그대로 두고, 화면에 보이는 메시지만 이 API 로 나중에 번역한다(보낼 때 번역하면 전송이 Google
 * 호출만큼 늦어진다). 메시지와 권한은 종류별 {@link MessageTranslationSource}(chat·tower 서비스)가 본다.
 *
 * <p>번역 규칙은 피드와 같다({@link TranslationService}: 같은 언어 건너뛰기·글자 2개 기준·캐시 3단계). 채팅은 원문 언어를 표에 저장하지 않고
 * 요청 때 {@link ContentLanguageDetector} 로 판정한다 — 같은 순수 함수라 저장해 둔 값과 결과가 같고, 큰 채팅 표에 컬럼·백필을 더하지 않는다.
 *
 * <p>운영 스위치 {@code app.translation.messages.enabled}(기본 true): 채팅·DM 내용이 Google 로 나가므로 개인정보 처리방침의
 * 번역 위탁 항목을 확인하기 전에는 운영에서 끈다(LUT-894 티켓 "확인 필요"). 꺼져 있으면 권한·메시지는 그대로 확인하고 모든 항목을 "번역 안 됨"(원문 언어만)으로
 * 돌려준다 — Google 을 부르지 않고, 웹은 원문을 보여 준다.
 */
@Service
public class BffMessageTranslationService {

    private final TranslationService translationService;
    private final Map<MessageTranslationType, MessageTranslationSource> sources;
    private final boolean enabled;

    public BffMessageTranslationService(
            TranslationService translationService,
            List<MessageTranslationSource> sources,
            @Value("${app.translation.messages.enabled:true}") boolean enabled) {
        this.translationService = translationService;
        this.enabled = enabled;
        this.sources = new EnumMap<>(MessageTranslationType.class);
        for (MessageTranslationSource source : sources) {
            this.sources.put(source.type(), source);
        }
    }

    /**
     * @param userId 로그인 유저 (비로그인 null — 탑 채팅만 방문객 허용)
     * @param acceptLanguage 읽는 사람 언어 (없으면 기본 언어 영어 — 피드와 같다). LUT-895: 기기·브라우저 언어({@code
     *     X-Content-Language})가 있으면 그 언어로 번역한다({@link ContentLocaleContextHolder#targetLocale})
     */
    public MessageTranslationResponse translate(
            MessageTranslationRequest request, String userId, String acceptLanguage) {
        MessageTranslationSource source = sources.get(request.type());
        if (source == null) {
            throw MessageTranslationException.invalidRequest();
        }
        List<String> ids =
                new ArrayList<>(
                        request.ids().stream()
                                .map(String::strip)
                                .collect(Collectors.toCollection(LinkedHashSet::new)));
        List<TranslatableMessage> messages =
                source.load(
                        request.scopeId(),
                        ids,
                        new MessageTranslationRequester(userId, request.visitorKey()));
        if (messages.isEmpty()) {
            return new MessageTranslationResponse(List.of());
        }

        Map<String, TranslatableMessage> byId =
                messages.stream()
                        .collect(
                                Collectors.toMap(
                                        TranslatableMessage::id, Function.identity(), (a, b) -> a));
        Map<Long, String> sourceLocales = new HashMap<>();
        List<TranslationService.BatchItem> items = new ArrayList<>();
        for (TranslatableMessage message : byId.values()) {
            String sourceLocale = ContentLanguageDetector.detect(message.content());
            sourceLocales.put(message.cacheId(), sourceLocale);
            items.add(
                    new TranslationService.BatchItem(
                            message.cacheId(), null, message.content(), sourceLocale));
        }
        Map<Long, TranslationInfo> translated =
                enabled
                        ? translationService.translateContents(
                                request.type().getContentType(),
                                items,
                                ContentLocaleContextHolder.targetLocale(acceptLanguage))
                        : Map.of();

        List<MessageTranslationResponse.Item> result = new ArrayList<>();
        for (String id : ids) {
            TranslatableMessage message = byId.get(id);
            if (message == null) {
                continue; // 그 방에 없거나 삭제됐거나 이력에서 사라진 메시지 — 그 항목만 뺀다
            }
            TranslationInfo translation =
                    translated.getOrDefault(
                            message.cacheId(),
                            TranslationInfo.notTranslated(sourceLocales.get(message.cacheId())));
            result.add(new MessageTranslationResponse.Item(id, translation));
        }
        return new MessageTranslationResponse(result);
    }
}
