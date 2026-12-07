package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpc;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpcWalk;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * LUT-693: 어드민 NPC 등록·수정 요청 (admin-service 패스스루 LUT-694 → 내부 API). 자리는 배경 원본 픽셀, 마스크 안이어야 한다. 대사는
 * 1개 이상, 순서대로 돌아간다. 상태 문구는 선택(비우면 표시 없음).
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TowerNpcAdminRequest(
        @NotBlank @Size(max = 30) String name,
        @NotBlank @Size(max = 30) String nameEn,
        @NotBlank @Size(max = 30) String nameJa,
        @Size(max = 30) String nameZh,
        @NotBlank @Size(max = 30) String nameAr,
        @NotBlank
                @Size(max = 500)
                @Pattern(regexp = TowerFloorAdminRequest.HTTPS_URL, message = "https URL 만 허용합니다")
                String profileImageUrl,
        @Size(max = 30) String statusText,
        @Size(max = 30) String statusTextEn,
        @Size(max = 30) String statusTextJa,
        @Size(max = 30) String statusTextZh,
        @Size(max = 30) String statusTextAr,
        @NotNull @Min(0) Integer seatX,
        @NotNull @Min(0) Integer seatY,
        @NotEmpty @Size(max = 50) List<@Valid @NotNull TowerNpcLineDto> lines,
        @NotNull Boolean isPublic,
        /** 비우면 0 — 같은 층 안에서 작은 값이 먼저 */
        @Min(0) Integer sortOrder,
        /** LUT-732: 자동 말풍선 — 등록 때 비우면 꺼짐, 수정 때 비우면 그대로 */
        Boolean autoBubble,
        /** LUT-732: 대사 간격(초) 5~60 — 등록 때 비우면 10, 수정 때 비우면 그대로 */
        @Min(5) @Max(60) Integer bubbleIntervalSeconds,
        /** LUT-733: 창 이미지·이동 링크 — 등록 때 비우면 없음, 수정 때 비우면 그대로(구 어드민 호환), 있으면 통째로 바꾼다 */
        @Valid TowerNpcCardDto card,
        /** LUT-760: 입력 받기 설정 — 등록 때 비우면 없음(안 받음), 수정 때 비우면 그대로, 있으면 통째로 바꾼다 */
        @Valid TowerNpcFormDto form,
        /** LUT-864: 움직이는 그림 — 등록 때 비우면 없음, 수정 때 비우면 그대로, sheet_url 이 비었으면 지운다, 있으면 통째로 바꾼다 */
        @Valid TowerNpcMotionDto motion,
        /** LUT-882: 구독자 전용 — 등록 때 비우면 꺼짐, 수정 때 비우면 그대로 */
        Boolean subscriberOnly,
        /** LUT-882: 구독자가 아닌 사람에게 보여 줄 대체 대사 — 등록 때 비우면 없음, 수정 때 비우면 그대로, 빈 목록이면 비운다(서버 기본 문장) */
        @Size(max = 50) List<@Valid @NotNull TowerNpcLineDto> lockedLines,
        /**
         * LUT-879: 걷는 동안의 그림 — {@code motion} 과 같은 모양·같은 검사. 등록 때 비우면 없음, 수정 때 비우면 그대로, sheet_url 이
         * 비었으면 지운다, 있으면 통째로 바꾼다
         */
        @Valid TowerNpcMotionDto walkMotion,
        /** LUT-879: 산책 설정 — 등록 때 비우면 꺼짐(기본값), 수정 때 비우면 그대로, 있으면 통째로 바꾼다(빠진 값은 기본값) */
        @Valid TowerNpcWalkDto walk) {

    public TowerNpc toEntity(Long floorId) {
        return TowerNpc.builder()
                .floorId(floorId)
                .name(name.trim())
                .nameEn(nameEn.trim())
                .nameJa(nameJa.trim())
                .nameZh(blankToNull(nameZh))
                .nameAr(nameAr.trim())
                .profileImageUrl(profileImageUrl)
                .statusText(blankToNull(statusText))
                .statusTextEn(blankToNull(statusTextEn))
                .statusTextJa(blankToNull(statusTextJa))
                .statusTextZh(blankToNull(statusTextZh))
                .statusTextAr(blankToNull(statusTextAr))
                .seatX(seatX)
                .seatY(seatY)
                .isPublic(isPublic)
                .sortOrder(sortOrder != null ? sortOrder : 0)
                .autoBubble(Boolean.TRUE.equals(autoBubble))
                .bubbleIntervalSeconds(
                        bubbleIntervalSeconds != null
                                ? bubbleIntervalSeconds
                                : TowerNpc.DEFAULT_BUBBLE_INTERVAL_SECONDS)
                .card(card != null ? card.toEntityOrNull() : null)
                .motion(motion != null ? motion.toEntityOrNull() : null)
                .walkMotion(walkMotion != null ? walkMotion.toEntityOrNull() : null)
                .walk(walk != null ? walk.toEntity() : TowerNpcWalk.disabled())
                .subscriberOnly(Boolean.TRUE.equals(subscriberOnly))
                .lockedLines(new java.util.ArrayList<>(lockedLineEntities()))
                .lines(
                        new java.util.ArrayList<>(
                                lines.stream().map(TowerNpcLineDto::toEntity).toList()))
                .build();
    }

    /** LUT-882: 대체 대사 엔티티 목록 — 요청에 없으면(null) 빈 목록 */
    public List<io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpcLine>
            lockedLineEntities() {
        return lockedLines == null
                ? List.of()
                : lockedLines.stream().map(TowerNpcLineDto::toEntity).toList();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
