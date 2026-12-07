package io.pinkspider.leveluptogethermvp.chatservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildDirectMessage;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DirectMessageResponse {

    private Long id;

    @JsonProperty("conversation_id")
    private Long conversationId;

    @JsonProperty("sender_id")
    private String senderId;

    @JsonProperty("sender_nickname")
    private String senderNickname;

    /**
     * LUT-905: 보낸 사람 닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO alpha-2, 아니면 null. 메시지 표에 저장하지 않고 응답을 만들 때 읽는다.
     */
    @JsonProperty("sender_country_code")
    private String senderCountryCode;

    private String content;

    @JsonProperty("image_url")
    private String imageUrl;

    @JsonProperty("is_read")
    private Boolean isRead;

    @JsonProperty("read_at")
    private LocalDateTime readAt;

    @JsonProperty("created_at")
    private LocalDateTime createdAt;

    public static DirectMessageResponse from(GuildDirectMessage message) {
        return DirectMessageResponse.builder()
                .id(message.getId())
                .conversationId(message.getConversation().getId())
                .senderId(message.getSenderId())
                .senderNickname(message.getSenderNickname())
                .content(message.getContent())
                .imageUrl(message.getImageUrl())
                .isRead(message.getIsRead())
                .readAt(message.getReadAt())
                .createdAt(message.getCreatedAt())
                .build();
    }
}
