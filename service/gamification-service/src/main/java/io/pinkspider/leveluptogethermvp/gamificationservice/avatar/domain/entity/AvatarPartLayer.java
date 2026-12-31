package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Comment;

/**
 * 아바타 아이템의 그림 한 장. 한 아이템은 (성별, 방향, 겹치는 자리)마다 그림을 한 장 가진다. 그림은 캔버스 전체 크기의 투명 PNG 라 자리 값이 따로 없다 — 같은
 * 캔버스를 포개면 맞는다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "avatar_part_layer",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_avatar_part_layer",
                        columnNames = {"part_id", "gender", "direction", "layer_position"}))
@Comment("아바타 아이템의 그림")
public class AvatarPartLayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("그림 ID")
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "part_id", nullable = false)
    @Comment("아바타 아이템 ID")
    private AvatarPart part;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false, length = 10)
    @Comment("성별 (MALE|FEMALE|UNISEX)")
    private AvatarGender gender;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 10)
    @Comment("방향 (FRONT|SIDE)")
    private AvatarDirection direction;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "layer_position", nullable = false, length = 30)
    @Comment("겹치는 자리")
    private AvatarLayerPosition layerPosition;

    @NotNull
    @Column(name = "image_url", nullable = false, length = 500)
    @Comment("그림 URL (그림 올리기 API 가 발급한 주소)")
    private String imageUrl;

    AvatarPartLayer(
            AvatarPart part,
            AvatarGender gender,
            AvatarDirection direction,
            AvatarLayerPosition layerPosition,
            String imageUrl) {
        this.part = part;
        this.gender = gender;
        this.direction = direction;
        this.layerPosition = layerPosition;
        this.imageUrl = imageUrl;
    }

    void changeImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    boolean hasKey(
            AvatarGender gender, AvatarDirection direction, AvatarLayerPosition layerPosition) {
        return this.gender == gender
                && this.direction == direction
                && this.layerPosition == layerPosition;
    }
}
