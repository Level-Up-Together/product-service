package io.pinkspider.leveluptogethermvp.guildservice.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** LUT-969: 예고해 둔 길드 마스터 자동 승계를 거둔 까닭 */
@Getter
@RequiredArgsConstructor
public enum GuildMasterSuccessionCancelReason {
    MASTER_ATTENDED("마스터가 예고 뒤에 출석함"),
    MASTER_CHANGED("그사이 마스터가 바뀜(직접 위임·회원 탈퇴)"),
    GUILD_CLOSED("길드가 해체되거나 정지됨");

    private final String description;
}
