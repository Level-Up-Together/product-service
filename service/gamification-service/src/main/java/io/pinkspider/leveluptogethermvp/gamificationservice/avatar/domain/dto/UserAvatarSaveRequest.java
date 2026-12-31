package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 내 아바타 저장 요청 — 통째로 저장한다(부분 저장 없음, 보낸 것이 전부).
 *
 * <ul>
 *   <li>{@code gender} — {@code MALE}·{@code FEMALE}. 글자로 받아 서비스가 본다(없거나 모르는 값이면 400 {@code
 *       121141}).
 *   <li>{@code skin_color_id} — 색 목록({@code palettes.SKIN})의 id 또는 null(고르지 않음).
 *   <li>{@code slots} — 꼭 보낸다. 상의({@code TOP})·하의({@code BOTTOM})는 꼭 있어야 하고, 몸({@code
 *       BODY})·머리카락({@code HAIR})은 보내지 않아도 된다(그릴 때 그 성별의 기본 부위로 채운다).
 * </ul>
 */
@JsonNaming(SnakeCaseStrategy.class)
public record UserAvatarSaveRequest(
        String gender,
        Long skinColorId,
        @NotNull @Size(max = MAX_SLOTS) List<@NotNull @Valid AvatarSlotRequest> slots) {

    /** 슬롯 수보다 넉넉한 상한 — 같은 슬롯이 겹치면 서비스가 거절한다 */
    public static final int MAX_SLOTS = 32;
}
