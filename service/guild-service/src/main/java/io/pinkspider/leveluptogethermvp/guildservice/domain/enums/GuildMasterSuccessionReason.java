package io.pinkspider.leveluptogethermvp.guildservice.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** LUT-969: 길드 마스터가 자동으로 넘어가는 까닭 */
@Getter
@RequiredArgsConstructor
public enum GuildMasterSuccessionReason {
    INACTIVE("마스터가 오래 출석하지 않음"),
    WITHDRAWAL("마스터가 회원 탈퇴함");

    private final String description;
}
