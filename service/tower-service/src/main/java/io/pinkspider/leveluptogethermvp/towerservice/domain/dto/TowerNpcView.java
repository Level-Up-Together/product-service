package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpc;
import java.util.List;

/**
 * LUT-693: 입장 스냅샷의 NPC — 이름·상태 문구·대사는 4개 locale 을 다 내리고 클라이언트가 고른다(층 이름과 같은 방식). 자리는 배경 원본 픽셀. 대사
 * 순번은 클라이언트가 기기에 기억한다. LUT-732: {@code auto_bubble}·{@code bubble_interval_seconds} = 자동 말풍선(추가 필드,
 * 구 서버는 없음 → 꺼짐). LUT-733: {@code card} = 창 이미지·이동 링크(오늘 노출 기간이 아니거나 링크 대상이 없으면 null). LUT-760:
 * {@code form} = 입력 받기 설정 + 공개 글 수(꺼졌거나 없으면 null — 구 클라이언트는 무시). LUT-864: {@code motion} = 움직이는
 * 그림(스프라이트 시트, 없으면 null — 앱 LUT-865 는 원형 썸네일, 구 클라이언트는 무시). LUT-882: {@code locked} = 구독자 전용 NPC 를
 * 구독자가 아닌 사람이 보는 중 — 이때 {@code lines} 는 실제 대사가 아니라 대체 대사다(실제 대사는 응답에 싣지 않는다). 그 밖에는 false. LUT-879:
 * {@code walk_motion} = 걷는 동안의 그림(없으면 null — 웹은 {@code motion} 으로 걷는다, 산책이 꺼져 있어도 있으면 내린다) · {@code
 * walk} = 산책 설정(켜져 있을 때만, 꺼져 있으면 null = 걷지 않음 — 구 서버에는 필드가 없다 = 걷지 않음).
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TowerNpcView(
        Long npcId,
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
        Integer x,
        Integer y,
        List<TowerNpcLineDto> lines,
        Boolean autoBubble,
        Integer bubbleIntervalSeconds,
        TowerNpcCardDto card,
        TowerNpcFormView form,
        TowerNpcMotionDto motion,
        Boolean locked,
        TowerNpcMotionDto walkMotion,
        TowerNpcWalkDto walk) {

    /** 창 이미지·링크 없이 (판정 전) */
    public static TowerNpcView from(TowerNpc n) {
        return from(n, null, null);
    }

    /** LUT-733: {@code card} = 노출 기간·링크 대상 판정을 마친 창 묶음(보여 줄 게 없으면 null) */
    public static TowerNpcView from(TowerNpc n, TowerNpcCardDto card) {
        return from(n, card, null);
    }

    /** LUT-760: {@code form} = 켜진 입력 받기 설정 + 공개 글 수(없으면 null) */
    public static TowerNpcView from(TowerNpc n, TowerNpcCardDto card, TowerNpcFormView form) {
        return from(n, card, form, false);
    }

    /**
     * LUT-882: {@code locked} = 대사를 가려서 내린다 — 실제 대사 대신 대체 대사({@link
     * TowerNpc#lockedLinesOrDefault()})를 싣는다. 구독자 전용이 아닌 NPC 에는 넘겨도 무시한다.
     */
    public static TowerNpcView from(
            TowerNpc n, TowerNpcCardDto card, TowerNpcFormView form, boolean locked) {
        boolean hideLines = locked && n.isSubscriberOnly();
        return new TowerNpcView(
                n.getId(),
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
                (hideLines ? n.lockedLinesOrDefault() : n.getLines())
                        .stream().map(TowerNpcLineDto::from).toList(),
                n.isAutoBubble(),
                n.getBubbleIntervalSeconds(),
                card,
                form,
                TowerNpcMotionDto.from(n.getMotion()),
                hideLines,
                TowerNpcMotionDto.from(n.getWalkMotion()),
                TowerNpcWalkDto.fromEnabled(n.getWalk()));
    }
}
