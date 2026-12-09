package io.pinkspider.leveluptogethermvp.towerservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.message.UserMessageTranslator;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcEntryRandomResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcEntryView;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-940: 탑 NPC 공개 글 번역 */
@ExtendWith(MockitoExtension.class)
class TowerNpcEntryTranslatorTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 9, 0, 0);

    @Mock private UserMessageTranslator userMessageTranslator;

    @InjectMocks private TowerNpcEntryTranslator translator;

    private static TowerNpcEntryView entry(long id, String body) {
        return new TowerNpcEntryView(id, body, null, 1234, "tag", null, false, AT, null);
    }

    @Test
    @DisplayName("목록의 글을 한 번에 번역해 글마다 싣는다 (번역 안 된 글은 그대로)")
    void translatesAll() {
        TranslationInfo info = TranslationInfo.translated("Merry Christmas", "ko", "en");
        when(userMessageTranslator.translate(
                        ContentType.TOWER_NPC_ENTRY, Map.of(1L, "메리 크리스마스", 2L, "ㅋ"), "en"))
                .thenReturn(Map.of(1L, info));

        TowerNpcEntryRandomResponse result =
                translator.translate(
                        new TowerNpcEntryRandomResponse(
                                List.of(entry(1L, "메리 크리스마스"), entry(2L, "ㅋ")), 2L),
                        "en");

        assertThat(result.entries().get(0).translation()).isEqualTo(info);
        assertThat(result.entries().get(1).translation()).isNull();
        assertThat(result.total()).isEqualTo(2L);
    }

    @Test
    @DisplayName("번역 결과가 없으면 응답을 그대로 돌려준다 (번역 꺼짐·실패)")
    void unchangedWhenNothingTranslated() {
        TowerNpcEntryRandomResponse response =
                new TowerNpcEntryRandomResponse(List.of(entry(1L, "소원")), 1L);
        when(userMessageTranslator.translate(any(), any(), any())).thenReturn(Map.of());

        assertThat(translator.translate(response, "en")).isSameAs(response);
    }

    @Test
    @DisplayName("글이 없으면 번역하지 않는다")
    void empty() {
        TowerNpcEntryRandomResponse response = new TowerNpcEntryRandomResponse(List.of(), 0L);

        assertThat(translator.translate(response, "en")).isSameAs(response);
        verifyNoInteractions(userMessageTranslator);
    }
}
