package io.pinkspider.leveluptogethermvp.chatservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildChatParticipant;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatParticipantResponse {

    @JsonProperty("user_id")
    private String userId;

    @JsonProperty("user_nickname")
    private String userNickname;

    /** LUT-905: 참여자 닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO alpha-2, 아니면 null */
    @Setter
    @JsonProperty("user_country_code")
    private String userCountryCode;

    @JsonProperty("joined_at")
    private LocalDateTime joinedAt;

    @JsonProperty("is_active")
    private Boolean isActive;

    public static ChatParticipantResponse from(GuildChatParticipant participant) {
        return ChatParticipantResponse.builder()
                .userId(participant.getUserId())
                .userNickname(participant.getUserNickname())
                .joinedAt(participant.getJoinedAt())
                .isActive(participant.getIsActive())
                .build();
    }
}
