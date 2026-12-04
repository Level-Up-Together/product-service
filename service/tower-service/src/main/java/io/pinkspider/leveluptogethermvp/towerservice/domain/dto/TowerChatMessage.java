package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.LocalDateTime;

/**
 * LUT-633: 처리(금칙어 가림)된 채팅 1건 — 브로드캐스트 {@code CHAT} 이벤트와 최근 50건 조회에 같은 모양. 원문은 절대 싣지 않는다(운영 로그만). 보낸
 * 사람 표시는 {@code nickname}(로그인) 또는 {@code visitor_no}(방문객, 클라이언트가 locale 접두사로 조립). {@code
 * visitor_tag} (LUT-705) = 방문객 세션의 공개 식별자 — 숨기기를 세션 기준으로 이어 가는 데 쓴다(로그인 유저는 null). {@code
 * country_code} (LUT-905) = 보낸 사람 닉네임 옆 국기 — 국기 표시를 켠 로그인 유저만 ISO alpha-2(방문객·숨김은 null). 이력 조회는
 * Redis 에 남은 값이 아니라 조회 때의 공개 국가로 다시 채운다(국기를 끄면 지난 메시지에서도 바로 빠진다).
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TowerChatMessage(
        String id,
        Long instanceId,
        Long occupantId,
        String userId,
        Integer visitorNo,
        String nickname,
        String content,
        Boolean masked,
        LocalDateTime sentAt,
        String visitorTag,
        String countryCode) {

    /** LUT-905 이전 모양 — 보낸 사람 국가 없음(null). 옛 이력 JSON·구 코드 호환용 */
    public TowerChatMessage(
            String id,
            Long instanceId,
            Long occupantId,
            String userId,
            Integer visitorNo,
            String nickname,
            String content,
            Boolean masked,
            LocalDateTime sentAt,
            String visitorTag) {
        this(
                id,
                instanceId,
                occupantId,
                userId,
                visitorNo,
                nickname,
                content,
                masked,
                sentAt,
                visitorTag,
                null);
    }

    /** LUT-905: 보낸 사람 공개 국가를 바꾼 사본 */
    public TowerChatMessage withCountryCode(String newCountryCode) {
        return new TowerChatMessage(
                id,
                instanceId,
                occupantId,
                userId,
                visitorNo,
                nickname,
                content,
                masked,
                sentAt,
                visitorTag,
                newCountryCode);
    }
}
