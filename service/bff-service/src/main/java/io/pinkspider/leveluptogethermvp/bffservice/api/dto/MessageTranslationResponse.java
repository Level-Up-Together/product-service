package io.pinkspider.leveluptogethermvp.bffservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.pinkspider.global.translation.dto.TranslationInfo;
import java.util.List;

/**
 * LUT-894: 채팅 묶음 번역 결과 — 요청한 ID 순서대로, 그 방에 없거나 삭제됐거나 이력에서 사라진 메시지는 빠진다.
 *
 * @param items 메시지별 번역
 */
public record MessageTranslationResponse(@JsonProperty("items") List<Item> items) {

    /**
     * @param id 요청한 메시지 ID
     * @param translation 번역 — 피드와 같은 모양(제목 없음). 번역할 것이 없으면(같은 언어·글자 2개 미만·사진만) {@code
     *     is_translated: false}
     */
    public record Item(
            @JsonProperty("id") String id,
            @JsonProperty("translation") TranslationInfo translation) {}
}
