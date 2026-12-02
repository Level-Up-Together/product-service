package io.pinkspider.leveluptogethermvp.towerservice.application.chat;

import io.pinkspider.leveluptogethermvp.profanity.application.ProfanityMasker;
import io.pinkspider.leveluptogethermvp.profanity.application.ProfanityValidationService;
import io.pinkspider.leveluptogethermvp.profanity.domain.enums.ProfanitySeverity;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * LUT-633: 채팅 금칙어 처리. 어드민 비속어 목록(분류·심각도·사용 여부, 캐시 {@code profanityWords} — 어드민 변경 시 evict)을 쓴다.
 *
 * <ul>
 *   <li>비교는 공백·특수문자를 지운 소문자 문장으로 한다(기본 우회 방지: "ㅅ ㅂ", "s.h.i.t").
 *   <li>LOW·MEDIUM — 해당 단어만 {@code **} 로 가리고 전송. MEDIUM 반복은 {@link TowerChatGuard} 가 제한.
 *   <li>HIGH — 메시지 전체 거부(150305). 원문은 운영 로그에만.
 * </ul>
 *
 * <p>LUT-887: 가리는 규칙 자체는 {@link ProfanityMasker}(공용 순수 함수)로 옮겼다 — 선물 메시지가 같은 규칙을 쓴다. 여기는 단어 목록을 읽어
 * 그 함수에 넘기기만 한다(동작은 그대로).
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TowerChatModerationService {
    static final String MASK = ProfanityMasker.MASK;

    private final ProfanityValidationService profanityValidationService;

    public record ModerationResult(
            String content,
            boolean masked,
            boolean rejected,
            ProfanitySeverity maxSeverity,
            List<String> matchedWords) {
        public static ModerationResult clean(String content) {
            return new ModerationResult(content, false, false, null, List.of());
        }
    }

    public ModerationResult moderate(String content) {
        if (content == null || content.isBlank()) {
            return ModerationResult.clean(content);
        }
        ProfanityMasker.Result result =
                ProfanityMasker.moderate(
                        content, profanityValidationService.getActiveProfanityWordsWithSeverity());
        return new ModerationResult(
                result.content(),
                result.masked(),
                result.rejected(),
                result.maxSeverity(),
                result.matchedWords());
    }

    /** 소문자 + 글자·숫자만 */
    static String normalize(String text) {
        return ProfanityMasker.normalize(text);
    }

    /** 원문에서 글자 사이 공백·특수문자를 허용하며 단어를 찾아 {@code **} 로 바꾼다 */
    static String mask(String content, String normalizedWord) {
        return ProfanityMasker.mask(content, normalizedWord);
    }
}
