package io.pinkspider.leveluptogethermvp.towerservice.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * LUT-693: NPC 대사 한 문장 (4개 locale 필수 + LUT-918 중국어 간체 {@code text_zh} 는 선택). 순서는 {@code
 * tower_npc_line.line_order}.
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class TowerNpcLine {

    @Column(name = "text", nullable = false, length = 200)
    private String text;

    @Column(name = "text_en", nullable = false, length = 200)
    private String textEn;

    @Column(name = "text_ja", nullable = false, length = 200)
    private String textJa;

    @Column(name = "text_zh", length = 200)
    private String textZh;

    @Column(name = "text_ar", nullable = false, length = 200)
    private String textAr;

    /** LUT-918 이전 생성자(중국어 대사 없음) — 중국어는 선택 값이라 비워 둔다. */
    public TowerNpcLine(String text, String textEn, String textJa, String textAr) {
        this(text, textEn, textJa, null, textAr);
    }
}
