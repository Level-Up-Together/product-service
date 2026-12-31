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
    GIFT("선물 사용"),
    // 아바타 상점에서 쓴 다이아(블루 먼저, 모자란 만큼 핑크). SHOP 과 나누는 이유 — 어드민 아이템 구매 이력이 SHOP 행의
    // source_id 를 프로필 꾸미기 아이템(shop_item) ID 로 읽는다. source_id = 아바타 구매 기록(avatar_purchase) ID,
    // amount = -가격, pink_amount = -핑크에서 나간 양
    AVATAR_SHOP("아바타 상점 사용");

    private final String description;
}
