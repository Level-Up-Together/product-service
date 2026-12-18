package io.pinkspider.leveluptogethermvp.missionservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.ExecutionStatus;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 고정 미션 일일 인스턴스 응답 DTO
 *
 * <p>MissionExecutionResponse와 호환되는 구조로 설계하여 기존 프론트엔드 코드 수정 최소화
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class DailyMissionInstanceResponse {

    private Long id;
    private Long participantId;
    private Long missionId;
    private String userId;

    // ============ 미션 정보 (스냅샷) ============

    private String missionTitle;
    private String missionDescription;
    private String missionCategoryName;
    // QA-184: 프론트에서 길드 공개 옵션 노출 여부 판단용 (mission_type)
    private MissionType missionType;

    /** QA-194: 길드 미션인 경우 길드명. 일반 미션이면 null. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String guildName;

    private Long categoryId;
    private Integer expPerCompletion;
    private Integer targetDurationMinutes;

    // ============ 수행 정보 ============

    private LocalDate instanceDate;

    private ExecutionStatus status;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    private Integer durationMinutes;
    private Integer expEarned;
    private Integer completionCount;
    private Integer totalExpEarned;
    private String note;

    /** 호환: 첫 장. QA-53 이후 imageUrls 의 0번 인덱스와 동일. */
    private String imageUrl;

    /** QA-53: 다중 이미지 (sort_order 순). null/미설정이면 JSON 응답에서 제외. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<String> imageUrls;

    // ============ 피드 연동 ============

    private Boolean isSharedToFeed;

    // ============ EXP 한도 안내 ============

    // SIMPLE 모드 일일 EXP 한도(10회) 도달로 EXP=0 처리됨 (프론트 안내 토스트용)
    private Boolean dailySimpleExpCapped;

    /** LUT-568: 이번 완료로 지급된 체크 일일 마일스톤 보너스 경험치. 미도달이면 응답에서 제외. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer milestoneBonusExp;

    /** LUT-860: 이번 완료에서 누적 마이너스 경험치를 갚느라 덜 받은 양. 차감이 없으면 응답에서 제외. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer expDeducted;

    /** LUT-632: 탑 자리(층·자동 착석·응원 수) — 완료 응답에만, 탑에 앉지 않았으면 없음 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private TowerSeatResponse towerSeat;

    /** LUT-568: 이번 완료로 도달한 마일스톤 수(3/5). 미도달이면 응답에서 제외. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer milestoneCount;

    /**
     * 이번 완료로 레벨이 올랐는가 — 완료 결과에만 채운다(true·false). {@link MissionExecutionResponse#getLeveledUp()} 과
     * 같다.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean leveledUp;

    /** {@code leveledUp} 이 true 일 때의 새 레벨(두 레벨 이상 올랐으면 최종 레벨). 레벨업이 아니면 제외. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer newLevel;

    // ============ 메타 정보 ============

    private LocalDateTime createdAt;

    private LocalDateTime modifiedAt;

    /** 엔티티를 응답 DTO로 변환 */
    public static DailyMissionInstanceResponse from(DailyMissionInstance instance) {
        return DailyMissionInstanceResponse.builder()
                .id(instance.getId())
                .participantId(instance.getParticipant().getId())
                .missionId(instance.getParticipant().getMission().getId())
                .userId(instance.getParticipant().getUserId())
                .missionTitle(instance.getMissionTitle())
                .missionDescription(instance.getMissionDescription())
                .missionCategoryName(instance.getCategoryName())
                .missionType(instance.getParticipant().getMission().getType())
                .guildName(instance.getParticipant().getMission().getGuildName())
                .categoryId(instance.getCategoryId())
                .expPerCompletion(instance.getExpPerCompletion())
                .targetDurationMinutes(instance.getTargetDurationMinutes())
                .instanceDate(instance.getInstanceDate())
                .status(instance.getStatus())
                .startedAt(instance.getStartedAt())
                .completedAt(instance.getCompletedAt())
                .durationMinutes(instance.getDurationMinutes())
                .expEarned(instance.getExpEarned())
                .completionCount(instance.getCompletionCount())
                .totalExpEarned(instance.getTotalExpEarned())
                .note(instance.getNote())
                .imageUrl(instance.getImageUrl())
                .isSharedToFeed(Boolean.TRUE.equals(instance.getIsSharedToFeed()))
                .createdAt(instance.getCreatedAt())
                .modifiedAt(instance.getModifiedAt())
                .build();
    }

    /** MissionExecutionResponse 호환 필드명으로 변환 (executionDate 필드를 instanceDate 대신 사용하는 경우) */
    public LocalDate getExecutionDate() {
        return this.instanceDate;
    }
}
