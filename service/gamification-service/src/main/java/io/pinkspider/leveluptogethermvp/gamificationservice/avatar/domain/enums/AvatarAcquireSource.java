package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums;

/** 유저가 부위를 얻은 길 — 기본 제공 부위는 보유 행이 없어 여기에 없다 */
public enum AvatarAcquireSource {
    /** 다이아 구매(낱개) */
    PURCHASE,
    /** 묶음(한 벌) 구매 — 낸 값은 보유 행이 아니라 구매 기록에 있다 */
    BUNDLE,
    /** 레벨 보상 */
    LEVEL,
    /** 운영 지급 */
    ADMIN
}
