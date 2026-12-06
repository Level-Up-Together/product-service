package io.pinkspider.leveluptogethermvp.gamificationservice.season.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("SeasonRankReward — 순위 구간 중국어(간체) 표기 (LUT-918)")
class SeasonRankRewardChineseTest {

    @Test
    @DisplayName("한 순위면 第1名, 구간이면 第2~5名")
    void rankRangeDisplayZh() {
        assertThat(
                        SeasonRankReward.builder()
                                .rankStart(1)
                                .rankEnd(1)
                                .build()
                                .getRankRangeDisplayZh())
                .isEqualTo("第1名");
        assertThat(
                        SeasonRankReward.builder()
                                .rankStart(2)
                                .rankEnd(5)
                                .build()
                                .getRankRangeDisplayZh())
                .isEqualTo("第2~5名");
    }
}
