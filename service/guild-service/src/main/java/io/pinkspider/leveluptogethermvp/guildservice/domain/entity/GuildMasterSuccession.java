package io.pinkspider.leveluptogethermvp.guildservice.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionCancelReason;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionReason;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionSelection;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildMasterSuccessionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

/**
 * LUT-969: 길드 마스터 자동 승계 기록.
 *
 * <p>두 가지 일을 한다. ① 오래 출석하지 않은 마스터에게 예고한 뒤 기한까지 기다리는 상태({@code NOTICED})를 들고 있는다 — 길드마다 많아야 한 행(DB 의
 * 부분 유니크 인덱스). ② 마스터가 실제로 넘어간 일({@code TRANSFERRED})과 예고를 거둔 일({@code CANCELED})을 이력으로 남긴다. 회원 탈퇴로
 * 넘어간 것은 예고 없이 바로 {@code TRANSFERRED} 행이 생긴다.
 */
@Entity
@Getter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "guild_master_succession",
        indexes = {@Index(name = "idx_guild_master_succession_guild", columnList = "guild_id, id")})
@Comment("길드 마스터 자동 승계 기록")
public class GuildMasterSuccession extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("기록 ID")
    private Long id;

    @NotNull
    @Column(name = "guild_id", nullable = false)
    @Comment("길드 ID")
    private Long guildId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 20)
    @Comment("까닭 (INACTIVE 오래 출석하지 않음 / WITHDRAWAL 회원 탈퇴)")
    private GuildMasterSuccessionReason reason;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Comment("상태 (NOTICED 예고함 / TRANSFERRED 넘김 / CANCELED 거둠)")
    private GuildMasterSuccessionStatus status;

    @NotNull
    @Column(name = "previous_master_id", nullable = false)
    @Comment("앞선 길드 마스터 (예고를 받은 사람)")
    private String previousMasterId;

    @Column(name = "new_master_id")
    @Comment("새 길드 마스터 (넘긴 뒤에 채운다)")
    private String newMasterId;

    @Column(name = "noticed_at")
    @Comment("예고한 시각 (UTC)")
    private LocalDateTime noticedAt;

    @Column(name = "due_at")
    @Comment("이 시각까지 마스터가 출석하지 않으면 넘긴다 (UTC)")
    private LocalDateTime dueAt;

    @Column(name = "transferred_at")
    @Comment("마스터를 넘긴 시각 (UTC)")
    private LocalDateTime transferredAt;

    @Column(name = "canceled_at")
    @Comment("예고를 거둔 시각 (UTC)")
    private LocalDateTime canceledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_reason", length = 30)
    @Comment("예고를 거둔 까닭")
    private GuildMasterSuccessionCancelReason cancelReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "selection", length = 20)
    @Comment("새 마스터를 고른 기준 (ACTIVITY 길드 미션 참여 / SENIORITY 가입 순)")
    private GuildMasterSuccessionSelection selection;

    @Column(name = "participation_count")
    @Comment("새 마스터의 최근 길드 미션 참여 횟수 (고를 때의 값)")
    private Long participationCount;

    @Column(name = "participation_exp")
    @Comment("새 마스터가 그 참여로 얻은 경험치 (고를 때의 값)")
    private Long participationExp;

    /** 오래 출석하지 않은 마스터에게 예고했다 */
    public static GuildMasterSuccession noticed(
            Long guildId, String masterId, LocalDateTime noticedAt, LocalDateTime dueAt) {
        return GuildMasterSuccession.builder()
                .guildId(guildId)
                .reason(GuildMasterSuccessionReason.INACTIVE)
                .status(GuildMasterSuccessionStatus.NOTICED)
                .previousMasterId(masterId)
                .noticedAt(noticedAt)
                .dueAt(dueAt)
                .build();
    }

    /** 회원 탈퇴로 예고 없이 바로 넘겼다 */
    public static GuildMasterSuccession transferredOnWithdrawal(
            Long guildId,
            String previousMasterId,
            String newMasterId,
            GuildMasterSuccessionSelection selection,
            long participationCount,
            long participationExp,
            LocalDateTime transferredAt) {
        return GuildMasterSuccession.builder()
                .guildId(guildId)
                .reason(GuildMasterSuccessionReason.WITHDRAWAL)
                .status(GuildMasterSuccessionStatus.TRANSFERRED)
                .previousMasterId(previousMasterId)
                .newMasterId(newMasterId)
                .selection(selection)
                .participationCount(participationCount)
                .participationExp(participationExp)
                .transferredAt(transferredAt)
                .build();
    }

    public boolean isNoticed() {
        return this.status == GuildMasterSuccessionStatus.NOTICED;
    }

    /** 예고한 대로 마스터를 넘겼다 */
    public void markTransferred(
            String newMasterId,
            GuildMasterSuccessionSelection selection,
            long participationCount,
            long participationExp,
            LocalDateTime transferredAt) {
        this.status = GuildMasterSuccessionStatus.TRANSFERRED;
        this.newMasterId = newMasterId;
        this.selection = selection;
        this.participationCount = participationCount;
        this.participationExp = participationExp;
        this.transferredAt = transferredAt;
    }

    /** 예고를 거뒀다 */
    public void cancel(GuildMasterSuccessionCancelReason cancelReason, LocalDateTime canceledAt) {
        this.status = GuildMasterSuccessionStatus.CANCELED;
        this.cancelReason = cancelReason;
        this.canceledAt = canceledAt;
    }
}
