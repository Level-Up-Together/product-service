package io.pinkspider.leveluptogethermvp.guildservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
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
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class GuildResponse {

    private Long id;
    private String name;
    private String description;
    private GuildVisibility visibility;
    private GuildJoinType joinType;
    private String masterId;
    private Integer maxMembers;
    private Integer currentMemberCount;
    private String imageUrl;
    private Integer currentLevel;
    private Integer currentExp;
    private Integer totalExp;
    // LUT-483: 누적 활동 포인트 — 길드 랭킹·레벨의 기준값 (EXP 는 표기용으로 유지)
    private Integer totalPoint;
    private Integer currentPoint;
    private Long categoryId;
    private String categoryName;
    private String categoryIcon;
    private String baseAddress;
    private Double baseLatitude;
    private Double baseLongitude;
    private LocalDateTime createdAt;

    // 신고 처리중 여부
    private Boolean isUnderReview;

    // 가입 신청 대기중 여부 (현재 로그인한 사용자 기준)
    private Boolean isPendingJoinRequest;

    /**
     * LUT-853: 길드 홈 목록(나의 길드·추천 길드)에서만 채운다 — 방금(기본 30분) 단체채팅에 사람이 쓴 대화가 있었는가. 카드의 '메시지' 표시용. 다른 응답은
     * null 이라 직렬화하지 않는다.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean recentChat;

    /**
     * LUT-853: 길드 홈 목록에서만 채운다 — 방금(기본 30분) 길드원이 길드 미션을 시작했거나 완료했는가. 카드의 '미션' 표시용(둘 다 true 면 화면은
     * '미션' 하나만 보인다).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean recentMission;

    /**
     * LUT-894: 읽는 사람 언어(Accept-Language)로 번역한 이름({@code title})·소개({@code content}) — 피드와 같은 모양.
     * 상세·목록 조회 응답에서만 채우고(내가 마스터인 길드는 원문 = {@code is_translated: false}), 생성·수정 응답 등 다른 응답은 null 이라
     * 직렬화하지 않는다.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private TranslationInfo translation;

    public static GuildResponse from(Guild guild) {
        return GuildResponse.builder()
                .id(guild.getId())
                .name(guild.getName())
                .description(guild.getDescription())
                .visibility(guild.getVisibility())
                .joinType(guild.getJoinType())
                .masterId(guild.getMasterId())
                .maxMembers(guild.getMaxMembers())
                .imageUrl(guild.getImageUrl())
                .currentLevel(guild.getCurrentLevel())
                .currentExp(guild.getCurrentExp())
                .totalExp(guild.getTotalExp())
                .totalPoint(guild.getTotalPoint())
                .currentPoint(guild.getCurrentPoint())
                .categoryId(guild.getCategoryId())
                .baseAddress(guild.getBaseAddress())
                .baseLatitude(guild.getBaseLatitude())
                .baseLongitude(guild.getBaseLongitude())
                .createdAt(guild.getCreatedAt())
                .build();
    }

    public static GuildResponse from(Guild guild, int memberCount) {
        return GuildResponse.builder()
                .id(guild.getId())
                .name(guild.getName())
                .description(guild.getDescription())
                .visibility(guild.getVisibility())
                .joinType(guild.getJoinType())
                .masterId(guild.getMasterId())
                .maxMembers(guild.getMaxMembers())
                .currentMemberCount(memberCount)
                .imageUrl(guild.getImageUrl())
                .currentLevel(guild.getCurrentLevel())
                .currentExp(guild.getCurrentExp())
                .totalExp(guild.getTotalExp())
                .totalPoint(guild.getTotalPoint())
                .currentPoint(guild.getCurrentPoint())
                .categoryId(guild.getCategoryId())
                .baseAddress(guild.getBaseAddress())
                .baseLatitude(guild.getBaseLatitude())
                .baseLongitude(guild.getBaseLongitude())
                .createdAt(guild.getCreatedAt())
                .build();
    }

    public static GuildResponse from(
            Guild guild, int memberCount, String categoryName, String categoryIcon) {
        return GuildResponse.builder()
                .id(guild.getId())
                .name(guild.getName())
                .description(guild.getDescription())
                .visibility(guild.getVisibility())
                .joinType(guild.getJoinType())
                .masterId(guild.getMasterId())
                .maxMembers(guild.getMaxMembers())
                .currentMemberCount(memberCount)
                .imageUrl(guild.getImageUrl())
                .currentLevel(guild.getCurrentLevel())
                .currentExp(guild.getCurrentExp())
                .totalExp(guild.getTotalExp())
                .totalPoint(guild.getTotalPoint())
                .currentPoint(guild.getCurrentPoint())
                .categoryId(guild.getCategoryId())
                .categoryName(categoryName)
                .categoryIcon(categoryIcon)
                .baseAddress(guild.getBaseAddress())
                .baseLatitude(guild.getBaseLatitude())
                .baseLongitude(guild.getBaseLongitude())
                .createdAt(guild.getCreatedAt())
                .build();
    }
}
