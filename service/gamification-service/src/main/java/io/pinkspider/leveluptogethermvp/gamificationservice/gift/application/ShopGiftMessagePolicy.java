package io.pinkspider.leveluptogethermvp.gamificationservice.gift.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftError;
import io.pinkspider.leveluptogethermvp.gamificationservice.gift.application.exception.ShopGiftException;
import io.pinkspider.leveluptogethermvp.profanity.application.ProfanityMasker;
import io.pinkspider.leveluptogethermvp.profanity.application.ProfanityValidationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * LUT-887: 선물 메시지(선택, 한 줄) 다듬기 — 줄바꿈·연속 공백을 한 칸으로 줄이고, 40자를 넘으면 거절(121009), 금칙어는 탑 채팅과 같은 규칙({@link
 * ProfanityMasker})으로 LOW·MEDIUM 은 {@code **} 로 가려 저장하고 HIGH 는 거절(121008)한다. 원문은 저장하지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ShopGiftMessagePolicy {

    /** 입력 글자 수 상한 — 유니코드 문자(코드 포인트) 단위 */
    public static final int MAX_LENGTH = 40;

    private final ProfanityValidationService profanityValidationService;

    /**
     * @return 저장할 메시지(가린 뒤 문장). 없거나 공백뿐이면 null
     */
    public String prepare(String raw) {
        if (raw == null) {
            return null;
        }
        String oneLine = raw.replaceAll("\\s+", " ").trim();
        if (oneLine.isEmpty()) {
            return null;
        }
        if (oneLine.codePointCount(0, oneLine.length()) > MAX_LENGTH) {
            throw new ShopGiftException(ShopGiftError.MESSAGE_TOO_LONG);
        }
        ProfanityMasker.Result result =
                ProfanityMasker.moderate(
                        oneLine, profanityValidationService.getActiveProfanityWordsWithSeverity());
        if (result.rejected()) {
            throw new ShopGiftException(ShopGiftError.MESSAGE_PROFANITY);
        }
        return result.content();
    }
}
