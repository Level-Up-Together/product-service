package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;

import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.profanity.application.ProfanityValidationService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** LUT-887: 선물 메시지 — 한 줄 40자, 금칙어는 탑 채팅과 같은 규칙(LOW·MEDIUM 가림, HIGH 거절). */
@ExtendWith(MockitoExtension.class)
class ShopGiftMessagePolicyTest {

    @Mock private ProfanityValidationService profanityValidationService;

    @InjectMocks private ShopGiftMessagePolicy policy;

    @BeforeEach
    void words() {
        Map<String, String> words = new LinkedHashMap<>();
        words.put("바보", "LOW");
        words.put("멍청이", "MEDIUM");
        words.put("shit", "HIGH");
        lenient()
                .when(profanityValidationService.getActiveProfanityWordsWithSeverity())
                .thenReturn(words);
    }

    @Test
    @DisplayName("메시지가 없거나 공백뿐이면 null — 금칙어 목록도 읽지 않는다")
    void emptyMessage() {
        assertThat(policy.prepare(null)).isNull();
        assertThat(policy.prepare("   \n\t ")).isNull();
        verifyNoInteractions(profanityValidationService);
    }

    @Test
    @DisplayName("줄바꿈·연속 공백은 한 칸으로 줄여 한 줄로 만든다")
    void collapsesToOneLine() {
        assertThat(policy.prepare("  생일\n축하해!   늘  고마워 ")).isEqualTo("생일 축하해! 늘 고마워");
    }

    @Test
    @DisplayName("40자까지는 통과, 41자부터 121009 (이모지는 한 글자로 센다)")
    void lengthLimit() {
        String forty = "가".repeat(40);
        assertThat(policy.prepare(forty)).isEqualTo(forty);
        String emojiForty = "🎁".repeat(40);
        assertThat(policy.prepare(emojiForty)).isEqualTo(emojiForty);

        assertThatThrownBy(() -> policy.prepare("가".repeat(41)))
                .isInstanceOfSatisfying(
                        ShopGiftException.class,
                        e -> assertThat(e.getError()).isEqualTo(ShopGiftError.MESSAGE_TOO_LONG));
    }

    @Test
    @DisplayName("LOW·MEDIUM 금칙어는 그 단어만 ** 로 가려 저장한다 (글자 사이 특수문자 우회 포함)")
    void masksLowAndMedium() {
        assertThat(policy.prepare("이 바보야 멍.청.이 선물이다")).isEqualTo("이 **야 ** 선물이다");
    }

    @Test
    @DisplayName("HIGH 금칙어가 있으면 121008 로 거절한다")
    void rejectsHigh() {
        assertThatThrownBy(() -> policy.prepare("s.h.i.t 선물"))
                .isInstanceOfSatisfying(
                        ShopGiftException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(ShopGiftError.MESSAGE_PROFANITY);
                            assertThat(e.getCode()).isEqualTo("121008");
                            assertThat(e.getStatus().value()).isEqualTo(400);
                        });
    }
}
