package io.pinkspider.leveluptogethermvp.profanity.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.profanity.domain.enums.ProfanitySeverity;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** LUT-887: 탑 채팅(LUT-633)에서 꺼낸 금칙어 가림 규칙 — 탑 채팅과 선물 메시지가 같이 쓴다. */
class ProfanityMaskerTest {

    private static Map<String, String> words() {
        Map<String, String> words = new LinkedHashMap<>();
        words.put("바보", "LOW");
        words.put("멍청이", "MEDIUM");
        words.put("shit", "HIGH");
        words.put("이상한값", "WHATEVER");
        words.put("널심각도", null);
        words.put("", "LOW");
        return words;
    }

    @Test
    @DisplayName("깨끗한 문장·빈 문장·빈 목록은 그대로 통과")
    void clean() {
        ProfanityMasker.Result result = ProfanityMasker.moderate("오늘도 레벨업!", words());
        assertThat(result.content()).isEqualTo("오늘도 레벨업!");
        assertThat(result.masked()).isFalse();
        assertThat(result.rejected()).isFalse();
        assertThat(result.maxSeverity()).isNull();
        assertThat(result.matchedWords()).isEmpty();

        assertThat(ProfanityMasker.moderate(null, words()).content()).isNull();
        assertThat(ProfanityMasker.moderate("  ", words()).rejected()).isFalse();
        assertThat(ProfanityMasker.moderate("바보", Map.of()).masked()).isFalse();
        assertThat(ProfanityMasker.moderate("바보", null).masked()).isFalse();
    }

    @Test
    @DisplayName("LOW·MEDIUM 은 그 단어만 ** 로 가린다 — 글자 사이 공백·특수문자도 잡는다")
    void masks() {
        ProfanityMasker.Result result = ProfanityMasker.moderate("야 바보야 멍 청 이 같이 굴지마", words());
        assertThat(result.content()).isEqualTo("야 **야 ** 같이 굴지마");
        assertThat(result.masked()).isTrue();
        assertThat(result.rejected()).isFalse();
        assertThat(result.maxSeverity()).isEqualTo(ProfanitySeverity.MEDIUM);
        assertThat(result.matchedWords()).containsExactly("바보", "멍청이");
    }

    @Test
    @DisplayName("HIGH 가 하나라도 있으면 글 전체를 거절한다 (content null)")
    void rejectsHigh() {
        ProfanityMasker.Result result = ProfanityMasker.moderate("this is S.h.I.t and 바보", words());
        assertThat(result.rejected()).isTrue();
        assertThat(result.content()).isNull();
        assertThat(result.maxSeverity()).isEqualTo(ProfanitySeverity.HIGH);
    }

    @Test
    @DisplayName("모르는 심각도·null 심각도는 MEDIUM 으로 본다")
    void unknownSeverityIsMedium() {
        assertThat(ProfanityMasker.moderate("이상한값이다", words()).maxSeverity())
                .isEqualTo(ProfanitySeverity.MEDIUM);
        assertThat(ProfanityMasker.moderate("널심각도다", words()).maxSeverity())
                .isEqualTo(ProfanitySeverity.MEDIUM);
    }

    @Test
    @DisplayName("normalize 는 소문자 + 글자·숫자만, mask 는 글자 사이 기호를 허용한다")
    void helpers() {
        assertThat(ProfanityMasker.normalize("S.h-I t 바 보!")).isEqualTo("shit바보");
        assertThat(ProfanityMasker.mask("ab c d", "abc")).isEqualTo("** d");
        assertThat(ProfanityMasker.MASK).isEqualTo("**");
    }
}
