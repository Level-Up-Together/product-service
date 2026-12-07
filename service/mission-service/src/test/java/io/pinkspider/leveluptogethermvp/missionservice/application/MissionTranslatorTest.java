package io.pinkspider.leveluptogethermvp.missionservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.TranslationService.BatchItem;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("MissionTranslator — 다른 사람이 만든 미션 번역 (LUT-894)")
class MissionTranslatorTest {

    @Mock private TranslationService translationService;

    @InjectMocks private MissionTranslator missionTranslator;

    private static Mission mission(long id, String creatorId, String sourceLocale) {
        Mission mission =
                Mission.builder()
                        .title("아침 달리기")
                        .description("매일 30분")
                        .creatorId(creatorId)
                        .sourceLocale(sourceLocale)
                        .build();
        setId(mission, id);
        return mission;
    }

    private static MissionResponse response(long id) {
        return MissionResponse.builder().id(id).build();
    }

    @Test
    @DisplayName("남의 미션만 번역 대상 — 내가 만든 미션·어드민이 그 언어 문구를 채운 미션은 원문(원문 언어만)")
    @SuppressWarnings("unchecked")
    void translatesOnlyOthersWithoutLocalizedText() {
        Mission others = mission(1L, "master", "ko");
        Mission mine = mission(2L, "me", "ko");
        Mission localized = mission(3L, "admin", "ko");
        localized.setTitleEn("Morning run");
        TranslationInfo translated =
                TranslationInfo.translated("Morning run", "30 minutes a day", "ko", "en");
        when(translationService.translateContents(eq(ContentType.MISSION), anyList(), eq("en")))
                .thenReturn(Map.of(1L, translated));
        MissionResponse othersResponse = response(1L);
        MissionResponse mineResponse = response(2L);
        MissionResponse localizedResponse = response(3L);

        missionTranslator.apply(
                List.of(others, mine, localized),
                List.of(othersResponse, mineResponse, localizedResponse),
                "me",
                "en");

        ArgumentCaptor<List<BatchItem>> items = ArgumentCaptor.forClass(List.class);
        verify(translationService)
                .translateContents(eq(ContentType.MISSION), items.capture(), eq("en"));
        assertThat(items.getValue()).containsExactly(new BatchItem(1L, "아침 달리기", "매일 30분", "ko"));
        assertThat(othersResponse.getTranslation()).isSameAs(translated);
        assertThat(mineResponse.getTranslation().isTranslated()).isFalse();
        assertThat(mineResponse.getTranslation().getSourceLocale()).isEqualTo("ko");
        assertThat(localizedResponse.getTranslation().isTranslated()).isFalse();
    }

    @Test
    @DisplayName("비로그인은 모든 미션이 번역 대상, 번역 결과가 없으면 원문")
    void anonymousViewerAndMissingResult() {
        Mission others = mission(1L, "master", null);
        when(translationService.translateContents(eq(ContentType.MISSION), anyList(), eq("ja")))
                .thenReturn(Map.of());
        MissionResponse othersResponse = response(1L);
        MissionResponse unrelated = response(9L);

        missionTranslator.apply(List.of(others), List.of(othersResponse, unrelated), null, "ja");

        assertThat(othersResponse.getTranslation().isTranslated()).isFalse();
        assertThat(othersResponse.getTranslation().getSourceLocale()).isNull();
        assertThat(unrelated.getTranslation()).isNull();
    }

    @Test
    @DisplayName("LUT-895: 기기·브라우저 언어(es)가 있으면 그 언어로 — 영어 문구(title_en)가 있는 미션도 스페인어로 번역한다")
    void contentLanguageHeaderWins() {
        Mission localized = mission(3L, "admin", "ko");
        localized.setTitleEn("Morning run");
        when(translationService.translateContents(eq(ContentType.MISSION), anyList(), eq("es")))
                .thenReturn(
                        Map.of(
                                3L,
                                TranslationInfo.translated(
                                        "Correr por la mañana", "30 minutos al día", "ko", "es")));
        MissionResponse localizedResponse = response(3L);

        ContentLocaleContextHolder.setFromHeader("es-MX");
        try {
            missionTranslator.apply(List.of(localized), List.of(localizedResponse), "me", "en");
        } finally {
            ContentLocaleContextHolder.reset();
        }

        assertThat(localizedResponse.getTranslation().isTranslated()).isTrue();
        assertThat(localizedResponse.getTranslation().getTargetLocale()).isEqualTo("es");
    }

