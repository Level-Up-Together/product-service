package io.pinkspider.leveluptogethermvp.towerservice.application.chat;

import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.global.translation.message.MessageTranslationRequester;
import io.pinkspider.global.translation.message.MessageTranslationSource;
import io.pinkspider.global.translation.message.MessageTranslationType;
import io.pinkspider.global.translation.message.TranslatableMessage;
import io.pinkspider.leveluptogethermvp.towerservice.application.TowerChatService;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerChatException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerChatHistoryResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * LUT-894: 탑 채팅 번역 원문 — {@code scope_id} = 탑 인스턴스 ID. 요청자(로그인 유저 또는 {@code visitor_key} 방문객)가 그 방
 * 점유자일 때만, 최근 이력(Redis {@code tower:chat:history:{id}}, 최근 50건)에 남은 메시지만. 이력 조회 API 와 같은 경로({@link
 * TowerChatService#history})라 차단한 유저의 메시지도 빠진다.
 *
 * <p>번역하는 글은 <b>금칙어를 가린 처리된 문장</b>(이력·브로드캐스트와 같은 값)이다 — 원문 로그({@code tower_chat_log}) 의 원문을 번역해
 * 내보내면 가린 욕설이 번역문으로 새어 나간다.
 *
 * <p>번역 캐시 ID: 메시지 ID 는 UUID 문자열인데 캐시 표의 {@code content_id} 는 BIGINT 라, ID 의 SHA-256 앞 8바이트(양수
 * 63비트)를 쓴다({@link #cacheIdOf}). 두 메시지가 같은 값이 되더라도 캐시는 원문 해시가 같을 때만 쓰이므로(Redis 값·DB 조회 모두 원문 해시 확인)
 * 다른 글의 번역이 나가지 않는다 — 서로의 캐시 행을 덮어써 캐시가 한 번 빗나갈 뿐이다. 이력은 최근 50건뿐이라 따로 매핑 표를 두지 않는다.
 */
@Component
@RequiredArgsConstructor
public class TowerChatTranslationSource implements MessageTranslationSource {

    private final TowerChatService towerChatService;

    @Override
    public MessageTranslationType type() {
        return MessageTranslationType.TOWER_CHAT;
    }

    @Override
    public List<TranslatableMessage> load(
            Long instanceId, List<String> ids, MessageTranslationRequester requester) {
        TowerChatHistoryResponse history;
        try {
            history =
                    towerChatService.history(
                            instanceId, requester.userId(), requester.visitorKey());
        } catch (TowerChatException e) {
            // 그 방 점유자가 아니다 (150301) — 묶음 번역 API 의 403 으로
            throw MessageTranslationException.forbidden();
        }
        Set<String> wanted = new HashSet<>(ids);
        return history.messages().stream()
                .filter(m -> m.id() != null && wanted.contains(m.id()))
                .map(m -> new TranslatableMessage(m.id(), cacheIdOf(m.id()), m.content()))
                .toList();
    }

    /** 메시지 ID(문자열) → 번역 캐시 ID: SHA-256 앞 8바이트, 양수 63비트 */
    static long cacheIdOf(String messageId) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(messageId.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest, 0, Long.BYTES).getLong() & Long.MAX_VALUE;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 알고리즘을 사용할 수 없습니다.", e);
        }
    }
}
