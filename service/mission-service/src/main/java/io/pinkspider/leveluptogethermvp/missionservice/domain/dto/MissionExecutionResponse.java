package io.pinkspider.leveluptogethermvp.missionservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.DailyMissionInstance;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionExecution;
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

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class MissionExecutionResponse {

    private Long id;
    private Long participantId;
    private Long missionId;
    private String missionTitle;
    private String missionCategoryName;
    private MissionType missionType;

    /** QA-194: 길드 미션인 경우 길드명. 일반 미션이면 null. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String guildName;

    /** LUT-915: 길드 미션인 경우 길드 ID(미션 응답과 같은 문자열). 일반 미션이면 null. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String guildId;

    /**
     * LUT-915: 미션 이름({@code mission_title}) 번역 — {@code title} 만. 오늘 수행 목록·오늘 완료한 고정 미션 목록에서 <b>내가
     * 만들지 않은 미션</b>(길드 마스터가 만든 길드 미션 등)에만 싣는다. 완료 뒤 이름이 바뀐 고정 미션에는 없다.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private TranslationInfo translation;

    /**
     * LUT-915: 길드 이름({@code guild_name}) 번역 — 오늘의 미션 BFF 만 채운다({@link MissionResponse} 와 같은 규칙).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private TranslationInfo guildTranslation;

    private String userId;

    private LocalDate executionDate;

    private ExecutionStatus status;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    // 수행 시간 (분)
    private Integer durationMinutes;

    private Integer expEarned;
    private String note;

    /** 호환: 첫 장. QA-53 이후 imageUrls 의 0번 인덱스와 동일. */
    private String imageUrl;

    /** QA-53: 다중 이미지 (sort_order 순). null/미설정이면 JSON 응답에서 제외 (RestDocs 호환). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<String> imageUrls;

    private Boolean isSharedToFeed;

    // 연결된 피드의 공개범위 (피드 미생성 시 null)
    private String feedVisibility;

    // 자동 종료 여부 (2시간 초과 시 true, 프론트엔드에서 알림 모달 표시용)
    private Boolean isAutoCompleted;

    // SIMPLE 모드 일일 EXP 한도(10회) 도달로 EXP=0 처리됨 (프론트 안내 토스트용)
    private Boolean dailySimpleExpCapped;

    /** LUT-568: 이번 완료로 지급된 체크 일일 마일스톤 보너스 경험치. 미도달이면 응답에서 제외. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer milestoneBonusExp;

    /** LUT-568: 이번 완료로 도달한 마일스톤 수(3/5). 미도달이면 응답에서 제외. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer milestoneCount;

    /**
     * LUT-860: 이번 완료에서 누적 마이너스 경험치(취소한 미션 때문에 생긴 빚)를 갚느라 덜 받은 양. 실제로 받은 양은 {@code expEarned -
     * expDeducted}. 차감이 없으면 응답에서 제외.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer expDeducted;

    /**
     * 이번 완료로 레벨이 올랐는가 — <b>완료 응답에만</b> 싣는다(true·false). 이번 요청에서 준 경험치 전부(미션 경험치 + 일일 마일스톤 보너스)의 전후
     * 레벨로 판정하며, 판정할 수 없으면 false. 시작·조회 등 다른 응답에는 없다(구 서버 응답과 같다 = 레벨업 아님).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean leveledUp;

    /** {@code leveledUp} 이 true 일 때의 새 레벨 — 한 번에 두 레벨 이상 올랐으면 최종 레벨. 레벨업이 아니면 응답에서 제외. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer newLevel;

    private LocalDateTime createdAt;

    /** LUT-632: 탑 자리(층·자동 착석·응원 수) — 완료 응답에만, 탑에 앉지 않았으면 없음 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private TowerSeatResponse towerSeat;

    public static MissionExecutionResponse from(MissionExecution execution) {
        Integer durationMinutes = null;
        if (execution.getStartedAt() != null && execution.getCompletedAt() != null) {
            durationMinutes =
                    (int)
                            java.time.Duration.between(
                                            execution.getStartedAt(), execution.getCompletedAt())
                                    .toMinutes();
        }

        return MissionExecutionResponse.builder()
                .id(execution.getId())
                .participantId(execution.getParticipant().getId())
                .missionId(execution.getParticipant().getMission().getId())
                .missionTitle(execution.getParticipant().getMission().getTitle())
                .missionCategoryName(execution.getParticipant().getMission().getCategoryName())
                .missionType(execution.getParticipant().getMission().getType())
                .guildName(execution.getParticipant().getMission().getGuildName())
                .guildId(execution.getParticipant().getMission().getGuildId())
                .userId(execution.getParticipant().getUserId())
                .executionDate(execution.getExecutionDate())
                .status(execution.getStatus())
                .startedAt(execution.getStartedAt())
                .completedAt(execution.getCompletedAt())
                .durationMinutes(durationMinutes)
                .expEarned(execution.getExpEarned())
                .note(execution.getNote())
                .imageUrl(execution.getImageUrl())
                .isSharedToFeed(Boolean.TRUE.equals(execution.getIsSharedToFeed()))
                .isAutoCompleted(execution.getIsAutoCompleted())
                .createdAt(execution.getCreatedAt())
                .build();
    }

    /**
     * DailyMissionInstanceResponse를 MissionExecutionResponse로 변환 (하위 호환성).
     *
     * <p>고정 미션의 완료 결과는 이 변환을 거쳐 나간다 — 두 응답에 필드를 더하면 <b>여기에도</b> 넣는다. 빠뜨리면 오류 없이 값만 사라진다(탑 자리가 그렇게
     * 빠졌다). {@code MissionExecutionResponseTest} 가 두 응답에 같은 이름으로 있는 필드를 모두 옮기는지 본다.
     */
    public static MissionExecutionResponse fromDailyInstance(
            DailyMissionInstanceResponse instanceResponse) {
        return MissionExecutionResponse.builder()
                .id(instanceResponse.getId())
                .participantId(instanceResponse.getParticipantId())
                .missionId(instanceResponse.getMissionId())
                .missionTitle(instanceResponse.getMissionTitle())
                .missionCategoryName(instanceResponse.getMissionCategoryName())
                // QA-184: 길드미션 공개 옵션 노출 판단용 mission_type 전파
                .missionType(instanceResponse.getMissionType())
                .guildName(instanceResponse.getGuildName())
                .userId(instanceResponse.getUserId())
                .executionDate(instanceResponse.getInstanceDate())
                .status(instanceResponse.getStatus())
                .startedAt(instanceResponse.getStartedAt())
                .completedAt(instanceResponse.getCompletedAt())
                .durationMinutes(instanceResponse.getDurationMinutes())
                .expEarned(instanceResponse.getExpEarned())
                .note(instanceResponse.getNote())
                .imageUrl(instanceResponse.getImageUrl())
                .imageUrls(instanceResponse.getImageUrls())
                .isSharedToFeed(instanceResponse.getIsSharedToFeed())
                .dailySimpleExpCapped(instanceResponse.getDailySimpleExpCapped())
                .milestoneBonusExp(instanceResponse.getMilestoneBonusExp())
                .milestoneCount(instanceResponse.getMilestoneCount())
                .expDeducted(instanceResponse.getExpDeducted())
                .leveledUp(instanceResponse.getLeveledUp())
                .newLevel(instanceResponse.getNewLevel())
                .towerSeat(instanceResponse.getTowerSeat())
                .createdAt(instanceResponse.getCreatedAt())
                .build();
    }

    /**
     * DailyMissionInstance를 MissionExecutionResponse로 변환 고정 미션(pinned mission)의 일일 인스턴스를 동일한 응답
     * 포맷으로 변환
     */
    public static MissionExecutionResponse fromDailyMissionInstance(DailyMissionInstance instance) {
        return MissionExecutionResponse.builder()
                .id(instance.getId())
                .participantId(instance.getParticipant().getId())
                .missionId(instance.getParticipant().getMission().getId())
                .missionTitle(instance.getMissionTitle())
                .missionCategoryName(instance.getCategoryName())
                .missionType(instance.getParticipant().getMission().getType())
                .guildName(instance.getParticipant().getMission().getGuildName())
                .guildId(instance.getParticipant().getMission().getGuildId())
                .userId(instance.getParticipant().getUserId())
                .executionDate(instance.getInstanceDate())
                .status(instance.getStatus())
                .startedAt(instance.getStartedAt())
                .completedAt(instance.getCompletedAt())
                .durationMinutes(instance.getDurationMinutes())
                .expEarned(instance.getExpEarned())
                .note(instance.getNote())
                .imageUrl(instance.getImageUrl())
                .isSharedToFeed(Boolean.TRUE.equals(instance.getIsSharedToFeed()))
                .isAutoCompleted(instance.getIsAutoCompleted())
                .createdAt(instance.getCreatedAt())
                .build();
    }
}
