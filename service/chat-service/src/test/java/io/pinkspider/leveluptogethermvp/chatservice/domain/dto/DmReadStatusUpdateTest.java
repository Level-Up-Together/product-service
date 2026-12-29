package io.pinkspider.leveluptogethermvp.chatservice.domain.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DmReadStatusUpdateTest {

    @Test
    @DisplayName("LUT-1044: 읽음 신호는 전역 설정이 없는 ObjectMapper 로도 snake_case 로 나간다")
    void serializesAsSnakeCase() throws Exception {
        // given: 이름 규칙을 주지 않은 기본 ObjectMapper
        ObjectMapper plain = new ObjectMapper();

        // when
        JsonNode json =
                plain.readTree(plain.writeValueAsString(new DmReadStatusUpdate(7L, "user-bbb")));

        // then: 웹(dm-websocket.ts)이 읽는 이름 그대로
        assertThat(json.get("conversation_id").asLong()).isEqualTo(7L);
        assertThat(json.get("read_by_user_id").asText()).isEqualTo("user-bbb");
        assertThat(json.size()).isEqualTo(2);
    }
}
