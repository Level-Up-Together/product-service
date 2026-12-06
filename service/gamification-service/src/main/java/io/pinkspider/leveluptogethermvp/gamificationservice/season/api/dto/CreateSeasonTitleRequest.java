package io.pinkspider.leveluptogethermvp.gamificationservice.season.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@JsonNaming(SnakeCaseStrategy.class)
public record CreateSeasonTitleRequest(
        @NotBlank String name,
        String nameEn,
        String nameAr,
        String nameJa,
        String nameZh,
        String description,
        @NotNull TitleRarity rarity,
        @NotNull TitlePosition positionType,
        String iconUrl,
        String seasonName,
        String rankRange) {}
