package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpc;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpcForm;
import java.time.LocalDateTime;
import java.util.List;

/** LUT-693: 어드민 NPC 응답 */
@JsonNaming(SnakeCaseStrategy.class)
public record TowerNpcAdminResponse(
        Long id,
        Long floorId,
        String name,
        String nameEn,
        String nameJa,
        String nameZh,
        String nameAr,
        String profileImageUrl,
        String statusText,
        String statusTextEn,
        String statusTextJa,
        String statusTextZh,
        String statusTextAr,
        Integer seatX,
        Integer seatY,
        Boolean isPublic,
        Integer sortOrder,
        List<TowerNpcLineDto> lines,
        LocalDateTime createdAt,
        LocalDateTime modifiedAt,
        Boolean autoBubble,
        Integer bubbleIntervalSeconds,
        TowerNpcCardDto card,
        /** LUT-760: 입력 받기 설정 (없으면 null = 안 받음) */
        TowerNpcFormDto form,
        /** LUT-864: 움직이는 그림 (없으면 null = 원형 썸네일) */
        TowerNpcMotionDto motion,
        /** LUT-882: 구독자 전용 */
        Boolean subscriberOnly,
        /** LUT-882: 구독자가 아닌 사람에게 보여 줄 대체 대사 (비었으면 서버 기본 문장이 쓰인다) */
        List<TowerNpcLineDto> lockedLines,
        /** LUT-879: 걷는 동안의 그림 (없으면 null — 웹은 서 있는 그림 motion 으로 걷는다) */
        TowerNpcMotionDto walkMotion,
        /** LUT-879: 산책 설정 — 늘 채워서 준다(꺼져 있어도, 저장한 적 없으면 기본값 + enabled:false) */
        TowerNpcWalkDto walk) {

    public static TowerNpcAdminResponse from(TowerNpc n) {
        return from(n, null);
    }

    public static TowerNpcAdminResponse from(TowerNpc n, TowerNpcForm form) {
        return new TowerNpcAdminResponse(
                n.getId(),
                n.getFloorId(),
                n.getName(),
                n.getNameEn(),
                n.getNameJa(),
                n.getNameZh(),
                n.getNameAr(),
                n.getProfileImageUrl(),
                n.getStatusText(),
                n.getStatusTextEn(),
                n.getStatusTextJa(),
                n.getStatusTextZh(),
                n.getStatusTextAr(),
                n.getSeatX(),
                n.getSeatY(),
                n.isPublicNpc(),
                n.getSortOrder(),
                n.getLines().stream().map(TowerNpcLineDto::from).toList(),
                n.getCreatedAt(),
                n.getModifiedAt(),
                n.isAutoBubble(),
                n.getBubbleIntervalSeconds(),
                TowerNpcCardDto.from(n.getCard()),
                TowerNpcFormDto.from(form),
                TowerNpcMotionDto.from(n.getMotion()),
                n.isSubscriberOnly(),
                n.getLockedLines().stream().map(TowerNpcLineDto::from).toList(),
                TowerNpcMotionDto.from(n.getWalkMotion()),
                TowerNpcWalkDto.from(n.getWalk()));
    }
}
