package io.pinkspider.leveluptogethermvp.statsservice.language.domain.dto;

import java.time.LocalDate;

/** LUT-900: 날짜 × 언어 유저 수 (JPQL 투영 — 행이 유저×날짜×언어 유니크라 행 수 = 유저 수) */
public record LanguageDailyCount(LocalDate date, String language, long users) {}
