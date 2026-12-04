package io.pinkspider.leveluptogethermvp.gamificationservice.season.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import java.util.List;

/** LUT-905: {@code countryCode} = 닉네임 옆 국기용 공개 국가(국기 표시를 켠 유저만, 아니면 null) */
@JsonNaming(SnakeCaseStrategy.class)
public record SeasonMvpPlayerResponse(
        String userId,
        String nickname,
        String profileImageUrl,
        Integer level,
        String title,
        TitleRarity titleRarity,
        String leftTitle,
        TitleRarity leftTitleRarity,
        String rightTitle,
        TitleRarity rightTitleRarity,
        Long seasonExp,
        Integer rank,
        List<EquippedItemRarityDto> equippedItemRarities,
        String countryCode) {

    /** LUT-905 이전 모양 — 공개 국가 없음(null). 구 코드·구 캐시 호환용 */
    public SeasonMvpPlayerResponse(
            String userId,
            String nickname,
            String profileImageUrl,
            Integer level,
            String title,
            TitleRarity titleRarity,
            String leftTitle,
            TitleRarity leftTitleRarity,
            String rightTitle,
            TitleRarity rightTitleRarity,
            Long seasonExp,
            Integer rank,
            List<EquippedItemRarityDto> equippedItemRarities) {
        this(
                userId,
                nickname,
                profileImageUrl,
                level,
                title,
                titleRarity,
                leftTitle,
                leftTitleRarity,
                rightTitle,
                rightTitleRarity,
                seasonExp,
                rank,
                equippedItemRarities,
                null);
    }

    public static SeasonMvpPlayerResponse of(
            String userId,
            String nickname,
            String profileImageUrl,
            Integer level,
            String title,
            TitleRarity titleRarity,
            String leftTitle,
            TitleRarity leftTitleRarity,
            String rightTitle,
            TitleRarity rightTitleRarity,
            Long seasonExp,
            Integer rank,
            List<EquippedItemRarityDto> equippedItemRarities) {
        return new SeasonMvpPlayerResponse(
                userId,
                nickname,
                profileImageUrl,
                level,
                title,
                titleRarity,
                leftTitle,
                leftTitleRarity,
                rightTitle,
                rightTitleRarity,
                seasonExp,
                rank,
                equippedItemRarities != null ? equippedItemRarities : List.of(),
                null);
    }

    /** LUT-905: 닉네임 옆 국기 — 국기 표시를 켠 유저만 공개 국가(ISO alpha-2), 아니면 null */
    public SeasonMvpPlayerResponse withCountryCode(String countryCode) {
        return new SeasonMvpPlayerResponse(
                userId,
                nickname,
                profileImageUrl,
                level,
                title,
                titleRarity,
                leftTitle,
                leftTitleRarity,
                rightTitle,
                rightTitleRarity,
                seasonExp,
                rank,
                equippedItemRarities,
                countryCode);
    }
}
