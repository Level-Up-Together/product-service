package io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** QA-220: 다이아 획득/사용 유형 */
@Getter
@RequiredArgsConstructor
public enum DiamondType {
    LEVEL_UP("레벨업"),
    MISSION_BOOK("미션북"),
    SHOP("상점 사용"),
    PINK_PURCHASE("핑크다이아 구매"),
    // LUT-453: 원장 source 태그 — 구독분 발행/소진 집계·추후 별도 재화 승격의 근거라 반드시 구분 기록
    SUBSCRIPTION("구독 스티펜드"),
    // LUT-887: 선물에 쓴 핑크 다이아. SHOP 과 나누는 이유 — 어드민 구매 이력이 SHOP 행으로 만들어져 선물이
    // "보낸 사람의 구매" 로 보이게 된다. source_id = 선물한 상점 아이템 ID, amount = pink_amount = -가격
    GIFT("선물 사용");

    private final String description;
}
