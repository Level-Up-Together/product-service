package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 목록 정렬의 "부위" 순서는 JPQL 안에 손으로 적은 CASE 식이다({@link AvatarPartRepository#SLOT_ORDER}). 부위 enum 에 값을
 * 더하고 이 식을 안 고치면 오류 없이 그 부위만 맨 뒤로 간다 — 둘이 같은지 여기서 본다. 식이 실제로 도는지는 app 의 H2 통합 테스트가 본다.
 */
@DisplayName("AvatarPartRepository 부위 정렬 식")
class AvatarPartRepositorySlotOrderTest {

    @Test
    @DisplayName("모든 부위가 enum 선언 순서 그대로 들어 있다")
    void slotOrderMatchesEnum() {
        StringBuilder expected = new StringBuilder("CASE");
        for (AvatarSlot slot : AvatarSlot.values()) {
            expected.append(" WHEN p.slot = ")
                    .append(AvatarSlot.class.getName())
                    .append('.')
                    .append(slot.name())
                    .append(" THEN ")
                    .append(slot.ordinal());
        }
        expected.append(" ELSE 99 END");

        assertThat(AvatarPartRepository.SLOT_ORDER).isEqualTo(expected.toString());
    }
}
