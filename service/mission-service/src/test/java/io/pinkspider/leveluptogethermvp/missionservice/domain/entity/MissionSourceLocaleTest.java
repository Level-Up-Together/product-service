package io.pinkspider.leveluptogethermvp.missionservice.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * LUT-894: 미션 원문 언어 판정 콜백·어드민 다국어 문구 여부 (실제 JPA 호출은 app {@code TranslationTargetIntegrationTest})
 */
@DisplayName("미션 원문 언어 판정·다국어 문구 여부 (LUT-894)")
class MissionSourceLocaleTest {

    @Test
    @DisplayName("대표 컬럼 제목+설명을 합쳐 판정하고, 고치면 다시 판정한다 (설명이 없어도 제목으로)")
    void detectsFromTitleAndDescription() {
        Mission mission = Mission.builder().title("아침 달리기").description("매일 30분 달리기").build();

        mission.detectSourceLocale();
        assertThat(mission.getSourceLocale()).isEqualTo("ko");

        mission.setTitle("朝のランニング");
        mission.setDescription(null);
        mission.detectSourceLocale();
        assertThat(mission.getSourceLocale()).isEqualTo("ja");

        mission.setTitle("Morning run");
        mission.setDescription("Run every day");
        mission.detectSourceLocale();
        assertThat(mission.getSourceLocale()).isNull();
    }

    @Test
    @DisplayName("어드민이 그 언어 제목·설명 중 하나라도 채웠으면 true — 한국어·지원 밖 언어는 대표 컬럼이라 false")
    void hasLocalizedText() {
        Mission system =
                Mission.builder()
                        .title("물 마시기")
                        .titleEn("Drink water")
                        .descriptionAr("اشرب الماء")
                        .titleJa(" ")
                        .titleZh(" ")
                        .build();

        assertThat(system.hasLocalizedText("en")).isTrue();
        assertThat(system.hasLocalizedText("en-US,en;q=0.9")).isTrue();
        assertThat(system.hasLocalizedText("ar")).isTrue();
        assertThat(system.hasLocalizedText("ja")).isFalse(); // 공백만 — 채운 것으로 보지 않는다
        assertThat(system.hasLocalizedText("ko")).isFalse();
        assertThat(system.hasLocalizedText(null)).isTrue(); // Accept-Language 없음 = 기본 언어(영어)
        assertThat(system.hasLocalizedText(" ")).isTrue();
        // LUT-895: 4개 밖 언어(기기·브라우저 언어)는 영어로 바꾸지 않는다 — 영어 문구가 있어도 번역 대상
        assertThat(system.hasLocalizedText("es")).isFalse();
        assertThat(system.hasLocalizedText("zh-TW")).isFalse();
        assertThat(system.hasLocalizedText(",")).isFalse();

        Mission user =
                Mission.builder()
                        .title("아침 달리기")
                        .descriptionEn("Run")
                        .descriptionJa("走る")
                        .descriptionZh("走る")
                        .titleAr("")
                        .build();
        assertThat(user.hasLocalizedText("en")).isTrue();
        assertThat(user.hasLocalizedText("ja")).isTrue();
        assertThat(user.hasLocalizedText("ar")).isFalse();
    }

    @Test
    @DisplayName("LUT-914: 제목만 볼 때는 그 언어 제목을 채웠을 때만 true — 설명만 채운 미션은 제목이 대표 컬럼이라 false")
    void hasLocalizedTitle() {
        Mission system =
                Mission.builder()
                        .title("물 마시기")
                        .titleEn("Drink water")
                        .titleAr("اشرب الماء")
                        .descriptionJa("水を飲む")
                        .descriptionZh("水を飲む")
                        .titleJa(" ")
                        .titleZh(" ")
                        .build();

        assertThat(system.hasLocalizedTitle("en")).isTrue();
        assertThat(system.hasLocalizedTitle("en-US,en;q=0.9")).isTrue();
        assertThat(system.hasLocalizedTitle("ar")).isTrue();
        assertThat(system.hasLocalizedTitle("ja")).isFalse(); // 설명만 있고 제목은 공백
        assertThat(system.hasLocalizedText("ja")).isTrue(); // 제목+설명 기준과 다른 점
        assertThat(system.hasLocalizedTitle("ko")).isFalse();
        assertThat(system.hasLocalizedTitle(null)).isTrue(); // 기본 언어(영어)
        assertThat(system.hasLocalizedTitle("es")).isFalse(); // 4개 밖 언어는 번역 대상

        Mission japanese = Mission.builder().title("朝のランニング").titleJa("朝のランニング").build();
        assertThat(japanese.hasLocalizedTitle("ja")).isTrue();
        assertThat(japanese.hasLocalizedTitle("en")).isFalse();
        assertThat(japanese.hasLocalizedTitle("ar")).isFalse();
    }

    @Test
    @DisplayName("LUT-918: 중국어 칸은 간체 — zh·zh-CN 독자는 채운 칸을 원문으로, 번체(zh-TW) 독자는 번역 대상")
    void chineseLocalizedColumns() {
        Mission system =
                Mission.builder()
                        .title("물 마시기")
                        .titleZh("喝水")
                        .description("하루 8잔")
                        .descriptionZh("每天八杯")
                        .build();

        assertThat(system.hasLocalizedText("zh")).isTrue();
        assertThat(system.hasLocalizedText("zh-CN")).isTrue(); // 번역 대상 코드
        assertThat(system.hasLocalizedText("zh-CN,zh;q=0.9")).isTrue();
        assertThat(system.hasLocalizedTitle("zh")).isTrue();
        assertThat(system.hasLocalizedTitle("zh-CN")).isTrue();
        assertThat(system.hasLocalizedText("zh-TW")).isFalse();
        assertThat(system.hasLocalizedText("zh-Hant")).isFalse();
        assertThat(system.hasLocalizedTitle("zh-TW")).isFalse();
        assertThat(system.hasLocalizedText("ja")).isFalse();
        assertThat(system.getLocalizedTitle("zh")).isEqualTo("喝水");
        assertThat(system.getLocalizedDescription("zh-CN")).isEqualTo("每天八杯");
        assertThat(system.getLocalizedTitle("zh-TW")).isEqualTo("물 마시기"); // 영어 값이 없어 대표 값

        Mission descriptionOnly =
                Mission.builder().title("물 마시기").titleZh(" ").descriptionZh("每天八杯").build();
        assertThat(descriptionOnly.hasLocalizedText("zh")).isTrue();
        assertThat(descriptionOnly.hasLocalizedTitle("zh")).isFalse();

        Mission user = Mission.builder().title("아침 달리기").build();
        assertThat(user.hasLocalizedText("zh")).isFalse();
        assertThat(user.hasLocalizedTitle("zh")).isFalse();
    }
}
