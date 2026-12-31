package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerFloor;

/**
 * 탑 공통 설정 응답의 {@code auto_seat_floor} — 미션 시작으로 자동 착석할 층으로 지정된 층. 지정이 없으면(또는 지정한 층이 지워졌으면) 응답에서
 * null 이다.
 *
 * <p>{@code is_public} 이 false 면 지정은 남아 있지만 지금은 쓰이지 않는다(비공개 층에는 자동 착석하지 않는다 — 다시 공개하면 쓰인다). 화면이 이
 * 값으로 경고한다.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TowerAutoSeatFloorView(
        Long floorId, Integer floorNumber, String floorName, Boolean isPublic) {

    public static TowerAutoSeatFloorView from(TowerFloor floor) {
        return new TowerAutoSeatFloorView(
                floor.getId(), floor.getFloorNumber(), floor.getName(), floor.isPublicFloor());
    }
}
