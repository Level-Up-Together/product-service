package io.pinkspider.leveluptogethermvp.userservice.friend.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.entity.Friendship;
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
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class FriendRequestResponse {
    private Long id;
    private String requesterId;
    private String requesterNickname;

    /** LUT-905: 요청한 사람 닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO alpha-2, 아니면 null(보낸 요청 목록은 닉네임처럼 비어 있다) */
    private String requesterCountryCode;

    private String requesterProfileImageUrl;
    private Integer requesterLevel;
    private String message;
    private LocalDateTime requestedAt;

    /**
     * LUT-938: 받은 요청 목록에서만 — 다른 사람이 쓴 메시지를 읽는 사람 언어로 번역한 결과(번역하지 않았으면 필드가 없다). 보낸 요청 목록은 내가 쓴 글이라
     * 원문이다.
     */
    @Setter
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private TranslationInfo translation;

    public static FriendRequestResponse from(
            Friendship friendship,
            String requesterNickname,
            String requesterCountryCode,
            String profileImageUrl,
            Integer level) {
        return FriendRequestResponse.builder()
                .id(friendship.getId())
                .requesterId(friendship.getUserId())
                .requesterNickname(requesterNickname)
                .requesterCountryCode(requesterCountryCode)
                .requesterProfileImageUrl(profileImageUrl)
                .requesterLevel(level)
                .message(friendship.getMessage())
                .requestedAt(friendship.getRequestedAt())
                .build();
    }

    public static FriendRequestResponse simpleFrom(Friendship friendship) {
        return FriendRequestResponse.builder()
                .id(friendship.getId())
                .requesterId(friendship.getUserId())
                .message(friendship.getMessage())
                .requestedAt(friendship.getRequestedAt())
                .build();
    }
}
