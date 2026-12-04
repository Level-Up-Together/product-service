package io.pinkspider.leveluptogethermvp.userservice.mypage.application.exception;

import io.pinkspider.global.exception.CustomException;

/**
 * LUT-904: 국가·국기 표시 설정 요청 거절 — 입력 오류라 {@code CountrySettingExceptionHandler} 가 플랫폼 500 대신 400 으로
 * 응답한다(선물 {@code ShopGiftException} 과 같은 구조). 코드는 user-service 03 + 카테고리 02(마이페이지 설정).
 */
public class CountrySettingException extends CustomException {

    /** ISO 3166-1 alpha-2 목록에 없는 국가 코드 */
    public static final String CODE_INVALID_COUNTRY = "030201";

    /** 국가를 고르지 않고 국기 표시를 켬 */
    public static final String CODE_FLAG_REQUIRES_COUNTRY = "030202";

    private CountrySettingException(String code, String messageKey) {
        super(code, messageKey);
    }

    public static CountrySettingException invalidCountry() {
        return new CountrySettingException(CODE_INVALID_COUNTRY, "error.country.invalid_code");
    }

    public static CountrySettingException flagRequiresCountry() {
        return new CountrySettingException(
                CODE_FLAG_REQUIRES_COUNTRY, "error.country.flag_requires_country");
    }
}
