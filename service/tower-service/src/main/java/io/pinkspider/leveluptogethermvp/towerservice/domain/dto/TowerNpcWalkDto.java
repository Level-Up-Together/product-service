package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpcWalk;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerNpcWalkArtFacing;
import io.pinkspider.leveluptogethermvp.towerservice.domain.enums.TowerNpcWalkRangeType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * LUT-879: NPC 산책 설정 — 어드민 요청·응답, 입장 스냅샷 공용. 켠 NPC 만 걷는다.
 *
 * <p>{@code enabled} = 산책 켬(비우면 false) · {@code range_type} = RADIUS(집 위치 반경, 비우면 이것) / MASK(칠한 영역
 * 마스크) · {@code radius} = 집 위치(NPC 자리) 반경(배경 원본 px 20~400, 비우면 90) · {@code mask_url} = MASK 일 때
 * 돌아다닐 영역 마스크 PNG(층 이미지 업로드 {@code kind=MASK}, 배경과 같은 비율 — 다르면 150420, 못 읽으면 150109) · {@code
 * speed} = 걷는 속도(배경 px/초 5~150, 비우면 30) · {@code rest_min_seconds}(0~60, 비우면 4)·{@code
 * rest_max_seconds}(1~120, 비우면 10) = 한 번 걷고 쉬는 시간, 최소 ≤ 최대 · {@code art_facing} = 설정한 그림(뒤집기 반영 후)이
 * 보는 쪽 LEFT(비우면 이것) / RIGHT.
 *
 * <p>수정 요청에서 {@code walk} 가 없으면 그대로(구 어드민 호환), 있으면 통째로 바꾼다(빠진 값은 기본값). 켜진 설정에서 MASK 인데 마스크가 없거나 쉬는
 * 시간 최소 &gt; 최대면 150419. 꺼진 설정은 값만 저장한다(다시 켤 때 검사). 어드민 응답은 늘 채워서 주고(저장한 적 없으면 기본값 + {@code
 * enabled:false}), 입장 스냅샷은 켜져 있을 때만 준다(꺼져 있으면 null = 걷지 않음).
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TowerNpcWalkDto(
        Boolean enabled,
        TowerNpcWalkRangeType rangeType,
        @Min(TowerNpcWalk.MIN_RADIUS) @Max(TowerNpcWalk.MAX_RADIUS) Integer radius,
        @Size(max = 500)
                @Pattern(
                        regexp = "^$|" + TowerFloorAdminRequest.HTTPS_URL,
                        message = "https URL 만 허용합니다")
                String maskUrl,
        @Min(TowerNpcWalk.MIN_SPEED) @Max(TowerNpcWalk.MAX_SPEED) Integer speed,
        @Min(TowerNpcWalk.MIN_REST_MIN_SECONDS) @Max(TowerNpcWalk.MAX_REST_MIN_SECONDS)
                Integer restMinSeconds,
        @Min(TowerNpcWalk.MIN_REST_MAX_SECONDS) @Max(TowerNpcWalk.MAX_REST_MAX_SECONDS)
                Integer restMaxSeconds,
        TowerNpcWalkArtFacing artFacing) {

    /** 비우면 꺼짐 (get·is 로 시작하지 않아 응답 필드가 아니다) */
    public boolean enabledOrFalse() {
        return Boolean.TRUE.equals(enabled);
    }

    public TowerNpcWalkRangeType rangeTypeOrDefault() {
        return rangeType != null ? rangeType : TowerNpcWalkRangeType.RADIUS;
    }

    public int restMinSecondsOrDefault() {
        return restMinSeconds != null ? restMinSeconds : TowerNpcWalk.DEFAULT_REST_MIN_SECONDS;
    }

    public int restMaxSecondsOrDefault() {
        return restMaxSeconds != null ? restMaxSeconds : TowerNpcWalk.DEFAULT_REST_MAX_SECONDS;
    }

    /** 앞뒤 공백을 떼고, 비었으면 null */
    public String maskUrlOrNull() {
        return maskUrl == null || maskUrl.isBlank() ? null : maskUrl.trim();
    }

    /** 통째로 바꿀 값 — 빠진 값은 기본값 */
    public TowerNpcWalk toEntity() {
        return TowerNpcWalk.builder()
                .enabled(enabledOrFalse())
                .rangeType(rangeTypeOrDefault())
                .radius(radius != null ? radius : TowerNpcWalk.DEFAULT_RADIUS)
                .maskUrl(maskUrlOrNull())
                .speed(speed != null ? speed : TowerNpcWalk.DEFAULT_SPEED)
                .restMinSeconds(restMinSecondsOrDefault())
                .restMaxSeconds(restMaxSecondsOrDefault())
                .artFacing(artFacing != null ? artFacing : TowerNpcWalkArtFacing.LEFT)
                .build();
    }

    /** 어드민 응답 — 늘 채운다. 저장한 적 없으면(null·LUT-879 이전 행의 빈 값) 기본값 + 꺼짐 */
    public static TowerNpcWalkDto from(TowerNpcWalk walk) {
        TowerNpcWalk source = walk != null ? walk : TowerNpcWalk.disabled();
        return new TowerNpcWalkDto(
                source.isEnabled(),
                source.getRangeType() != null
                        ? source.getRangeType()
                        : TowerNpcWalkRangeType.RADIUS,
                source.getRadius() != null ? source.getRadius() : TowerNpcWalk.DEFAULT_RADIUS,
                source.getMaskUrl(),
                source.getSpeed() != null ? source.getSpeed() : TowerNpcWalk.DEFAULT_SPEED,
                source.getRestMinSeconds() != null
                        ? source.getRestMinSeconds()
                        : TowerNpcWalk.DEFAULT_REST_MIN_SECONDS,
                source.getRestMaxSeconds() != null
                        ? source.getRestMaxSeconds()
                        : TowerNpcWalk.DEFAULT_REST_MAX_SECONDS,
                source.getArtFacing() != null ? source.getArtFacing() : TowerNpcWalkArtFacing.LEFT);
    }

    /** 입장 스냅샷 — 켜져 있을 때만, 꺼져 있으면 null(걷지 않음) */
    public static TowerNpcWalkDto fromEnabled(TowerNpcWalk walk) {
        return walk != null && walk.isEnabled() ? from(walk) : null;
    }
}
