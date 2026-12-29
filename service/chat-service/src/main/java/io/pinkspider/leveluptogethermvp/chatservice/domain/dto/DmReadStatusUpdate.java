package io.pinkspider.leveluptogethermvp.chatservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

// 개인 대화 읽음 신호 (/user/queue/dm/read) — 메시지를 보낸 사람에게 "상대가 읽었다"를 알린다.
// 프론트(dm-websocket.ts)는 conversation_id/read_by_user_id(snake_case)로 읽는다 —
// 전역 ObjectMapper 설정에 기대지 않도록 어노테이션으로 고정한다 (단체 채팅 ReadStatusUpdate 와 같은 이유, LUT-395)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record DmReadStatusUpdate(Long conversationId, String readByUserId) {}
