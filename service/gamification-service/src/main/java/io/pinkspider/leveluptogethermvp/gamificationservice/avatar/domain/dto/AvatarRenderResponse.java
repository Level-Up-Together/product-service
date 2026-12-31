package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.util.List;

/** 저장한 모습을 그릴 그림 목록 — 방향별(정면·왼쪽을 보는 옆모습). 오른쪽을 보는 모습은 화면이 옆모습을 좌우로 뒤집어 그린다 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarRenderResponse(
        List<AvatarRenderLayerResponse> front, List<AvatarRenderLayerResponse> side) {}
