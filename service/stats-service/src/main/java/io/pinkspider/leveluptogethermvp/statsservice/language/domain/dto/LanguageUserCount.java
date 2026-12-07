package io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto;

/** LUT-900: 기간 안 그 언어로 기록된 서로 다른 유저 수 (JPQL 투영) */
public record LanguageUserCount(String language, long users) {}
