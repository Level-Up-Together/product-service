package io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.global.enums.ExpSourceType;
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
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "experience_history",
        indexes = {
            @Index(name = "idx_exp_history_created_at", columnList = "created_at"),
            @Index(
                    name = "idx_exp_history_category_created",
                    columnList = "category_name, created_at"),
            @Index(name = "idx_exp_history_user_created", columnList = "user_id, created_at"),
            // 운영은 Flyway 가 NULL 을 뺀 부분 유니크 인덱스로 만든다(같은 이름). 테스트(H2)는 이 선언으로 만든다 — 두 DB 모두 NULL 은
            // 여러 행에 있어도 된다.
            @Index(
                    name = "uk_exp_history_idempotency_key",
                    columnList = "idempotency_key",
                    unique = true)
        })
@Comment("경험치 획득 이력")
public class ExperienceHistory extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("ID")
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false)
    @Comment("사용자 ID")
    private String userId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    @Comment("획득 유형")
    private ExpSourceType sourceType;

    @Column(name = "source_id")
    @Comment("출처 ID (미션 ID 등)")
    private Long sourceId;

    @NotNull
    @Column(name = "exp_amount", nullable = false)
    @Comment("획득 경험치")
    private Integer expAmount;

    @Column(name = "description", length = 500)
    @Comment("설명")
    private String description;

    @Column(name = "category_name", length = 50)
    @Comment("카테고리명 (미션 카테고리)")
    private String categoryName;

    @Column(name = "level_before")
    @Comment("획득 전 레벨")
    private Integer levelBefore;

    @Column(name = "level_after")
    @Comment("획득 후 레벨")
    private Integer levelAfter;

    /**
     * 이 지급에서 누적 마이너스 경험치를 갚느라 덜 받은 양. 이 칸이 생기기 전의 행과 지급이 아닌 행은 NULL.
     *
     * <p>이 엔티티는 내 경험치 이력 API({@code GET /api/v1/users/experience/me/history})의 응답으로 그대로 나간다. 이 칸과
     * 멱등 키는 서버 안에서만 쓰는 값이라 응답에 싣지 않는다({@code @JsonIgnore}) — 응답 모양은 예전 그대로다.
     */
    @JsonIgnore
    @Column(name = "exp_deducted")
    @Comment("이 지급에서 갚은 누적 마이너스 경험치")
    private Integer expDeducted;

    /**
     * 같은 지급인지 알아보는 값(예: MISSION_COMPLETE:E123). 키가 있는 지급은 한 번만 반영된다. 지급을 되돌리면 "사용 끝" 값(키 뒤에 :R{행
     * ID})으로 바뀌어 같은 키로 다시 지급할 수 있다. 키 없는 지급은 NULL.
     */
    @JsonIgnore
    @Column(name = "idempotency_key", length = 150)
    @Comment("멱등 키 — 같은 지급을 한 번만 반영한다")
    private String idempotencyKey;
}
