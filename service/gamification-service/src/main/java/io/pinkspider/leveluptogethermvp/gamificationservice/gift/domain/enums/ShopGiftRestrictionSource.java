package io.pinkspider.leveluptogethermvp.gamificationservice.gift.domain.enums;

/** LUT-887: 선물 제한·해제의 출처 */
public enum ShopGiftRestrictionSource {
    /** 선물 관련 환불이 기준 건수 이상이라 서버가 자동으로 제한 */
    AUTO_REFUND,
    /** 운영자가 직접 제한·해제 */
    ADMIN
}
