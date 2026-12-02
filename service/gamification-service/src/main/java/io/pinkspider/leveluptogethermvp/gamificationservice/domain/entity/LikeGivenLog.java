package io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity;

import io.pinkspider.global.domain.auditentity.CreatedAtEntity;
import io.pinkspider.global.enums.LikeTargetType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

/**
 * LUT-890: 좋아요 주기 기록 — 유저가 좋아요를 누른 적 있는 대상(게시물·댓글), 대상당 1행.
 *
 * <p>업적 "좋아요 주기"는 이 표에 행이 <b>처음 생길 때만</b> {@code user_stats.total_likes_given} 을 +1 한다. 그래서 같은 대상을
 * 취소·재클릭해도 한 번만 세고, 취소해도 행을 지우지 않는다(수도 줄지 않는다). 게시물·댓글이 지워져도 그대로 둔다 — feed_db 와 FK 가 없다.
 *
 * <p>행은 {@code ON CONFLICT DO NOTHING} 네이티브 쿼리로만 넣는다({@code
 * LikeGivenLogRepository.insertIfAbsent}). 이 엔티티는 표 정의와 조회용이다.
 */
@Entity
@Getter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "like_given_log",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_like_given_log",
                        columnNames = {"user_id", "target_type", "target_id"}))
@Comment("좋아요 주기 기록 (대상당 1행)")
public class LikeGivenLog extends CreatedAtEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("ID")
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false)
    @Comment("좋아요를 누른 유저 ID")
    private String userId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    @Comment("대상 종류 — FEED(게시물) / COMMENT(댓글)")
    private LikeTargetType targetType;

    @NotNull
    @Column(name = "target_id", nullable = false)
    @Comment("게시물 ID 또는 댓글 ID")
    private Long targetId;
}
