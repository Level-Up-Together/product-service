package io.pinkspider.leveluptogethermvp.userservice.friend.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.entity.Friendship;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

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
