package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import jakarta.validation.constraints.Positive;

/**
 * 탑 공통 설정 수정의 {@code auto_seat_floor} — 미션 시작으로 자동 착석할 층.
 *
 * <ul>
 *   <li>요청에 {@code auto_seat_floor} 가 없으면(또는 null) 그대로 둔다 — 이 필드를 모르는 구 어드민의 저장이 지정 층을 지우지 않게.
 *   <li>{@code {"floor_id": 12}} = 그 층으로 지정(층 ID, 비공개 층도 받는다).
 *   <li>{@code {"floor_id": null}} = 지정을 지운다(사람이 가장 적은 층으로 — 어드민 화면의 "랜덤").
 * </ul>
 *
 * <p>조회 응답의 {@code auto_seat_floor} 를 그대로 되돌려 보내도 되도록 모르는 값(층 번호·이름 등)은 무시한다.
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record TowerAutoSeatFloorRequest(@Positive Long floorId) {}