    @Test
    @DisplayName("미션이나 응답이 비어 있으면 번역 서비스를 부르지 않는다")
    void emptyInputs() {
        missionTranslator.apply(List.of(), List.of(response(1L)), "me", "ko");
        missionTranslator.apply(List.of(mission(1L, "a", "ko")), List.of(), "me", "ko");

        verify(translationService, never()).translateContents(any(), anyList(), anyString());
    }

    @Test
    @DisplayName("LUT-914: 제목만 번역 — 설명은 보내지 않고, 내가 만든 미션·그 언어 제목을 채운 미션은 원문")
    @SuppressWarnings("unchecked")
    void translateTitlesSendsTitleOnly() {
        Mission others = mission(1L, "master", "ko");
        Mission mine = mission(2L, "me", "ko");
        Mission localizedTitle = mission(3L, "admin", "ko");
        localizedTitle.setTitleEn("Morning run");
        // 설명만 영어로 채운 미션 — 제목은 대표 컬럼(한국어)이 나가므로 제목 번역 대상
        Mission localizedDescriptionOnly = mission(4L, "admin", "ko");
        localizedDescriptionOnly.setDescriptionEn("30 minutes a day");
        TranslationInfo translated = TranslationInfo.translated("Morning run", null, "ko", "en");
        when(translationService.translateContents(eq(ContentType.MISSION), anyList(), eq("en")))
                .thenReturn(Map.of(1L, translated));

        Map<Long, TranslationInfo> result =
                missionTranslator.translateTitles(
                        List.of(others, mine, localizedTitle, localizedDescriptionOnly),
                        "me",
                        "en");

        ArgumentCaptor<List<BatchItem>> items = ArgumentCaptor.forClass(List.class);
        verify(translationService)
                .translateContents(eq(ContentType.MISSION), items.capture(), eq("en"));
        assertThat(items.getValue())
                .containsExactly(
                        new BatchItem(1L, "아침 달리기", null, "ko"),
                        new BatchItem(4L, "아침 달리기", null, "ko"));
        assertThat(result.get(1L)).isSameAs(translated);
        assertThat(result.get(2L).isTranslated()).isFalse();
        assertThat(result.get(3L).isTranslated()).isFalse();
        // 번역 서비스가 결과를 주지 않은 미션은 원문(원문 언어만)
        assertThat(result.get(4L).isTranslated()).isFalse();
        assertThat(result.get(4L).getSourceLocale()).isEqualTo("ko");
    }

    @Test
    @DisplayName("LUT-914: 제목만 번역도 기기·브라우저 언어(es)를 따른다 — 영어 제목이 있어도 스페인어로")
    void translateTitlesFollowsContentLanguage() {
        Mission localized = mission(3L, "admin", "ko");
        localized.setTitleEn("Morning run");
        when(translationService.translateContents(eq(ContentType.MISSION), anyList(), eq("es")))
                .thenReturn(
                        Map.of(
                                3L,
                                TranslationInfo.translated(
                                        "Correr por la mañana", null, "ko", "es")));

        ContentLocaleContextHolder.setFromHeader("es-MX");
        Map<Long, TranslationInfo> result;
        try {
            result = missionTranslator.translateTitles(List.of(localized), null, "en");
        } finally {
            ContentLocaleContextHolder.reset();
        }

        assertThat(result.get(3L).isTranslated()).isTrue();
        assertThat(result.get(3L).getTitle()).isEqualTo("Correr por la mañana");
        assertThat(result.get(3L).getContent()).isNull();
    }
}
