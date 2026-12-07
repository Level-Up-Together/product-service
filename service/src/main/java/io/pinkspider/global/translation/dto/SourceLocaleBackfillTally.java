package io.pinkspider.global.translation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

/**
 * LUT-892: 표 하나의 원문 언어 백필 결과.
 *
 * @param read 읽은 행 수 (원문 언어가 비어 있던 행 — 판정할 수 없는 글은 다시 돌려도 또 읽는다)
 * @param filled 원문 언어를 채운 행 수 — 다시 돌리면 0
 * @param byLocale 채운 행 수의 언어별 내역 ({@code ko}·{@code ja}·{@code ar})
 */
public record SourceLocaleBackfillTally(
        @JsonProperty("read") long read,
        @JsonProperty("filled") long filled,
        @JsonProperty("by_locale") Map<String, Long> byLocale) {}
