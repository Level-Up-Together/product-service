package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import io.pinkspider.global.translation.dto.TranslationInfo;
import java.util.List;

/**
 * LUT-1006: 탑 '미션 중' 카드의 미션 이름 번역 — 화면에 보이는 점유자만 모아 조회한 결과.
 *
 * <p>{@code items} 는 요청한 점유자 ID 순서이고, 번역할 것이 없는 점유자는 <b>그 항목만 빠진다</b>(그 방에 없음·미션 중이 아님·비공개 미션·미션 ID
 * 를 모르는 presence·수행 중에 이름이 바뀐 미션). 빠진 점유자는 스냅샷·브로드캐스트로 받은 원문 이름을 그대로 보여 준다. 요청한 사람 자신의 점유자도 요청에 넣으면
 * 같은 기준으로 나온다(LUT-1021 — 예전엔 늘 빠졌다): 내가 직접 쓴 미션이면 {@code is_translated: false}, 남이 만든 미션이면 번역 이름,
 * 언어별 제목이 있는 미션(미션북에서 가져온 미션 등)이면 그 제목.
 *
 * @param items 점유자별 번역
 */
@JsonNaming(SnakeCaseStrategy.class)
public record TowerMissionTranslationResponse(List<Item> items) {

    /**
     * @param occupantId 점유자 ID (스냅샷·{@code ENTER} 의 {@code occupant_id})
     * @param translation 미션 이름 번역 — 캘린더·프로필의 미션 이름 번역과 같은 모양({@code title}, {@code source_locale},
     *     {@code target_locale}, {@code is_translated}, {@code content} 없음). {@code is_translated:
     *     false} 면 {@code title} 없이 원문을 그대로 쓴다(읽는 사람이 만든 미션·원문이 이미 읽는 사람 언어)
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Item(Long occupantId, TranslationInfo translation) {}

    public static TowerMissionTranslationResponse empty() {
        return new TowerMissionTranslationResponse(List.of());
    }
}
