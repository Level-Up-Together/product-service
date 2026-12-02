package io.pinkspider.leveluptogethermvp.gamificationservice.stats.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserStats;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class UserStatsResponse {

    private String userId;
    private Integer totalMissionCompletions;
    private Integer totalMissionFullCompletions;
    private Integer totalGuildMissionCompletions;
    private Integer currentStreak;
    private Integer maxStreak;
    private LocalDate lastActivityDate;
    private Integer totalAchievementsCompleted;
    private Integer totalTitlesAcquired;
    private Long rankingPoints;
    private Integer maxCompletedMissionDuration;
    private Long totalLikesReceived;

    /** LUT-890: 좋아요를 누른 서로 다른 게시물·댓글 수 (추가 필드 — 구 클라이언트는 무시) */
    private Long totalLikesGiven;

    private Integer friendCount;

    public static UserStatsResponse from(UserStats stats) {
        return UserStatsResponse.builder()
                .userId(stats.getUserId())
                .totalMissionCompletions(stats.getTotalMissionCompletions())
                .totalMissionFullCompletions(stats.getTotalMissionFullCompletions())
                .totalGuildMissionCompletions(stats.getTotalGuildMissionCompletions())
                .currentStreak(stats.getCurrentStreak())
                .maxStreak(stats.getMaxStreak())
                .lastActivityDate(stats.getLastActivityDate())
                .totalAchievementsCompleted(stats.getTotalAchievementsCompleted())
                .totalTitlesAcquired(stats.getTotalTitlesAcquired())
                .rankingPoints(stats.getRankingPoints())
                .maxCompletedMissionDuration(stats.getMaxCompletedMissionDuration())
                .totalLikesReceived(stats.getTotalLikesReceived())
                .totalLikesGiven(stats.getTotalLikesGiven())
                .friendCount(stats.getFriendCount())
                .build();
    }
}
