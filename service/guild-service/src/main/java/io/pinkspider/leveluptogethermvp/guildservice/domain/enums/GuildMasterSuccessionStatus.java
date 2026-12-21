package io.pinkspider.leveluptogethermvp.guildservice.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** LUT-969: 길드 마스터 자동 승계 기록의 상태 */
@Getter
@RequiredArgsConstructor
public enum GuildMasterSuccessionStatus {
    NOTICED("예고함 — 기한이 지나면 넘긴다"),
    TRANSFERRED("마스터를 넘김"),
    CANCELED("예고를 거둠");

    private final String description;
}
