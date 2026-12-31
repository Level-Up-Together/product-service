package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import java.util.List;
import java.util.Map;

/**
 * 아바타 상점 목록. <b>키는 늘 모두 싣는다</b>.
 *
 * <ul>
 *   <li>{@code parts} — 판매 중인 부위 전부 + 내가 가진 부위(판매가 끝났어도). 슬롯 → 정렬 순서 → ID 순.
 *   <li>{@code bundles} — 판매 중인 묶음 중 든 부위가 모두 판매 중인 것. 정렬 순서 → ID 순. 묶음에 든 부위는 {@code slot} 으로 걸러도
 *       {@code parts} 에 실린다.
 *   <li>{@code defaults}·{@code canvas} — 입혀 보기용(비로그인·아바타를 만들지 않은 사람은 기본 구성 위에 입혀 본다).
 *   <li>{@code palettes} — 고를 수 있는 색(내 아바타 응답과 같은 모양·같은 순서, 지금은 {@code SKIN} 키 하나, 비어 있을 수 있다).
 *       비로그인·아바타를 만들지 않은 사람의 입혀 보기는 첫 색으로 몸을 물들인다.
 * </ul>
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AvatarCatalogResponse(
        AvatarCanvasResponse canvas,
        Map<AvatarGender, List<AvatarSlotRef>> defaults,
        List<AvatarCatalogPartResponse> parts,
        List<AvatarCatalogBundleResponse> bundles,
        Map<AvatarPaletteType, List<AvatarSkinColorResponse>> palettes) {}
