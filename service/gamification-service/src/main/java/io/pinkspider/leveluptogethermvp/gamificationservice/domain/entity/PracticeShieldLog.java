package io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity;

import io.pinkspider.global.domain.auditentity.CreatedAtEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

/**
 * LUT-924: 연속 실천 방어권이 쓰인 날 — 유저·날짜당 1행.
 *
 * <p>{@code user_stats} 는 이번 달에 쓴 수와 마지막으로 방어된 날만 갖는다. 월별 캘린더가 방어된 날을 표시하고, 그 날을 한 번만 알리려고 날짜별로
 * 남긴다.
 *
 * <p>행은 {@code ON CONFLICT DO NOTHING} 네이티브 쿼리로만 넣는다({@code
 * PracticeShieldLogRepository.insertIfAbsent}). {@code notifiedAt} 이 비어 있으면 알림 대기다.
 */
@Entity
@Getter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "practice_shield_log",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_practice_shield_log",
                        columnNames = {"user_id", "shield_date"}))
@Comment("연속 실천 방어권이 쓰인 날 (유저·날짜당 1행)")
public class PracticeShieldLog extends CreatedAtEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("ID")
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false)
    @Comment("방어권이 쓰인 유저 ID")
    private String userId;

    @NotNull
    @Column(name = "shield_date", nullable = false)
    @Comment("방어된 날 (유저 로컬 날짜)")
    private LocalDate shieldDate;

    @Column(name = "notified_at")
    @Comment("알림을 낸 시각(UTC) — 알리지 않고 닫은 행도 채운다. NULL = 알림 대기")
    private LocalDateTime notifiedAt;

    /** 알림을 냈거나(또는 때를 놓쳐 내지 않기로 하고) 대기를 끝낸다 */
    public void closeNotification(LocalDateTime at) {
        this.notifiedAt = at;
    }
}
