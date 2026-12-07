package io.pinkspider.leveluptogethermvp.metaservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class MissionCategoryCreateRequest {

    @NotBlank(message = "카테고리 이름은 필수입니다.")
    @Size(max = 50, message = "카테고리 이름은 50자 이하여야 합니다.")
    private String name;

    @Size(max = 50, message = "카테고리 이름(영어)은 50자 이하여야 합니다.")
    private String nameEn;

    @Size(max = 50, message = "카테고리 이름(아랍어)은 50자 이하여야 합니다.")
    private String nameAr;

    @Size(max = 50, message = "카테고리 이름(일본어)은 50자 이하여야 합니다.")
    private String nameJa;

    @Size(max = 50, message = "카테고리 이름(중국어(간체))은 50자 이하여야 합니다.")
    private String nameZh;

    @Size(max = 200, message = "카테고리 설명은 200자 이하여야 합니다.")
    private String description;

    @Size(max = 200, message = "카테고리 설명(영어)은 200자 이하여야 합니다.")
    private String descriptionEn;

    @Size(max = 200, message = "카테고리 설명(아랍어)은 200자 이하여야 합니다.")
    private String descriptionAr;

    @Size(max = 200, message = "카테고리 설명(일본어)은 200자 이하여야 합니다.")
    private String descriptionJa;

    @Size(max = 200, message = "카테고리 설명(중국어(간체))은 200자 이하여야 합니다.")
    private String descriptionZh;

    @Size(max = 50, message = "아이콘은 50자 이하여야 합니다.")
    private String icon;

    private Integer displayOrder;
}
