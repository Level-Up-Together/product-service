package io.pinkspider.leveluptogethermvp.towerservice.application;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.message.UserMessageTranslator;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcEntryRandomResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcEntryView;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * LUT-940: 탑 NPC 공개 글(트리 쪽지·소원 등)을 읽는 사람 언어로 번역해 싣는다 — 방문객도 같은 규칙(헤더로 언어가 정해진다).
 *
 * <p>공개 조회({@link TowerNpcEntryService#random})는 노출 수를 올리는 쓰기 트랜잭션이라, 그 안에서 Google 을 부르지 않도록 조회가 끝난
 * 뒤 이 부품이 따로 번역한다. 목록(최대 50개)을 한 번에 번역한다 — 캐시가 비었을 때 Google 호출은 목록당 한 번(세그먼트 100개 묶음)이고, 다음부터는 언어별
 * 캐시를 함께 쓴다. 저장된 본문은 이미 금칙어를 가린 문장이라 그대로 번역한다. 운영 스위치·실패 규칙은 {@link UserMessageTranslator}.
 */
@Component
@RequiredArgsConstructor
public class TowerNpcEntryTranslator {

    private final UserMessageTranslator userMessageTranslator;

    public TowerNpcEntryRandomResponse translate(
            TowerNpcEntryRandomResponse response, String acceptLanguage) {
        if (response.entries().isEmpty()) {
            return response;
        }
        Map<Long, String> bodies = new LinkedHashMap<>();
        for (TowerNpcEntryView entry : response.entries()) {
            bodies.put(entry.entryId(), entry.body());
        }
        Map<Long, TranslationInfo> translations =
                userMessageTranslator.translate(
                        ContentType.TOWER_NPC_ENTRY, bodies, acceptLanguage);
        if (translations.isEmpty()) {
            return response;
        }
        return new TowerNpcEntryRandomResponse(
                response.entries().stream()
                        .map(e -> e.withTranslation(translations.get(e.entryId())))
                        .toList(),
                response.total());
    }
}
