package io.pinkspider.leveluptogethermvp.towerservice.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.global.translation.message.MessageTranslationRequester;
import io.pinkspider.global.translation.message.MessageTranslationType;
import io.pinkspider.global.translation.message.TranslatableMessage;
import io.pinkspider.leveluptogethermvp.towerservice.application.TowerChatService;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerChatException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerChatHistoryResponse;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerChatMessage;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("TowerChatTranslationSource — 탑 채팅 번역 원문·권한 (LUT-894)")
class TowerChatTranslationSourceTest {

    private static final Long INSTANCE_ID = 3L;

    @Mock private TowerChatService towerChatService;

    @InjectMocks private TowerChatTranslationSource source;

    private static TowerChatMessage message(String id, String content, boolean masked) {
        return new TowerChatMessage(
                id,
                INSTANCE_ID,
                1L,
                "user-1",
                null,
                "닉네임",
                content,
                masked,
                LocalDateTime.now(),
                null);
    }

    @Test
    @DisplayName("종류는 TOWER_CHAT")
    void type() {
        assertThat(source.type()).isEqualTo(MessageTranslationType.TOWER_CHAT);
    }

    @Test
    @DisplayName("점유자면 이력 API 와 같은 경로로 읽어 요청한 ID 만, 가린(처리된) 문장을 돌려준다")
    void loadsProcessedHistoryMessages() {
        TowerChatMessage masked = message("m-1", "이 ** 뭐야", true);
        TowerChatMessage other = message("m-2", "안녕", false);
        TowerChatMessage noId = message(null, "아이디 없음", false);
        when(towerChatService.history(INSTANCE_ID, null, "visitor-key"))
                .thenReturn(
                        new TowerChatHistoryResponse(INSTANCE_ID, List.of(masked, other, noId)));

        List<TranslatableMessage> result =
                source.load(
                        INSTANCE_ID,
                        List.of("m-1", "gone"),
                        new MessageTranslationRequester(null, "visitor-key"));

        assertThat(result)
                .containsExactly(
                        new TranslatableMessage(
                                "m-1", TowerChatTranslationSource.cacheIdOf("m-1"), "이 ** 뭐야"));
    }

    @Test
    @DisplayName("그 방 점유자가 아니면(150301) 묶음 번역의 403 000203 으로 바꾼다")
    void notOccupantForbidden() {
        when(towerChatService.history(INSTANCE_ID, "user-9", null))
                .thenThrow(TowerChatException.notInInstance());

        assertThatThrownBy(
                        () ->
                                source.load(
                                        INSTANCE_ID,
                                        List.of("m-1"),
                                        new MessageTranslationRequester("user-9", null)))
                .isInstanceOf(MessageTranslationException.class)
                .extracting("code")
                .isEqualTo(MessageTranslationException.CODE_FORBIDDEN);
    }

    @Test
    @DisplayName("캐시 ID 는 같은 메시지 ID 면 늘 같고, 양수이며, UUID 1만 개에서 겹치지 않는다")
    void cacheIdStable() {
        String id = "6f1c2c1e-3f1a-4a4b-9c55-0c1d2e3f4a5b";
        assertThat(TowerChatTranslationSource.cacheIdOf(id))
                .isEqualTo(TowerChatTranslationSource.cacheIdOf(id))
                .isNotNegative();

        Set<Long> seen = new HashSet<>();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            ids.add(UUID.randomUUID().toString());
        }
        ids.forEach(each -> seen.add(TowerChatTranslationSource.cacheIdOf(each)));
        assertThat(seen).hasSize(ids.size());
        assertThat(seen).allMatch(value -> value >= 0);
    }
}
