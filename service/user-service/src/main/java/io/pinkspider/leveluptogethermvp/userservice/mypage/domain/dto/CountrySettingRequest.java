package io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * LUT-904: 국가·국기 표시 설정 요청 ({@code PUT /api/v1/mypage/country}).
 *
 * @param countryCode ISO 3166-1 alpha-2(소문자도 받아 대문자로 저장). null·빈 값 = 국가 지움(표시도 꺼짐)
 * @param showCountryFlag 닉네임 옆에 국기를 보여 줄지. 빠지면 false. 국가 없이 true 면 400
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record CountrySettingRequest(String countryCode, Boolean showCountryFlag) {}
