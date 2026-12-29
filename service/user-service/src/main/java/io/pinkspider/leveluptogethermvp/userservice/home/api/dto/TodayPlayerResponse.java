package io.pinkspider.leveluptogethermvp.userservice.home.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import java.util.List;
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
public class TodayPlayerResponse {

    private String userId;
    private String nickname;

    /** LUT-905: 닉네임 옆 국기 — 국기 표시를 켠 유저만 ISO alpha-2, 아니면 null */
    private String countryCode;

    private String profileImageUrl;
    private Integer level;
    private String title;
    private TitleRarity titleRarity;
    private String titleColorCode;
    private String leftTitle;
    private TitleRarity leftTitleRarity;
    private String leftTitleColorCode;
    private String rightTitle;
    private TitleRarity rightTitleRarity;
    private String rightTitleColorCode;
    private Long earnedExp;
    private Integer rank;

    // LUT-424: 장착 아이템 타입·희귀도 (썸네일 등급 표식용). 미장착이면 빈 배열.
    private List<EquippedItemRarityDto> equippedItemRarities;

    /**
     * LUT-1037: 구독자 여부 (썸네일 테두리용) — 구독 권한(활성·체험·유예 기간)이 있으면 true. 목록을 만든 뒤 한 번에 채우고(조회 실패 시 false),
     * 응답과 함께 캐시(todayPlayers*)에 들어간다.
     */
    @Setter private Boolean isSubscriber;

    /** 구버전 Redis 캐시(todayPlayers*) 역직렬화 시 필드 부재 → null 방지 (항상 배열 보장) */
    public List<EquippedItemRarityDto> getEquippedItemRarities() {
        return equippedItemRarities != null ? equippedItemRarities : List.of();
    }

    /** 구버전 Redis 캐시(todayPlayers*) 역직렬화 시 필드 부재 → null 방지 (항상 true/false) */
    public Boolean getIsSubscriber() {
        return Boolean.TRUE.equals(isSubscriber);
    }

    public static TodayPlayerResponse of(
            String userId,
            String nickname,
            String profileImageUrl,
            Integer level,
            String title,
            TitleRarity titleRarity,
            String titleColorCode,
            String leftTitle,
            TitleRarity leftTitleRarity,
            String leftTitleColorCode,
            String rightTitle,
            TitleRarity rightTitleRarity,
            String rightTitleColorCode,
            Long earnedExp,
            Integer rank,
            List<EquippedItemRarityDto> equippedItemRarities) {
        return of(
                userId,
                nickname,
                profileImageUrl,
                level,
                title,
                titleRarity,
                titleColorCode,
                leftTitle,
                leftTitleRarity,
                leftTitleColorCode,
                rightTitle,
                rightTitleRarity,
                rightTitleColorCode,
                earnedExp,
                rank,
                equippedItemRarities,
                null);
    }

    /** LUT-905: 공개 국가(국기 표시를 켠 유저만, 아니면 null)까지 */
    public static TodayPlayerResponse of(
            String userId,
            String nickname,
            String profileImageUrl,
            Integer level,
            String title,
            TitleRarity titleRarity,
            String titleColorCode,
            String leftTitle,
            TitleRarity leftTitleRarity,
            String leftTitleColorCode,
            String rightTitle,
            TitleRarity rightTitleRarity,
            String rightTitleColorCode,
            Long earnedExp,
            Integer rank,
            List<EquippedItemRarityDto> equippedItemRarities,
            String countryCode) {
        return TodayPlayerResponse.builder()
                .userId(userId)
                .nickname(nickname)
                .countryCode(countryCode)
                .profileImageUrl(profileImageUrl)
                .level(level)
                .title(title)
                .titleRarity(titleRarity)
                .titleColorCode(titleColorCode)
                .leftTitle(leftTitle)
                .leftTitleRarity(leftTitleRarity)
                .leftTitleColorCode(leftTitleColorCode)
                .rightTitle(rightTitle)
                .rightTitleRarity(rightTitleRarity)
                .rightTitleColorCode(rightTitleColorCode)
                .earnedExp(earnedExp)
                .rank(rank)
                .equippedItemRarities(
                        equippedItemRarities != null ? equippedItemRarities : List.of())
                .build();
    }
}
