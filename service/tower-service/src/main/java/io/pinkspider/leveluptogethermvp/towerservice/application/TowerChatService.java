package io.pinkspider.leveluptogethermvp.towerservice.application;

import io.pinkspider.global.country.PublicCountryCodes;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.leveluptogethermvp.profanity.domain.enums.ProfanitySeverity;
import io.pinkspider.leveluptogethermvp.towerservice.application.chat.TowerChatGuard;
import io.pinkspider.leveluptogethermvp.towerservice.application.chat.TowerChatHistoryStore;
import io.pinkspider.leveluptogethermvp.towerservice.application.chat.TowerChatLogWriter;
import io.pinkspider.leveluptogethermvp.towerservice.application.chat.TowerChatModerationService;
import io.pinkspider.leveluptogethermvp.towerservice.application.chat.TowerChatModerationService.ModerationResult;
import io.pinkspider.leveluptogethermvp.towerservice.application.chat.TowerChatProperties;
import io.pinkspider.leveluptogethermvp.towerservice.application.chat.TowerCheerWindowStore;
import io.pinkspider.leveluptogethermvp.towerservice.application.chat.TowerVisitorContentPolicy;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerChatException;
import io.pinkspider.leveluptogethermvp.towerservice.application.visitor.TowerVisitorGate;
import io.pinkspider.leveluptogethermvp.towerservice.application.visitor.TowerVisitorTag;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerChatHistoryResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerChatMessage;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerInstanceEvent;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerReactionPresetsResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerReactionResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerChatLog;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerOccupant;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerOccupantRepository;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresence;
import io.pinkspider.leveluptogethermvp.towerservice.presence.TowerPresenceStore;
import io.pinkspider.leveluptogethermvp.towerservice.realtime.TowerRealtimePublisher;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

