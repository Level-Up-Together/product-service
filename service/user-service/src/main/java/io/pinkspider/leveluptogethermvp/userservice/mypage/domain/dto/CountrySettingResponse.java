package io.pinkspider.leveluptogethermvp.userservice.mypage.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * LUT-904: 저장한 국가·국기 표시 설정 (내 값 — 표시를 꺼도 고른 국가는 그대로 내려간다).
 *
 * @param countryCode 고른 국가(ISO 3166-1 alpha-2), 안 골랐으면 null
 * @param showCountryFlag 닉네임 옆 국기 표시 여부(국가가 없으면 늘 false)
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record CountrySettingResponse(String countryCode, boolean showCountryFlag) {}
