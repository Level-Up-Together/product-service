package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.towerservice.domain.entity.TowerNpcLine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("TowerNpcLineDto — 중국어(간체) 대사는 선택 값 (LUT-918)")
class TowerNpcLineDtoTest {

    @Test
    @DisplayName("중국어 대사가 있으면 앞뒤 공백을 떼어 저장하고, 응답에 그대로 싣는다")
    void withChinese() {
        TowerNpcLine line =
                new TowerNpcLineDto(" 어서 와 ", "Welcome", "ようこそ", " 欢迎 ", "مرحبا").toEntity();

        assertThat(line.getText()).isEqualTo("어서 와");
        assertThat(line.getTextZh()).isEqualTo("欢迎");
        assertThat(TowerNpcLineDto.from(line).textZh()).isEqualTo("欢迎");
        assertThat(TowerNpcLineDto.from(line).textAr()).isEqualTo("مرحبا");
    }

    @Test
    @DisplayName("중국어 대사가 없거나 공백이면 비워 둔다 — 구 어드민 요청(칸 없음)도 그대로 저장된다")
    void withoutChinese() {
        assertThat(new TowerNpcLineDto("a", "b", "c", null, "d").toEntity().getTextZh()).isNull();
        assertThat(new TowerNpcLineDto("a", "b", "c", "  ", "d").toEntity().getTextZh()).isNull();

        TowerNpcLine legacy = new TowerNpcLine("a", "b", "c", "d");
        assertThat(legacy.getTextZh()).isNull();
        assertThat(legacy.getTextJa()).isEqualTo("c");
        assertThat(legacy.getTextAr()).isEqualTo("d");
    }
}
