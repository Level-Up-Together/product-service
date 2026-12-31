package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import java.util.List;
import java.util.Map;

/**
 * 내 아바타 — 조회와 저장의 응답이 같은 모양이다. <b>키는 늘 모두 싣는다</b>(값이 null·빈 배열이어도 — 화면이 키의 유무로 서버를 가르지 않게. NON_NULL
 * 로 빼지 말 것).
 *
 * <ul>
 *   <li>{@code available} — 새로 만들 수 있는가(기본 구성이 준비됐는가). false 면 화면은 아바타 입구를 보여 주지 않는다. 이미 만든 아바타의
 *       표시·저장과는 상관없다.
 *   <li>{@code configured} — 성별을 고르고 저장한 적이 있는가. false 면 {@code gender}·{@code skin_color}·{@code
 *       render} 는 null, {@code version} 은 0, {@code slots} 는 빈 배열이다.
 *   <li>{@code skin_color} — 만든 아바타에 입힐 피부색. 색을 고르지 않고 저장했으면 색 목록의 첫 색으로 채워서 준다(색 목록이 비었으면 null).
 *   <li>{@code slots} — 저장한 그대로. {@code render} — 그것을 그릴 그림 목록(고르지 않은 몸·머리카락은 기본 제공 부위로 채운다).
 *   <li>{@code parts} — 내가 입을 수 있는 부위 전부. {@code defaults} — 성별별 기본 구성. {@code palettes} — 고를 수 있는
 *       색.
 * </ul>
 */
@JsonNaming(SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.ALWAYS)
public record MyAvatarResponse(
        boolean available,
        boolean configured,
        AvatarGender gender,
        AvatarSkinColorResponse skinColor,
        int version,
        List<AvatarSlotRef> slots,
        AvatarRenderResponse render,
        AvatarCanvasResponse canvas,
        List<AvatarWearablePartResponse> parts,
        Map<AvatarGender, List<AvatarSlotRef>> defaults,
        Map<AvatarPaletteType, List<AvatarSkinColorResponse>> palettes) {}