/**
 * LUT-633: 탑 채팅·리액션. 전송은 REST(거부 사유 코드를 바로 받는다), 전파는 같은 인스턴스 토픽의 {@code CHAT}/{@code REACTION} 이벤트.
 *
 * <p>판정 순서(채팅): 점유자 확인(150301) → 길이(150307) → 방문객 내용 제한(150308) → 제한 중(150306) → 전송 간격(150302) → 같은
 * 내용(150303) → 금칙어(HIGH 150305, LOW/MEDIUM 가림, MEDIUM 반복은 다음부터 제한). 원문은 운영 로그에만. 차단 유저의 메시지는 이력 API
 * 가 요청자 기준으로 빼고, 실시간은 클라이언트가 {@code user_id} 로 숨긴다(토픽은 방 공용).
 *
 * <p>LUT-768: 미션 중에도 채팅을 보낼 수 있다 — 예전의 미션 중 거부(150304)는 폐지했고 번호만 예약해 둔다.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TowerChatService {
    private final TowerOccupantRepository occupantRepository;
    private final TowerPresenceStore presenceStore;
    private final TowerChatModerationService moderationService;
    private final TowerChatGuard guard;
    private final TowerChatHistoryStore historyStore;
    private final TowerCheerWindowStore cheerWindowStore;
    private final TowerChatLogWriter logWriter;
    private final TowerRealtimePublisher realtimePublisher;
    private final TowerSeatService towerSeatService;
    private final TowerChatProperties properties;
    @Lazy private final UserQueryFacade userQueryFacade;
    private final TowerVisitorGate visitorGate;

    public TowerChatMessage send(
            Long instanceId,
            @Nullable String userId,
            @Nullable String visitorKey,
            String rawContent) {
        return send(instanceId, userId, visitorKey, rawContent, null);
    }

    /** LUT-705: {@code clientIp} = 요청 IP — 방문객 제재·IP 빈도 판정용(없으면 세션의 IP) */
    public TowerChatMessage send(
            Long instanceId,
            @Nullable String userId,
            @Nullable String visitorKey,
            String rawContent,
            @Nullable String clientIp) {
        TowerOccupant me = resolveOccupant(instanceId, userId, visitorKey);
        String subject = guardSubject(me);
        String content = rawContent == null ? "" : rawContent.trim();
        boolean visitor = me.isVisitor();
        int maxLength = visitor ? properties.getVisitorMaxLength() : properties.getMaxLength();
        if (content.isEmpty() || content.length() > maxLength) {
            throw TowerChatException.contentInvalid();
        }
        if (visitor) {
            Optional<String> violation = TowerVisitorContentPolicy.violation(content);
            if (violation.isPresent()) {
                writeLog(
                        me,
                        visitorKey,
                        content,
                        null,
                        TowerChatLog.RESULT_REJECTED,
                        TowerChatException.VISITOR_CONTENT_BLOCKED,
                        violation.get());
                throw TowerChatException.visitorContentBlocked();
            }
        }
        if (guard.isMuted(subject)) {
            throw TowerChatException.muted();
        }
        if (visitor) {
            visitorGate.checkChat(
                    me.getVisitorKey(), clientIp); // LUT-705: 기기·IP 제재 403 · IP 빈도 429
        }
        if (!guard.tryAcquireSend(subject, visitor)) {
            throw TowerChatException.rateLimited();
        }
        if (guard.isDuplicate(subject, content)) {
            throw TowerChatException.duplicate();
        }
        ModerationResult moderation = moderationService.moderate(content);
        if (moderation.rejected()) {
            writeLog(
                    me,
                    visitorKey,
                    content,
                    null,
                    TowerChatLog.RESULT_REJECTED,
                    TowerChatException.PROFANITY_REJECTED,
                    String.join(",", moderation.matchedWords()));
            throw TowerChatException.profanityRejected();
        }
        if (moderation.maxSeverity() == ProfanitySeverity.MEDIUM) {
            guard.recordMediumHit(subject);
        }
        guard.rememberContent(subject, content);
        LocalDateTime now = LocalDateTime.now();
        Optional<TowerPresence> presence = presenceStore.find(instanceId, me.getId());
        TowerChatMessage message =
                new TowerChatMessage(
                        UUID.randomUUID().toString(),
                        instanceId,
                        me.getId(),
                        me.getUserId(),
                        presence.map(TowerPresence::visitorNo).orElse(me.getVisitorNo()),
                        presence.map(TowerPresence::nickname).orElse(null),
                        moderation.content(),
                        moderation.masked(),
                        now,
                        TowerVisitorTag.of(me.getVisitorKey()),
                        // LUT-905: 보낸 사람 국기 — presence 의 공개 국가(방문객·숨김은 presence 에도 null)
                        presence.map(TowerPresence::countryCode).orElse(null));
        writeLog(
                me,
                visitorKey,
                content,
                moderation.content(),
                moderation.masked() ? TowerChatLog.RESULT_MASKED : TowerChatLog.RESULT_SENT,
                null,
                String.join(",", moderation.matchedWords()));
        historyStore.push(message);
        realtimePublisher.publishToInstance(instanceId, TowerInstanceEvent.chat(message, now));
        return message;
    }

    public TowerReactionResponse react(
            Long instanceId,
            @Nullable String userId,
            @Nullable String visitorKey,
            String emoji,
            @Nullable String targetUserId) {
        return react(instanceId, userId, visitorKey, emoji, targetUserId, null);
    }

    public TowerReactionResponse react(
            Long instanceId,
            @Nullable String userId,
            @Nullable String visitorKey,
            String emoji,
            @Nullable String targetUserId,
            @Nullable String clientIp) {
        TowerOccupant me = resolveOccupant(instanceId, userId, visitorKey);
        if (emoji == null || !properties.getReactionEmojis().contains(emoji)) {
            throw TowerChatException.invalidReaction();
        }
        String subject = guardSubject(me);
        if (guard.isMuted(subject)) {
            throw TowerChatException.muted();
        }
        if (me.isVisitor()) {
            visitorGate.checkChat(me.getVisitorKey(), clientIp);
        }
        if (!guard.tryAcquireReaction(subject, me.isVisitor())) {
            throw TowerChatException.rateLimited();
        }
        boolean cheer = false;
        Integer cheerCount = null;
        String target = targetUserId == null || targetUserId.isBlank() ? null : targetUserId;
        if (target != null
                && !target.equals(me.getUserId())
                && cheerWindowStore.isOpen(instanceId, target)
                && cheerWindowStore.markCheered(instanceId, target, me.getId())) {
            int count = towerSeatService.addCheer(target);
            if (count >= 0) {
                cheer = true;
                cheerCount = count;
            }
        }
        realtimePublisher.publishToInstance(
                instanceId,
                TowerInstanceEvent.reaction(
                        me.getId(),
                        me.getUserId(),
                        emoji,
                        cheer ? target : null,
                        cheer,
                        LocalDateTime.now()));
        return new TowerReactionResponse(emoji, cheer, cheerCount);
    }

    /** 최근 N건(오래된 것부터). 로그인 요청자는 차단한 유저의 메시지를 뺀다 */
    public TowerChatHistoryResponse history(
            Long instanceId, @Nullable String userId, @Nullable String visitorKey) {
        resolveOccupant(instanceId, userId, visitorKey);
        List<TowerChatMessage> messages = historyStore.recent(instanceId);
        if (userId != null && !messages.isEmpty()) {
            Set<String> blocked = Set.copyOf(safeBlockedIds(userId));
            if (!blocked.isEmpty()) {
                messages =
                        messages.stream()
                                .filter(m -> m.userId() == null || !blocked.contains(m.userId()))
                                .toList();
            }
        }
        return new TowerChatHistoryResponse(instanceId, withCurrentCountries(messages));
    }

    /**
     * LUT-905: 이력의 보낸 사람 국기를 지금 공개 국가로 다시 채운다 — Redis 이력에는 보낼 때 값이 남아 있어, 그 뒤 국기를 끈 유저의 국가가 이력 TTL
     * 동안 나가지 않게 한다(로그인 유저 ID 를 모아 쿼리 1번). 방문객 메시지는 늘 null.
     */
    private List<TowerChatMessage> withCurrentCountries(List<TowerChatMessage> messages) {
        if (messages.isEmpty()) {
            return messages;
        }
        PublicCountryCodes codes =
                PublicCountryCodes.load(
                        userQueryFacade, messages.stream().map(TowerChatMessage::userId).toList());
        return messages.stream().map(m -> m.withCountryCode(codes.of(m.userId()))).toList();
    }

    /** LUT-705: 전송 제한 단위 — 유저 또는 방문객 세션(점유자 ID 는 층 이동·재입장마다 바뀐다) */
    static String guardSubject(TowerOccupant me) {
        return me.isVisitor() ? "v:" + me.getVisitorKey() : "u:" + me.getUserId();
    }

    public TowerReactionPresetsResponse presets() {
        return new TowerReactionPresetsResponse(properties.getReactionEmojis());
    }

    private List<String> safeBlockedIds(String userId) {
        try {
            List<String> ids = userQueryFacade.getBlockedUserIds(userId);
            return ids == null ? List.of() : ids;
        } catch (RuntimeException e) {
            log.warn("[tower-chat] 차단 목록 조회 실패: {}", e.getMessage());
            return List.of();
        }
    }

    private TowerOccupant resolveOccupant(
            Long instanceId, @Nullable String userId, @Nullable String visitorKey) {
        Optional<TowerOccupant> me =
                userId != null
                        ? occupantRepository.findByUserId(userId)
                        : (visitorKey == null || visitorKey.isBlank()
                                ? Optional.empty()
                                : occupantRepository.findByVisitorKey(visitorKey));
        if (me.isEmpty() || !me.get().getInstanceId().equals(instanceId)) {
            throw TowerChatException.notInInstance();
        }
        return me.get();
    }

    private void writeLog(
            TowerOccupant me,
            @Nullable String visitorKey,
            String original,
            @Nullable String processed,
            String result,
            @Nullable String rejectCode,
            @Nullable String matched) {
        logWriter.write(
                TowerChatLog.builder()
                        .instanceId(me.getInstanceId())
                        .floorNumber(me.getFloorNumber())
                        .occupantId(me.getId())
                        .userId(me.getUserId())
                        .visitorKey(me.isVisitor() ? visitorKey : null)
                        .originalContent(original)
                        .processedContent(processed)
                        .result(result)
                        .rejectCode(rejectCode)
                        .matchedWords(matched == null || matched.isEmpty() ? null : matched)
                        .build());
    }
}
