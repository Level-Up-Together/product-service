package io.pinkspider.leveluptogethermvp.userservice.friend.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.entity.Friendship;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.enums.FriendshipStatus;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class FriendResponse {
    private Long friendshipId;
    private String friendId;
    private String friendNickname;

    /** LUT-905: 친구(차단 목록이면 차단한 상대) 닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO alpha-2, 아니면 null */
    private String friendCountryCode;

    private String friendProfileImageUrl;
    private Integer friendLevel;

    /** 좌측 칭호 (형용사형). 기존 호환을 위해 friendTitle과 동일값 유지. */
    private String friendTitle;

    /** 좌측 칭호 (QA-93: 명시적으로 분리). */
    private String friendTitleLeft;

    /** 좌측 칭호 등급 (QA-114: 등급별 색상 적용용). 예: COMMON, UNCOMMON, RARE, EPIC, LEGENDARY */
    private String friendTitleLeftRarity;

    /** 우측 칭호 (QA-93). */
    private String friendTitleRight;

    /** 우측 칭호 등급 (QA-114). */
    private String friendTitleRightRarity;

    private FriendshipStatus status;
    private LocalDateTime friendsSince;
    private Boolean isOnline;

    // LUT-424: 장착 아이템 타입·희귀도 (썸네일 등급 표식용). 미장착이면 빈 배열.
    private List<EquippedItemRarityDto> equippedItemRarities;

    /**
     * LUT-1037: 친구(차단 목록이면 차단한 상대) 구독자 여부 (썸네일 테두리용) — 구독 권한(활성·체험·유예 기간)이 있으면 true. 조회 실패·미조회 경로는
     * false.
     */
    private Boolean friendIsSubscriber;

    /** simpleFrom 등 미설정 경로에서도 항상 배열 보장 */
    public List<EquippedItemRarityDto> getEquippedItemRarities() {
        return equippedItemRarities != null ? equippedItemRarities : List.of();
    }

    /** simpleFrom 등 미설정 경로에서도 항상 true/false (필드가 빠지지 않게) */
    public Boolean getFriendIsSubscriber() {
        return Boolean.TRUE.equals(friendIsSubscriber);
    }

    public static FriendResponse from(
            Friendship friendship,
            String currentUserId,
            String friendNickname,
            String friendCountryCode,
            String profileImageUrl,
            Integer level,
            String leftTitle,
            String leftTitleRarity,
            String rightTitle,
            String rightTitleRarity,
            List<EquippedItemRarityDto> equippedItemRarities,
            boolean friendIsSubscriber) {
        String friendId =
                friendship.getUserId().equals(currentUserId)
                        ? friendship.getFriendId()
                        : friendship.getUserId();

        return FriendResponse.builder()
                .friendshipId(friendship.getId())
                .friendId(friendId)
                .friendNickname(friendNickname)
                .friendCountryCode(friendCountryCode)
                .friendProfileImageUrl(profileImageUrl)
                .friendLevel(level)
                .friendTitle(leftTitle)
                .friendTitleLeft(leftTitle)
                .friendTitleLeftRarity(leftTitleRarity)
                .friendTitleRight(rightTitle)
                .friendTitleRightRarity(rightTitleRarity)
                .status(friendship.getStatus())
                .friendsSince(friendship.getAcceptedAt())
                .equippedItemRarities(
                        equippedItemRarities != null ? equippedItemRarities : List.of())
                .friendIsSubscriber(friendIsSubscriber)
                .build();
    }

    public static FriendResponse simpleFrom(Friendship friendship, String currentUserId) {
        String friendId =
                friendship.getUserId().equals(currentUserId)
                        ? friendship.getFriendId()
                        : friendship.getUserId();

        return FriendResponse.builder()
                .friendshipId(friendship.getId())
                .friendId(friendId)
                .status(friendship.getStatus())
                .friendsSince(friendship.getAcceptedAt())
                .build();
    }
}
