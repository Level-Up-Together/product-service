package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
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
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Comment;

/**
 * 색 목록의 색 하나 — 유저가 아바타에 고를 수 있는 색(지금은 피부색). 종류마다 어드민이 순서대로 등록한다.
 *
 * <p>유저의 아바타는 색을 <b>행 ID</b> 로 가리킨다. 그래서 색을 고칠 때는 행을 그대로 두고 값만 바꾼다(그 색을 고른 유저의 아바타가 함께 바뀐다) — 지우고
 * 새로 만들지 않는다. 다른 표에 묶여 있지 않다(부위·그림과 관계가 없다).
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "avatar_palette",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_avatar_palette_type_color",
                        columnNames = {"palette_type", "color"}))
@Comment("아바타 색 목록")
public class AvatarPalette extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("색 ID")
    private Long id;

    /** 만든 뒤에는 바꾸지 않는다 */
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "palette_type", nullable = false, length = 20, updatable = false)
    @Comment("색 종류 (SKIN|HAIR|EYE)")
    private AvatarPaletteType paletteType;

    @NotNull
    @Column(name = "color", nullable = false, length = 7)
    @Comment("색 (#rrggbb 소문자)")
    private String color;

    @NotNull
    @Column(name = "sort_order", nullable = false)
    @Comment("보이는 순서 (종류 안에서, 0부터)")
    private Integer sortOrder;

    public AvatarPalette(AvatarPaletteType paletteType, String color, int sortOrder) {
        this.paletteType = paletteType;
        this.color = color;
        this.sortOrder = sortOrder;
    }

    public void changeColor(String color) {
        this.color = color;
    }

    public void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }
}
