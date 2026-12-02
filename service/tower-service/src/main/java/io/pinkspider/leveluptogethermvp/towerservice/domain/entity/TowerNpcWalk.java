package io.pinkspider.leveluptogethermvp.towerservice.domain.entity;

import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerNpcWalkArtFacing;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerNpcWalkRangeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * LUT-879: NPC 산책 설정 — 켠 NPC 만 걷는다(기본 꺼짐). 범위는 집 위치(NPC 자리) 반경 또는 칠한 영역 마스크, 속도는 배경 px/초, 쉬는 시간은 한
 * 번 걷고 서 있는 시간(초, 최소~최대 사이에서 웹이 고른다), 그림이 보는 쪽은 웹이 반대쪽으로 걸을 때만 뒤집는 기준이다.
 *
 * <p>{@code walk_enabled} 만 NOT NULL 이고 나머지는 NULL 일 수 있다 — LUT-879 이전 NPC 는 설정을 저장한 적이 없어 NULL 로
 * 남고, 읽을 때 기본값으로 채운다({@code TowerNpcWalkDto.from}). 저장할 때는 늘 값을 다 채운다.
 */
@Embeddable
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class TowerNpcWalk {

    public static final int MIN_RADIUS = 20;
    public static final int MAX_RADIUS = 400;
    public static final int DEFAULT_RADIUS = 90;

    public static final int MIN_SPEED = 5;
    public static final int MAX_SPEED = 150;
    public static final int DEFAULT_SPEED = 30;

    public static final int MIN_REST_MIN_SECONDS = 0;
    public static final int MAX_REST_MIN_SECONDS = 60;
    public static final int DEFAULT_REST_MIN_SECONDS = 4;

    public static final int MIN_REST_MAX_SECONDS = 1;
    public static final int MAX_REST_MAX_SECONDS = 120;
    public static final int DEFAULT_REST_MAX_SECONDS = 10;

    @Column(name = "walk_enabled", nullable = false)
    @Builder.Default
    private Boolean enabled = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "walk_range_type", length = 10)
    private TowerNpcWalkRangeType rangeType;

    /** 집 위치(NPC 자리) 반경 — 배경 원본 px 20~400 */
    @Column(name = "walk_radius")
    private Integer radius;

    /** 범위가 MASK 일 때 돌아다닐 영역 마스크 PNG (층 이미지 업로드 kind=MASK) */
    @Column(name = "walk_mask_url", length = 500)
    private String maskUrl;

    /** 걷는 속도 — 배경 px/초 5~150 */
    @Column(name = "walk_speed")
    private Integer speed;

    @Column(name = "walk_rest_min_seconds")
    private Integer restMinSeconds;

    @Column(name = "walk_rest_max_seconds")
    private Integer restMaxSeconds;

    @Enumerated(EnumType.STRING)
    @Column(name = "walk_art_facing", length = 10)
    private TowerNpcWalkArtFacing artFacing;

    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    /** 꺼짐 + 기본값 — 등록 때 설정을 넘기지 않은 NPC */
    public static TowerNpcWalk disabled() {
        return TowerNpcWalk.builder()
                .enabled(false)
                .rangeType(TowerNpcWalkRangeType.RADIUS)
                .radius(DEFAULT_RADIUS)
                .speed(DEFAULT_SPEED)
                .restMinSeconds(DEFAULT_REST_MIN_SECONDS)
                .restMaxSeconds(DEFAULT_REST_MAX_SECONDS)
                .artFacing(TowerNpcWalkArtFacing.LEFT)
                .build();
    }
}
