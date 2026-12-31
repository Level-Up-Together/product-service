package io.pinkspider.leveluptogethermvp.chatservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildDirectConversation;
import java.time.LocalDateTime;
import java.util.List;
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
public class DirectConversationResponse {

    private Long id;

    @JsonProperty("guild_id")
    private Long guildId;

    @JsonProperty("other_user_id")
    private String otherUserId;

    @JsonProperty("other_user_nickname")
    private String otherUserNickname;

    /** LUT-905: 대화 상대 닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO alpha-2, 아니면 null */
    @JsonProperty("other_user_country_code")
    private String otherUserCountryCode;

    @JsonProperty("other_user_profile_image")
    private String otherUserProfileImage;

    @JsonProperty("last_message")
    private String lastMessage;

    @JsonProperty("last_message_at")
    private LocalDateTime lastMessageAt;

    @JsonProperty("unread_count")
    private Integer unreadCount;

    @JsonProperty("created_at")
    private LocalDateTime createdAt;

    // LUT-443: DM 썸네일 등급 스파크용 — 상대방 칭호 등급 (미장착 시 null)
    @JsonProperty("other_user_left_title_rarity")
    private TitleRarity otherUserLeftTitleRarity;

    @JsonProperty("other_user_right_title_rarity")
    private TitleRarity otherUserRightTitleRarity;

    /** LUT-443: 상대방 장착 아이템 희귀도 (LUT-424 패턴, 미장착 시 빈 배열) */
    @Builder.Default
    @JsonProperty("other_user_equipped_item_rarities")
    private List<EquippedItemRarityDto> otherUserEquippedItemRarities = List.of();

    /** LUT-1037: 상대방 구독자 여부 (썸네일 테두리용) — 구독 권한(활성·체험·유예 기간)이 있으면 true, 조회 실패 시 false */
    @Builder.Default
    @JsonProperty("other_user_is_subscriber")
    private Boolean otherUserIsSubscriber = false;

    public static DirectConversationResponse from(
            GuildDirectConversation conversation,
            String currentUserId,
            String otherUserNickname,
            String otherUserProfileImage,
            int unreadCount) {
        return DirectConversationResponse.builder()
                .id(conversation.getId())
                .guildId(conversation.getGuildId())
                .otherUserId(conversation.getOtherUserId(currentUserId))
                .otherUserNickname(otherUserNickname)
                .otherUserProfileImage(otherUserProfileImage)
                .lastMessage(conversation.getLastMessageContent())
                .lastMessageAt(conversation.getLastMessageAt())
                .unreadCount(unreadCount)
                .createdAt(conversation.getCreatedAt())
                .build();
    }
}
